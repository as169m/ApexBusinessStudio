# Apex Business Studio — PHP 8.1+ & MySQL Backend

Zero-dependency, ready-to-upload REST API backend for **Apex Business Studio**. Works out-of-the-box on **cPanel / Hostinger / Plesk shared hosting** (Apache) or **Ubuntu VPS** (Nginx + PHP-FPM) with **PHP 8.1+** and **MySQL 8.0 / MariaDB 10.6+**.

---

## 1. Quick Upload & Setup (cPanel / Hostinger)

1. **Create a MySQL Database & User** in cPanel -> *MySQL Databases* and grant ALL PRIVILEGES to the user.
2. **Import the Database Schema**: Open *phpMyAdmin*, select your new database, click **Import**, and upload `sql/schema.sql`.
3. **Upload the `backend-php/` folder** into your hosting folder (for example `public_html/apex-api/` or point a subdomain `api.yourdomain.com` directly to `backend-php/public/`).
4. **Create `.env`**: Copy `.env.example` to `.env` inside `backend-php/` and enter your real `DB_HOST`, `DB_NAME`, `DB_USER`, and `DB_PASS`.
   - Leave `BOOTSTRAP_SETUP_KEY` set to a secret passphrase if you want to protect the one-time admin registration call.
5. **Verify Health**: Visit `https://api.yourdomain.com/api/v1/health` in your browser. You should see:
   ```json
   { "ok": true, "database": "connected", "service": "Apex Business Studio PHP/MySQL API" }
   ```
6. **Connect the Android App**: Open **Apex Studio -> Settings -> Backend Endpoint** and paste:
   ```
   https://api.yourdomain.com/api/v1/health
   ```
   Then tap **Test & Sync** in Reports -> Sync & Audit!

---

## 2. First-Run Admin Setup (One-Time)

Create your initial Super Admin account and default company once. The endpoint automatically locks itself permanently after the first user is created:

```bash
curl -X POST https://api.yourdomain.com/api/v1/auth/setup \
  -H "Content-Type: application/json" \
  -d '{
    "full_name": "Founder Name",
    "email": "admin@yourdomain.com",
    "password": "ChooseAStrongPassword123!",
    "company_name": "Your Software Studio Pvt Ltd"
  }'
```

The response returns your `token` and `default_company_id`. Pass `Authorization: Bearer <token>` on all subsequent requests.

---

## 3. REST API Reference

| Method | Endpoint | Purpose |
|---|---|---|
| `GET` | `/api/v1/health` | Health & DB connectivity probe |
| `POST` | `/api/v1/auth/setup` | One-time Super Admin + company bootstrap |
| `POST` | `/api/v1/auth/login` | Sign in (returns Bearer token) |
| `GET` | `/api/v1/auth/me` | Active user profile & RBAC permissions |
| `POST` | `/api/v1/auth/logout` | Revoke active Bearer token |
| `POST` | `/api/v1/auth/users` | Create team member with RBAC role (Admin only) |
| `GET` / `POST` | `/api/v1/companies` | List or create company profiles |
| `GET` | `/api/v1/dashboard/summary?company_id=ID` | Live SQL financial & operational KPI rollup |
| `POST` | `/api/v1/sync/push` | Batch upsert/delete offline queue mutations |
| `GET` | `/api/v1/sync/pull?company_id=ID&since=MS` | Delta sync records changed since timestamp |
| `POST` | `/api/v1/backup/import?company_id=ID` | Import Android `schemaVersion: 4` JSON backup |
| `GET` | `/api/v1/backup/export?company_id=ID` | Export `schemaVersion: 4` JSON backup for Android |
| `GET/POST/PUT/DELETE` | `/api/v1/{resource}` & `/api/v1/{resource}/{id}` | Full CRUD for all 41 business resources |
| `GET` | `/api/v1/templates` | List all 10 built-in Invoice Studio PDF templates |
| `POST` | `/api/v1/invoices/calculate` | Server-authoritative GST, discount, HSN & Indian words calculator |
| `POST` | `/api/v1/invoices/{id}/issue` | Atomically issue a Draft invoice with sequential numbering |
| `POST` | `/api/v1/invoices/{id}/duplicate` | Clone an invoice with line items & template meta into a Draft |
| `GET` | `/api/v1/reports/aging?company_id=ID` | 5-bucket Receivables Aging report (net of Credit Notes) |
| `GET` | `/api/v1/reports/gst-summary?company_id=ID` | Aggregated GST HSN/SAC filing summary |

### Supported `{resource}` Slugs (41 Tables)
`clients`, `client-contacts`, `leads`, `followups`, `services`, `quotations`, `contracts`, `communication-logs`, `projects`, `tasks`, `bugs`, `milestones`, `change-requests`, `timesheets`, `sprints`, `test-cases`, `invoices`, `invoice-line-items`, `invoice-additional-charges`, `invoice-studio-meta`, `bank-accounts`, `credit-debit-notes`, `recurring-invoices`, `payments`, `expenses`, `vendors`, `renewals`, `servers`, `server-backups`, `monitors`, `incidents`, `maintenance-windows`, `deployments`, `code-files`, `knowledge-articles`, `campaigns`, `content-posts`, `portfolio`, `support-tickets`, `automations`, `activity-logs`.

### Recurring Invoices Cron Job (Optional)
Run daily via cPanel Cron Jobs or Linux crontab:
```bash
0 2 * * * /usr/bin/php /path/to/backend-php/cron/generate_recurring.php >> /var/log/apex_recurring.log 2>&1
```

---

## 4. VPS Deployment (Ubuntu + Nginx)

See `nginx.conf.example` for a ready-to-use HTTPS Nginx server block pointing `root` to `/var/www/apex-backend/public`.
