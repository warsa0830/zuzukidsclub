> **Superseded:** the complete, newer guide is `ZuzuKidsClub-GoLive-Guide.pdf` (AWS account, Lightsail, GitHub auto-deploy, Cloudflare, costs, fraud protection). It uses a Cloudflare origin certificate instead of certbot.

# ZuzuKidsClub – Deployment guide (Ubuntu server, step by step)

The shop is ONE Spring Boot jar (it also serves the React site) plus a MySQL database.
Plan: one small Linux server in India (Mumbai or Bangalore) running Java + MySQL + nginx + free HTTPS.

## 0. What you need before you start
- A domain name (e.g. zuzukidsclub.com or .in) from any registrar (GoDaddy, Namecheap, Hostinger, Cloudflare).
- A cloud account: AWS Lightsail (region Mumbai) or DigitalOcean (region Bangalore).
- Your keys: Razorpay, Shiprocket, SendGrid (and Twilio if you use SMS/WhatsApp).
- On your own PC: Java 17, Maven, Node.js 18+.

## 1. Create the server
1. Lightsail: Create instance > Linux > OS only > Ubuntu 24.04 > region Mumbai > plan with **2 GB RAM** (about USD 12/month).
   DigitalOcean: Create Droplet > Ubuntu 24.04 > Bangalore > Basic **1 vCPU / 2 GB** (about USD 12/month).
2. Attach a **static/reserved IP** so the address never changes.
3. Firewall: allow ports **22 (SSH), 80 (HTTP), 443 (HTTPS)** only. Never open 3306 (MySQL) or 8080.
4. Point your domain: at your registrar (or Cloudflare) add an **A record** `@` and `www` -> server IP.

## 2. Install software (SSH into the server)
```bash
sudo apt update && sudo apt -y upgrade
sudo apt -y install openjdk-17-jre-headless mysql-server nginx certbot python3-certbot-nginx ufw
sudo timedatectl set-timezone Asia/Kolkata
```

## 3. Create the database
```bash
sudo mysql
```
```sql
CREATE DATABASE toysdb CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
CREATE USER 'zuzu'@'localhost' IDENTIFIED BY 'PUT-A-LONG-RANDOM-PASSWORD';
GRANT ALL ON toysdb.* TO 'zuzu'@'localhost';
EXIT;
```

## 4. Build on your PC and upload
```bash
cd frontend
npm install
npm run deploy          # builds React and copies it into backend/src/main/resources/static
cd ../backend
mvn clean package -DskipTests
```
Upload the jar (and your admin photo folder if you already have one):
```bash
ssh ubuntu@YOUR_SERVER_IP "sudo mkdir -p /opt/zuzukidsclub && sudo chown ubuntu /opt/zuzukidsclub"
scp target/zuzukidsclub-0.0.1.jar ubuntu@YOUR_SERVER_IP:/opt/zuzukidsclub/app.jar
```

## 5. Settings (environment file)
Create `/etc/zuzukidsclub.env` (`sudo nano /etc/zuzukidsclub.env`, then `sudo chmod 600 /etc/zuzukidsclub.env`):
```
APP_PRODUCTION=true
APP_BASE_URL=https://www.zuzukidsclub.com
DB_HOST=localhost
DB_NAME=toysdb
DB_USER=zuzu
DB_PASSWORD=the-password-from-step-3
ADMIN_EMAIL=your-admin-email
ADMIN_PASSWORD=a-NEW-strong-password
SHOP_NAME=ZuzuKidsClub
SHOP_ADDRESS=ANP ATLANTIS, Pune, Maharashtra
SHOP_PHONE=+91 your number
SHOP_EMAIL=your shop email
SHOP_GSTIN=your GSTIN
RAZORPAY_KEY_ID=...
RAZORPAY_KEY_SECRET=...
RAZORPAY_WEBHOOK_SECRET=...
SENDGRID_API_KEY=...
SENDGRID_FROM_EMAIL=...
SHIPROCKET_EMAIL=...
SHIPROCKET_PASSWORD=...
SHIP_PICKUP_PINCODE=411xxx
```
IMPORTANT: change `ADMIN_PASSWORD` (the default in the code is public in the project). Keep `OTP_SHOW_DEV_CODE=false`.

## 6. Run it as a service (starts on reboot, restarts on crash)
`sudo nano /etc/systemd/system/zuzukidsclub.service`
```
[Unit]
Description=ZuzuKidsClub shop
After=network.target mysql.service

[Service]
User=ubuntu
WorkingDirectory=/opt/zuzukidsclub
EnvironmentFile=/etc/zuzukidsclub.env
ExecStart=/usr/bin/java -Xms256m -Xmx640m -jar /opt/zuzukidsclub/app.jar
Restart=always
RestartSec=5

[Install]
WantedBy=multi-user.target
```
```bash
sudo systemctl daemon-reload
sudo systemctl enable --now zuzukidsclub
sudo journalctl -u zuzukidsclub -f      # watch the log; Ctrl+C to leave
```

## 7. nginx + free HTTPS
`sudo nano /etc/nginx/sites-available/zuzukidsclub`
```
server {
    listen 80;
    server_name zuzukidsclub.com www.zuzukidsclub.com;
    client_max_body_size 50M;           # admin photo/video uploads
    location / {
        proxy_pass http://127.0.0.1:8080;
        proxy_set_header Host $host;
        proxy_set_header X-Real-IP $remote_addr;
        proxy_set_header X-Forwarded-For $proxy_add_x_forwarded_for;
        proxy_set_header X-Forwarded-Proto $scheme;
    }
}
```
```bash
sudo ln -s /etc/nginx/sites-available/zuzukidsclub /etc/nginx/sites-enabled/
sudo rm -f /etc/nginx/sites-enabled/default
sudo nginx -t && sudo systemctl reload nginx
sudo certbot --nginx -d zuzukidsclub.com -d www.zuzukidsclub.com   # free HTTPS, auto-renews
```

## 8. Connect Razorpay and Shiprocket
- Razorpay webhook: `https://www.zuzukidsclub.com/api/payments/razorpay-webhook`, event `payment_link.paid`, same secret as `RAZORPAY_WEBHOOK_SECRET`.
- Shiprocket webhook: `https://www.zuzukidsclub.com/api/shipping/track-hook`, same token as `SHIPROCKET_WEBHOOK_TOKEN`.

## 9. Backups (do this on day one)
- Turn on the provider's automatic snapshots (Lightsail snapshots / DigitalOcean backups).
- Nightly database dump: `crontab -e`
```
0 2 * * * mysqldump -uzuzu -p'PASSWORD' toysdb | gzip > /opt/zuzukidsclub/backup-$(date +\%a).sql.gz
```
- Photos uploaded in admin live in the `uploads` folder next to the jar. Back it up too.

## 10. Updating the shop later
Build again (step 4), then:
```bash
scp target/zuzukidsclub-0.0.1.jar ubuntu@YOUR_SERVER_IP:/opt/zuzukidsclub/app.jar
ssh ubuntu@YOUR_SERVER_IP "sudo systemctl restart zuzukidsclub"
```

## 11. Be found on Google (SEO)
Already built into the app:
- `/sitemap.xml` (all pages and every visible toy) and `/robots.txt`.
- Every page is sent with its own title, description, canonical link and WhatsApp/Facebook preview picture. Each toy page also carries Google "Product" data (price in INR, in stock / out of stock, star rating when it has reviews).
- Cart, login, orders, wishlist, admin and search-result pages are marked "noindex" so Google skips them. A toy that is hidden or deleted answers "404 not found".
- `/feeds/google-merchant.xml` - a product feed for Google Merchant Center.

What you do:
1. Open https://search.google.com/search-console > add your domain > verify (DNS record) > Sitemaps > submit `https://www.zuzukidsclub.com/sitemap.xml`. Do the same in Bing Webmaster Tools.
2. Test one toy page at https://search.google.com/test/rich-results (paste a toy link). It should show "Product" with no errors.
3. **Google Merchant Center** (free): create an account, verify your website, then Products > Feeds > add a feed with "Scheduled fetch" and the address `https://www.zuzukidsclub.com/feeds/google-merchant.xml`. Your toys can then appear in free Google Shopping listings. Toys without a price or photo are left out.
4. Create a free **Google Business Profile** with the address ANP ATLANTIS, Pune (helps "toy shop near me").
5. Give every toy a clear name that people search for ("RC stunt car for kids 5+ years"), a 2-3 sentence description of your own, and a good first photo.
6. Share the shop on WhatsApp, Instagram and Facebook; put the link in your Instagram bio.
7. Check Search Console once a week: it shows which searches bring people and any page errors.

Note: Google needs weeks to months to trust a new site. Nobody can promise page one.

## 12. Growing bigger
| Stage | Setup | Approx. cost per month |
|---|---|---|
| Launch | 1 server (2 GB) running app + MySQL, Cloudflare free in front | USD 12 + domain |
| Growing | App server 2-4 GB + separate managed MySQL (from about USD 15) | USD 27-40 |
| Busy | 2+ app servers, load balancer (Lightsail LB is USD 18), managed MySQL | USD 80-150+ |

Before running **more than one app server** you must move the `uploads` folder to shared storage (S3 / DigitalOcean Spaces),
because each server would otherwise have its own photos. Also check that rate limiting and login/OTP state do not live only in one server's memory.
Check prices on the provider's pricing page before buying; they change.
