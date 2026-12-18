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

## 확인할 것

- 백엔드 컨테이너에는 `docker-compose.prod.yml`의 `environment`에 적은 값만 들어간다. `.env`에 새 변수를 추가하면 거기에도 적는다.

- 서버·JVM 시간대는 `Asia/Seoul`. UTC로 띄우면 DB에 저장되는 시각이 9시간 밀린다.
- prod 프로필에는 목 로그인이 없다. 로그인은 구글·네이버 실제 계정으로 한다.
- 정산은 매일 00:30에 전날 것까지 돈다.
- 무료 플랜 크레딧은 결제 콘솔의 Credits에서 본다. 예산 알림을 하나 걸어 둔다.
