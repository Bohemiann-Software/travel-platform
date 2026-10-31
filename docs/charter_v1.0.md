# Project Charter: Travel and Tourism Planning & Booking Platform

## 1. Project Purpose and Objectives

Planning a trip usually means juggling many websites to compare flights, find hotels, and keep track of bookings. We plan to build a cloud-hosted travel platform that will bring these tasks into one place: travelers will be able to search and compare flights and hotels (using data from a public travel API), browse ready-made travel packages, build a day-by-day itinerary, book and pay online, and receive confirmation emails, while administrators will manage the offerings and monitor activity. The system will follow a service-based design: a backend service will offer RESTful APIs, and a separately deployed web frontend (and, optionally, an Android app) will consume them. The frontend and the backend will be independent cloud services, so either can be updated and redeployed without touching the other, and the PostgreSQL database will run as a container alongside the backend on the cloud server. A recommendation feature will suggest hotels and packages that match each user’s preferences, which will make trip planning faster and more personal.

## 2. Stakeholders & Roles

- **Product Owner:** { Deniz Sipahi }
- **Software Engineering Team:**
  - { Murat Toprak } : Project Manager; Authentication & Platform Infrastructure Developer (project setup, API conventions, user accounts, JWT authentication and role-based authorization, Git workflow, separate CI/CD pipelines and cloud deployment)
  - { Mehmet Berkay Balcı } : Flights Module Developer; Technical Lead for external travel API integration (shared API client, flight search and price comparison APIs and pages)
  - { İnci Ganbarlı } : Hotels Module Developer; UI/UX Lead (hotel search and price comparison APIs and pages, consistent look and feel across the frontend, lead for the optional Android app)
  - { Cumali Sarı } : Packages & Itinerary Planner Developer; Requirements Lead (travel packages, itinerary planner, requirement documents)
  - { Anıl Tevek } : Booking & Payment Developer (booking flow, booking management, payment gateway integration)
  - { Deniz Sipahi } : Admin Dashboard, Recommendation & Email Notifications Developer; Data/Database Lead (admin panel, statistics, recommendation engine, email notification service, database schema and backups)
- **GH Repo/Project URL:** {_Do not fill this field in yet; to be filled after charter approval_}

## 3. Project Scope

### Project domain

The application domain is **travel and tourism**. Possible customers are small and mid-size travel agencies that want an online platform for their offerings, and tourism-related businesses that want to present flights, hotels, and packages together. The key users are **travelers** (leisure or business, who search, plan, and book trips) and **administrators** (agency staff who manage flights, hotels, packages, and monitor users and bookings).

### In-Scope

- **Epic 1: User Account Management, Authentication & Authorization:** registration, login, logout, password reset, profile management, token-based authentication, and role-based access control (User and Admin).
- **Epic 2: Flight Search & Price Comparison:** search flights by origin, destination, and date using data from a public travel API; filter and sort results; compare prices across airlines; view flight details.
- **Epic 3: Hotel Search & Price Comparison:** search hotels by city and dates using data from a public travel API; filter by price, rating, and amenities; compare prices across hotels; view hotel and room details.
- **Epic 4: Travel Packages:** browse, search, and view travel packages that combine flights, hotels, and activities for a destination.
- **Epic 5: Itinerary Planner:** create a trip, organize it into days, attach flights, hotels, and activities, and view or print the resulting day-by-day plan.
- **Epic 6: Booking Management & Online Payment:** book flights, hotels, and packages inside the system; pay online through an integrated payment gateway (sandbox/test mode), where card details are handled by the gateway's hosted checkout and are never stored by our system; payment confirmation and receipt; view booking history; cancel bookings with refund handling through the gateway.
- **Epic 7: Admin Dashboard & Content Management:** admin login; view users and bookings; add, edit, and delete packages and locally managed offerings; basic statistics (users, bookings, revenue).
- **Epic 8: Recommendation Feature:** suggest hotels and packages to users based on their preferences and booking history using content-based filtering (feature vectors and cosine similarity), implemented as a deterministic algorithm inside the backend service.
- **Epic 9: REST API Services & Cloud Deployment:** design and document the backend as RESTful APIs (OpenAPI/Swagger documentation); containerize the backend; host the backend service (with its PostgreSQL database container, persistent storage volume, and scheduled backups) and the frontend as two separate cloud services; set up independent CI/CD pipelines so that a frontend change never requires a backend redeployment and vice versa, and a backend redeployment never recreates the database container.
- **Epic 10: Email Notifications:** transactional emails sent by the backend through an email delivery service: account emails (registration confirmation, password reset), booking confirmation, payment receipt, and cancellation or refund notices.
- **Epic 11 (Optional / Stretch Goal): Android Mobile Application:** an Android app (distributed as an APK) that consumes the same backend APIs and covers the core traveler flows (search, packages, itinerary, bookings).

### Out-of-Scope

- **Chatbot or any conversational assistant**
- **Live payments with real money** (the payment gateway is integrated and tested in sandbox/test mode only, because live payments require a registered merchant account)
- **Real ticket or room issuance** with airlines and hotels (bookings are recorded in our own system only)
- **iOS application and app store publishing** (the optional Android app is distributed as an APK only)
- **Microservice-per-feature architecture and container orchestration** (for example, Kubernetes); the backend is one modular API service
- **Cloud-managed database services (for example AWS RDS), database replication, and high-availability setups** (the team runs and maintains its own PostgreSQL container instead)
- **SMS and push notifications**
- **Multi-language support and multi-currency conversion**
- **User-generated reviews and ratings**
- **Visa, insurance, and loyalty program features**

## 4. Technology Stack

### Backend Stack

- Java (LTS version)
- Spring Boot (modular RESTful API service)
- Spring Web (REST controllers) and Bean Validation (request validation)
- springdoc-openapi (auto-generated OpenAPI/Swagger documentation)
- Spring Data JPA with Hibernate (ORM) and Flyway (database migrations)
- Spring Security with JWT (token-based authentication and role-based authorization)
- **Database:** PostgreSQL (structured relational database) running as a Docker container (Docker Compose) next to the backend on the same cloud server, on a persistent storage volume, not exposed to the public internet, with scheduled automated backups (e.g., pg_dump to cloud storage)
- Public travel API (e.g., Amadeus), accessed through a single client class
- **Payments:** payment gateway API/SDK in sandbox/test mode (e.g., iyzico or Stripe), with webhook handling for payment confirmation
- **Email:** Spring Boot Mail (JavaMailSender) with an email delivery service (e.g., Amazon SES or SendGrid), and a local fake SMTP server (e.g., Mailpit) for development and testing
- Recommendation engine implemented in plain Java (content-based filtering with cosine similarity); Apache Commons Math optional for vector operations
- **Cloud:** Docker containers deployed to a cloud virtual machine (AWS EC2 preferred; Azure or Google Cloud as alternatives depending on available student credits); the backend API together with its database container, and the frontend, are deployed as two separate services
- Maven or Gradle (build tool)
- JUnit 5 and Mockito (unit and integration testing, written test-first by each member for their own modules)
- Git and GitHub (version control, pull requests, issue tracking); GitHub Actions with separate CI/CD pipelines for frontend and backend

### Frontend Stack

- React (single-page web application, built with Vite), deployed as static files on a cloud hosting service, separate from the backend
- React Router (page navigation) and Axios or the Fetch API (API calls)
- HTML5 and CSS3
- Bootstrap 5 (responsive layout and components)
- Chart.js (admin dashboard statistics)
- Vitest and React Testing Library (frontend component and page tests, written test-first by each member for their own pages)
- Payment gateway hosted checkout or client-side payment component (so card details never reach our servers)
- React Native with Expo (optional Android app built as an APK, consuming the same REST APIs)

### AI Stack

- The product itself will not use AI agents or LLMs. The recommendation feature is a deterministic algorithm implemented in the backend (see Backend Stack).
- We do not plan to use AI as a separate workforce member. We will use AI assistants only as development support tools (for example, for code suggestions, debugging help, and drafting documentation), and every member remains responsible for reviewing, testing, and understanding the code and documents they submit.

## 5. Project Milestones

| Deliverable                      | Deadline         |
| -------------------------------- | ---------------- |
| Project Charter                  | 11.10.2026 23:59 |
| Project Plan                     | 19.10.2026 23:59 |
| Requirement Specification Report | 02.11.2026 23:59 |
| Requirement Analysis Report      | 23.11.2026 23:59 |
| Software Design Report           | 07.12.2026 23:59 |
| Software Test Report             | 21.12.2026 23:59 |
| Codebase                         | 25.12.2026 23:59 |
| Demo                             | 26.12.2026 23:59 |
| Presentation                     | 28.12.2026 23:59 |
