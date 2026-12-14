# College Stock & Inventory Management System

Role-based stock and indent management portal for an engineering college built with **Java 17+, Spring Boot 3, Spring MVC, Spring Data JPA, Spring Security, Thymeleaf (Bootstrap 5), Flyway, OpenPDF, Apache POI, and MySQL 8**.

---

## 1. Quick Start

### Option A: Local Maven + MySQL 8
```powershell
$env:SPRING_PROFILES_ACTIVE="dev"
$env:DB_USERNAME="root"
$env:DB_PASSWORD="your_mysql_password"
mvn spring-boot:run
```

### Option B: One-Command Docker Compose
```powershell
docker compose up --build
```
Open `http://localhost:8080` once healthy.

---

## 2. Profiles & Environment Variables

| Profile | Purpose | Required Env Vars |
| --- | --- | --- |
| `dev` *(default)* | Local MySQL 8 development (`format_sql: true`) | `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` (optional defaults provided) |
| `prod` | Production hardening (`secure` cookies, `format_sql: false`) | `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`, `BACKUP_DIR`, `UPLOADS_DIR`, `MYSQLDUMP_PATH` |
| `test` | H2 in `MODE=MySQL` for automated integration tests | None (runs automatically in `mvn test`) |

---

## 3. Seeded Users (`V4__seed_initial_data.sql`)

All sample accounts use password **`Password@123`** (BCrypt-hashed):

| Username | Role | Department |
| --- | --- | --- |
| `dept_cse` | `DEPARTMENT` | `CSE` |
| `ietw_admin` | `IETW` | `ADMIN` |
| `gsssr_admin` | `GSSSR` | `ADMIN` |

---

## 4. Role Menu Matrix

| Role | Accessible Menu & Capabilities |
| --- | --- |
| **`DEPARTMENT`** | Dashboard, Create Request, My Requests (simplified status), My Stock, Notifications, Change Password |
| **`IETW`** | Dashboard, Consolidation Desk, Distribution Desk (Largest-Remainder + adjust + issue), Central Stock (`INWARD`/`RETURN`/`ADJUSTMENT` only), Items Catalog (read-only), Notifications, Change Password |
| **`GSSSR`** | Dashboard (with backup health banner), Approval Desk, Central Stock (all types including `OUTWARD`), Items, Categories, Users, Reports & Import/Export (PDF/XLSX/CSV), Backups, Audit & Login Logs, Notifications, Change Password |

---

## 5. `RequestStatus` Transition & Visibility Table

| Internal `RequestStatus` | Meaning | Department-Visible Status |
| --- | --- | --- |
| `PENDING_IETW` | Raised by department, awaiting `IETW` consolidation | `Pending` |
| `CONSOLIDATED_BY_IETW` | Merged request under `ADMIN` department, awaiting `GSSSR` | `Pending` |
| `CONSOLIDATED` | Original department request absorbed into a merged request | `Pending` |
| `REJECTED_BY_GSSSR` | Rejected by `GSSSR`; originals return to `PENDING_IETW` (hidden from departments) | `Pending` |
| `APPROVED_BY_GSSSR` | Fully approved by `GSSSR`, awaiting `IETW` distribution | `Approved` |
| `PARTIALLY_APPROVED_BY_GSSSR` | Partially approved by `GSSSR`, awaiting `IETW` distribution | `Approved` |
| `PARTIALLY_ISSUED` | Some approved quantities issued to departments | `Partially Issued` |
| `ISSUED` | All approved quantities issued to departments | `Issued` |

---

## 6. Largest-Remainder (Hamilton) Distribution Algorithm

When `GSSSR` approves `A` units of an item across `k` source department requests with requested quantities `q_1 ... q_k` (`Q = sum(q_i)`):
1. If `A >= Q`, each department receives its full requested quantity `q_i`.
2. If `A < Q`, each department receives `floor((A * q_i) / Q)` whole units.
3. The leftover `R = A - sum(floor_i)` units are distributed `+1` each to the `R` departments with the largest exact remainders `(A * q_i) % Q` (ties broken by larger `q_i`, then lower `departmentId`).
4. `IETW` can adjust the proposed split before calling `DistributionService.issueStock`, which deducts central stock (`OUTWARD` via `StockService`) and increments `DepartmentInventory`.

---

## 7. Stock Locking, Backups & Security

- **Stock Concurrency:** All stock mutations go through `StockService`, which locks the item row via `@Lock(LockModeType.PESSIMISTIC_WRITE)` (`SELECT ... FOR UPDATE`), rejects negative resulting stock, and writes both `stock_transactions` and `stock_book`. `Item` also carries `@Version` for optimistic locking on metadata edits.
- **Backups:** Manual (`POST /admin/backups/create`) and daily `@Scheduled` (`inventory.backup.cron`, default `0 0 2 * * *`) backups generate timestamped `.sql` and `.zip` files in `BACKUP_DIR` and log to `backup.log`. `/backups/**` and `/uploads/**` are denied for direct web access.
- **Security:** BCrypt password hashing (min 8 chars), `sessionFixation().changeSessionId()`, `HttpOnly` + `SameSite=lax` cookies, CSRF protection, `UserStatusValidationFilter` re-validating `ACTIVE` status and `Role` on every request, and IP-tracked `ActivityLog` / `LoginHistory`.

---

## 8. End-to-End Verification Checklist

1. Department (`dept_cse`) raises a request → status `PENDING_IETW`.
2. `IETW` (`ietw_admin`) consolidates → `CONSOLIDATED_BY_IETW`.
3. `GSSSR` (`gsssr_admin`) rejects → originals return to `PENDING_IETW`; department still sees `"Pending"`.
4. `IETW` consolidates again → `GSSSR` approves → `IETW` distributes & issues → department `"My Stock"` increases.
5. `GSSSR` downloads Stock Book PDF + `.xlsx` export → `PdfExportLog` & `ActivityLog` recorded.
6. `GSSSR` creates manual backup → dashboard banner turns green (`alert-success`).
7. Stock rules: `INWARD 10` + `ADJUSTMENT -3` → balance `7`, `outwardQty = 3`; `IETW` direct `OUTWARD` returns `403`.

Run the full automated test suite (including `EndToEndWorkflowIntegrationTest` and `StockConcurrencyIntegrationTest`):
```powershell
mvn test
```

---

## 9. Improvements Over Original PHP System

- **Excel/CSV Import Ledger Consistency:** Importing **new** items with `quantity > 0` automatically creates an `INWARD` `StockTransaction` and `StockBook` entry so the ledger matches central stock from day one.
- **Row-Level Concurrency Control:** Replaced ad-hoc SQL updates with `PESSIMISTIC_WRITE` row locking + `@Version`.
- **Per-Request Session Re-Validation:** `UserStatusValidationFilter` immediately invalidates sessions if a user is deactivated or their role changes mid-session.
- **Strict Backup & Upload Isolation:** Stored outside static web roots with path-traversal protection and `.sql`/`.zip` extension whitelisting.
