# Deployment & Render Free-Tier Speed Tuning

This document records the measured performance of the School Management System Docker image under Render free-tier constraints (`512 MB` RAM, `0.1` vCPU) and documents how to operate it reliably for a live demo.

---

## 1. Benchmark Environment & Method

All timings were measured locally using Docker resource limits matching Render's free web service:

```bash
docker run --memory 512m --cpus 0.1 ...
```

- **Startup time**: Wall-clock time from `docker run` until `GET /actuator/health/readiness` returns HTTP `200`.
- **Login 1 / Login 2**: `POST /api/v1/auth/login` (first request triggers lazy auth/JWT initialization; second measures steady-state BCrypt + JWT).
- **Swagger**: First `GET /v3/api-docs` request (on-demand OpenAPI generation).
- **Warm DB**: Database already migrated by Flyway and seeded (`DemoDataSeeder` skips cleanly) — matches a Render spin-down wake-up.
- **Cold Empty DB**: Empty PostgreSQL 16 database with `SEED_DEMO_DATA=true`.

---

## 2. Measured Before / After Results (`512 MB`, `0.1 CPU`)

| Stage | DB State | BCrypt Cost | Startup to Readiness | `Started` Log | 1st Login | 2nd Login | 1st `/v3/api-docs` |
|---|---|---|---|---|---|---|---|
| **Baseline** (fat JAR, G1GC, C1+C2 JIT, eager init, Hikari 10) | Cold Empty | 12 | 280.0 s | 195.2 s | 10.6 s | 5.3 s | 29.3 s |
| **Baseline** (fat JAR, G1GC, C1+C2 JIT, eager init, Hikari 10) | Warm | 12 | 265.4 s | 243.8 s | 12.8 s | 4.9 s | 27.2 s |
| **Step 1**: Extracted JAR (`jarmode=tools`) + AppCDS (`application.jsa`) | Warm | 12 | 191.9 s | 181.4 s | 8.8 s | 3.8 s | 22.6 s |
| **Step 2**: + Serial GC (`-XX:+UseSerialGC`) + C1-only JIT (`-XX:TieredStopAtLevel=1`) | Warm | 12 | 83.2 s | 76.6 s | 4.8 s | 3.0 s | 13.0 s |
| **Step 3**: + Lazy init (`spring.main.lazy-initialization=true`) | Warm | 12 | 77.3 s | 64.6 s | 10.6 s | 3.1 s | 11.6 s |
| **Step 4**: + Hikari 5/1 + excluded unused auto-config + lazy Swagger (`Dockerfile` full build) | Warm | 12 | 98.6 s | 84.7 s | 8.4 s | 1.3 s | 20.2 s |
| **Step 5 (Final Tuned)**: + `BCRYPT_COST=10` in `render.yaml` | Warm | **10** | **69.6 s** | **62.8 s** | **4.5 s** | **0.90 s** | **9.8 s** |
| **Step 5 (Final Tuned)**: + `BCRYPT_COST=10` in `render.yaml` | Cold Empty | **10** | **117.2 s** | **80.4 s** | **6.4 s** | **0.91 s** | **19.5 s** |

### Key Takeaways
- **Largest startup gain (`-69%`)**: AppCDS + `-XX:TieredStopAtLevel=1 -XX:+UseSerialGC` stopped C2 JIT compiler threads from saturating the `0.1` CPU quota during class loading and Spring initialization.
- **Largest login gain (`-82%`)**: Lowering `BCRYPT_COST` from `12` to `10` *only on the small instance* via `render.yaml` reduced steady-state login from **4.9 s** to **0.90 s** at `0.1` CPU. Existing `$2a$12$` password hashes still verify automatically because BCrypt embeds the cost factor in each hash string.
- **Lazy initialization safety**: `SecurityPropertiesValidator` (JWT secret fail-fast check), `AdminBootstrap`, `DemoDataSeeder`, and `DomainEventNotifier` (`@TransactionalEventListener`) are explicitly annotated `@Lazy(false)` so configuration errors still abort startup and domain events still fire after commit.

---

## 3. Configuration Summary

- **`Dockerfile`**: Extracts layered Spring Boot artifacts (`java -Djarmode=tools -jar app.jar extract`), builds a container-matched AppCDS archive (`application.jsa` using `-Dspring.context.exit=onRefresh`), and runs as non-root `app` with `-XX:MaxRAMPercentage=75.0 -XX:+ExitOnOutOfMemoryError -XX:+UseSerialGC -XX:TieredStopAtLevel=1 -XX:SharedArchiveFile=/app/application/application.jsa`.
- **`src/main/resources/application-prod.properties`**: Enables `spring.main.lazy-initialization=${LAZY_INIT:true}`, caps Hikari (`maximum-pool-size=${HIKARI_MAX_POOL_SIZE:5}`, `minimum-idle=${HIKARI_MIN_IDLE:1}`), disables springdoc pre-loading and unused converters (`groovy`, `hateoas`, `kotlin`, `data-rest`), and excludes 9 unused auto-configurations (`JMX`, `Multipart`, `RestClient`, `RestTemplate`, `HttpClient`, `JdbcClient`, `WebSocket`, `TaskScheduling`).
- **`render.yaml`**: Sets `BCRYPT_COST=10` for the Render free web service while keeping the application default at `12` elsewhere.

---

## 4. Render Free-Tier Cold-Start Behaviour

1. Render's free web service **spins down after 15 minutes of inactivity**.
2. The first request after spin-down triggers a cold container boot (**~70 s** on an already-seeded database, or **~117 s** on an empty database running `DemoDataSeeder`).
3. With `spring.main.lazy-initialization=true`, the **first** login after boot takes **~4.5 s** (while `AuthController`, `JwtEncoder`, and `AuthService` finish initializing), and **all subsequent logins take ~0.9 s**.
4. Similarly, the **first** `/v3/api-docs` or `/swagger-ui.html` load takes **~10 s**, after which SpringDoc caches the specification.

---

## 5. Pre-Demo Wake-Up Step (15 Minutes Before Demo)

Because Render free instances sleep after 15 minutes idle, run this wake-up checklist **10–15 minutes before the demo** (and keep a tab open or ping once every ~10 minutes until presenting):

1. **Wake the instance and wait for readiness (`200 {"status":"UP"}`)**:
   ```bash
   curl -i https://<your-render-service>.onrender.com/actuator/health/readiness
   ```
2. **Warm the lazy auth & OpenAPI paths once**:
   ```bash
   curl -s -X POST https://<your-render-service>.onrender.com/api/v1/auth/login \
     -H "Content-Type: application/json" \
     -d '{"username":"admin","password":"<ADMIN_PASSWORD>"}' > /dev/null
   curl -s https://<your-render-service>.onrender.com/v3/api-docs > /dev/null
   ```
3. **Open the web UI (`https://<your-render-service>.onrender.com`)** in the presenter's browser so the Vite JS/CSS bundles are cached locally.

---

## 6. When a Paid Instance Is Needed

The tuned free instance is usable for a single-presenter live walkthrough once woken up, **but consider upgrading to a paid tier (e.g., Render Starter, $7/month, or equivalent 0.5+ CPU always-on plan)** if any of the following apply on evaluation/demo day:

- Evaluators will click the live URL cold without you waking it 10–15 minutes beforehand (a ~70 s cold boot may look like a timeout or hang to a first-time visitor).
- Multiple students/evaluators log in at the exact same moment (~0.9 s per login at `0.1` CPU serializes concurrent BCrypt checks).
- You need uninterrupted uptime without Render's 15-minute idle sleep or free PostgreSQL 90-day expiration limits.
