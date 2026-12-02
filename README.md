# Library Management System

A Java 21 application built with Spring Boot 3.5.5, Spring MVC, Thymeleaf,
Spring Security, Spring Data JPA, Hibernate, and MySQL. The responsive interface
uses Bootstrap 5.3.3 from jsDelivr.

## Prerequisites

- JDK 21
- Apache Maven
- MySQL 8.0 or later (new installations should use a maintained MySQL 8.4 LTS release)

The development database connection has been verified against MySQL 8.0.46.

## Database setup

Start MySQL, sign in locally using your own account, then create the database:

```sql
CREATE DATABASE library_management
  CHARACTER SET utf8mb4
  COLLATE utf8mb4_0900_ai_ci;
```

The local datasource URL and username are configured in
`src/main/resources/application.properties`. The password is read from the
`DB_PASSWORD` environment variable; do not put it in this file, in source
control, or in a command-line argument.

### Set `DB_PASSWORD` on Windows

For a persistent user environment variable, open **Edit environment variables
for your account**, add `DB_PASSWORD` under **User variables**, and enter the
password in the Windows dialog. Restart VS Code and open a new terminal so the
variable is inherited by Maven.

For a single PowerShell session, enter the password at a secure prompt and run
Maven in that same session:

```powershell
$secure = Read-Host 'MySQL password' -AsSecureString
$pointer = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
try {
    $env:DB_PASSWORD = [Runtime.InteropServices.Marshal]::PtrToStringBSTR($pointer)
    mvn verify
    if ($LASTEXITCODE -ne 0) { throw 'Maven verification failed.' }
    mvn spring-boot:run
}
finally {
    [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($pointer)
    Remove-Variable secure -ErrorAction SilentlyContinue
    Remove-Item Env:DB_PASSWORD -ErrorAction SilentlyContinue
}
```

The prompt does not echo the password. The variable is removed when the command
finishes; close the terminal to clear it from the process environment.

## Build and run

From the project root, with `DB_PASSWORD` available in the terminal:

```powershell
mvn verify
mvn spring-boot:run
```

Open [http://localhost:8080](http://localhost:8080). Stop the application with
Ctrl+C. Public member registration is available at `/register` and creates
`MEMBER` accounts only. The project does not create staff accounts or sample
records automatically.

To package and run the executable JAR:

```powershell
mvn package
java -jar target/library-management-system-0.0.1-SNAPSHOT.jar
```

The daily fine rate is configured by `library.fine.daily-rate` in
`src/main/resources/application.properties`.

## Automatic book-return reminders

The application checks every day at **9:00 AM Asia/Kolkata** for unreturned
issues due today or earlier. Set `LIBRARY_REMINDER_CRON` to a Spring cron
expression to change the time (for example, `0 30 8 * * *` for 8:30 AM).
Reminder delivery records are added to the existing MySQL database by the
current Hibernate `ddl-auto=update` schema strategy. No existing records are
deleted or reset.

Email uses Spring Boot Mail and requires these environment variables:

| Variable | Description |
| --- | --- |
| `SMTP_HOST` | SMTP server hostname |
| `SMTP_PORT` | SMTP server port (defaults to `587`) |
| `SMTP_USERNAME` | SMTP account username |
| `SMTP_PASSWORD` | SMTP account password |
| `REMINDER_EMAIL_FROM` | Optional sender address; defaults to the SMTP server's sender |

SMS uses MSG91 Flow and is **disabled by default**. To enable it, first obtain
an approved Indian DLT template/flow and sender configuration from MSG91, then
provide all of the following environment variables:

| Variable | Description |
| --- | --- |
| `MSG91_ENABLED` | Set to `true` only after the approved flow and credentials are configured |
| `MSG91_AUTH_KEY` | MSG91 API authentication key |
| `MSG91_FLOW_ID` | Approved MSG91 Flow/template ID |
| `MSG91_SENDER_ID` | Approved sender ID |

The approved Flow must accept `VAR1` (member name), `VAR2` (book title), and
`VAR3` (due date in `dd MMM yyyy` format). The member's mobile number must be
a 10-digit Indian number, optionally prefixed with `91`. Do not put SMTP
passwords, MSG91 keys, or other credentials in this file or source control.

Each issue and due-date pair has a unique delivery record with separate email
and SMS completion timestamps. A successful channel is not resent, while a
failed channel is retried on the next scheduled run. If the application is
offline on the due date, an eligible unreturned issue is picked up on its next
run.

## Staff account provisioning

There is no staff registration route or staff-role management screen.
Registration always produces a member account, and profile updates cannot
change roles or account status. Do not work around this through public
registration. The separate `admin-bootstrap` executable is a one-time,
out-of-band tool; it does not add an HTTP endpoint and always runs with no web
server. It requires the explicitly activated `admin-bootstrap` profile.
The bootstrap excludes JPA and uses JDBC only for the existing `users` table;
before prompting, it validates the mapped `users` columns with a zero-row
SELECT. It never creates or alters tables. The launcher hard-codes a non-web
application type, and normal application startup and Hibernate settings are
unchanged.

Before provisioning, back up the database and use a restricted MySQL account
for the bootstrap. It needs only `SELECT` and `INSERT` on
`library_management.users`; do not grant `UPDATE`, `DELETE`, or DDL privileges.
MySQL's `GET_LOCK`/`RELEASE_LOCK` functions require no additional table
permissions. The tool serializes attempts and refuses to proceed if an ADMIN
already exists or the chosen email is already in use.

The configured datasource password remains in `DB_PASSWORD`; the configured
username defaults to `root`, so the command below explicitly overrides it with
a restricted account. In an interactive PowerShell terminal, run:

```powershell
$secureDb = Read-Host 'Bootstrap MySQL password' -AsSecureString
$pointer = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secureDb)
try {
    $env:DB_PASSWORD = [Runtime.InteropServices.Marshal]::PtrToStringBSTR($pointer)
    $env:DB_USERNAME = 'library_bootstrap'
    mvn verify
    if ($LASTEXITCODE -ne 0) { throw 'Maven verification failed.' }

    java -jar target\library-management-system-0.0.1-SNAPSHOT-admin-bootstrap.jar `
        --spring.profiles.active=admin-bootstrap `
        --spring.main.web-application-type=none `
        --spring.datasource.username=$env:DB_USERNAME
    if ($LASTEXITCODE -ne 0) { throw 'ADMIN bootstrap failed.' }
}
finally {
    [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($pointer)
    Remove-Variable secureDb -ErrorAction SilentlyContinue
    Remove-Item Env:DB_PASSWORD -ErrorAction SilentlyContinue
    Remove-Item Env:DB_USERNAME -ErrorAction SilentlyContinue
}
```

The tool prompts for the ADMIN name, email, and password. The password prompt
is hidden, requires confirmation, and does not accept a password from an
argument or environment variable. Use a strong password of at least 12
characters; BCrypt supports at most 72 UTF-8 bytes. After successful creation,
remove the bootstrap classes and the `admin-bootstrap` Maven execution, or
otherwise ensure the classified bootstrap JAR is removed from deployment
artifacts. Provision additional staff accounts through a separately controlled
and audited process.

## Production preparation

The current configuration is for local development, not production deployment:

- `spring.jpa.hibernate.ddl-auto=update` is set for local schema evolution.
  Production should use reviewed, versioned database migrations and
  `ddl-auto=validate`; back up the database before applying migrations.
- Hibernate's open-in-view behavior is currently enabled by default, and some
  Thymeleaf views traverse lazy relationships. Disable it only after required
  data is explicitly fetched or mapped into view DTOs.
- Use a dedicated least-privilege MySQL account, TLS for database connections,
  and a secrets manager or protected environment injection for credentials.
- Serve only over HTTPS, enable secure session cookies and appropriate
  security headers at the application or trusted proxy, and review session
  lifetime, login throttling, monitoring, backups, and log redaction.
- Keep CSRF enabled. Do not expose staff provisioning publicly.
- Bootstrap CSS and JavaScript are loaded from jsDelivr; provide network access
  or vendor the assets locally for offline deployments.
- Before release, update to currently maintained framework and dependency
  patch versions and run dependency and container/image vulnerability scans.

The project has not been deployed or published.
