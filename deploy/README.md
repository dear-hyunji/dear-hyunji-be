# EC2 배포 (시연용)

EC2 한 대에서 MySQL·백엔드·웹(Caddy)을 Docker Compose로 띄운다. Caddy가 두 FE 앱을 서빙하고 `/api`·`/oauth2`·`/login/oauth2`를 백엔드로 넘기며, https 인증서를 자동으로 받는다.

```
guest.<IP>.sslip.io    → 현지에게(여행자)   ┐
planner.<IP>.sslip.io  → 유빈이에게(현지)   ┴ Caddy :443 → backend:8080 → mysql:3306
```

## 1. EC2 만들기 (콘솔)

| 항목 | 값 |
|---|---|
| 리전 | 아시아 태평양(서울) ap-northeast-2 |
| AMI | Ubuntu Server 24.04 LTS |
| 인스턴스 유형 | t3.small (2GB). micro는 MySQL+Spring에 부족 |
| 키 페어 | 새로 만들어 `.pem` 보관 |
| 보안 그룹 | 22 = 내 IP, 80·443 = 0.0.0.0/0 |
| 스토리지 | 20GB gp3 |

만든 뒤 탄력적 IP를 할당해 인스턴스에 연결한다. IP가 `3.35.1.2`면 주소는 `guest.3-35-1-2.sslip.io`, `planner.3-35-1-2.sslip.io`.

## 2. 외부 콘솔 등록

- 구글 Cloud 콘솔 OAuth 클라이언트 → 승인된 리디렉션 URI
  - `https://guest.<IP>.sslip.io/login/oauth2/code/google`
  - `https://planner.<IP>.sslip.io/login/oauth2/code/google`
- 네이버 개발자센터 → Callback URL에 같은 두 주소(`.../naver`), 서비스 URL에 두 도메인
- 카카오 개발자 콘솔 → 플랫폼 Web 사이트 도메인에 `https://planner.<IP>.sslip.io`

## 3. 서버 준비 (SSH)

```bash
ssh -i dear-hyunji.pem ubuntu@<IP>
sudo timedatectl set-timezone Asia/Seoul
sudo fallocate -l 2G /swapfile && sudo chmod 600 /swapfile && sudo mkswap /swapfile && sudo swapon /swapfile
echo '/swapfile none swap sw 0 0' | sudo tee -a /etc/fstab
curl -fsSL https://get.docker.com | sudo sh
sudo usermod -aG docker ubuntu && exit
```

## 4. 코드 받고 설정

```bash
mkdir ~/app && cd ~/app
git clone -b develop https://github.com/dear-hyunji/dear-hyunji-be.git
git clone https://github.com/dear-hyunji/dear-hyunji-fe.git
cd dear-hyunji-be/deploy
cp .env.example .env && nano .env
```

비밀값은 `openssl rand -base64 32`로 만든다. `.env`는 서버에만 둔다.

## 5. 띄우기

```bash
docker compose -f docker-compose.prod.yml up -d --build
docker compose -f docker-compose.prod.yml logs -f backend
```

`Started DearHyunjiApplication`이 보이면 `https://guest.<IP>.sslip.io`로 접속한다. 첫 접속에 인증서 발급으로 몇 초 걸릴 수 있다.

## 6. 다시 배포

```bash
cd ~/app/dear-hyunji-be && git pull && cd ../dear-hyunji-fe && git pull
cd ../dear-hyunji-be/deploy && docker compose -f docker-compose.prod.yml up -d --build
```

## 7. DB 백업·복구

시연 전이나 다시 배포하기 전에 덤프를 떠 둔다. 볼륨(`mysql-data`)이 지워지면 이 파일로만 되살릴 수 있다.

```bash
cd ~/app/dear-hyunji-be/deploy
docker compose -f docker-compose.prod.yml exec -T mysql sh -c 'mysqldump -uroot -p"$MYSQL_ROOT_PASSWORD" --single-transaction --routines "$MYSQL_DATABASE"' > ~/backup-$(date +%m%d-%H%M).sql
docker compose -f docker-compose.prod.yml exec -T mysql sh -c 'mysql -uroot -p"$MYSQL_ROOT_PASSWORD" "$MYSQL_DATABASE"' < ~/backup-MMDD-HHMM.sql
```

## 8. 인허가데이터 초기 적재

장소 등록 때 식당·카페·숙소의 영업 상태를 확인하는 데이터다(ADR-0006). 전국 초기 적재는 파일로 한 번 하고, 그 뒤로는 백엔드가 매일 04:10 API로 바뀐 것만 받는다. 폐업일이 3년보다 오래된 사업장은 넣지 않는다.

1. 공공데이터포털에서 업종별 전국 파일(CSV)을 내려받아 서버 `~/licenses/`에 올린다(예: `scp -i dear-hyunji.pem general.csv ubuntu@<IP>:~/licenses/`).
2. 디스크를 확인하고(`df -h /`), 7번대로 DB를 백업한다.
3. 쓰지 않고 건수·열 매핑만 먼저 본다. 로그의 `열 매핑`에 MNG_NO·BPLC_NM·DAT_UPDT_PNT가 있어야 한다.

```bash
cd ~/app/dear-hyunji-be/deploy
flock ~/.deploy.lock docker compose -f docker-compose.prod.yml run --rm --no-deps -v ~/licenses:/data:ro \
  -e JAVA_TOOL_OPTIONS=-Xmx384m backend \
  --spring.profiles.active=prod,license-import --spring.main.web-application-type=none \
  --app.scheduling.enabled=false --app.public-business.import.dry-run=true \
  --app.public-business.import.files=GENERAL_RESTAURANT=/data/general.csv
```

4. 결과가 맞으면 `dry-run=true`를 빼고 같은 명령을 돌린다. 업종은 쉼표로 이어 한 번에 넣을 수 있다(`GENERAL_RESTAURANT=/data/a.csv,LODGING=/data/b.csv`). 업종 이름: `GENERAL_RESTAURANT`, `TOURIST_RESTAURANT`, `REST_RESTAURANT`, `BAKERY`, `LODGING`, `TOURIST_LODGING`, `FOREIGN_HOMESTAY`.

5. **이미 장소함에 있는 장소를 다시 확인한다.** 장소는 등록·복원 때만 확인하므로, 적재 전에 등록한 장소는 이걸 돌려야 "공공데이터 확인" 배지가 붙는다. 4번 명령의 `--app.public-business.import.files=...` 대신 `--app.public-business.import.recheck-library=true`를 넣어 돌린다(`dry-run=true`를 함께 주면 바꿀 건수만 본다). 4번과 한 번에 하려면 두 옵션을 같이 준다. 로그의 `장소함 영업 상태 재확인 끝 Result[...]`에서 `changed`가 올린 수, `closed`가 폐업으로 보이는 수(바꾸지 않음)다.

- 서버 메모리가 2GB라 적재 컨테이너는 힙을 384MB로 묶는다. 사용자가 없는 시간에 돌린다.
- 같은 파일을 다시 돌려도 된다. 관리번호 기준으로 원천 갱신 시점이 더 새로울 때만 덮어쓴다.
- 끝나면 업종마다 동기화 기준 시점이 파일의 가장 늦은 갱신 시점으로 맞춰진다. 초기 적재를 안 한 업종은 일간 동기화가 건너뛴다(API로 전국을 읽지 않음).
- 일간 동기화에는 `.env`의 `PUBLIC_DATA_SERVICE_KEY`가 있어야 한다. 결과는 `public_business_sync_states`의 `last_success_point`·`last_error`와 백엔드 로그(`인허가데이터 동기화`)로 본다.
- 04:10 무렵에는 초기 적재를 돌리지 않는다(같은 행을 동시에 쓰면 한쪽이 다시 시도해 느려진다).
- 명령 앞의 `flock ~/.deploy.lock`은 배포 스크립트(`deploy.sh`)와 같은 잠금이다. 배포 중이면 끝날 때까지 기다렸다가 적재하고, 적재 중에 온 배포는 적재가 끝난 뒤에 돈다(배포 전 백업·백엔드 재시작과 겹치지 않게). 배포는 15분까지만 기다리므로 적재가 그보다 길면 그사이 온 배포가 실패한다. 적재 뒤 Actions의 Deploy를 다시 돌리면 된다.

## 확인할 것

- 백엔드 컨테이너에는 `docker-compose.prod.yml`의 `environment`에 적은 값만 들어간다. `.env`에 새 변수를 추가하면 거기에도 적는다.

- 서버·JVM 시간대는 `Asia/Seoul`. UTC로 띄우면 DB에 저장되는 시각이 9시간 밀린다.
- prod 프로필에는 목 로그인이 없다. 로그인은 구글·네이버 실제 계정으로 한다.
- 정산은 매일 00:30에 전날 것까지 돈다.
- 인허가데이터 동기화는 매일 04:10에 돈다(8번).
- 무료 플랜 크레딧은 결제 콘솔의 Credits에서 본다. 예산 알림을 하나 걸어 둔다.
