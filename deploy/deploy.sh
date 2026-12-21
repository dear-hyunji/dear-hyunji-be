#!/usr/bin/env bash
# 서버에서 BE·FE를 main으로 맞추고 다시 띄운다. GitHub Actions가 SSH로 부르고, 손으로 돌려도 같다.
# 스크립트 자신도 git checkout으로 바뀔 수 있어 전부 main 함수 안에 둔다(bash가 끝까지 읽은 뒤 실행).
set -euo pipefail

main() {
  local app_dir="${APP_DIR:-$HOME/app}"
  local be_dir="$app_dir/dear-hyunji-be"
  local fe_dir="$app_dir/dear-hyunji-fe"
  local branch="${DEPLOY_BRANCH:-main}"
  local backup_dir="${BACKUP_DIR:-$HOME/backups}"
  local keep="${BACKUP_KEEP:-14}"
  local deploy_dir="$be_dir/deploy"
  local compose=(docker compose -f "$deploy_dir/docker-compose.prod.yml")

  # BE·FE 배포가 겹치면 하나만 돈다. 다른 쪽은 끝날 때까지 기다린다.
  exec 9>"$HOME/.deploy.lock"
  if ! flock -w 900 9; then
    echo "다른 배포가 15분 넘게 진행 중이라 멈춘다." >&2
    exit 1
  fi

  echo "== $(date '+%F %T') 배포 시작 ($branch)"
  cd "$deploy_dir"

  # 마이그레이션이 붙기 전에 DB를 떠 둔다. mysql이 안 떠 있으면(첫 배포) 건너뛴다.
  mkdir -p "$backup_dir"
  if [ -n "$("${compose[@]}" ps --status running -q mysql 2>/dev/null)" ]; then
    local dump="$backup_dir/db-$(date +%Y%m%d-%H%M%S).sql.gz"
    # 인허가데이터(약 129만 행)는 파일·API로 다시 채울 수 있어 구조만 뜬다. 복구 뒤 README 8번으로 다시 적재.
    "${compose[@]}" exec -T mysql sh -c '
      mysqldump -uroot -p"$MYSQL_ROOT_PASSWORD" --single-transaction --routines \
        --ignore-table="$MYSQL_DATABASE.public_business_licenses" "$MYSQL_DATABASE" &&
      mysqldump -uroot -p"$MYSQL_ROOT_PASSWORD" --no-data "$MYSQL_DATABASE" public_business_licenses
    ' | gzip > "$dump"
    echo "백업: $dump"
    ls -1t "$backup_dir"/db-*.sql.gz | tail -n +"$((keep + 1))" | xargs -r rm --
  else
    echo "mysql이 떠 있지 않아 백업을 건너뛴다."
  fi

  # 서버에서 고친 추적 파일이 있으면 checkout이 실패해서 멈춘다(덮어쓰지 않음). .env는 추적하지 않는다.
  for dir in "$be_dir" "$fe_dir"; do
    git -C "$dir" fetch --prune origin "$branch"
    git -C "$dir" checkout -B "$branch" "origin/$branch"
    echo "$(basename "$dir"): $(git -C "$dir" log --oneline -1)"
  done

  "${compose[@]}" up -d --build --remove-orphans
  docker image prune -f >/dev/null

  check_health "$deploy_dir/.env" || {
    "${compose[@]}" ps
    "${compose[@]}" logs --tail 80 backend web
    exit 1
  }
  echo "== $(date '+%F %T') 배포 끝"
}

# 서버 안에서 Caddy(443)로 바로 부른다. 공인 IP를 돌아 나가지 않게 --resolve로 127.0.0.1에 묶는다.
check_health() {
  local env_file="$1" guest planner
  guest="$(grep -E '^GUEST_HOST=' "$env_file" | cut -d= -f2-)"
  planner="$(grep -E '^PLANNER_HOST=' "$env_file" | cut -d= -f2-)"
  local urls=("https://$guest/api/regions" "https://$guest/" "https://$planner/")
  local url host code
  for url in "${urls[@]}"; do
    host="${url#https://}"
    host="${host%%/*}"
    # 백엔드는 뜨는 데 1~2분 걸린다. 5초마다 최대 3분 기다린다.
    for _ in $(seq 1 36); do
      code="$(curl -s -o /dev/null -w '%{http_code}' --max-time 5 --resolve "$host:443:127.0.0.1" "$url" || true)"
      [ "$code" = "200" ] && break
      sleep 5
    done
    echo "$code $url"
    [ "$code" = "200" ] || return 1
  done
}

main "$@"
exit
