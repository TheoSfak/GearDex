# GearDex Routes — PHP + MariaDB Web Platform

Bilingual (EL / EN) route-plotting, sharing, and live GPS backend & web app for GearDex.

## Local Quick Start (Docker)

```bash
cd web
docker compose up --build
```

- Web app: http://localhost:8080
- MariaDB: `127.0.0.1:3306` (`geardex_routes` / `geardex` / `geardex_dev_pass`)
- Android emulator points to `http://10.0.2.2:8080`

## Manual Hosting (cPanel / VPS)

1. Requires **PHP 8.2+** (`pdo_mysql`, `openssl`, `mbstring`) and **MariaDB 10.6+**.
2. Import `sql/001_init.sql` into your database.
3. Point the web server document root to `web/public`.
4. Copy `.env.example` to `.env` and fill in `BASE_URL`, `DB_*`, and optionally `ORS_API_KEY` / `FIREBASE_PROJECT_ID`.
5. Replace the placeholder SHA-256 fingerprint in `public/.well-known/assetlinks.json`.
6. Schedule a cron job every 15 minutes:
   ```cron
   */15 * * * * php /path/to/web/cron/cleanup_live.php
   ```
