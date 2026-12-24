# Shahrud

Travel & Booking Platform for Software Engineering (BLG 411E) Project.

## Project documentation

Current revisions: [requirements](docs/requirements-spec-v1.4.md),
[requirements analysis](docs/RequirementsAnalysis.md), [design specification](docs/DesignSpec.pdf),
[project plan](docs/plan_v1.4.pdf), [charter](docs/charter_v1.3.md),
[glossary](docs/glossary_v1.5.md), [ER model](docs/er/er-diagram_v1.5.md),
[UI design](docs/ui/ui-design_v1.2.md), and [API conventions](docs/api-conventions_v1.2.md).
The design specification also has an [editable Word source](docs/DesignSpec.docx).
Earlier versioned documents remain available for historical reference.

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

- **Frontend:** `https://bohemian-software.online/`
- **Backend API:** `https://api.bohemian-software.online/`
- **PostgreSQL:** `jdbc:postgresql://ep-steep-credit-bg4b74pq.c-9.eu-central-1.aws.neon.tech/neondb?sslmode=require`
