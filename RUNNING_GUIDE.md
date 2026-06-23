# NetPulse NMS — Complete Running Guide

This guide walks you through starting the full NetPulse Network Management System locally: infrastructure, backend microservices, and the React operations dashboard.

---

## 1. What You Are Running

NetPulse-NMS is a distributed network element management platform built as a **multi-module Maven project** with a **React dashboard**.

| Component | Port | Purpose |
|-----------|------|---------|
| **gateway-service** | `8080` | API gateway (routes REST calls to backend services) |
| **discovery-service** | `8081` | Subnet scanning, device inventory, metrics polling, SSE event stream |
| **saga-orchestrator** | `8082` | Kafka-driven bulk configuration saga (apply + rollback) |
| **southbound-simulator** | `8083` | Mock network device for config apply / failure injection |
| **netpulse-dashboard** (Vite) | `5173` | React dark-mode NOC dashboard (recommended UI) |

### Infrastructure Dependencies

| Service | Port | Used For |
|---------|------|----------|
| PostgreSQL | `5432` | Device inventory, saga logs, outbox events |
| Redis | `6379` | Distributed locks for metrics polling (UC2) |
| Apache Kafka | `9092` | Saga commands, acknowledgements, rollbacks, status events |

### Kafka Topics (auto-created on startup)

- `config-commands`
- `config-acknowledgements`
- `config-rollbacks`
- `ne-status-events`

---

## 2. Prerequisites

Install the following on your machine:

| Tool | Version | Verify             |
|------|---------|--------------------|
| **Java JDK** | 17+ | `java -version`    |
| **Apache Maven** | 3.8+ | `mvn -vers ion`    |
| **Node.js** | 18+ (20.13+ tested) | `node -version`    |
| **npm** | 9+ | `npm -version`     |
| **Docker Desktop** (recommended) | Latest | `docker --version` |

> You can run PostgreSQL, Redis, and Kafka natively instead of Docker, but Docker is the fastest way to get all three running consistently.

---

## 3. Start Infrastructure (Docker — Recommended)

From the project root:

```powershell
cd d:\BrigdeLabz-solutions\NetPulse-NMS
docker compose up -d
```

Wait until all containers are healthy:

```powershell
docker compose ps
```

Expected: `postgres`, `redis`, and `kafka` all show **healthy** or **running**.

### Database Credentials (default)

- **Host:** `localhost:5432`
- **Database:** `netpulse`
- **Username:** `postgres`
- **Password:** `postgresql`

These match the `application.yaml` files in each service. No manual schema setup is required — Hibernate creates tables on first startup (`ddl-auto: update`).

### If You Already Run Kafka Locally

If Kafka is already running on port `9092` (as noted in your setup), you can start only PostgreSQL and Redis:

```powershell
docker compose up -d postgres redis
```

---

## 4. Build the Backend

From the project root:

```powershell
cd d:\BrigdeLabz-solutions\NetPulse-NMS
mvn clean install -DskipTests
```

To run tests as well:

```powershell
mvn clean test
```

---

## 5. Start Backend Microservices

Open **four separate terminals** and run one service per terminal. Order matters: start infrastructure first, then backend services.

### Terminal 1 — Southbound Simulator (start first)

```powershell
cd d:\BrigdeLabz-solutions\NetPulse-NMS\southbound-simulator
mvn spring-boot:run
```

Verify: `http://localhost:8083/actuator/health` or check logs for `Started SouthboundSimulatorApplication`.

### Terminal 2 — Discovery Service

```powershell
cd d:\BrigdeLabz-solutions\NetPulse-NMS\discovery-service
mvn spring-boot:run
```

Verify: `http://localhost:8081/api/v1/discovery/elements` returns `[]`.

### Terminal 3 — Saga Orchestrator

```powershell
cd d:\BrigdeLabz-solutions\NetPulse-NMS\saga-orchestrator
mvn spring-boot:run
```

Verify: `http://localhost:8082/api/v1/config/sagas` returns `[]`.

### Terminal 4 — API Gateway

```powershell
cd d:\BrigdeLabz-solutions\NetPulse-NMS\gateway-service
mvn spring-boot:run
```

Verify: `http://localhost:8080/api/v1/discovery/elements` proxies to discovery-service.

---

## 6. Start the React Dashboard (Recommended UI)

### Install dependencies (first time only)

```powershell
cd d:\BrigdeLabz-solutions\NetPulse-NMS\netpulse-dashboard
npm install
```

### Run the dev server

```powershell
npm run dev
```

Open: **http://localhost:5173**

The Vite dev server proxies:
- `/api/v1/streams/*` → discovery-service (`8081`) for live SSE events
- All other `/api/v1/*` → gateway (`8080`) for REST APIs

### Alternative: Static HTML Dashboard

A built-in HTML dashboard is also served by the gateway at:

**http://localhost:8080**

The React dashboard (`5173`) is the primary, feature-complete UI.

---

## 7. End-to-End Demo Workflow

Follow these steps in the React dashboard to validate all user stories (UC1–UC6):

### Step 1 — Discover Network Elements (UC1)

1. In the **Subnet Scanner** panel, enter: `192.168.1.0/29`
2. Click **Scan Network Range**
3. Watch the **Live Event Stream Terminal** for scan logs
4. The **Network Elements Inventory** table populates with discovered devices

> The simulator marks hosts ending in `.2` and `.3` as active by default (`active-host-suffixes: 2,3`).

### Step 2 — Observe Live Metrics (UC2)

- Every **15 seconds**, the discovery service polls ACTIVE devices (Redis-guarded)
- CPU and memory bars update in the inventory table
- `[METRICS]` events appear in the terminal

### Step 3 — Push Bulk Configuration (UC3)

1. Select one or more **ACTIVE** devices (checkboxes)
2. In **Bulk Saga Provisioning**, set:
   - New config: `ntp server 10.0.0.1 prefer`
   - Rollback config: `no ntp server 10.0.0.1`
3. Click **Push Config Saga**
4. Watch `[SAGA]` events in the terminal as Kafka commands flow

### Step 4 — Test Rollback with Failure Injection

1. Toggle **Inject Failure** on one device
2. Run another config push including that device
3. The saga orchestrator detects the failure and triggers compensating rollbacks
4. Terminal shows rollback events; saga status transitions to `ROLLED_BACK`

### Step 5 — Observe Outbox / Status Events (UC5)

- Device status changes are written to the outbox table
- A background publisher sends them to Kafka topic `ne-status-events`
- The SSE bridge streams `[NE-STATUS]` events to the dashboard in real time

---

## 8. API Quick Reference

All endpoints are reachable via the gateway at `http://localhost:8080` (or via Vite proxy at `http://localhost:5173`).

| Method | Endpoint | Description |
|--------|----------|-------------|
| `POST` | `/api/v1/discovery/scan?subnet={cidr}` | Trigger async subnet scan (returns `jobId`) |
| `GET` | `/api/v1/discovery/elements` | List all discovered network elements |
| `GET` | `/api/v1/discovery/jobs/{jobId}` | Check scan job status |
| `GET` | `/api/v1/streams/events` | SSE live event stream (discovery-service `:8081`) |
| `POST` | `/api/v1/config/push` | Start bulk config saga |
| `GET` | `/api/v1/config/sagas` | List all saga transactions |
| `POST` | `/api/v1/simulator/inject-failure?elementId={uuid}&inject={true\|false}` | Inject device failure for rollback testing |

### Example: Trigger a Config Saga

```powershell
curl -X POST http://localhost:8080/api/v1/config/push `
  -H "Content-Type: application/json" `
  -d '{"elementIds":["<device-uuid>"],"newConfig":"ntp server 10.0.0.1","rollbackConfig":"no ntp server 10.0.0.1"}'
```

---

## 9. Troubleshooting

### Dashboard shows "Reconnecting to Event Stream"

- Ensure **discovery-service** is running on port `8081`
- SSE connects to `/api/v1/streams/events` (proxied to `8081` by Vite)
- Check browser dev tools → Network tab for failed EventSource requests

### `Scan request failed` or empty inventory

- Confirm **discovery-service** and **gateway-service** are running
- Check PostgreSQL is reachable: `docker compose ps` or test `psql` connection
- Review discovery-service logs for connection errors

### Saga push fails or no `[SAGA]` events

- Confirm **Kafka** is running on `localhost:9092`
- Confirm **saga-orchestrator** (`8082`) and **southbound-simulator** (`8083`) are running
- List Kafka topics: `docker exec netpulse-kafka kafka-topics.sh --bootstrap-server localhost:9092 --list`

### Metrics not updating

- Confirm **Redis** is running on `localhost:6379`
- Only devices with status `ACTIVE` are polled
- Polling runs every 15 seconds — wait briefly after discovery

### Port already in use

```powershell
netstat -ano | findstr :8081
```

Stop the conflicting process or change the port in the service's `application.yaml`.

### Maven build fails

```powershell
mvn clean install -U
```

Ensure Java 17 is active: `java -version`.

### `npm run dev` or `npm run build` fails (Vite / rolldown errors)

Reinstall dashboard dependencies:

```powershell
cd d:\BrigdeLabz-solutions\NetPulse-NMS\netpulse-dashboard
Remove-Item -Recurse -Force node_modules
Remove-Item -Force package-lock.json
npm install
npm run dev
```

The project uses **Vite 5** for broad Node.js compatibility. If you upgrade Vite manually, ensure Node.js is **20.19+** or **22.12+**.

---

## 10. Stopping Everything

### Stop backend services

Press `Ctrl+C` in each terminal running a Spring Boot service.

### Stop the React dev server

Press `Ctrl+C` in the `netpulse-dashboard` terminal.

### Stop infrastructure

```powershell
cd d:\BrigdeLabz-solutions\NetPulse-NMS
docker compose down
```

To also remove persisted PostgreSQL data:

```powershell
docker compose down -v
```

---

## 11. Project Structure

```
NetPulse-NMS/
├── netpulse-common/          # Shared enums (DeviceStatus, VendorType)
├── discovery-service/        # UC1, UC2, UC5 — Port 8081
├── saga-orchestrator/        # UC3, UC4 — Port 8082
├── southbound-simulator/     # Mock devices — Port 8083
├── gateway-service/          # API gateway + static HTML — Port 8080
├── netpulse-dashboard/       # React Vite dashboard — Port 5173
├── docker-compose.yml        # PostgreSQL, Redis, Kafka
├── pom.xml                   # Parent Maven POM
└── RUNNING_GUIDE.md          # This file
```

---

## 12. Quick Start Checklist

- [ ] Docker infrastructure up (`docker compose up -d`)
- [ ] Backend built (`mvn clean install -DskipTests`)
- [ ] southbound-simulator running (`8083`)
- [ ] discovery-service running (`8081`)
- [ ] saga-orchestrator running (`8082`)
- [ ] gateway-service running (`8080`)
- [ ] React dashboard running (`npm run dev` → `5173`)
- [ ] Subnet scan executed (`192.168.1.0/29`)
- [ ] Devices visible in inventory table
- [ ] SSE terminal shows live events
- [ ] Config saga push tested

Once all boxes are checked, NetPulse NMS is fully operational.
