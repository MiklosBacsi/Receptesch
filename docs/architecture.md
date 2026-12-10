# Receptesch — Architecture & Code Structure

## High-Level Architecture

Receptesch is a monorepo full-stack application with a **Spring Boot + Kotlin** backend and a **React + TypeScript + Vite** frontend.

```mermaid
flowchart LR
    SPA["React SPA (Vite + TypeScript)<br/>openapi-fetch + AuthProvider"] -- "Cookies (JSESSIONID)<br/>+ X-XSRF-TOKEN" --> SEC["Spring Security<br/>(Session + SPA CSRF)"]
    SEC --> CTRL["REST Controllers<br/>(/api/**)"]
    CTRL --> SVC["Services<br/>(Business Logic)"]
    SVC --> REPO["JPA Repositories"]
    REPO --> H2[("H2 File DB<br/>./data/receptesch")]
    CTRL -.-> SWAGGER["Swagger / OpenAPI<br/>(/swagger-ui.html, /v3/api-docs)"]
    SWAGGER -. "pnpm generate-api" .-> SPA
```

## Backend Package Structure (`backend/src/main/kotlin/hu/receptesch`)

Code is organized **by domain feature** (matching `kir-dev/foodex-web`) rather than technical layer:

```text
hu.receptesch
├── RecepteschApplication.kt   # Spring Boot entry point
├── common/
│   ├── GlobalExceptionHandler.kt  # Maps validation/auth/HTTP errors to RFC 7807 ProblemDetail
│   ├── HungarianCollator.kt       # Thread-safe hu-HU Collator for Hungarian alphabetical sorting
│   └── PageResponse.kt            # Standard pagination DTO wrapper
├── config/
│   ├── WebSecurityConfig.kt       # Session + SPA CSRF, CORS, RoleHierarchy, route rules
│   ├── CsrfHeaderFilter.kt        # Exposes XSRF token in X-XSRF-TOKEN response header
│   ├── OpenApiConfig.kt           # Swagger/OpenAPI metadata
│   └── DevDataSeeder.kt           # Optional `dev` profile Hungarian sample data seeder
├── security/
│   ├── RecepteschUserDetails.kt        # Spring Security UserDetails wrapper around UserEntity
│   ├── RecepteschUserDetailsService.kt # Loads users by case-insensitive username
│   └── CurrentUserService.kt           # Resolves current UserEntity (OIDC-ready abstraction)
├── auth/
│   ├── AuthController.kt          # /api/auth/{csrf,register,login,logout}
│   ├── AuthService.kt             # Registration, login, HTTP session persistence & logout
│   └── AuthDtos.kt                # Validated RegisterRequest & LoginRequest
├── user/
│   ├── Role.kt                    # USER, ADMIN
│   ├── UserEntity.kt              # JPA entity for `users` (includes nullable `external_id` for OIDC)
│   ├── UserRepository.kt          # Spring Data JPA repository + Specification executor
│   ├── UserService.kt             # Current profile, password update, public profile
│   ├── UserController.kt          # /api/users/me, /api/users/{id}
│   ├── AdminUserService.kt        # Admin user listing, role/status/deletion guards
│   ├── AdminUserController.kt     # /api/admin/users/** endpoints
│   └── UserDtos.kt / AdminUserDtos.kt
├── taxonomy/
│   ├── CategoryEntity.kt          # Admin-managed recipe categories
│   ├── TagEntity.kt               # Admin-managed recipe tags
│   ├── SlugUtils.kt               # Hungarian accent-stripping slug normalizer
│   ├── TaxonomyService.kt         # CRUD + category reassignment & tag-detach guards
│   └── CategoryController.kt / TagController.kt
├── recipe/
│   ├── RecipeEntity.kt            # Recipe + ingredients + steps + stars entities & enums
│   ├── RecipeStarRepository.kt    # Idempotent star storage & counts
│   ├── DagValidator.kt            # Kahn's topological sort verifying step DAG acyclicity
│   ├── RecipeSpecifications.kt    # JPA Criteria search/filter (EXISTS subqueries + sorting)
│   ├── RecipeSecurity.kt          # Owner-or-ADMIN modification check
│   ├── RecipeService.kt           # CRUD, search, toplist/recent/random, starring, forking, images
│   └── RecipeController.kt        # /api/recipes/** endpoints
└── storage/
    ├── ImageStorageService.kt     # Local disk storage with magic-byte MIME, copy & traversal checks
    └── UploadController.kt        # Public GET /api/uploads/{filename}
```

## Security & Future AuthSCH OIDC Swap

Authentication uses **Spring Security Server-Side Sessions (`JSESSIONID`)** + **SPA-friendly CSRF (`CookieCsrfTokenRepository.withHttpOnlyFalse()` + `CsrfHeaderFilter`)**:

- Unauthenticated `/api/**` calls always receive `401 Unauthorized` (`application/problem+json`), never an HTML login redirect.
- `RoleHierarchy` enforces `ROLE_ADMIN > ROLE_USER > ROLE_GUEST`.
- Controllers never inspect Spring Security's `Principal` directly; they always call `CurrentUserService`.
- Swapping to AuthSCH OIDC later only requires adding `RecepteschOidcUser` + one branch in `CurrentUserService` and enabling `.oauth2Login` — controllers, DB schema (`users.external_id`), and the frontend `AuthProvider` stay untouched.

## Database & Migrations

- **Runtime DB:** H2 file-based database at `backend/data/receptesch.mv.db` (ignored by git).
- **Test DB:** Ephemeral in-memory H2 (`jdbc:h2:mem:receptesch-test`).
- **Schema Management:** **Flyway** (`backend/src/main/resources/db/migration/`):
  - `V1__init.sql` — Creates all tables (`users`, `categories`, `tags`, `recipes`, `recipe_tags`, `recipe_ingredients`, `recipe_steps`, `recipe_step_dependencies`, `recipe_stars`).
  - `V2__seed_taxonomy.sql` — Seeds initial Hungarian categories and tags.
- Hibernate runs with `ddl-auto: validate` so any mismatch between JPA entities and SQL migrations fails fast at startup.

## Frontend Structure (`frontend/src`)

```text
frontend/src
├── api/
│   ├── schema.d.ts               # Auto-generated via `pnpm generate-api` from /v3/api-docs
│   ├── types.ts                  # Clean strict DTO aliases derived from OpenAPI schema
│   └── client.ts                 # openapi-fetch client with credentials + auto X-XSRF-TOKEN middleware
├── auth/
│   └── AuthProvider.tsx          # FoodEx-style session auth context (/api/users/me)
├── components/
│   ├── Navbar.tsx                # Hungarian navigation bar with role-aware links
│   ├── RecipeCard.tsx            # Catalog / Toplist / Recent / Favorites card with star toggle
│   ├── Pagination.tsx            # Reusable pagination controls
│   ├── PortionCalculator.tsx     # Smart serving scaler with metric auto-conversion
│   ├── ShoppingListModal.tsx     # Pantry check-off + Markdown/plain clipboard export
│   ├── MermaidRenderer.tsx       # Mermaid SVG renderer with zoom, copy, download & node clicks
│   ├── CookModePanel.tsx         # Interactive Cook Mode (synced checklist + Mermaid + localStorage)
│   ├── StepEditorPanel.tsx       # Visual DAG dependency chip editor with live cycle blocking
│   └── RecipeDetailView.tsx      # Shared full recipe view (used by Detail & Random pages)
├── pages/
│   ├── HomePage.tsx              # Debounced search, category, AND/OR tags, difficulty, time, sort
│   ├── ToplistPage.tsx           # Ranked top-starred recipes
│   ├── RecentPage.tsx            # Chronological newest recipes
│   ├── RandomPage.tsx            # Filterable random picker with excludeId re-roll
│   ├── RecipeDetailPage.tsx      # /recipes/:id view
│   ├── RecipeFormPage.tsx        # Create & edit recipe with cover upload + live DAG preview
│   ├── FavoritesPage.tsx         # Searchable & filterable user starred recipes
│   ├── MyRecipesPage.tsx         # Current user's authored & forked recipes
│   ├── AdminPage.tsx             # Admin panel (Users, Categories w/ reassignment, Tags)
│   └── LoginPage.tsx / RegisterPage.tsx / ProfilePage.tsx
└── utils/
    ├── labels.ts                 # Hungarian enum & time/date formatters
    ├── portionCalculator.ts      # Pure scaling, g↔kg / ml↔dl↔l conversion & smart rounding
    ├── shoppingList.ts           # Checklist formatter (Markdown & plain text)
    └── mermaidGraph.ts           # DAG cycle detection, cook status & Mermaid code generator
```

