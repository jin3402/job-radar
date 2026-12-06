# AWS Lightsail 배포

서버 한 대에 `app + PostgreSQL`(Docker Compose)과 Caddy(HTTPS)를 올린다. 앱은 `127.0.0.1:8080`에만 열고, 밖에서는 Caddy를 거쳐 443으로만 들어온다.

## 1단계. 인스턴스 만들기 (AWS 콘솔)
1. [Lightsail 콘솔](https://lightsail.aws.amazon.com/) → **Create instance**
2. 리전: **Seoul (ap-northeast-2)**
3. 플랫폼 **Linux/Unix** → Blueprint **OS Only → Ubuntu 24.04 LTS**
4. **Add launch script** → [`deploy/lightsail-launch.sh`](../deploy/lightsail-launch.sh) 내용 전체를 붙여 넣기
5. 요금제: **Dual-stack(IPv4) 2 GB / $12** 권장
   - 1 GB / $7도 스왑 2GB로 돌지만, Docker 안 Gradle 빌드 때 느리거나 멈출 수 있다.
   - IPv6-only 요금제는 고정 IP를 붙일 수 없어서 쓰지 않는다.
   - 서울 리전 금액은 생성 화면에 표시된 값을 기준으로 한다.
6. 이름 `job-radar` → **Create**
7. **Networking → Create static IP** → 이 인스턴스에 연결 (연결된 동안은 무료, 떼어 두면 과금)
8. 인스턴스 **Networking → IPv4 Firewall**: `SSH 22`, `HTTP 80`은 기본으로 있음 → **HTTPS 443 추가**

부팅 후 2~3분 기다린 뒤, 콘솔의 **Connect using SSH**(브라우저 터미널)에서 확인:
```bash
tail -n 5 /var/log/cloud-init-output.log   # 오류 없이 끝났는지
docker --version && caddy version && ls /opt/job-radar
```

## 2단계. 비밀값 채우고 띄우기 (SSH)
```bash
cd /opt/job-radar
nano .env                  # DATABASE_PASSWORD, JOBRADAR_ADMIN_PASSWORD, (있으면) API 키
nano config/profile.yml    # 내 관심 회사·경력 상한
docker compose up -d --build
curl -s localhost:8080/actuator/health   # {"status":"UP"}
```

## 3단계. HTTPS (Caddy)
도메인이 없으면 `<고정IP>.sslip.io` 주소를 그대로 쓸 수 있다 (예: `3.38.10.20.sslip.io`). Caddy가 인증서를 자동으로 받는다.
```bash
echo '<도메인>.sslip.io {
  reverse_proxy 127.0.0.1:8080
}' | sudo tee /etc/caddy/Caddyfile
sudo systemctl reload caddy
```
`.env`의 `JOBRADAR_DASHBOARD_URL`을 `https://<도메인>`으로 바꾸고 `docker compose up -d`.

## 업데이트
```bash
cd /opt/job-radar && git pull && docker compose up -d --build
```
