# travel-platform
Travel & Booking Platform for Software Engineering (BLG 411E) Project.

## Prerequisites
- [Docker](https://www.docker.com/) & Docker Compose
- Java 17+ (only required if running the backend locally outside Docker)

## Quick Start

1. **Configure environment variables**
   ```bash
   cp .env.example .env
   ```

2. **Start PostgreSQL and Mailpit**
   ```bash
   docker compose up -d
   ```

3. **Run the Backend**
   - **Locally with Docker services (dev profile):**
     ```bash
     cd backend
     mvn spring-boot:run
     ```
   - **Backend only without Docker/DB/Mail (uses in-memory H2 DB):**
     ```bash
     cd backend
     mvn spring-boot:run "-Dspring-boot.run.arguments=--spring.profiles.active=test --server.port=8080"
     ```
     *(If Maven is not installed globally, you can use `./mvnw` on macOS/Linux or `.\mvnw.cmd` on Windows instead of `mvn`.)*
   - **Or via Docker (full-stack profile):**
     ```bash
     docker compose --profile full-stack up -d --build
     ```

## Services & Ports
- **Backend API:** `http://localhost:8080`
- **Swagger UI:** `http://localhost:8080/swagger-ui.html`
- **PostgreSQL:** `localhost:5432`
- **Mailpit Web UI (Email testing):** `http://localhost:8025`
