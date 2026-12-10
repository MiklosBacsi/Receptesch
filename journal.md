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

