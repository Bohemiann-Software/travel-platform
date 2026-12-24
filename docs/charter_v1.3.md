# Project Charter: Shahrud

**Version:** 1.3 · **Date:** 2026-12-24 · **Group:** Bohemian Software

This revision reflects the package, booking and upload changes in the current code. The milestones and team assignments below remain the original project commitments; this revision does not certify their completion. See [Project Plan v1.3](plan_v1.3.pdf).

## 1. Project Purpose and Objectives

Shahrud is a cloud-hosted travel platform bringing flight and hotel search, packages, itineraries, bookings, sandbox payments, emails and reviews together. Administrators manage offerings and monitor activity. A modular Spring Boot REST backend serves a separately deployed React frontend and PostgreSQL database. Recommendations suggest hotels and packages using traveler preferences.

## 2. Stakeholders & Roles

- **Product Owner:** { Deniz Sipahi }
- **Software Engineering Team:** 
  - { Murat Toprak } : Project Manager; Authentication & Platform Infrastructure Developer (project setup, API conventions, user accounts, JWT authentication and role-based authorization, Git workflow, separate CI/CD pipelines and cloud deployment)
  - { Mehmet Berkay Balcı } : Flights Module Developer; Technical Lead for external travel API integration (shared API client, flight search and price comparison APIs and pages) and Reviews & Ratings Developer (reviews and ratings APIs and pages for hotels and packages)
  - { İnci Ganbarlı } : Hotels Module Developer; UI/UX Lead (hotel search and price comparison APIs and pages, consistent look and feel across the frontend)
  - { Cumali Sarı } : Packages & Itinerary Planner Developer; Requirements Lead (travel packages, itinerary planner, requirement documents)
  - { Anıl Tevek } : Booking & Payment Developer (booking flow, booking management, payment gateway integration)
  - { Deniz Sipahi } : Admin Dashboard, Recommendation & Email Notifications Developer; Data/Database Lead (admin panel, statistics, recommendation engine, email notification service, database schema and backups)
- **GH Repo/Project URL:** https://github.com/Bohemiann-Software

## 3. Project Scope

### Project domain

The application domain is **travel and tourism**. Possible customers are small and mid-size travel agencies that want an online platform for their offerings, and tourism-related businesses that want to present flights, hotels, and packages together. The key users are **travelers** (leisure or business, who search, plan, and book trips) and **administrators** (agency staff who manage flights, hotels, packages, and monitor users and bookings).

### In-Scope

- **Epic 1: User Account Management, Authentication & Authorization:** registration, login, logout, password reset, profile management, token-based authentication, and role-based access control (User and Admin).
- **Epic 2: Flight Search & Price Comparison:** search flights by origin, destination, and date using data from a public travel API; filter and sort results; compare prices across airlines; view flight details.
- **Epic 3: Hotel Search & Price Comparison:** search hotels by city and dates using data from a public travel API; filter by price, rating, and amenities; compare prices across hotels; view hotel and room details.
- **Epic 4: Travel Packages:** browse and search packages with flights, hotels, activities, cover images, departure dates and capacity; administrators can manage day-by-day content, featured status, discounts, starting flights and optional return flights. Each starting option carries its own date, capacity and one- and two-adult prices. Admin-only cost snapshots support estimates without replacing the editable selling prices.
- **Epic 5: Itinerary Planner:** create a trip, organize it into days, attach flights, hotels, and activities, and view or print the resulting day-by-day plan.
- **Epic 6: Booking Management & Online Payment:** book flights, hotels, and packages inside the system; pay through a sandbox hosted checkout without storing card details; view booking history and receipts; cancel eligible bookings with refunds subject to the applicable terms. A flight and stay may share a checkout while remaining separate bookings.
- **Epic 7: Admin Dashboard & Content Management:** admin login; search, deactivate, reactivate and, subject to safeguards, delete users; search bookings and perform permitted cancellation or completion actions; manage packages, activities and landing slides; moderate reviews; and view statistics.
- **Epic 8: Recommendation Feature:** suggest hotels and packages to users based on their preferences and booking history using content-based filtering (feature vectors and cosine similarity), implemented as a deterministic algorithm inside the backend service.
- **Epic 9: REST API Services & Cloud Deployment:** document REST APIs, containerize the backend, deploy frontend and backend separately, and protect database and uploaded-image data. Backup and restore remain acceptance goals, not verified claims.
- **Epic 10: Email Notifications:** transactional emails sent by the backend through an email delivery service: account emails (registration confirmation, password reset), booking confirmation, payment receipt, and cancellation or refund notices.
- **Epic 11: Reviews & Ratings:** users who have a completed booking can write a review and a star rating for the hotels and packages they booked; average ratings and reviews are shown on hotel and package pages; administrators can delete inappropriate reviews.

### Out-of-Scope

- **Chatbot or any conversational assistant**
- **Live payments with real money** (the payment gateway is integrated and tested in sandbox/test mode only, because live payments require a registered merchant account)
- **Real ticket or room issuance** with airlines and hotels (bookings are recorded in our own system only)
- **Native mobile applications (Android and iOS) and app store publishing** (the product is a responsive web application only)
- **Microservice-per-feature architecture and container orchestration** (for example, Kubernetes); the backend is one modular API service
- **Database replication and high-availability setups**
- **SMS and push notifications**
- **Multi-language support and multi-currency conversion**
- **Cookie-based tracking, cookie consent banners, and cookie policy management**
- **Visa, insurance, and loyalty program features**

## 4. Technology Stack

### Backend Stack

- Java (LTS version)
- Spring Boot (modular RESTful API service)
- Spring Web (REST controllers) and Bean Validation (request validation)
- springdoc-openapi (auto-generated OpenAPI/Swagger documentation)
- Spring Data JPA with Hibernate (ORM) and Flyway (database migrations)
- Spring Security with JWT (token-based authentication and role-based authorization)
- **Database:** PostgreSQL; local development can use Docker Compose, while deployment uses a separately configured database.
- Travel providers: Duffel for flights and LiteAPI for hotels, with configurable mock providers.
- **Payments:** payment gateway API/SDK in sandbox/test mode (e.g., iyzico or Stripe), with webhook handling for payment confirmation
- **Email:** SMTP/Mailpit for local development and a configurable Resend HTTPS integration for deployment.
- Recommendation engine implemented in plain Java (content-based filtering with cosine similarity); Apache Commons Math optional for vector operations
- **Cloud:** frontend and backend are deployed separately. New uploaded pictures are stored in the database; database persistence, capacity, backup and restore depend on the deployment and must be verified.
- Maven or Gradle (build tool)
- JUnit 5 and Mockito (unit and integration testing, written test-first by each member for their own modules)
- Git and GitHub (version control, pull requests, issue tracking); GitHub Actions with separate CI/CD pipelines for frontend and backend

### Frontend Stack

- React (single-page web application, built with Vite), deployed as static files on a cloud hosting service, separate from the backend
- React Router (page navigation) and Axios or the Fetch API (API calls)
- HTML5 and CSS3
- Shared responsive components and CSS design tokens
- Chart.js (admin dashboard statistics)
- Vitest and React Testing Library (frontend component and page tests, written test-first by each member for their own pages)
- Payment gateway hosted checkout or client-side payment component (so card details never reach our servers)

### AI Stack

- The product itself will not use AI agents or LLMs. The recommendation feature is a deterministic algorithm implemented in the backend (see Backend Stack).
- We do not plan to use AI as a separate workforce member. We will use AI assistants only as development support tools (for example, for code suggestions, debugging help, and drafting documentation), and every member remains responsible for reviewing, testing, and understanding the code and documents they submit.

## 5. Project Milestones

| Deliverable | Deadline |
| --- | --- |
| Project Charter | 11.10.2026 23:59 |
| Project Plan | 19.10.2026 23:59 |
| Requirement Specification Report | 02.11.2026 23:59 |
| Requirement Analysis Report | 23.11.2026 23:59 |
| Software Design Report | 07.12.2026 23:59 |
| Software Test Report | 21.12.2026 23:59 |
| Codebase | 25.12.2026 23:59 |
| Demo | 26.12.2026 23:59 |
| Presentation | 28.12.2026 23:59 |