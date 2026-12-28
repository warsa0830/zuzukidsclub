#!/usr/bin/env bash
# Run ON THE SERVER once, as the ubuntu user:  bash server-setup.sh
# Installs Java 17, MySQL, nginx, ufw, fail2ban, automatic security updates, and a swap file for the small server.
set -euo pipefail
sudo apt-get update
sudo DEBIAN_FRONTEND=noninteractive apt-get -y upgrade
sudo DEBIAN_FRONTEND=noninteractive apt-get -y install openjdk-17-jre-headless mysql-server nginx ufw fail2ban unattended-upgrades curl
sudo timedatectl set-timezone Asia/Kolkata

# 2 GB swap so a small server survives memory spikes
if ! swapon --show | grep -q swapfile; then
  sudo fallocate -l 2G /swapfile && sudo chmod 600 /swapfile && sudo mkswap /swapfile && sudo swapon /swapfile
  echo '/swapfile none swap sw 0 0' | sudo tee -a /etc/fstab >/dev/null
fi

# automatic security updates
sudo dpkg-reconfigure -f noninteractive unattended-upgrades

# fail2ban: bans addresses that keep guessing the SSH password/keys
sudo tee /etc/fail2ban/jail.d/zk.local >/dev/null <<'JAIL'
[sshd]
enabled = true
maxretry = 5
findtime = 10m
bantime = 1h
JAIL
sudo systemctl enable --now fail2ban

# folders
sudo mkdir -p /opt/zuzukidsclub /etc/ssl/cloudflare
sudo chown ubuntu:ubuntu /opt/zuzukidsclub
echo "Server software installed."
