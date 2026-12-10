# Receptesch — Detailed Specification

> This document refines and expands [specification.md](specification.md) into an unambiguous blueprint covering exact use-cases, architecture, security & future OIDC migration, database schema, REST API contracts, and frontend features.
>
> **Language rule:** All user-facing UI text, labels, seed categories/tags, and validation messages are in **Hungarian**; all source code, identifiers, API paths, database schemas, and developer documentation are in **English**.

---

## 1. Overview & Feature Scope

**Receptesch** is a full-stack recipe book web application built with **Spring Boot + Kotlin** on the backend and **React + TypeScript + Vite + Mermaid** on the frontend.

### Core Requirements (from `specification.md`)
1. **Recipe CRUD** — Create, read, update, and delete recipes with structured attributes, ingredients, cover photo, and optional preparation flowchart.
2. **Search & Filtering** — Search by recipe name/ingredients and filter by category, tags, difficulty, cooking time, author, and starred status.
3. **Smart Ingredient Portion Calculator** (*Hozzávaló adag kalkulátor*) — Dynamically scale ingredient amounts for any target serving count with automatic metric unit conversion and non-scalable items.
4. **Discovery Pages** — **Toplista** (top-starred), **Legfrissebbek** (most recent), and **Véletlen** (random recipe).
5. **Interactive Flowchart (DAG) & Cook Mode** — Optional step dependency graph rendered with Mermaid, preventing cycles, supporting interactive step check-offs and per-step countdown timers (building on `../flowchart-demo`).
6. **Starring Recipes** — Logged-in users can star/unstar recipes, see star counts, and browse/search their starred recipes.
7. **Multi-User & Role-Based Access Control** — `GUEST`, `USER`, and `ADMIN` roles using FoodEx-style session authentication designed for near-zero-effort future AuthSCH OIDC migration.

### Agreed Enhancements
- **Local Cover Image Upload** served by the backend with fallback placeholder.
- **Admin-Managed Categories & Tags** stored in dedicated database tables with Hungarian defaults.
- **Interactive Cook Mode + Built-In Step Timers** (start/pause/reset countdowns per step).
- **Smart Portion Calculator** (`g ↔ kg`, `ml ↔ dl ↔ l` auto-scaling, smart rounding, `scalable` toggle for *"ízlés szerint"*).
- **Shopping List Export** (copy scaled ingredients as Markdown/plain-text checklist, excluding already-owned items).
- **Recipe Forking** (*Recept másolása*) to create a personal customizable copy linked to the original recipe.
- **OpenAPI → TypeScript Client Generation** so frontend types and API calls stay 100% synced with backend Swagger/OpenAPI.

---

## 2. Roles, Permissions & Admin Privileges

Roles follow a strict Spring Security `RoleHierarchy`:

```
ROLE_ADMIN > ROLE_USER > ROLE_GUEST
```

- **`GUEST`** — Unauthenticated visitor (not stored in DB as an account; represents anonymous security context).
- **`USER`** — Registered authenticated user. Owns the recipes they create.
- **`ADMIN`** — Privileged moderator/administrator with full moderation and taxonomy management rights.

> **Homework-only registration rule:** Per [specification.md](specification.md), the registration form allows choosing either `USER` or `ADMIN` for easy evaluation/testing. When migrating to AuthSCH OIDC in the future, public role selection is removed and admin roles are assigned via OIDC claims or admin promotion.

### 2.1 Permission Matrix

| Capability | `GUEST` | `USER` | `ADMIN` |
|---|:---:|:---:|:---:|
| Browse, search, filter recipes | Yes | Yes | Yes |
| View recipe details, Toplist, Most Recent, Random | Yes | Yes | Yes |
| Use Portion Calculator & Shopping List Export | Yes | Yes | Yes |
| Use Interactive Cook Mode & Step Timers (client-side state) | Yes | Yes | Yes |
| Register & Login | Yes | — | — |
| Logout & view/edit own profile (display name, bio) | No | Yes | Yes |
| Create new recipe (published immediately) | No | Yes | Yes |
| Edit / Delete **own** recipe & manage its cover image | No | Yes | Yes |
| Star / Unstar recipes & search **My Starred Recipes** | No | Yes | Yes |
| View **My Recipes** | No | Yes | Yes |
| Fork any recipe into own copy | No | Yes | Yes |
| Edit / Delete **any** recipe & its cover image | No | No | **Yes** |
| Create / Rename / Delete **Categories** | No | No | **Yes** |
| Create / Rename / Delete **Tags** | No | No | **Yes** |
| View all users, change user roles (`USER` ↔ `ADMIN`) | No | No | **Yes** |
| Enable / Disable (ban) or delete user accounts | No | No | **Yes** |

### 2.2 Admin Safety Guards
1. **Last-Admin Protection:** An admin cannot demote, disable, or delete themselves if they are the last active `ADMIN` in the system (`409 Conflict`).
2. **Self-Lockout Prevention:** An admin cannot deactivate or delete their own currently logged-in account (`400 Bad Request`).
3. **Category Deletion Rule:** Deleting a category that still has recipes either requires reassigning those recipes to a target `replacementCategoryId` or fails with `409 Conflict` if no replacement is supplied.
4. **Tag Deletion Rule:** Deleting a tag removes its join-table links from recipes without deleting the recipes themselves.

---

## 3. Use-Cases

```mermaid
flowchart LR
    Guest(("👤 GUEST<br/>(Vendég)"))
    User(("👨‍🍳 USER<br/>(Felhasználó)"))
    Admin(("🛡️ ADMIN<br/>(Adminisztrátor)"))

    User -.->|inherits| Guest
    Admin -.->|inherits| User

    subgraph Public["Public Discovery & Cooking"]
        UC1["UC-01 Browse, Search & Filter"]
        UC2["UC-02 View Recipe & Portion Calc"]
        UC3["UC-03 Interactive Cook Mode & Timers"]
        UC4["UC-04 Toplist / Recent / Random"]
        UC5["UC-05 Export Shopping List"]
        UC6["UC-06 Register & Login"]
    end

    subgraph Member["Authenticated User Actions"]
        UC7["UC-07 Create Recipe + DAG + Photo"]
        UC8["UC-08 Edit / Delete Own Recipe"]
        UC9["UC-09 Star / Unstar & My Favorites"]
        UC10["UC-10 Fork Recipe"]
        UC11["UC-11 Profile & Logout"]
    end

    subgraph Moderation["Admin Panel"]
        UC12["UC-12 Edit / Delete Any Recipe"]
        UC13["UC-13 Manage Categories & Tags"]
        UC14["UC-14 Manage Users & Roles"]
    end

    Guest --> UC1 & UC2 & UC3 & UC4 & UC5 & UC6
    User --> UC7 & UC8 & UC9 & UC10 & UC11
    Admin --> UC12 & UC13 & UC14
```

### Detailed Use-Case Specifications

#### UC-01: Browse, Search & Filter Recipes
- **Actor:** `GUEST`+
- **Flow:** User enters a search query (matches recipe `title`, `description`, or ingredient `name`, case-insensitive) and optionally combines filters: `categoryId`, `tagIds` (multi-select), `difficulty`, `maxTotalTimeMin`, `authorId`, and `starredOnly` (only when authenticated). Results are paginated and sortable (`NEWEST`, `MOST_STARRED`, `FASTEST`, `TITLE_ASC`).
- **Edge cases:** Empty result set shows a friendly Hungarian empty-state message with a "Szűrők törlése" button.

#### UC-02: View Recipe & Portion Calculator
- **Actor:** `GUEST`+
- **Flow:** User opens a recipe detail page showing cover photo, metadata (category, tags, difficulty, prep/cook time, author, star count, fork attribution if forked), scaled ingredient list, and optional flowchart/steps. User adjusts target servings (`1..99`, defaults to `recipe.baseServings`), and all scalable ingredients recalculate immediately in the UI with automatic unit conversion.

#### UC-03: Interactive Cook Mode & Step Timers
- **Actor:** `GUEST`+
- **Flow:** If the recipe has steps, the user toggles **Főzés mód** (*Cook Mode*). Each step displays status `ready` (all prerequisite steps done), `locked` (waiting on prerequisites), or `done`. Clicking a step card or clicking its node directly inside the Mermaid SVG toggles completion. Each step with `durationMin > 0` provides an independent countdown timer (Start / Pause / Reset) with an audio/visual notification on completion.
- **State:** Stored in `localStorage` keyed by `recipeId` so accidental page refreshes during cooking do not lose progress.

#### UC-04: Toplist, Most Recent & Random
- **Actor:** `GUEST`+
- **Flow:**
  - **Toplista (`/toplist`)**: Paginated recipes sorted by `starCount DESC, createdAt DESC`.
  - **Legfrissebbek (`/recent`)**: Paginated recipes sorted by `createdAt DESC`.
  - **Véletlen (`/random`)**: Calls `GET /api/recipes/random` (accepting optional `categoryId`, `difficulty`, `maxTotalTimeMin`, and `excludeId` so re-rolling avoids immediately repeating the same recipe) and displays the recipe with a prominent **"Új véletlen recept"** button.
- **Edge case:** If no recipes match the filter (or DB is empty), returns `404` and UI prompts to clear filters or add a recipe.

#### UC-05: Shopping List Export
- **Actor:** `GUEST`+
- **Flow:** On a recipe detail page, user opens **"Bevásárlólista"** modal using the currently selected serving size. User can uncheck items they already have at home, then click **"Másolás vágólapra"** (copies clean plain-text or Markdown `- [ ] ...` checklist).

#### UC-06: Register & Login
- **Actor:** `GUEST`
- **Register flow:** User submits `username` (3–32 chars, alphanumeric + `_`/`-`, unique), `displayName` (2–64 chars), `password` (min 8 chars), and `role` (`USER` or `ADMIN`). Backend hashes password with BCrypt, saves user, and immediately establishes an authenticated session (auto-login).
- **Login flow:** User submits `username` and `password`. Backend verifies credentials via Spring Security `AuthenticationManager`, establishes HTTP session (`JSESSIONID`), refreshes CSRF token, and returns `UserDto`.
- **Edge cases:** Duplicate username → `409 Conflict`; invalid credentials or disabled account → `401 Unauthorized` (generic Hungarian message: *"Hibás felhasználónév vagy jelszó"*).

#### UC-07: Create Recipe (with Ingredients, Photo & Optional DAG Flowchart)
- **Actor:** `USER`+
- **Flow:** User fills recipe attributes, adds at least 1 ingredient, optionally defines steps and picks dependencies (`dependsOn`) via visual dependency chips (matching `../flowchart-demo` with live Mermaid preview and automatic cycle prevention), and optionally uploads a cover photo. Backend validates DTOs + verifies DAG acyclicity before persisting atomically.

#### UC-08: Edit & Delete Own Recipe
- **Actor:** `USER` (owner) or `ADMIN`
- **Flow:** Owner opens edit form, modifies attributes/ingredients/steps/photo, and saves (`PUT /api/recipes/{id}`). On delete (`DELETE /api/recipes/{id}`), recipe, its ingredients, steps, dependencies, stars, and uploaded cover image file are cleaned up. Any forked recipes keep working with `forkedFromId = NULL` (preserving their own data).

#### UC-09: Star / Unstar & My Starred Recipes
- **Actor:** `USER`+
- **Flow:** Clicking the star button calls `POST /api/recipes/{id}/star` (idempotent) or `DELETE /api/recipes/{id}/star` (idempotent), returning `{ starred: boolean, starCount: number }`. The **"Kedvenceim" (`/favorites`)** page lists all recipes starred by the current user with full search and attribute filtering.

#### UC-10: Fork Recipe
- **Actor:** `USER`+
- **Flow:** On any recipe detail page, logged-in user clicks **"Saját verzió készítése"** (`POST /api/recipes/{id}/fork`). Backend creates a deep copy owned by the current user (title suffixed with `" (saját verzió)"`, copying ingredients, tags, category, steps, and DAG dependencies, setting `forkedFromId = original.id`), and frontend navigates straight to the edit page for the new copy.

#### UC-11: Profile & Logout
- **Actor:** `USER`+
- **Flow:** User can view their profile (`/profile`), update `displayName` or `password`, view their authored recipes (`/my-recipes`), and log out (`POST /api/auth/logout`, invalidating the session).

#### UC-12: Admin Recipe Moderation
- **Actor:** `ADMIN`
- **Flow:** On any recipe card or detail page, admins see Edit and Delete controls regardless of who authored the recipe. Backend authorizes via `@PreAuthorize("@recipeSecurity.canModify(#id)")`.

#### UC-13: Admin Category & Tag Management
- **Actor:** `ADMIN`
- **Flow:** Under `/admin`, admin can create, rename, and delete Categories and Tags. Names are unique (case-insensitive).

#### UC-14: Admin User Management
- **Actor:** `ADMIN`
- **Flow:** Under `/admin/users`, admin views all users (username, display name, role, enabled status, recipe count, created date), can toggle role (`USER` ↔ `ADMIN`), disable/enable accounts (disabling immediately invalidates active sessions or blocks login), or delete a user (recipes authored by a deleted user are either reassigned or deleted — **decision: block deletion if user has recipes unless `deleteRecipes=true` is confirmed**, preventing accidental data loss).

---

## 4. System Architecture

### 4.1 High-Level Architecture

```mermaid
flowchart TB
    subgraph Client["Frontend SPA (React + TypeScript + Vite)"]
        UI["Pages & Components<br/>(Hungarian UI)"]
        Calc["Smart Portion Calculator<br/>& Shopping List"]
        Cook["Interactive Cook Mode<br/>(Mermaid SVG + Timers)"]
        ApiClient["Auto-Generated Type-Safe Client<br/>(openapi-fetch + XSRF interceptor)"]
        AuthCtx["AuthProvider<br/>(GET /api/users/me)"]
    end

    subgraph Server["Backend (Spring Boot + Kotlin + Gradle)"]
        Sec["Spring Security Filter Chain<br/>(Session Cookie + SPA CSRF + RoleHierarchy)"]
        Ctrl["REST Controllers<br/>(/api/**)"]
        Svc["Domain Services<br/>(DAG Validator, File Storage, Forking)"]
        Repo["Spring Data JPA Repositories"]
        Swagger["springdoc-openapi<br/>(/v3/api-docs & /swagger-ui.html)"]
    end

    subgraph Storage["Local Persistence (Zero External Infra)"]
        H2[("H2 File Database<br/>./data/receptesch.mv.db<br/>(Flyway migrations)")]
        FS[("Local File Storage<br/>./data/uploads/")]
    end

    UI --> Calc & Cook & AuthCtx
    UI --> ApiClient
    AuthCtx --> ApiClient
    ApiClient -- "HTTPS/HTTP + Cookies<br/>(JSESSIONID + X-XSRF-TOKEN)" --> Sec
    Sec --> Ctrl
    Ctrl --> Svc
    Svc --> Repo --> H2
    Svc --> FS
    Ctrl -.-> Swagger
    Swagger -. "pnpm generate-api<br/>(build-time codegen)" .-> ApiClient
```

### 4.2 Repository & Package Structure

```text
Receptesch/
├── specification.md
├── specification-improved.md
├── journal.md
├── docs/                          # Architecture, workflow, and run guides
├── backend/                       # Spring Boot + Kotlin + Gradle (Kotlin DSL)
│   ├── build.gradle.kts
│   └── src/
│       ├── main/
│       │   ├── kotlin/hu/receptesch/
│       │   │   ├── RecepteschApplication.kt
│       │   │   ├── config/        # WebSecurityConfig, CsrfHeaderFilter, OpenApiConfig, WebMvcConfig
│       │   │   ├── security/      # CurrentUserService, RecepteschUserDetails, RecipeSecurity
│       │   │   ├── auth/          # AuthController, AuthService, AuthDtos
│       │   │   ├── user/          # UserEntity, Role, UserRepository, UserService, UserController, AdminUserController
│       │   │   ├── taxonomy/      # CategoryEntity, TagEntity, Repositories, Services, Controllers
│       │   │   ├── recipe/        # RecipeEntity, IngredientEntity, StepEntity, StarEntity, DagValidator, RecipeService, RecipeController
│       │   │   ├── storage/       # ImageStorageService, UploadController
│       │   │   └── common/        # GlobalExceptionHandler (ProblemDetail), PageResponse
│       │   └── resources/
│       │       ├── application.yml
│       │       └── db/migration/  # Flyway SQL scripts (V1__init.sql, V2__seed_taxonomy.sql)
│       └── test/                  # Unit tests (DagValidator) & SpringBootTest/MockMvc integration tests (in-memory H2)
└── frontend/                      # React 19 + TypeScript + Vite + pnpm
    ├── package.json
    └── src/
        ├── api/                   # Auto-generated schema.d.ts + configured fetch client (CSRF + credentials)
        ├── auth/                  # AuthProvider, RequireAuth, RequireAdmin
        ├── components/            # Navbar, RecipeCard, PortionCalculator, StepEditor, MermaidRenderer, CookModePanel, StepTimer
        ├── pages/                 # HomePage, RecipeDetailPage, RecipeFormPage, ToplistPage, RecentPage, RandomPage, FavoritesPage, AdminPage, LoginPage, RegisterPage
        ├── utils/                 # portionCalculator.ts, mermaidGraph.ts, shoppingList.ts
        └── styles/
```

> **Why feature-based packages on the backend?** Grouping by domain (`auth`, `user`, `taxonomy`, `recipe`, `storage`) matches `kir-dev/foodex-web` and keeps related entities, DTOs, services, and controllers together instead of scattering one feature across 5 distant folders.

### 4.3 Technology Stack

| Layer | Technology | Rationale |
|---|---|---|
| Backend Runtime | Kotlin + Spring Boot 3.x (Java 21) + Gradle (Kotlin DSL) | Required by specification; idiomatic, concise Kotlin |
| Persistence | Spring Data JPA + H2 file DB (`./data/receptesch`) + Flyway | Zero external DB setup; Flyway gives clean versioned schema & seed data |
| API Docs | `springdoc-openapi-starter-webmvc-ui` | Swagger UI at `/swagger-ui.html` + OpenAPI JSON at `/v3/api-docs` |
| Frontend | React 19 + TypeScript + Vite + pnpm + React Router | Fast HMR, modern TS, matches `../flowchart-demo` |
| Flowchart | `mermaid` + `lucide-react` | Directly reuses proven components from `../flowchart-demo` |
| API Client | `openapi-typescript` + `openapi-fetch` | Zero-drift end-to-end type safety generated directly from Swagger |
| Server State | `@tanstack/react-query` (or clean custom hooks) | Caching, invalidation on star/create/delete, loading & error states |

---

## 5. Authentication, Security & Future OIDC Migration

Modeled directly after `kir-dev/foodex-web` so migrating from temporary username/password login to **AuthSCH OIDC** requires minimal changes.

### 5.1 Session + SPA CSRF Flow

```mermaid
sequenceDiagram
    actor Browser as React SPA (Vite)
    participant API as Spring Security + Controllers
    participant DB as H2 Database

    Note over Browser,API: 1. Initial App Boot
    Browser->>API: GET /api/users/me (credentials: include)
    API-->>Browser: 401 Unauthorized + Set-Cookie: XSRF-TOKEN=<token>

    Note over Browser,API: 2. Login (or Register)
    Browser->>API: POST /api/auth/login<br/>Header: X-XSRF-TOKEN: <token><br/>Body: { username, password }
    API->>DB: Load UserEntity & verify BCrypt hash
    DB-->>API: UserEntity (enabled=true)
    API-->>Browser: 200 OK (UserDto)<br/>Set-Cookie: JSESSIONID=<id>; HttpOnly; SameSite=Lax<br/>Set-Cookie: XSRF-TOKEN=<new-token>

    Note over Browser,API: 3. Authenticated Mutation
    Browser->>API: POST /api/recipes/42/star<br/>Cookie: JSESSIONID=<id><br/>Header: X-XSRF-TOKEN: <new-token>
    API->>API: CurrentUserService.requireUser()
    API->>DB: Insert recipe_stars(user_id, 42)
    API-->>Browser: 200 OK { starred: true, starCount: 15 }
```

### 5.2 Key Security Details (Matching `foodex-web`)
1. **CSRF Configuration:**
   - `CookieCsrfTokenRepository.withHttpOnlyFalse()` exposes `XSRF-TOKEN` cookie readable by JS.
   - `CsrfTokenRequestAttributeHandler` (non-deferred) + `CsrfHeaderFilter` ensures the CSRF token is eagerly written on responses.
   - Frontend fetch wrapper reads `XSRF-TOKEN` from `document.cookie` and attaches `X-XSRF-TOKEN` on every mutating request (`POST`, `PUT`, `PATCH`, `DELETE`).
   - Also expose a lightweight `GET /api/auth/csrf` endpoint (returns `204 No Content`) so a fresh browser tab can guarantee a CSRF cookie before submitting Login/Register.
2. **SPA-Friendly Unauthorized Handling:**
   - Custom `AuthenticationEntryPoint`: requests to `/api/**` receive `401 Unauthorized` (JSON `ProblemDetail`), never an HTML `302` redirect.
   - Custom `AccessDeniedHandler`: authenticated users lacking permission receive `403 Forbidden`.
3. **CORS:**
   - `allowCredentials = true`, `allowedOrigins = [frontendUrl]` (default `http://localhost:5173`), `exposedHeaders = ["X-XSRF-TOKEN"]`.
   - In dev, Vite can also proxy `/api` → `http://localhost:8080` so cookies are same-origin seamlessly.
4. **Password Hashing:** `BCryptPasswordEncoder` (strength 10).
5. **`CurrentUserService` Abstraction:**
   ```kotlin
   @Service
   class CurrentUserService(private val userRepository: UserRepository) {
       fun findCurrentUser(): UserEntity? { /* inspects Principal */ }
       fun requireUser(): UserEntity =
           findCurrentUser() ?: throw ResponseStatusException(HttpStatus.UNAUTHORIZED)
   }
   ```
   Currently resolves `RecepteschUserDetails(userId, username, role)`.

### 5.3 Future AuthSCH OIDC Migration Checklist
Because of this design, switching to AuthSCH OIDC later only requires:
1. Add `spring-boot-starter-oauth2-client` and AuthSCH `application.yml` registration.
2. Add `RecepteschOidcUser` + `RecepteschOidcUserService` matching `UserEntity.externalId` (OIDC `sub` claim — column already exists in DB!).
3. Add `is RecepteschOidcUser -> userRepository.findByExternalId(principal.internalId)` inside `CurrentUserService`.
4. Swap `POST /api/auth/login` & `/register` with `.oauth2Login { ... }.defaultSuccessUrl(frontendUrl, true)`.
5. On the frontend, replace the Login form button with `<a href="/oauth2/authorization/authsch">Bejelentkezés AuthSCH-val</a>`. **`AuthProvider`, `apiFetch`, CSRF, and all controllers stay unchanged.**

---

## 6. Database Schema

### 6.1 Entity-Relationship Diagram

```mermaid
erDiagram
    USERS ||--o{ RECIPES : authors
    USERS ||--o{ RECIPE_STARS : stars
    CATEGORIES ||--o{ RECIPES : categorizes
    RECIPES ||--o{ RECIPES : "forked_from (optional)"
    RECIPES ||--o{ RECIPE_INGREDIENTS : contains
    RECIPES ||--o{ RECIPE_STEPS : defines
    RECIPES ||--o{ RECIPE_STARS : receives
    RECIPES ||--o{ RECIPE_TAGS : tagged_with
    TAGS ||--o{ RECIPE_TAGS : applied_to
    RECIPE_STEPS ||--o{ RECIPE_STEP_DEPENDENCIES : "depends_on (step_id)"
    RECIPE_STEPS ||--o{ RECIPE_STEP_DEPENDENCIES : "prerequisite (depends_on_step_id)"

    USERS {
        bigint id PK
        varchar external_id UK "Nullable; reserved for future OIDC sub"
        varchar username UK "3-32 chars"
        varchar display_name "2-64 chars"
        varchar password_hash "Nullable for future OIDC-only users"
        varchar role "USER | ADMIN"
        boolean enabled "Default true"
        timestamp created_at
    }

    CATEGORIES {
        bigint id PK
        varchar name UK "Hungarian label, e.g. Főétel"
        varchar slug UK "URL-friendly slug"
    }

    TAGS {
        bigint id PK
        varchar name UK "Hungarian label, e.g. Vegán"
        varchar slug UK
    }

    RECIPES {
        bigint id PK
        varchar title "3-120 chars"
        text description
        int base_servings "Default 4, >= 1"
        int prep_time_min ">= 0"
        int cook_time_min ">= 0"
        varchar difficulty "EASY | MEDIUM | HARD"
        varchar image_filename "Nullable; file in ./data/uploads"
        bigint category_id FK "NOT NULL"
        bigint author_id FK "NOT NULL"
        bigint forked_from_id FK "Nullable; ON DELETE SET NULL"
        timestamp created_at
        timestamp updated_at
    }

    RECIPE_TAGS {
        bigint recipe_id PK,FK
        bigint tag_id PK,FK
    }

    RECIPE_INGREDIENTS {
        bigint id PK
        bigint recipe_id FK
        int sort_order
        varchar name "e.g. Liszt"
        decimal amount "Nullable if non-scalable"
        varchar unit "g | kg | ml | dl | l | db | ek | tk | csipet | csomag | izles_szerint"
        boolean scalable "Default true"
        varchar note "Optional, e.g. átszitálva"
    }

    RECIPE_STEPS {
        bigint id PK
        bigint recipe_id FK
        int step_number "1..N unique per recipe"
        varchar title "Short label for Mermaid node"
        text description "Detailed instructions for Cook Mode"
        int duration_min ">= 0"
    }

    RECIPE_STEP_DEPENDENCIES {
        bigint step_id PK,FK "Dependent step"
        bigint depends_on_step_id PK,FK "Prerequisite step"
    }

    RECIPE_STARS {
        bigint user_id PK,FK
        bigint recipe_id PK,FK
        timestamp created_at
    }
```

### 6.2 Key Constraints & Indexing Rules
- `users`: `UNIQUE(username)`, `UNIQUE(external_id)` (H2 allows multiple `NULL`s in unique columns).
- `categories` & `tags`: `UNIQUE(LOWER(name))` (enforced via normalized `slug` unique constraint).
- `recipes`:
  - `CHECK (base_servings >= 1)`
  - `CHECK (prep_time_min >= 0 AND cook_time_min >= 0)`
  - `forked_from_id` uses `ON DELETE SET NULL` so deleting an original recipe never breaks forks.
  - Indexes on `(category_id)`, `(author_id)`, `(created_at DESC)`, `(difficulty)`.
- `recipe_steps`:
  - `UNIQUE(recipe_id, step_number)` — `step_number` is the clean `#1, #2, #3` ID displayed in the UI and Mermaid nodes (`S1`, `S2`).
- `recipe_step_dependencies`:
  - Composite PK `(step_id, depends_on_step_id)`, `CHECK (step_id <> depends_on_step_id)`.
  - Both referenced steps MUST belong to the same `recipe_id` (enforced by service layer).
  - Full graph acyclicity (no cycles of any length) enforced by `DagValidator` on every create/update.
- `recipe_stars`:
  - Composite PK `(user_id, recipe_id)` prevents duplicate starring.
  - Index on `(recipe_id)` accelerates star count aggregation and Toplist sorting.

### 6.3 Initial Flyway Seed Data (`V2__seed_taxonomy.sql`)
- **Categories (Hungarian):** `Leves` (`leves`), `Főétel` (`foetel`), `Desszert` (`desszert`), `Ital` (`ital`), `Előétel` (`eloetel`), `Köret` (`koret`), `Saláta` (`salata`), `Péksütemény` (`peksutemeny`), `Egyéb` (`egyeb`).
- **Tags (Hungarian):** `Vegán`, `Vegetáriánus`, `Gluténmentes`, `Laktózmentes`, `Gyors`, `Olcsó`, `Csípős`, `Kolesz-barát`, `Egészséges`.
- **Optional Dev Seed (`dev` profile only):** 1 default `admin` / `user` account + 2–3 Hungarian sample recipes (including a multi-branch DAG recipe like *Carbonara* or *Paprikás csirke nokedlivel*) so the app is immediately rich on first launch.

---

## 7. REST API Design

### 7.1 Conventions
- **Base path:** `/api`
- **Format:** JSON (`application/json`), except image upload (`multipart/form-data`) and image download (`image/*`).
- **OpenAPI Spec:** Auto-generated at `/v3/api-docs` with interactive Swagger UI at `/swagger-ui.html`.
- **Error Format:** Spring Boot standard **RFC 7807 `ProblemDetail`**:
  ```json
  {
    "type": "about:blank",
    "title": "Bad Request",
    "status": 400,
    "detail": "A lépések függőségi gráfja kört tartalmaz.",
    "fieldErrors": {
      "steps": "Cycle detected involving steps #2 -> #3 -> #2"
    }
  }
  ```
- **Pagination Wrapper (`PageResponse<T>`):**
  ```json
  {
    "items": [],
    "page": 0,
    "size": 12,
    "totalElements": 42,
    "totalPages": 4
  }
  ```

### 7.2 Endpoint Catalog

#### A. Authentication (`/api/auth`)

| Method | Path | Access | Description |
|---|---|---|---|
| `GET` | `/api/auth/csrf` | `GUEST`+ | Returns `204` and ensures `XSRF-TOKEN` cookie is set |
| `POST` | `/api/auth/register` | `GUEST` | Register `{ username, displayName, password, role }` (`USER`\|`ADMIN`), auto-login, returns `201 UserDto` |
| `POST` | `/api/auth/login` | `GUEST` | Authenticate `{ username, password }`, sets `JSESSIONID`, returns `200 UserDto` |
| `POST` | `/api/auth/logout` | `USER`+ | Invalidates session, returns `204` |

#### B. Current User & Profiles (`/api/users`)

| Method | Path | Access | Description |
|---|---|---|---|
| `GET` | `/api/users/me` | `USER`+ | Returns current `UserDto` (`401` if guest) |
| `PATCH` | `/api/users/me` | `USER`+ | Update own `displayName` or `password` (requires `currentPassword`) |
| `GET` | `/api/users/{id}` | `GUEST`+ | Public profile summary (`id`, `username`, `displayName`, `recipeCount`, `createdAt`) |

#### C. Recipes & Discovery (`/api/recipes`)

| Method | Path | Access | Description |
|---|---|---|---|
| `GET` | `/api/recipes` | `GUEST`+ | Search & filter recipes. Query params: `q`, `categoryId`, `tagIds` (repeatable), `tagMode` (`AND`\|`OR`, default `AND`), `difficulty`, `maxTotalTimeMin`, `authorId`, `starredOnly` (`boolean`, requires auth), `sort` (`NEWEST`\|`MOST_STARRED`\|`FASTEST`\|`TITLE_ASC`), `page`, `size` |
| `GET` | `/api/recipes/toplist` | `GUEST`+ | Paginated Toplist (`starCount DESC, createdAt DESC`) |
| `GET` | `/api/recipes/recent` | `GUEST`+ | Paginated Most Recent (`createdAt DESC`) |
| `GET` | `/api/recipes/random` | `GUEST`+ | Returns 1 random `RecipeDetailDto`. Optional filters: `categoryId`, `difficulty`, `maxTotalTimeMin`, `excludeId` |
| `GET` | `/api/recipes/{id}` | `GUEST`+ | Full `RecipeDetailDto` (includes ingredients, steps + dependencies, `starCount`, `starredByMe`, `forkedFrom`) |
| `POST` | `/api/recipes` | `USER`+ | Create recipe (validated including DAG acyclicity), returns `201 RecipeDetailDto` |
| `PUT` | `/api/recipes/{id}` | Owner / `ADMIN` | Full update of recipe, ingredients, tags, steps & dependencies, returns `200 RecipeDetailDto` |
| `DELETE` | `/api/recipes/{id}` | Owner / `ADMIN` | Delete recipe & its image file, returns `204` |
| `POST` | `/api/recipes/{id}/fork` | `USER`+ | Deep-copy recipe into current user's ownership, returns `201 RecipeDetailDto` |

#### D. Cover Images (`/api/recipes/{id}/image` & `/api/uploads`)

| Method | Path | Access | Description |
|---|---|---|---|
| `POST` | `/api/recipes/{id}/image` | Owner / `ADMIN` | Upload `multipart/form-data` (`file`), validates JPEG/PNG/WebP & ≤5 MB, replaces previous image if any, returns `200 { imageUrl }` |
| `DELETE` | `/api/recipes/{id}/image` | Owner / `ADMIN` | Removes cover image from recipe & disk, returns `204` |
| `GET` | `/api/uploads/{filename}` | `GUEST`+ | Serves uploaded image with `Cache-Control` and safe path-traversal protection |

#### E. Starring (`/api/recipes/{id}/star`)

| Method | Path | Access | Description |
|---|---|---|---|
| `POST` | `/api/recipes/{id}/star` | `USER`+ | Star recipe (idempotent), returns `200 { starred: true, starCount }` |
| `DELETE` | `/api/recipes/{id}/star` | `USER`+ | Unstar recipe (idempotent), returns `200 { starred: false, starCount }` |

#### F. Categories & Tags (`/api/categories`, `/api/tags`)

| Method | Path | Access | Description |
|---|---|---|---|
| `GET` | `/api/categories` | `GUEST`+ | List all categories (with `recipeCount`) |
| `POST` | `/api/categories` | `ADMIN` | Create category `{ name }` |
| `PUT` | `/api/categories/{id}` | `ADMIN` | Rename category `{ name }` |
| `DELETE` | `/api/categories/{id}` | `ADMIN` | Delete category (optional `?replacementCategoryId=...`; `409` if in use without replacement) |
| `GET` | `/api/tags` | `GUEST`+ | List all tags (with `recipeCount`) |
| `POST` | `/api/tags` | `ADMIN` | Create tag `{ name }` |
| `PUT` | `/api/tags/{id}` | `ADMIN` | Rename tag `{ name }` |
| `DELETE` | `/api/tags/{id}` | `ADMIN` | Delete tag (detaches from recipes) |

#### G. Admin User Management (`/api/admin/users`)

| Method | Path | Access | Description |
|---|---|---|---|
| `GET` | `/api/admin/users` | `ADMIN` | Paginated list of all users (`q`, `role`, `enabled`, `page`, `size`) |
| `PATCH` | `/api/admin/users/{id}/role` | `ADMIN` | Change role `{ role: "USER" \| "ADMIN" }` (protected by last-admin guard) |
| `PATCH` | `/api/admin/users/{id}/status` | `ADMIN` | Enable/disable account `{ enabled: boolean }` (protected by self/last-admin guard) |
| `DELETE` | `/api/admin/users/{id}` | `ADMIN` | Delete user (`?deleteRecipes=false` default; returns `409` if user owns recipes unless `deleteRecipes=true`) |

### 7.3 Core DTO Shapes

```typescript
// RecipeCreateUpdateRequest (POST / PUT /api/recipes)
{
  title: string;                // 3..120 chars
  description: string;          // 0..2000 chars
  baseServings: number;         // 1..99
  prepTimeMin: number;          // 0..1440
  cookTimeMin: number;          // 0..1440
  difficulty: "EASY" | "MEDIUM" | "HARD";
  categoryId: number;
  tagIds: number[];
  ingredients: Array<{
    name: string;               // 1..100 chars
    amount: number | null;      // > 0 when scalable=true
    unit: IngredientUnit;       // G | KG | ML | DL | L | DB | EK | TK | CSIPET | CSOMAG | IZLES_SZERINT
    scalable: boolean;          // default true
    note?: string | null;
  }>;
  steps: Array<{                // optional: [] allowed when no flowchart/steps defined
    stepNumber: number;         // unique positive integer 1..N
    title: string;              // 1..80 chars
    description: string;        // 0..1000 chars
    durationMin: number;        // 0..1440
    dependsOn: number[];        // list of prerequisite stepNumbers (must form a DAG)
  }>;
}
```

---

## 8. Key Feature Specifications

### 8.1 Smart Portion Calculator & Shopping List
Given `ratio = targetServings / recipe.baseServings`:

1. **Non-scalable items (`scalable == false` or `amount == null`):** Displayed unchanged (e.g., *"Só — ízlés szerint"*, *"1 csipet bors"*), subtly marked with a badge (*"nem skálázódik"*).
2. **Scalable items:** `raw = amount * ratio`.
3. **Automatic Metric Conversion:**
   - **Mass:** `G` ↔ `KG`
     - If unit is `G` and `raw >= 1000` → convert to `KG` (`raw / 1000`).
     - If unit is `KG` and `raw < 1` → convert to `G` (`raw * 1000`).
   - **Volume:** `ML` ↔ `DL` ↔ `L`
     - Normalize to `ml`: `< 100 ml` → `ml`; `100..999 ml` → `dl` (if clean 0.5 step) or `ml`; `>= 1000 ml` → `l`.
4. **Friendly Rounding:**
   - Values `>= 100` → round to whole integer.
   - Values `10..99.9` → round to 1 decimal place (strip trailing `.0`).
   - Values `< 10` → round to max 2 decimals (or nearest `0.25` for `db` / `ek` / `tk`).
5. **Shopping List Export:**
   - Uses the active `targetServings` values.
   - Lets the user toggle off items already in their pantry before copying as Markdown (`- [ ] 500 g liszt`) or plain text.

### 8.2 DAG Flowchart & Interactive Cook Mode (Building on `../flowchart-demo`)

```mermaid
stateDiagram-v2
    [*] --> Locked: Has unfinished dependencies
    [*] --> Ready: No dependencies
    Locked --> Ready: All prerequisite steps become Done
    Ready --> Done: User clicks step card or Mermaid node
    Done --> Ready: User clicks again (undo)
    Ready --> Locked: Prerequisite step was undone
```

- **Editor Mode (in Recipe Form):**
  - Reuses the clean chip-based `Requires:` picker from `../flowchart-demo` (no Mermaid syntax required from users!).
  - Cycles are disabled in real time via `wouldCreateCycle()` AND re-validated on the backend using topological sort (Kahn's algorithm) so invalid API payloads can never corrupt the DB.
  - Supports toggling flowchart orientation (`TD` Top-Down vs `LR` Left-Right).
- **Cook Mode (in Recipe Detail Page):**
  - Synchronized interactive checklist + clickable Mermaid SVG nodes (`done` green, `ready` amber, `locked` slate).
  - **Built-In Step Countdown Timers:** Every step with `durationMin > 0` gets an inline timer (`MM:SS`) with Start, Pause, and Reset buttons. Multiple timers can run in parallel (matching parallel DAG branches!). When a timer hits `00:00`, it plays a gentle Web Audio chime + displays a Hungarian toast notification (*"Lejárt az idő: #3. Tészta főzése!"*).

### 8.3 Local Cover Photo Storage
- Stored on disk under configurable `${receptesch.upload-dir:./data/uploads}`.
- Filenames are generated as `<UUID>.<ext>` (never trusting client filenames) to avoid collisions and path traversal.
- Validation:
  - Max size: `5 MB`.
  - Allowed MIME types (verified by magic bytes / content type): `image/jpeg`, `image/png`, `image/webp`.
- Served via `GET /api/uploads/{filename}` with `Cache-Control: public, max-age=86400`.
- When a recipe's image is replaced or the recipe is deleted, the orphaned file is deleted from disk.

### 8.4 OpenAPI → TypeScript Client Generation
- Backend generates OpenAPI 3.1 JSON at `http://localhost:8080/v3/api-docs` (also exportable via a Gradle task without keeping the server running).
- Frontend defines `"generate-api": "openapi-typescript http://localhost:8080/v3/api-docs -o src/api/schema.d.ts"` in `package.json`.
- All frontend requests go through a typed `openapi-fetch` client wrapped with:
  - `credentials: 'include'` (sends `JSESSIONID` cookie)
  - Automatic `X-XSRF-TOKEN` header injection on non-GET requests.

---

## 9. Frontend Routes & Hungarian UI Map

| Route | Page Title (HU) | Access | Purpose |
|---|---|---|---|
| `/` | Receptek | `GUEST`+ | Main searchable & filterable recipe catalog |
| `/toplist` | Toplista | `GUEST`+ | Top-starred recipes |
| `/recent` | Legfrissebbek | `GUEST`+ | Most recently created recipes |
| `/random` | Véletlen recept | `GUEST`+ | Random recipe picker with optional filter & re-roll |
| `/recipes/:id` | Recept részletei | `GUEST`+ | Detail view, Portion Calculator, Shopping List, Cook Mode + Timers, Star & Fork |
| `/recipes/new` | Új recept | `USER`+ | Recipe editor + DAG step builder + image uploader |
| `/recipes/:id/edit` | Recept szerkesztése | Owner / `ADMIN` | Edit existing recipe |
| `/favorites` | Kedvenceim | `USER`+ | Searchable & filterable list of user's starred recipes |
| `/my-recipes` | Saját receptjeim | `USER`+ | Manage recipes authored by current user |
| `/profile` | Profilom | `USER`+ | Edit display name / password |
| `/admin` | Adminisztráció | `ADMIN` | Tabs: Felhasználók (Users), Kategóriák (Categories), Címkék (Tags) |
| `/login` | Bejelentkezés | `GUEST` | Username & password login form |
| `/register` | Regisztráció | `GUEST` | Registration form with `USER` / `ADMIN` role selector |

### Key Hungarian Enum Labels

| Code Value | Hungarian UI Label |
|---|---|
| `EASY` / `MEDIUM` / `HARD` | `Könnyű` / `Közepes` / `Nehéz` |
| `USER` / `ADMIN` | `Felhasználó` / `Adminisztrátor` |
| `G`, `KG`, `ML`, `DL`, `L`, `DB`, `EK`, `TK`, `CSIPET`, `CSOMAG`, `IZLES_SZERINT` | `g`, `kg`, `ml`, `dl`, `l`, `db`, `ek`, `tk`, `csipet`, `csomag`, `ízlés szerint` |

---

## 10. Testing Strategy & Development Milestones

### 10.1 Testing Strategy
- **Backend Unit Tests (JUnit 5):**
  - `DagValidatorTest` (valid DAG, self-loop, 2-node cycle, deep cycle, unknown step reference).
  - `ImageStorageServiceTest` (valid uploads, invalid MIME, path traversal rejection).
- **Backend Integration Tests (`@SpringBootTest` + `MockMvc` + in-memory H2):**
  - `SecuritySmokeTest` (inspired by `foodex-web`: verifies `GUEST`, `USER`, `ADMIN` permissions, 401 vs 403, CSRF enforcement, owner vs non-owner edit/delete).
  - `RecipeApiTest` (CRUD, search/filter combinations, starring idempotency, toplist order, random exclusion, forking).
  - `AdminApiTest` (category replacement deletion, tag deletion, last-admin protection).
- **Frontend Unit Tests (Vitest):**
  - `portionCalculator.test.ts` (scaling, `g↔kg` / `ml↔dl↔l` conversions, rounding, non-scalable items).
  - `mermaidGraph.test.ts` (cycle detection, cook status transitions, Mermaid code generation).
  - `shoppingList.test.ts` (checked filtering & Markdown formatting).

### 10.2 Recommended Implementation Milestones

```mermaid
flowchart LR
    M1["M1: Skeleton & Auth<br/>Gradle + H2 + Flyway<br/>Session/CSRF + Users"] --> M2["M2: Taxonomy & Recipes<br/>Categories, Tags, CRUD<br/>Search/Filter + Image Upload"]
    M2 --> M3["M3: Discovery & Social<br/>Stars, Toplist, Recent<br/>Random, Forking"]
    M3 --> M4["M4: Frontend Core<br/>Vite + OpenAPI Client<br/>Catalog, Detail, Portion Calc"]
    M4 --> M5["M5: Flowchart & Polish<br/>DAG Editor, Cook Mode<br/>Timers, Shopping List, Admin UI"]
```

1. **M1 — Backend Skeleton & Auth:** Gradle Kotlin project, H2 + Flyway migrations, Spring Security (Session + CSRF + RoleHierarchy + `CurrentUserService`), `/api/auth/*`, `/api/users/*`, Swagger UI.
2. **M2 — Taxonomy, Recipes & Uploads:** Categories, Tags, Recipe + Ingredients + Steps + DAG validation, search/filter endpoint, local image upload.
3. **M3 — Stars, Discovery & Admin APIs:** Starring, Toplist, Most Recent, Random, Forking, Admin User/Category/Tag endpoints + integration tests.
4. **M4 — Frontend Foundation & Recipe Flows:** Vite + React + TypeScript, `openapi-typescript` client generation, AuthProvider, Hungarian layout, Catalog/Search/Filter, Toplist/Recent/Random, Recipe Detail + Smart Portion Calculator + Shopping List export.
5. **M5 — Flowchart Integration, Cook Mode & Admin Panel:** Port & localize `../flowchart-demo` into Recipe Form & Detail Page, add step countdown timers, build `/favorites`, `/my-recipes`, and `/admin` UIs, finalize `docs/`.
