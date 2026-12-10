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
     _(If Maven is not installed globally, you can use `./mvnw` on macOS/Linux or `.\mvnw.cmd` on Windows instead of `mvn`.)_
   - **Or via Docker (full-stack profile):**
     ```bash
     docker compose --profile full-stack up -d --build
     ```

4. **Run the Frontend (React + Vite)**
   ```bash
   cd frontend
   npm ci
   npm run dev
   ```
   The dev server reads the API base URL from `frontend/.env` (`VITE_API_BASE_URL`); the default
   value already points at the local backend. See `frontend/README.md` for the component library,
   the API client and how to add a module page.

## Services & Ports

#### Local

- **Backend API:** `http://localhost:8080`
- **Swagger UI:** `http://localhost:8080/swagger-ui.html`
- **PostgreSQL:** `localhost:5432`
- **Mailpit Web UI (Email testing):** `http://localhost:8025`
- **Frontend (Vite dev server):** `http://localhost:5173`

#### Production

- **Frontend:** `https://travel-platform-5og.pages.dev`
- **Backend API:** `https://travel-platform-backend-m711.onrender.com`
- **PostgreSQL:** `jdbc:postgresql://ep-steep-credit-bg4b74pq.c-9.eu-central-1.aws.neon.tech/neondb?sslmode=require`
