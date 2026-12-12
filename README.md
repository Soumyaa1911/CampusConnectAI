# CampusConnectAI
### Premium campus lost & found management system

A full-stack application for students and college administrators. It uses a pastel light design, React + Vite + Axios + React Router + Framer Motion and a real Java 17 / Spring Boot 3 REST backend backed by MySQL 8. No permanent sample database or hardcoded dashboard counts are used.

## 1. What you need on your Windows laptop

- VS Code (open the extracted **CampusConnectAI** folder, not the ZIP itself).
- JDK 17 or 21 (set JAVA_HOME and add its bin directory to PATH).
- Node.js LTS (18+; 20 or 22 recommended), with npm.
- MySQL Server 8+ running, and your MySQL root password.
- Internet to download dependencies the first time. The Maven Wrapper is included: you do not need to separately install Maven or find mvn.cmd.
- Optional: an SMTP mailbox/account for actual emails.

Open the VS Code terminal using Terminal → New Terminal. Check:

```powershell
java -version
node -v
npm -v
mysql --version
```

If MySQL is not on PATH, open **MySQL 8.0 Command Line Client** from the Windows Start menu. Do not enter SQL in the PowerShell prompt.

## 2. Create the database one time

In the MySQL command line (the prompt is mysql>), enter:

```sql
CREATE DATABASE IF NOT EXISTS campusconnectai CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
SHOW DATABASES;
EXIT;
```

Flyway automatically creates all application tables at backend startup. Do not manually create the tables or run the migration twice. For a deployed installation, create a dedicated database account with permissions limited to this database instead of using root.

## 3. Configure the environment

Go to CampusConnectAI in the VS Code PowerShell terminal:

```powershell
Copy-Item .env.example .env
node -e "console.log(require('crypto').randomBytes(48).toString('base64url'))"
```

Copy the displayed random string. Open the new .env file with VS Code. Replace:
- DB_PASSWORD: your actual MySQL password, not a new password.
- JWT_SECRET: the generated random value.
- ADMIN_EMAIL: an email that starts with a letter; choose the administrator's email.
- ADMIN_PASSWORD: a password containing letters and digits, at least 8 characters.
- Leave MAIL_ENABLED=false until configured (email alerts then show explicit failure; reports are not falsely solved).

Keep other default fields unchanged for local testing. Values in .env are literal, without quotes or extra spaces. Never commit .env. Changing ADMIN_PASSWORD after first startup does not change an existing database admin password; choose it correctly initially.

## 4. Launch the project — easiest on Windows

From the **CampusConnectAI** directory in VS Code PowerShell:

```powershell
.\start.bat
```

Two command windows open. Wait for the backend to display "Started CampusConnectApplication" and the frontend to display "Local: http://localhost:5173/". The first run downloads Maven and Maven/npm dependencies.

Open **http://localhost:5173/** in Chrome or Edge. Do not use port 8080 as the frontend address; port 8080 is the REST API. To stop, press Ctrl+C in each server window.

### Manual start (two separate terminals, useful for troubleshooting)

Terminal 1: at project root, load .env into this PowerShell session and start backend:

```powershell
Get-Content .env | ForEach-Object {
  if ($_ -match '^([A-Z_][A-Z0-9_]*)=(.*)$') {
    [Environment]::SetEnvironmentVariable($Matches[1], $Matches[2], 'Process')
  }
}
cd backend
.\mvnw.cmd spring-boot:run
```

Terminal 2: open a new terminal at the project root:

```powershell
cd frontend
npm ci
npm run dev
```

If you installed Maven separately, you can use mvn spring-boot:run in backend, but the included wrapper is recommended.

Linux/macOS:

```bash
cp .env.example .env
# Edit .env as above, then:
chmod +x start.sh backend/mvnw
./start.sh
```

## 5. Try a user account and administrator account

**User:**
1. Register → Continue as User. Enter your full name, choose Student, Faculty, or Non-Teaching Staff, provide a valid mobile number and a college email that starts with a letter, then enter your department, academic year and matching strong passwords.
2. Log in as User. Create a lost report (e.g. Blue backpack, Library, Black zipper). The generated LC-ID and pending status appear in the dashboard and profile.
3. Browse active reports; click a report to see details and the non-sensitive public user profile.
4. Browse upcoming events and download the authenticated PDF.

**Administrator:**
1. Sign out; Log in → Continue as Administrator. Use ADMIN_EMAIL and ADMIN_PASSWORD that you configured in .env on the first launch. Administrator accounts are provisioned securely and cannot be created through public registration.
2. Go to Lost Reports and verify the report is present. Search or filter.
3. Open Found Items → Register found item. Use matching details. Review the similarity score and suggested user, or select a different active report manually.
4. Confirm the correct match. Only after confirmation is the Alert action available.
5. Request the alert. It is queued in the database; refresh delivery status after a few seconds. If SMTP is not configured or fails, the report remains OPEN and a failure reason appears, allowing retry.
6. After a successful SMTP submission, the report becomes SOLVED, the found item becomes MATCHED, and the solved statistic comes directly from the database.
7. For a found item with no suggested match, use Send general found-item alert. Confirm before sending. Each registered user receives the administration-office message in a separate email. Repeated requests do not enqueue already sent recipients.
8. Open Events Management, publish a future event with a PDF (under 10 MB), edit it, download it, or delete it. Publishing or changing an event automatically queues an email notification for each registered user; unchanged edits do not send duplicates. User events are ordered by date.
9. Registered Users shows roles, contact numbers, history and statistics. Deleting a user account requires confirmation and also removes its reports and notifications. Expired report history is separate from active reports.

## 6. Send real emails with Gmail SMTP (optional)

For your own Gmail mailbox, enable two-step verification and create an App Password if your Google account supports it. In .env:
```
MAIL_ENABLED=true
MAIL_HOST=smtp.gmail.com
MAIL_PORT=587
MAIL_USERNAME=your_mailbox@gmail.com
MAIL_PASSWORD=your_app_password
MAIL_FROM=your_mailbox@gmail.com
MAIL_SMTP_AUTH=true
MAIL_SMTP_STARTTLS=true
```
Use the app password without spaces. Do not use your normal Gmail password. Restart the backend so new settings take effect. You may also use your institution's SMTP settings. Test with a real student mailbox you control before sending notifications to a campus.

The app queues notifications in a unique database outbox and sends at most 10 per worker iteration. Resolution happens only after JavaMailSender returns successfully. Provider acceptance does not prove inbox delivery. SMTP cannot guarantee exactly-once delivery if a server accepts a message and the connection subsequently fails; verify provider logs before retrying a FAILED notice. An interrupted worker leaves a SENDING row rather than automatically resending it, to avoid duplicate emails. An administrator/database operator must reconcile ambiguous SENDING rows against provider logs before retrying or finalizing. The app does not pretend emails are sent if MAIL_ENABLED=false.

## 7. Project structure

```
CampusConnectAI/
├── frontend/
│   ├── src/
│   │   ├── App.jsx              # Pages, routing, UI components
│   │   ├── api.js               # Axios API + JWT
│   │   ├── validation.js       # Form validation
│   │   ├── validation.test.js  # Frontend unit tests
│   │   ├── styles.css          # Consistent responsive light design
│   │   └── main.jsx
│   ├── package.json
│   ├── package-lock.json
│   └── vite.config.js
├── backend/
│   ├── .mvn/wrapper/
│   ├── mvnw / mvnw.cmd
│   ├── pom.xml
│   └── src/
│       ├── main/java/com/campusconnect/
│       │   ├── CampusConnectApplication.java
│       │   ├── SecurityConfig.java   # JWT and role enforcement
│       │   ├── CampusApi.java        # REST APIs + persistence
│       │   ├── Matching.java         # Text similarity
│       │   ├── Jobs.java             # Email outbox and expiration
│       │   └── Account, Report, FoundItem, CampusEvent and history entities
│       ├── main/resources/
│       │   ├── application.properties
│       │   └── db/migration/V1__initial.sql
│       └── test/java/com/campusconnect/
├── uploads/
├── .env.example
├── start.bat
├── start.sh
└── README.md
```

## 8. Tests and build

Frontend:
```powershell
cd frontend
npm ci
npm test
npm run build
```

Backend (in its own terminal):
```powershell
cd backend
.\mvnw.cmd clean test
.\mvnw.cmd -DskipTests package
```

Backend tests use a temporary H2 database in MySQL compatibility mode and mock JavaMailSender: they check registration/login, authorization, report creation, matching, email failure/retry, broadcast deduplication, solved count, expiration, PDF access and cleanup. Production runs on MySQL with Flyway validation. A live MySQL and SMTP smoke test should be performed with your actual configuration, before campus deployment.

## 9. Implemented backend design

- Separate STUDENT and ADMIN roles; admin initialization is environment-only.
- BCrypt passwords; HMAC-SHA256 signed eight-hour JWT; server-enforced access.
- Numeric student email and alphabetical admin email validation.
- Real JPA entities and database constraints. Students cannot read private profile emails or report histories belonging to others.
- Lost reports expire after 30 days; scheduler moves minimal title/ID/time/student history into expired_reports, deletes operational record, and releases inactive matches.
- Explainable similarity = 50% title Jaccard keyword overlap + 30% description overlap + 20% location overlap after normalization. This is lightweight heuristic matching, not a trained or generative AI model.
- Persisted match confirmation in found_items.report_id (unique); scored candidates are computed dynamically.
- Durable email queue, unique deduplication keys, processing state, delivery history and row locks. Solved count derived from SOLVED rows; only successful notifications resolve reports.
- PDF upload maximum 10 MB with type and signature checks, random storage names, authenticated downloads, and deletion on event cleanup. The signature check is not malware scanning.
- APIs use JSON with HTTP status codes; field validation; search and filters operate on returned records. For a very large institution, add server-side paginated listings and rate limiting before deployment.
- This is a local development project. For a production campus deployment use HTTPS, a restricted DB account, secure secret management, backups, email rate limits, PDF scanning, account verification/recovery and security review.

## 10. Troubleshooting

| Problem | Fix |
|---|---|
| mvn or mvnw.cmd not recognized | Use the included wrapper from inside backend: .\mvnw.cmd spring-boot:run. Confirm that the ZIP was fully extracted. |
| java not recognized | Install JDK 17 or 21 and restart VS Code after setting PATH/JAVA_HOME. |
| npm.ps1 cannot be loaded | Use Command Prompt or npm.cmd ci and npm.cmd run dev in PowerShell. |
| Access denied for user root | Recheck DB_USERNAME and DB_PASSWORD in .env and confirm MySQL Server is running. |
| Unknown database campusconnectai | Run CREATE DATABASE in MySQL in Step 2. |
| Flyway migration fails | Use an empty MySQL database with the provided name; do not drop a database that contains existing data. |
| Port 8080 already in use | Stop the previous backend; if you change SERVER_PORT, update frontend/vite.config.js proxy target too. |
| Port 5173 already in use | Stop the old Vite server; default port is strict to preserve CORS. |
| Network Error or connection refused | Confirm the backend window has started and no database errors appear. |
| JWT_SECRET must be 32 characters | Generate the random secret in Step 3 and restart. |
| Admin login invalid | Select ADMIN and use the email and password from initial startup, not student credentials. |
| Alert says FAILED | Enable SMTP and configure valid settings; inspect notification logs before retrying. |
| PDF missing | Confirm UPLOAD_DIR is correct and the file exists; do not manually delete stored files. |
| First build slow | Maven and npm download dependencies. Wait or check your network. |

## 11. Notes

The UI uses the requested palette with responsive cards, sidebar transitions, toast notifications, loading skeletons, confirmation modals, soft gradients, and keyboard-focus styling. Inter/Plus Jakarta Sans are requested via Google Fonts with system font fallbacks if offline.

The first run starts an empty real MySQL database. Register students and create events/reports to populate it. Event emails are queued automatically when administrators publish or update an event. Lost-item recovery and general found-item alerts are queued after explicit administrator action.

See VERIFICATION.md for the exact checks performed and limitations.
