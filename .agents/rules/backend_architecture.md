# Backend Architecture & Code Conventions (Spring Boot)

All backend development in `backend/` must adhere to the layered architecture pattern:

## 1. Directory Structure
```
backend/src/main/java/com/travelplatform/
├── aspect/          # AOP aspects (cross-cutting logging, performance metrics)
├── config/          # Spring configuration (@Configuration, Security, Swagger/OpenAPI, JPA Auditing)
├── controller/      # REST API endpoints (@RestController) - Thin controllers
├── dto/
│   ├── request/     # Incoming request models with Jakarta Bean Validation (@Valid, @NotBlank, etc.)
│   └── response/    # Outgoing response models and ApiResponse<T> envelope
├── entity/          # JPA database entities extending BaseEntity
│   └── common/      # Shared mapped superclasses (BaseEntity)
├── exception/       # GlobalExceptionHandler (@RestControllerAdvice) and custom domain exceptions
├── mapper/          # Entity <-> DTO mappers
├── repository/      # Spring Data JPA repositories (extends JpaRepository)
└── service/         # Business service classes (@Service, @Transactional)
```

## 2. Invariants & Rules
- **Unidirectional Layered Flow**: Controller -> Service -> Repository -> Database. No layer may skip a layer or call an upper layer.
- **Thin Controllers**: Controllers strictly handle HTTP concerns (request parsing, delegating to service, wrapping into `ResponseEntity<ApiResponse<T>>`, setting status code). Zero business logic or database queries allowed in controllers.
- **Direct Endpoint Mapping**: Map route strings directly using standard literals (e.g. `@RequestMapping("/api/v1/users")`, `@GetMapping("/{id}")`).
- **Concrete Service Classes**: Use single concrete service classes (e.g., `UserService.java`, `AuthService.java`) with `@Service` and `@RequiredArgsConstructor`. Interfaces are reserved exclusively for components with multiple swappable implementations (e.g., payment gateways or third-party travel API clients).
- **Entity Secrecy**: JPA entities must NEVER be returned directly by controllers or accepted as request parameters. Always use DTOs.
- **Standard Envelope**: All controller responses return `ResponseEntity<ApiResponse<T>>` for consistency.
- **Centralized Error Handling**: Throw domain exceptions from services (`ResourceNotFoundException`, `BadRequestException`); handle them centrally in `GlobalExceptionHandler` returning `ApiResponse.error(message)`.
- **Cloud-Ready Configuration**: Datasource credentials and application secrets must use environment variable fallbacks (e.g., `${DB_URL:...}`, `${DB_USERNAME:...}`, `${JWT_SECRET:...}`) to support containerized cloud VM deployments.
