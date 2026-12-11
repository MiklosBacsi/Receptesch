# Receptesch

A full-stack recipe book web application with a **Hungarian UI** and an **English codebase**, built with **Spring Boot + Kotlin** and **React + TypeScript + Vite**.

## Features

- **Recipe CRUD & Cover Photos** — Create, edit, delete, and fork recipes with local cover image uploads.
- **Search, Filter & Discovery** — Search by title, description, or ingredient; filter by admin-managed categories, tags (`AND`/`OR`), difficulty, and max time; browse **Toplista**, **Legfrissebbek**, and **Véletlen** pages.
- **Smart Portion Calculator & Shopping List** — Scale ingredients for any serving count with automatic `g ↔ kg` and `ml ↔ dl ↔ l` conversion, non-scalable items (*ízlés szerint*), and Markdown/plain-text clipboard export.
- **Interactive Flowchart (DAG) & Cook Mode** — Visual dependency editor with cycle prevention and live Mermaid flowchart rendering; interactive Cook Mode with clickable diagram nodes and `localStorage` progress persistence.
- **Starring & Role-Based Access** — Multi-user session authentication (`JSESSIONID` + SPA CSRF, structured for easy future AuthSCH OIDC migration) with `GUEST`, `USER`, and `ADMIN` roles plus an admin panel for users, categories, and tags.

## Architecture

```mermaid
flowchart LR
    SPA["React + TS + Vite SPA<br/>(openapi-fetch + Mermaid)"] -- "JSESSIONID + X-XSRF-TOKEN" --> API["Spring Boot + Kotlin API<br/>(Spring Security + Swagger)"]
    API --> H2[("H2 File DB + Flyway<br/>backend/data/receptesch.mv.db")]
    API --> FS[("Local Uploads<br/>backend/data/uploads/")]
```

## Tech Stack

- **Backend:** Kotlin, Spring Boot 4, Gradle (Kotlin DSL), Spring Data JPA, Spring Security, Flyway, H2, springdoc OpenAPI (Swagger)
- **Frontend:** React 19, TypeScript, Vite, pnpm, React Router, Mermaid, `openapi-typescript` + `openapi-fetch`, Vitest

## Quick Start

### Prerequisites
- **JDK 25**
- **Node.js 22+** and **pnpm 11+**
- *(No external database required — H2 runs embedded.)*

### 1. Start the Backend (port `8080`)
```bash
cd backend
./gradlew bootRun --args='--spring.profiles.active=dev'
```
The `dev` profile seeds **10 sample users** (`admin` / `admin1234`, `chef` / `chef1234`, etc.) and **110 Hungarian recipes** idempotently.

- **Swagger UI:** `http://localhost:8080/swagger-ui.html`
- **H2 Console:** `http://localhost:8080/h2-console` (`jdbc:h2:file:./data/receptesch`, user `sa`, empty password)

### 2. Start the Frontend (port `5173`)
```bash
cd frontend
pnpm install
pnpm dev
```
Open **`http://localhost:5173`** (Vite automatically proxies `/api/**` to `http://localhost:8080`).

## Tests & API Codegen

```bash
# Backend unit & integration tests (in-memory H2)
cd backend && ./gradlew test

# Frontend unit tests & production build
cd frontend && pnpm test && pnpm build

# Regenerate TypeScript API types from running backend OpenAPI spec
cd frontend && pnpm generate-api
```

## Documentation

- [Detailed Specification](specification-improved.md)
- [Architecture & Code Structure](docs/architecture.md)
- [Getting Started & Workflow](docs/getting-started.md)
- [Development Journal](journal.md)
