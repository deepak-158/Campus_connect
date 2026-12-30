# Campus Connect

A full-stack campus community platform built using **React, Spring Boot and MySQL**, designed to simplify campus interactions and provide a centralized platform for students and other campus users.

The application features secure authentication, role-based access control, marketplace functionality, email-based verification and real-time communication. It is deployed on AWS EC2 with Nginx and HTTPS.

<p align="center">
  <a href="https://campusconnectspring.duckdns.org">
    <img src="https://img.shields.io/badge/Live%20Demo-Visit%20Website-2ea44f?style=for-the-badge" alt="Live Demo"/>
  </a>
  <img src="https://img.shields.io/badge/Java-21-orange?style=for-the-badge&logo=openjdk" alt="Java 21"/>
  <img src="https://img.shields.io/badge/Spring%20Boot-Backend-6DB33F?style=for-the-badge&logo=springboot" alt="Spring Boot"/>
  <img src="https://img.shields.io/badge/React-Frontend-61DAFB?style=for-the-badge&logo=react" alt="React"/>
  <img src="https://img.shields.io/badge/MySQL-Database-4479A1?style=for-the-badge&logo=mysql" alt="MySQL"/>
</p>

---

## Live Application

**Website:** https://campusconnectspring.duckdns.org

The application is hosted on AWS EC2 and served over HTTPS using Nginx and Let's Encrypt.

## Key Features

- Password and Google sign-in with per-device sessions and role-based access control.
- Student profiles with a Google picture or an uploaded photo, plus private college, course, branch and admission year details.
- Delivery requests close to new runners after 24 hours. Free deliveries and purchases finish without a payment step.
- A marketplace with saved listings, gallery retries and an order history that keeps the original reservation price and title.
- **Email Verification:** Email-based verification for important user actions.
- WebSocket updates for the affected views, including private chat and order notifications.
- **Database Management:** Persistent storage using MySQL.
- **Password Security:** BCrypt password hashing.
- **REST APIs:** Structured backend APIs for frontend and database communication.
- Laptop navigation, a compact tablet sidebar and bottom navigation on phones.

## Technology Stack

| Category | Technologies |
|---|---|
| Programming Language | Java 21, JavaScript |
| Frontend | React 19, Vite 6, HTML, CSS |
| Backend | Spring Boot, Spring Security |
| API | REST APIs, WebSocket |
| Database | MySQL 8 |
| Authentication | Google Identity Services, BCrypt, rotating bearer tokens |
| Build Tools | Maven, npm |
| Web Server | Nginx |
| Cloud Platform | AWS EC2 |
| Process Management | systemd |
| Domain | DuckDNS |
| SSL Certificate | Let's Encrypt |
| Version Control | Git, GitHub |

## Application Architecture

```text
                    USER / BROWSER
                          |
                          |
                       HTTPS
                          |
                          v
                    NGINX SERVER
                          |
                +---------+---------+
                |                   |
                v                   v
          React Frontend       API Requests
                                    |
                                    v
                              SPRING BOOT
                               (Port 8080)
                                    |
                       +------------+------------+
                       |            |            |
                       v            v            v
                  Spring       WebSocket      MySQL
                  Security       (/ws)       Database
                       |
                       v
                 REST Controllers
                       |
                       v
                  Service Layer
                       |
                       v
                 Repository Layer
```

### Real-Time Communication

The app loads data over REST. The WebSocket tells browsers which data changed. For example, a chat message prompts the participants to refresh their conversations and notifications. Marketplace updates refresh the list only when it is visible.

### Student profiles

Students can save their full name, college, course (e.g. B.Tech), branch (e.g. Computer Science) and calendar year of admission (e.g. 2023) after registration. Phone and photo are optional. Selecting **Finish later** postpones the form until the next sign-in. Students can also edit their details from **Profile**.

The profile API at `/api/me` keeps student details separate from the name and photo shown to peers. Custom JPG or PNG uploads up to 2 MB take priority over the Google picture. The server stores a square thumbnail of up to 384 pixels and deletes the previous upload on replacement or removal. Removing the upload restores the available Google photo or initials.

For existing installations, back up MySQL before upgrading. With `DDL_AUTO=update`, Hibernate adds the nullable `users` columns `college`, `course`, `branch`, `admission_year`, `study_year`, `avatar_image` and `google_photo`. The legacy `study_year` is retained and never converted to an admission year. Leaving the new fields empty preserves existing accounts and prompts students to complete their details. The application stores the Google profile URL separately so removing an upload can restore the Google photo.

Persistent application data is stored in the MySQL database.

## Project Structure

```text
Campus_connect/
│
├── .github/
│
├── .mvn/
│   └── wrapper/
│
├── frontend/
│   ├── src/
│   ├── public/
│   ├── package.json
│   └── vite.config.js
│
├── src/
│   └── main/
│       ├── java/
│       └── resources/
│           ├── db/migration/
│           └── application.properties
│
├── .env.example
├── .gitignore
├── mvnw
├── mvnw.cmd
├── pom.xml
└── README.md
```

## Local Installation and Setup

### Prerequisites

Install the following software:

- Java JDK 21
- Node.js 20 or later
- npm
- MySQL 8
- Git

### 1. Clone the Repository

```bash
git clone https://github.com/deepak-158/Campus_connect.git

cd Campus_connect
```

### 2. Configure MySQL

Start MySQL and log in:

```bash
mysql -u root -p
```

Create the database:

```sql
CREATE DATABASE campus_connect
CHARACTER SET utf8mb4
COLLATE utf8mb4_unicode_ci;
```

Create an application database user:

```sql
CREATE USER 'campus'@'localhost'
IDENTIFIED BY 'your-secure-password';

GRANT ALL PRIVILEGES ON campus_connect.*
TO 'campus'@'localhost';

FLUSH PRIVILEGES;
```

### 3. Configure Environment Variables

Create a `.env` file using `.env.example` as a reference.

Configure the following variables:

```env
DB_URL=jdbc:mysql://localhost:3306/campus_connect
DB_USER=campus
DB_PASSWORD=your-secure-password

APP_ORIGIN=http://localhost:5173

SPRING_MAIL_HOST=smtp.gmail.com
SPRING_MAIL_PORT=587
SPRING_MAIL_USERNAME=your-email@gmail.com
SPRING_MAIL_PASSWORD=your-app-password
MAIL_FROM=your-email@gmail.com

GOOGLE_CLIENT_ID=

APP_LOG_CODES=false
ADMIN_EMAILS=

DDL_AUTO=update
PORT=8080
SWAGGER_ENABLED=false
```

Use your own credentials and configuration values. Never commit actual passwords, API keys or `.env` files to GitHub.

### 4. Run the Backend

Open a terminal in the project root.

**Windows PowerShell:**

```powershell
.\mvnw.cmd spring-boot:run
```

**Linux / macOS:**

```bash
chmod +x mvnw

./mvnw spring-boot:run
```

The backend runs at:

```text
http://localhost:8080
```

Ensure the required environment variables are configured in your terminal or IDE before starting the application.

### 5. Run the Frontend

Open another terminal:

```bash
cd frontend

npm install

npm run dev
```

The frontend runs at:

```text
http://localhost:5173
```

Vite is configured to proxy API and WebSocket requests to the Spring Boot backend during local development.

### Sign in with Google

In [Google Auth Platform](https://console.cloud.google.com/auth/clients), select the Campus Connect project and its Web application client. Add the exact site origins under **Authorized JavaScript origins**.

- `https://campusconnectspring.duckdns.org` for the deployed site
- `http://localhost` and `http://localhost:5173` for local development

Set the server environment variable `GOOGLE_CLIENT_ID` to the public Web client ID and restart Spring Boot. The React app reads this ID from `GET /api/auth/config`. Leaving the variable empty hides the Google button. No client secret or frontend rebuild is required. Use a Gmail or Google Workspace account and select the student role on the first sign-in. If the OAuth app is in testing, add the intended testers in Google Auth Platform.

## Production Deployment

Campus Connect is deployed on an AWS EC2 instance running Ubuntu.

### Deployment Infrastructure

| Component | Implementation |
|---|---|
| Cloud Server | AWS EC2 |
| Operating System | Ubuntu |
| Frontend | React Production Build |
| Backend | Spring Boot Executable JAR |
| Database | MySQL 8 |
| Reverse Proxy | Nginx |
| Process Management | systemd |
| Domain Management | DuckDNS |
| HTTPS | Let's Encrypt / Certbot |

### Deployment Workflow

1. Push application changes to GitHub.
2. Pull the latest source code onto the EC2 instance.
3. Build the React frontend using `npm run build`.
4. Package the Spring Boot backend using Maven.
5. Run the backend as a systemd service.
6. Configure Nginx to serve frontend files and proxy API and WebSocket requests.
7. Access the application through the HTTPS domain.

**Production URL:** https://campusconnectspring.duckdns.org

## Security

- Short-lived access tokens and per-device refresh tokens.
- Role-based authorization using Spring Security.
- BCrypt password hashing.
- Environment-based configuration for sensitive credentials.
- HTTPS encryption using Let's Encrypt.
- Nginx reverse proxy for application traffic.
- MySQL database access restricted to the application server.

## Build and Testing

### Backend Build

```bash
./mvnw clean package -DskipTests
```

### Frontend Production Build

```bash
cd frontend

npm install

npm run build
```

### Backend Verification

Tests connect only to the local MySQL schema `campus_connect_test`. Give a dedicated test account access to that schema. Set `TEST_DB_USER`, `TEST_DB_PASSWORD` and optionally `TEST_DB_PORT` (default 3306). Credentials default to `DB_USER` and `DB_PASSWORD` when the test variables are absent. Tests ignore `DB_URL` and never send verification mail.

```bash
./mvnw verify
```

### Frontend Tests

```bash
cd frontend

npm test
```

### API Documentation

Swagger can be enabled during development through:

```env
SWAGGER_ENABLED=true
```

Keep Swagger disabled in production unless required.

## Future Improvements

- Automated CI/CD deployment pipeline.
- Automated database backups and recovery.
- Enhanced application monitoring and logging.
- Scalable WebSocket infrastructure.
- Payment gateway integration.
- Additional notification capabilities.

## Developer

**Deepak Shukla**

B.Tech Computer Science and Engineering  
Vellore Institute of Technology, Bhopal

- GitHub: https://github.com/deepak-158
- LinkedIn: https://www.linkedin.com/in/deepak-shukla-27a60628a/
- Portfolio: https://deepakshukla.netlify.app/

---

<p align="center">
  Developed to improve campus connectivity and digital collaboration.
</p>
