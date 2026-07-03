# Forum

A Java 21/Spring Boot forum API with a small browser UI, PostgreSQL persistence, JWT authentication, and role-based authorization. In the assignment language the main discussion resource is a **Topic**; internally, this project deliberately implements it as a **Post** (`/posts`, `PostEntity`, and related classes).

This is an educational project, not a production-ready deployment.

## Features

- Public user registration and login with BCrypt password hashing
- JWT-secured create and update operations
- Public topic/post listing and details
- Unique post titles and deterministic newest-first listing
- Post author, creation/modification timestamps, and view counter
- Atomic view-count increment when an individual post is opened
- Replies with author and creation/modification timestamps
- Replies ordered oldest-first and paginated at 10 per page
- Ownership- and role-based post/reply editing
- Admin-only promotion of users to `MODERATOR`
- Responsive static forum UI and a separate admin view
- OpenAPI specification and Scalar documentation

## Roles and permissions

| Role | Permissions |
| --- | --- |
| Anonymous | View public posts and replies. Cannot create, reply, edit, or perform admin actions. |
| `USER` | Create posts and replies; edit only their own posts and replies. |
| `MODERATOR` | All regular-user actions; edit their own and other users' posts and replies. |
| `ADMIN` | All forum actions; edit any post/reply and promote users to moderator. |

The backend remains the authorization source of truth. Hiding controls in the UI is only a convenience and is not the security boundary.

## API overview

Authenticated requests use:

```http
Authorization: Bearer <accessToken>
```

| Method and path | Authentication | Purpose |
| --- | --- | --- |
| `POST /auth/register` | Public | Register a new `USER` account. |
| `POST /auth/login` | Public | Authenticate and receive a bearer JWT. |
| `GET /posts` | Public | List posts, newest first (`createdAt DESC`, then `id DESC`). |
| `GET /posts/{id}` | Public | Open one post and increment its view counter. |
| `POST /posts` | Required | Create a post as the current user. |
| `PUT /posts/{id}` | Required | Update a post subject to ownership/role rules. |
| `GET /posts/{postId}/replies?page=0` | Public | List a post's replies, 10 per page. |
| `POST /posts/{postId}/replies` | Required | Add a reply as the current user. |
| `GET /replies/{id}` | Public | Retrieve one reply. |
| `PUT /replies/{id}` | Required | Update a reply subject to ownership/role rules. |
| `PATCH /users/{id}/moderator` | `ADMIN` only | Promote a user to `MODERATOR`. |

The OpenAPI document contains the complete request/response schemas and status codes.

## Web UI

After starting the application:

- Forum UI: <http://localhost:9000/>
- Scalar API documentation: <http://localhost:9000/scalar> (also available through `/docs`)
- OpenAPI JSON: <http://localhost:9000/v3/api-docs>

Logged-out visitors can browse posts, open details, and read replies. Logged-in users can create and, when authorized, edit posts and replies. An `ADMIN` sees an **Admin** navigation item leading to the separate moderator-promotion view.

Authors are displayed as `username #id`. UI timestamps use `dd/mm/yy, HH:mm` with a 24-hour clock; API timestamps remain unchanged.

The editable UI source is in [`frontend/`](frontend/). Maven copies these files to `target/classes/static`, from which Spring Boot serves them. Do not edit `target/classes/static`; edit `frontend/` and rebuild or restart the application.

## Local setup

### Prerequisites

- JDK 21 (`java -version` and `JAVA_HOME` should both refer to it)
- Docker Desktop or another working Docker Engine
- The included Maven Wrapper; a separate Maven installation is unnecessary
- Optional: IntelliJ IDEA

### 1. Configure the environment

Create the local environment file in PowerShell:

```powershell
Copy-Item .env.dev.example .env
```

Replace the example database passwords and `JWT_SECRET`. The JWT secret must be at least 32 bytes. For the supplied Compose database, ensure `SPRING_DATASOURCE_USERNAME` matches `POSTGRES_USER` and `SPRING_DATASOURCE_PASSWORD` matches `POSTGRES_PASSWORD`.

Docker Compose reads `.env` automatically. Before running Spring Boot directly, import it into the current PowerShell session:

```powershell
Get-Content .env | ForEach-Object {
    if ($_ -match '^\s*([^#][^=]*)=(.*)$') {
        [Environment]::SetEnvironmentVariable($matches[1].Trim(), $matches[2], 'Process')
    }
}
```

Alternatively, configure the same variables in the IntelliJ run configuration.

### 2. Start PostgreSQL

```powershell
docker compose up -d postgres
docker compose ps
```

Adminer is optional and is exposed at <http://localhost:8090/>:

```powershell
docker compose up -d adminer
```

### 3. Run the application

Windows PowerShell:

```powershell
.\mvnw.cmd spring-boot:run
```

Linux/macOS (export the variables from `.env` first):

```bash
set -a
source .env
set +a
./mvnw spring-boot:run
```

Open <http://localhost:9000/> when startup completes.

### Build

```powershell
.\mvnw.cmd clean package
```

Linux/macOS:

```bash
./mvnw clean package
```

## Database migrations

Flyway manages the schema from `src/main/resources/db/migration`. Applied migration files must not be edited because Flyway validates their checksums. Add every later schema change as a new versioned migration, for example `V7__describe_change.sql`.

Hibernate is configured with `ddl-auto: validate`; it checks that the mapped entities match the migrated schema rather than creating the schema itself.

## Testing

Integration tests start isolated PostgreSQL instances with Testcontainers, so Docker must be available even if the development database is already running.

Windows:

```powershell
.\mvnw.cmd clean test
```

Linux/macOS:

```bash
./mvnw clean test
```

## Docker and Testcontainers troubleshooting

1. Start Docker Desktop and wait until its engine reports that it is running.
2. Confirm the CLI can reach it:

   ```powershell
   docker ps
   ```

3. Confirm `JAVA_HOME` points to the JDK 21 directory, not JDK 17 and not its `bin` subdirectory:

   ```powershell
   $env:JAVA_HOME = "C:\Program Files\Java\jdk-21"
   $env:Path = "$env:JAVA_HOME\bin;$env:Path"
   java -version
   ```

4. If Testcontainers still cannot discover Docker on Windows, set the named-pipe endpoint in the same terminal:

   ```powershell
   $env:DOCKER_HOST = "npipe:////./pipe/docker_engine"
   .\mvnw.cmd clean test
   ```

The Maven test configuration already selects Docker API version `1.44`, which is needed by newer Docker Engine releases.

## Project structure

```text
frontend/                           Editable HTML/CSS/JavaScript UI source
src/main/java/com/mse/edu/forum/    Application, API, security, services, and persistence
src/main/resources/                 Spring configuration and application resources
src/main/resources/db/migration/    Flyway SQL migrations
src/main/resources/openapi/         OpenAPI source specification
src/test/java/com/mse/edu/forum/    Unit and Testcontainers integration tests
docker-compose.yaml                 Local PostgreSQL and optional Adminer services
pom.xml                             Maven build and code-generation configuration
```

The project intentionally has no maintained `src/main/resources/static` copy. Maven maps `frontend/` into `target/classes/static` during resource processing.

