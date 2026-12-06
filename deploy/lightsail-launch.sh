#!/bin/bash
# Lightsail 인스턴스 생성 화면의 "Launch script" 칸에 붙여 넣는다 (Ubuntu 24.04 LTS).
# 처음 부팅할 때 root로 한 번 돈다. 진행 로그: /var/log/cloud-init-output.log
set -euxo pipefail

# 1) 스왑 2GB: Gradle 빌드와 JVM이 메모리를 순간적으로 많이 쓴다
if [ ! -f /swapfile ]; then
  fallocate -l 2G /swapfile && chmod 600 /swapfile && mkswap /swapfile && swapon /swapfile
  echo '/swapfile none swap sw 0 0' >> /etc/fstab
fi

# 2) Docker, Compose, Caddy(HTTPS 리버스 프록시) — 모두 Ubuntu 공식 저장소 패키지
export DEBIAN_FRONTEND=noninteractive
apt-get update
apt-get install -y docker.io docker-compose-v2 caddy git
systemctl enable --now docker
usermod -aG docker ubuntu

# 3) 코드 받기. 앱은 .env를 채운 뒤 직접 띄운다 (비밀번호를 스크립트에 넣지 않기 위해)
git clone https://github.com/jin3402/job-radar.git /opt/job-radar
cp /opt/job-radar/.env.example /opt/job-radar/.env
cp /opt/job-radar/config/profile.example.yml /opt/job-radar/config/profile.yml
chmod 600 /opt/job-radar/.env
chown -R ubuntu:ubuntu /opt/job-radar

# 4) 시간대: 로그를 한국 시간으로 (수집 cron은 앱 안에서 Asia/Seoul로 돈다)
timedatectl set-timezone Asia/Seoul
