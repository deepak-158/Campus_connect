# VIT Campus Connect
Spring Boot (Java 21) + React (Vite) + MySQL 8. Needs Node 20+.

## 1. Database (MySQL 8)
Install MySQL Server and make sure it is running. Open a shell with `mysql -u root -p`, then:

    CREATE DATABASE campus_connect;
    CREATE USER 'campus'@'localhost' IDENTIFIED BY 'change-this-password';
    GRANT ALL PRIVILEGES ON campus_connect.* TO 'campus'@'localhost';

Tables are created automatically when the backend first starts.

## 2. Backend (terminal 1, project root)
macOS / Linux / Git Bash:

    chmod +x mvnw
    DB_USER=campus DB_PASSWORD=change-this-password APP_LOG_CODES=true ./mvnw spring-boot:run

Windows PowerShell:

    $env:DB_USER="campus"; $env:DB_PASSWORD="change-this-password"; $env:APP_LOG_CODES="true"
    .\mvnw spring-boot:run

`APP_LOG_CODES=true` prints email/phone codes in this terminal. Local use only.

## 3. Frontend (terminal 2)

    cd frontend
    npm install
    npm run dev

Open http://localhost:5173. Use two different browsers to test two users.

## Build and test
    DB_USER=campus DB_PASSWORD=change-this-password ./mvnw clean package   # needs MySQL running
    cd frontend && npm run build

## Deploy (one server, one jar)
From the project root (macOS / Linux / Git Bash):

    (cd frontend && npm install && npm run build)
    mkdir -p src/main/resources/static && cp -r frontend/dist/* src/main/resources/static/
    ./mvnw clean package -DskipTests
    set -a; source .env; set +a
    java -jar target/campus-connect-backend-0.0.1-SNAPSHOT.jar

Copy `.env.example` to `.env` and fill it in first, quoting values that contain spaces.
`VITE_GOOGLE_CLIENT_ID` must be in `frontend/.env` before the build.
Put the app behind HTTPS with WebSocket upgrade enabled for `/ws`.

## Environment variables
- DB_URL, DB_USER (default root), DB_PASSWORD
- APP_ORIGIN: your site address (needed for WebSocket when deployed)
- SPRING_MAIL_HOST, SPRING_MAIL_PORT, SPRING_MAIL_USERNAME, SPRING_MAIL_PASSWORD, MAIL_FROM
- GOOGLE_CLIENT_ID (backend) and VITE_GOOGLE_CLIENT_ID (in `frontend/.env`)
- PORT (default 8080), DDL_AUTO (default update), APP_LOG_CODES (default false)

## Email verification
Required to post, sell, buy or accept. In Profile, press Send code and enter it.
With `spring-boot:run` and no mail settings, the code prints in the backend terminal.
The packaged jar never prints codes unless APP_LOG_CODES=true.

## How chat works
Messages are sent over HTTP and saved in MySQL. The server then signals connected
browsers over WebSocket to reload. Offline users see messages and alerts at next sign-in.

## Known limits
- No email or push notification for offline users.
- One server only (in-memory sockets and rate limit).
- Payments are confirmed by the payee, not by a bank. Phone codes need an SMS provider.

## Backups and logs
`DB_USER=campus DB_PASSWORD=... sh scripts/backup.sh` writes a dump to `backups/`.
Restore: `gunzip -c backups/FILE.sql.gz | mysql -u campus -p campus_connect`.
Logs go to `logs/` (override with LOG_FILE).

## Upgrading an existing database
Skip this for a new database. Otherwise, before running this version, run:
`mysql -u campus -p campus_connect < src/main/resources/db/migration/V4__payment_pending.sql`

## Tests and API docs
Backend (needs MySQL): `./mvnw verify`. Frontend: `cd frontend && npm test`.
Start with `SWAGGER_ENABLED=true`, then open http://localhost:8080/swagger-ui.html. Keep it off in production.
