# Receptesch — Development Journal

## 2026-12-10 — Detailed Specification (`specification-improved.md`)

Created [specification-improved.md](specification-improved.md) to refine the high-level [specification.md](specification.md) into an actionable blueprint before writing code.

### Key Decisions & Why

- **Database: H2 file-based DB + Flyway** — Chosen for zero external setup (runs directly with Gradle) while still persisting data locally and keeping versioned SQL migrations cleanly portable if moved to PostgreSQL later.
- **Authentication: Spring Security Server-Side Session (`JSESSIONID`) + SPA CSRF (`XSRF-TOKEN` / `X-XSRF-TOKEN`) + `CurrentUserService`** — Modeled directly after `kir-dev/foodex-web`. Because the future production version will use AuthSCH OIDC via Spring Security `oauth2Login` + session cookies, using the exact same session/CSRF pattern for temporary username/password auth makes the future OIDC swap almost zero-effort on both backend and frontend.
- **Roles & Permissions:** Direct publishing for `USER` (edit/delete own recipes, star, fork), full moderation + user/category/tag management for `ADMIN` with last-admin and self-lockout safeguards.
- **Categories & Tags:** Both modeled as Admin-managed DB tables seeded with Hungarian defaults via Flyway, giving admins full control over recipe taxonomy.
- **Cover Photos:** Local file upload under `./data/uploads/` served by the backend (with UUID filenames, MIME/size checks, and cleanup on delete) — self-contained without needing cloud storage.
- **Enhanced Features:** Integrated the interactive DAG editor & Cook Mode from `../flowchart-demo` plus built-in per-step countdown timers, smart metric unit conversion in the portion calculator, shopping list export, recipe forking, and OpenAPI-to-TypeScript client generation to eliminate backend/frontend type drift.
- **Primary Key Strategy: `BIGINT` (`Long` auto-increment) everywhere** — Evaluated `BIGINT` vs. `UUID` vs. hybrid. Kept `BIGINT` (`GenerationType.IDENTITY`) across all entities for simplicity, fast joins, readable URLs (`/recipes/42`), easy Swagger testing, and consistency with `kir-dev/foodex-web`.

## 2026-12-10 — Milestone 1: Backend Skeleton, Flyway & Session/CSRF Auth

Implemented the Spring Boot + Kotlin backend foundation under `backend/` along with architecture and developer guides in `docs/`.

### Key Decisions & Why
- **Spring Boot 4.1.1 + Kotlin 2.4.20 + Gradle 9.8.1 + Java 25** — Matches the user's installed toolchain and `kir-dev/foodex-web` so dependencies and future AuthSCH OIDC patterns align directly. Used `tools.jackson.module:jackson-module-kotlin` (Jackson 3 for Spring Boot 4) so Kotlin default parameter values deserialize cleanly.
- **Full Schema in `V1__init.sql` + Hungarian Taxonomy Seed in `V2__seed_taxonomy.sql`** — Defining all tables upfront with Flyway and `hibernate.ddl-auto: validate` ensures schema integrity from day one and lets Milestone 2/3 entities drop in cleanly without breaking earlier migrations.
- **FoodEx-Style Session + SPA CSRF (`CookieCsrfTokenRepository` + `CsrfHeaderFilter` + `CurrentUserService`)** — Persists authentication in HTTP sessions (`JSESSIONID`), exposes `X-XSRF-TOKEN` in response headers for cross-origin SPAs, returns RFC 7807 `ProblemDetail` (`401`/`403`) on `/api/**`, and isolates principal resolution in `CurrentUserService` for an easy future AuthSCH OIDC swap.
- **Integration Test Verification** — Added `AuthAndSecurityIntegrationTest` covering CSRF issuance/enforcement, register/login/logout/profile update, role selection, duplicate conflicts, validation `fieldErrors`, public profiles, and `/v3/api-docs`.

## 2026-12-10 — Milestone 2: Taxonomy, Recipe CRUD, DAG Validation & Cover Uploads

Implemented the core recipe domain (`taxonomy`, `recipe`, and `storage` packages) along with unit and integration tests.

### Key Decisions & Why
- **EXISTS Subqueries in `RecipeSpecifications`** — Filtering by ingredient name (`q`), multi-tags (`AND`/`OR`), and `starredOnly` uses correlated `EXISTS` subqueries rather than top-level `JOIN`s so pagination totals (`COUNT(*)`) are always exact with zero duplicate rows.
- **Kahn's Algorithm in `DagValidator`** — Backend validates step uniqueness, valid dependency references, no self-loops, and full graph acyclicity on every create/update so invalid API payloads can never corrupt the DAG even outside the UI.
- **Two-Phase Step Persistence** — When saving/updating DAG steps, step rows are flushed first so they obtain database IDs before `recipe_step_dependencies` join rows are inserted; on update/delete, old dependency rows are cleared explicitly first to prevent FK constraint errors.
- **Magic-Byte Image Validation in `ImageStorageService`** — Verifies JPEG/PNG/WebP headers directly from file bytes instead of trusting client `Content-Type`, stores under UUID filenames to block path traversal, and cleans up orphaned files when images are replaced or recipes are deleted.
- **Taxonomy Deletion Guards** — Deleting a category in use requires `replacementCategoryId` to safely reassign recipes (otherwise `409 Conflict`), while deleting a tag cleanly detaches it from recipes without data loss.

## 2026-12-10 — Milestone 3: Starring, Discovery, Forking & Admin User Management

Completed the remaining backend REST APIs: starring, Toplist/Most Recent/Random discovery, recipe forking, Admin User Management, and an optional `dev` profile sample seeder.

### Key Decisions & Why
- **Idempotent Star Endpoints (`POST/DELETE /api/recipes/{id}/star`)** — Checking existence before insert/delete ensures repeated clicks or network retries never produce duplicate key errors and always return the exact `{ starred, starCount }`.
- **Smart `excludeId` Fallback in `/api/recipes/random`** — Excludes the currently displayed recipe so re-rolling avoids immediate repeats, while gracefully falling back when only 1 recipe matches the active filter instead of throwing a confusing `404`.
- **Independent Image Copy on Fork (`ImageStorageService.copy`)** — Deep-copying a recipe duplicates its cover photo under a new UUID filename so deleting either the original or the fork never deletes the other's image.
- **Admin Safety Guards** — Enforced last-admin protection (`409 Conflict`), self-lockout prevention (`400 Bad Request`), and explicit `?deleteRecipes=true` confirmation before deleting users who own recipes; disabling a user takes effect immediately because `CurrentUserService` checks `user.enabled` on every request.
- **Profile-Scoped `DevDataSeeder` (`@Profile("dev")`)** — Gives rich Hungarian sample accounts and parallel-DAG recipes on demand during manual testing without ever polluting automated tests.

## 2026-12-10 — Milestone 4: React + TypeScript Frontend, OpenAPI Codegen & Core Recipe Flows

Built the `frontend/` SPA with Vite, React 19, TypeScript, auto-generated OpenAPI types, FoodEx-style session/CSRF auth, and core Hungarian recipe browsing & cooking utilities.

### Key Decisions & Why
- **Live OpenAPI → TypeScript Generation (`openapi-typescript` + `openapi-fetch`)** — Generated `src/api/schema.d.ts` directly from Spring Boot's `/v3/api-docs` and wrapped `openapi-fetch` with automatic `XSRF-TOKEN` / `X-XSRF-TOKEN` middleware and `credentials: 'include'`. This eliminates manual type drift and ensures every mutation automatically satisfies Spring Security CSRF.
- **Vite `/api` Dev Proxy** — Proxying `/api` to `localhost:8080` keeps session cookies (`JSESSIONID`) and uploaded images same-origin during local development with zero CORS friction.
- **Pure Unit-Tested Calculation Utilities (`portionCalculator.ts`, `shoppingList.ts`)** — Extracted linear serving scaling, metric auto-conversion (`g↔kg`, `ml↔dl↔l`), quarter-unit rounding (`db`/`ek`/`tk`), non-scalable handling, and shopping list formatting into pure functions verified by Vitest.
- **Shared `RecipeDetailView` Component** — Reused across both `/recipes/:id` and `/random` so starring, forking, portion scaling, shopping list export, and owner/admin actions stay 100% consistent.
- **Visual Consistency with `../flowchart-demo`** — Adopted the same warm-orange accent + clean slate CSS variable palette so Milestone 5's Mermaid DAG editor & Cook Mode integrate seamlessly.

## 2026-12-10 — Milestone 5: Mermaid DAG Editor, Cook Mode + Timers, Favorites, My Recipes & Admin UI

Completed the final milestone, bringing the entire full-stack Receptesch specification to 100% completion.

### Key Decisions & Why
- **Ported & Localized `../flowchart-demo` (`mermaidGraph.ts`, `MermaidRenderer.tsx`, `StepEditorPanel.tsx`, `CookModePanel.tsx`)** — Adapted to backend `stepNumber`-based DTOs with Hungarian labels, real-time cycle blocking (`wouldCreateCycle`), synchronized clickable Mermaid SVG nodes, `TD`/`LR` toggle, and `localStorage` cook-progress persistence per recipe so accidental refreshes during cooking never lose progress.
- **Built-In Independent Step Timers (`StepTimer.tsx`)** — Each step with `durationMin > 0` runs its own countdown (`MM:SS`) in parallel (matching parallel DAG branches) and plays a synthesized Web Audio triad chime + Hungarian toast banner upon completion, requiring zero external audio assets.
- **Unified Create & Edit Form (`RecipeFormPage.tsx`)** — Handles both `/recipes/new` and `/recipes/:id/edit` with cover image upload/replacement/deletion, dynamic scalable ingredients, and live side-by-side Mermaid preview; forking a recipe navigates straight into edit mode so users can immediately customize their copy.
- **Admin Panel Safeguard UX (`AdminPage.tsx`)** — Exposes full User, Category, and Tag management, including inline replacement-category migration when deleting a category that still has recipes, explicit confirmation for cascading user recipe deletion, and clear Hungarian error surfacing for last-admin/self-lockout guards.

## 2026-12-10 — Removed Step Timer Feature

Removed `StepTimer.tsx`, its Cook Mode integration, CSS, and all timer references from [specification-improved.md](specification-improved.md) and [docs/architecture.md](docs/architecture.md).

### Why
- User decided against built-in countdown timers to keep Cook Mode simpler, cleaner, and focused on the interactive DAG flowchart + checklist (each step still displays its static `durationMin` badge).

## 2026-12-10 — Expanded Dev Seed Dataset (10 Users & 110 Hungarian Recipes)

Expanded [DevDataSeeder.kt](backend/src/main/kotlin/hu/receptesch/config/DevDataSeeder.kt) and added [DevDataSeederTest.kt](backend/src/test/kotlin/hu/receptesch/config/DevDataSeederTest.kt) to populate 10 Hungarian user accounts (2 `ADMIN`, 8 `USER`) and 110 distinct Hungarian recipes across all 9 categories, all 9 tags, all 3 difficulties, DAG flowcharts, staggered creation dates, deterministic star distributions, and a forked recipe.

### Why
- Gives realistic multi-page pagination, lively Toplist rankings, rich search/filter combinations, and varied flowchart vs. non-flowchart recipes out of the box when running with `--spring.profiles.active=dev`, while staying idempotent so existing local databases are topped up safely without duplicating records.

## 2026-12-10 — Fixed Hungarian Alphabetical Sorting (`HungarianCollator`)

Added [HungarianCollator.kt](backend/src/main/kotlin/hu/receptesch/common/HungarianCollator.kt) and applied it to categories, tags, per-recipe tag lists, and recipe title sorting (`RecipeSort.TITLE_ASC`).

### Why
- Default SQL (H2) and Kotlin string sorting uses Unicode code-point order, placing accented Hungarian letters (`Á`, `É`, `Ö`, `Ő`, `Ü`, `Ű`) after `Z` and ignoring Hungarian digraph rules (`Cs`, `Gy`, `Sz`, `Zs`). Using `java.text.Collator` with `hu-HU` (`SECONDARY` strength) guarantees accurate, case-insensitive Hungarian sorting everywhere without requiring H2 database re-creation.

## 2026-12-11 — Added Project `README.md`

Created a concise [README.md](README.md) at the repository root summarizing features, architecture, tech stack, quick-start commands, tests, and links to the specification and `docs/`.

### Why
- Gives anyone opening the repository an immediate overview and copy-pasteable run/test instructions without having to dig into subdirectories first.










