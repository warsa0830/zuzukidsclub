# Running ZuzuKidsClub on MySQL

## 1. Start MySQL
Easiest: `docker compose up -d` (MySQL 8.4, database `toysdb`, root password `toys123` unless you set `DB_PASSWORD`).
Or use a MySQL 8 you already have: create nothing, the app creates the database `toysdb` if it is missing.

## 2. Start the app
Windows PowerShell:
```powershell
$env:DB_PASSWORD="toys123"
cd backend
mvn spring-boot:run
```
Variables: `DB_HOST` (localhost), `DB_PORT` (3306), `DB_NAME` (toysdb), `DB_USER` (root), `DB_PASSWORD`.
On first start the tables are created and the sample toys, categories and the admin account are added.

## 3. Your old H2 data
The old data lived in `backend/data/toysdb.mv.db`. It is not copied automatically. Test orders and test users can simply
be left behind. If you must keep real orders or customers, tell me and I will write a one-time copy tool for you.
Toys, categories and banners are re-created by the seeder, so re-check your product edits and photos in the admin page.

## 4. Before going live
* `APP_PRODUCTION=true` and a strong `ADMIN_PASSWORD` (the app refuses to start otherwise).
* A MySQL user that is not root (`CREATE USER 'toys'@'%' ...; GRANT ALL ON toysdb.* ...`), then set `DB_USER`/`DB_PASSWORD`.
* `DDL_AUTO=validate` once the tables exist.
* Back up daily: `scripts/backup-mysql.sh` (put it in cron). Test a restore once.
* Razorpay: set `RAZORPAY_KEY_ID`, `RAZORPAY_KEY_SECRET`, `RAZORPAY_WEBHOOK_SECRET` (see application.properties).
