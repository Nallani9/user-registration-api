# User registration API

This Spring Boot 3.5 service supports account registration, login, password changes and email verification. It targets Java 21 and uses PostgreSQL. The base URL is `https://localhost:8443/nallani`.

## Build and test

Run `./mvnw clean verify` or `.\mvnw.cmd clean verify` on Windows. Tests load [the PostgreSQL schema](dbscripts/schema.sql) into H2 in PostgreSQL mode, mock mail delivery and generate temporary JWT keys. No running database, SMTP account or TLS file is needed for the tests.

## Configure and run

Supply secrets through environment variables or a secret manager. Rotate credentials and replace any certificates or keys from the original sample before reuse.

| Variable | Value |
| --- | --- |
| `REGISTRATION_DB_USERNAME`, `REGISTRATION_DB_PASSWORD` | PostgreSQL credentials |
| `REGISTRATION_DB_URL` | Defaults to `jdbc:postgresql://localhost:5432/springbootjpa` for a local JVM |
| `REGISTRATION_JWT_SECRET` | Standard Base64 of at least 32 random bytes. Generate a fresh value, for example with `openssl rand -base64 32` |
| `REGISTRATION_MAIL_USERNAME`, `REGISTRATION_MAIL_PASSWORD` | SMTP sender address and credential |
| `REGISTRATION_MAIL_HOST`, `REGISTRATION_MAIL_PORT` | Default to `smtp.gmail.com` and `587`. STARTTLS is required |
| `REGISTRATION_KEYSTORE` | PKCS12 file URL for a local JVM. Defaults to `file:./dev.localhost.com.p12` outside the JAR |
| `REGISTRATION_KEYSTORE_PASSWORD`, `REGISTRATION_KEY_PASSWORD` | Store password and optional separate private key password |
| `REGISTRATION_ADMIN_KEY` | Optional independent random secret for listing and deleting accounts. Both routes deny access when unset |

For an empty local database, apply `dbscripts/schema.sql` once as the intended table owner. Run `./mvnw spring-boot:run` from this folder. The application does not change the database schema. Existing installations should check that `user_id` is a PostgreSQL UUID, `username` is the primary key and `password` has room for the encoded value, as in the supplied `varchar(255)` column.

For local Docker Compose, run `docker compose up --build`. Compose uses its own PostgreSQL volume, initializes only an empty database and binds HTTPS to loopback. Set `REGISTRATION_KEYSTORE_FILE` to the host path of the PKCS12 file if different from `./dev.localhost.com.p12`. It must be readable by container UID 10001. The default database user in this local setup is the bootstrap role. Use a separate least-privilege database user for deployments.

After startup, check `/nallani/health`, `/nallani/swagger-ui.html` and `/nallani/v3/api-docs`. The old extra HTTP listener is disabled by default. Only set `HTTP_PORT` in a trusted development environment, since the extra listener accepts plaintext requests.

## Client and data changes

* `POST /registration` validates the request, returns a one-hour JWT header on HTTP 201 and rejects duplicate usernames with HTTP 409. Dates of birth use month, day and four-digit year with slash, dash or dot separators.
* `POST /login` requires the original `x-useragent`, `x-ipaddress`, `x-application-context` and `x-device-token` headers. Successful login returns the session header and a secure HttpOnly `transfer-id` cookie. Failed login issues neither.
* `POST /updatePassword` requires an explicit transfer token. A native client reads the `transfer-id` cookie from the login response and sends its value in the `X-Transfer-Id-Token` header alongside a JSON body containing `username` and the new `password`. The legacy `transferIdToken` query parameter remains supported. Send only one of these and redact credentials from logs. Browser JavaScript cannot read the HttpOnly cookie and the endpoint does not accept the cookie alone, so this flow requires a native client. Tokens expire after 15 minutes, are single-use and stop working when the password changes. If another request changes the same password first, sign in again.
* New and updated passwords use salted PBKDF2. Legacy plaintext rows remain readable for compatibility and are not silently rewritten on login. Arrange password resets for those accounts. No password is exposed by the listing endpoint.
* `GET /otp/{userName}` emails the six-digit code to the registered address. The response contains the username only. Submit `username` and `code` to `POST /validateOtp`. Codes expire after 15 minutes and can be used once. Codes and transfer tokens live in bounded, per-instance memory and expire on restart.
* `GET /findAll` and `GET /deleteUser/{info}` require `X-Admin-Key`. The legacy deletion route can match multiple accounts by date of birth, email or phone. Use the user UUID to identify one account.

This is a sample service. Restrict network access, rate-limit login and OTP requests, and account for the legacy state-changing GET endpoints before exposing it publicly.

[Original Postman collection](https://app.getpostman.com/run-collection/997e16703bda66ec8730) may require updates for these changes.
