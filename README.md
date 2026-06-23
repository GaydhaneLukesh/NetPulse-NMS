# NetPulse NMS

A distributed Network Management System for discovering network elements, polling device metrics, orchestrating bulk configuration changes via Kafka sagas, and monitoring everything through a real-time dark-mode operations dashboard.

## Features (User Stories)

| UC | Feature |
|----|---------|
| UC1 | Asynchronous multi-threaded subnet discovery |
| UC2 | Redis-guarded device metrics polling |
| UC3 | Kafka saga orchestrator for bulk config push + rollback |
| UC4 | Resilience4j circuit breaker & retry on southbound calls |
| UC5 | Transactional outbox pattern for reliable Kafka publishing |
| UC6 | Real-time dark-mode monitoring dashboard with SSE |

## Tech Stack

- **Backend:** Java 17, Spring Boot 3.5, Spring Kafka, JPA, Redisson, Resilience4j
- **Frontend:** React 19, Vite, Lucide icons
- **Infrastructure:** PostgreSQL, Redis, Apache Kafka

## Quick Start

```powershell
# 1. Start infrastructure
docker compose up -d

# 2. Build backend
mvn clean install -DskipTests

# 3. Start services (one terminal each)
cd southbound-simulator && mvn spring-boot:run
cd discovery-service   && mvn spring-boot:run
cd saga-orchestrator   && mvn spring-boot:run
cd gateway-service     && mvn spring-boot:run

# 4. Start React dashboard
cd netpulse-dashboard
npm install
npm run dev
```

Open **http://localhost:5173** for the React dashboard.

## Documentation

See **[RUNNING_GUIDE.md](./RUNNING_GUIDE.md)** for the complete step-by-step setup, API reference, demo workflow, and troubleshooting guide.

## Service Ports

| Service | Port |
|---------|------|
| gateway-service | 8080 |
| discovery-service | 8081 |
| saga-orchestrator | 8082 |
| southbound-simulator | 8083 |
| React dashboard | 5173 |
