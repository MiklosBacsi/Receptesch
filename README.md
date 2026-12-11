# Receptesch

Attempting to be the best **recipe book** full-stack web application, built with **Spring Boot + Kotlin** and **React + TypeScript + Vite**.

## Tech Stack

- **Backend:** Kotlin, Spring Boot 4, Gradle (Kotlin DSL), Spring Data JPA, Spring Security, Flyway, H2, springdoc OpenAPI (Swagger)
- **Frontend:** React 19, TypeScript, Vite, pnpm, React Router, Mermaid

## Quick Start

### Prerequisites

- **JDK 25**
- **Node.js 22+** and **pnpm 11+**

### 1. Start the Backend (port `8080`)

```bash
cd backend
./gradlew bootRun --args='--spring.profiles.active=dev'
```

The `dev` profile seeds **10+ sample users** and **100+ recipes**.

**Swagger UI:** [http://localhost:8080/swagger-ui.html](http://localhost:8080/swagger-ui.html)

### 2. Start the Frontend (port `5173`)

```bash
cd frontend
pnpm install
pnpm dev
```

Open [http://localhost:5173](http://localhost:5173)

## Tests

```bash
# Backend unit & integration tests
cd backend && ./gradlew test

# Frontend unit tests & production build
cd frontend && pnpm test && pnpm build
```
