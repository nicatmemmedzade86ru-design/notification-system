<picture>
  <source media="(prefers-color-scheme: dark)" srcset="https://img.shields.io/badge/notification--system-1.0.0-6C47FF?style=for-the-badge&logo=spring&logoColor=white">
  <img alt="Notification System" src="https://img.shields.io/badge/notification--system-1.0.0-6C47FF?style=for-the-badge&logo=spring&logoColor=white">
</picture>

<div align="center">

  # Distributed Notification & Alerting Engine

  **Высоконагруженная распределённая система уведомлений**  
  *Enterprise-grade · Асинхронная · Отказоустойчивая*

  [![Java 21](https://img.shields.io/badge/Java-21-%23ED8B00?logo=openjdk&logoColor=white)](https://openjdk.org/projects/jdk/21/)
  [![Spring Boot 3.4](https://img.shields.io/badge/Spring_Boot-3.4-%236DB33F?logo=springboot&logoColor=white)](https://spring.io/projects/spring-boot)
  [![Apache Kafka](https://img.shields.io/badge/Apache_Kafka-3.9-%23231F20?logo=apachekafka&logoColor=white)](https://kafka.apache.org/)
  [![PostgreSQL 16](https://img.shields.io/badge/PostgreSQL-16-%234169E1?logo=postgresql&logoColor=white)](https://www.postgresql.org/)
  [![Redis 7](https://img.shields.io/badge/Redis-7-%23DC382D?logo=redis&logoColor=white)](https://redis.io/)
  [![Grafana](https://img.shields.io/badge/Grafana-11.5-%23F46800?logo=grafana&logoColor=white)](https://grafana.com/)
  [![Prometheus](https://img.shields.io/badge/Prometheus-3.2-%23E6522C?logo=prometheus&logoColor=white)](https://prometheus.io/)
  [![Docker](https://img.shields.io/badge/Docker-Compose-%232496ED?logo=docker&logoColor=white)](https://www.docker.com/)
  [![Testcontainers](https://img.shields.io/badge/Testcontainers-1.20-%2300C7B7?logo=docker&logoColor=white)](https://testcontainers.com/)
  [![Resilience4j](https://img.shields.io/badge/Resilience4j-2.3-%23FF6F00?logo=java&logoColor=white)](https://resilience4j.readme.io/)
  [![License: MIT](https://img.shields.io/badge/License-MIT-yellow.svg)](LICENSE)

  ### Демонстрация навыков: Java 21 · Spring Boot · Kafka · Highload · Clean Architecture · SOLID

</div>

---

## 📋 Содержание

- [Архитектура](#архитектура)
- [Tech Stack](#tech-stack)
- [Clean Architecture](#clean-architecture)
- [Возможности](#возможности)
- [Структура проекта](#структура-проекта)
- [Быстрый старт](#быстрый-старт)
- [API](#api)
- [Мониторинг](#мониторинг)
- [Тестирование](#тестирование)
- [Оценка нагрузки](#оценка-нагрузки)
- [Безопасность](#безопасность)
- [TODO / Roadmap](#todo--roadmap)

---

## 🏗 Архитектура

```mermaid
graph TB
    Client[Client / Service] -->|POST /api/v1/notifications/send| Controller[REST Controller]
    Controller -->|CompletableFuture| Producer[Kafka Producer]
    Producer -->|notifications-queue| Kafka[Apache Kafka<br/>6 partitions · 3 replicas]
    Kafka -->|@KafkaListener concurrency=3| Consumer[Kafka Consumer]
    Consumer --> Processor[Notification Processor<br/>@Transactional]
    Processor --> UserService[(User Repository)]
    Processor --> TemplateService[(Template Repository)]
    Processor --> DeliveryService[Delivery Orchestrator]

    subgraph delivery[Delivery Layer — Strategy Pattern]
        DeliveryService --> Registry[NotificationProviderRegistry]
        Registry --> Email[Email Sender]
        Registry --> Telegram[Telegram Sender]
        Registry --> SMS[SMS Sender]
    end

    Email -->|REST API| EmailProvider[(Email Provider)]
    Telegram -->|Bot API| TelegramProvider[(Telegram API)]
    SMS -->|SMS Gateway| SMSProvider[(SMS Gateway)]

    DeliveryService -.->|Metrics| Metrics[Micrometer]
    Metrics -.->|/actuator/prometheus| Prometheus[Prometheus]
    Prometheus -.->|scrape 15s| Grafana[Grafana Dashboard]

    subgraph resilience[Resilience4j]
        Retry[Retry ×3<br/>exponential backoff]
        CB[Circuit Breaker<br/>50% → OPEN 30s]
    end

    Email --> resilience
    Telegram --> resilience
    SMS --> resilience

    Kafka -.->|DLT after 3 retries| DLT[(Dead Letter Topic)]
    Processor -.-> DB[(PostgreSQL 16<br/>partitioned)]
```

### Data Flow

```
HTTP Request → Validation → Kafka Producer → Queue (6 partitions) 
→ Consumer (3 threads) → Processor (@Transactional) 
→ DeliveryService → MetricsDecorator → @Retry → @CircuitBreaker → Sender.send()
                                                ↓
                                         Fallback → DeliveryException → FAILED status in DB
```

---

## 🛠 Tech Stack

### Backend Core

| Технология | Назначение | Конфигурация |
|---|---|---|
| **Java 21** | Язык — sealed classes, records, pattern matching, virtual threads | `java.toolchain = 21` |
| **Spring Boot 3.4.3** | Web, Data JPA, Validation, Actuator, AOP | `spring-boot-starter-*` |
| **Apache Kafka 3.9** | Асинхронная очередь (KRaft, no ZooKeeper) | 6 partitions, RF=3, min.isr=2 |
| **PostgreSQL 16** | Основная БД (partitioned tables) | HikariCP pool=50 |
| **Redis 7** | Rate limiting + template cache | AOF+RDB, allkeys-lru |
| **Resilience4j 2.3** | Retry (×3) + Circuit Breaker (50%) | Programmatic + annotation config |
| **Flyway** | Миграции схемы БД | `ddl-auto=validate` |
| **Lombok** | Бойлерплейт | `@Slf4j`, `@Builder`, getters |

### Остальное

| Технология | Назначение |
|---|---|
| **Docker Compose** | Инфраструктура: PG + Redis + Kafka×3 + Prometheus + Grafana |
| **Micrometer + Prometheus** | Метрики: `notification.sent.total`, `notification.delivery.duration`, `notification.processing.time` |
| **Grafana** | Визуализация с авто-провижнингом (datasource + dashboard) |
| **Testcontainers** | Интеграционные тесты на реальных Docker-контейнерах |
| **Awaitility** | Асинхронные assertions для Kafka consumer |
| **OpenAPI / Swagger** | Документация API (`/swagger-ui.html`) |
| **Spring Boot Actuator** | Health, info, metrics, prometheus endpoints |

---

## 🧬 Clean Architecture

Проект строго следует **Clean Architecture** и **SOLID**:

```
┌──────────────────────────────────────────────────┐
│              Controller Layer                     │
│  POST /api/v1/notifications/send → 202 Accepted  │
│  → DTO → ProducerService                         │
├──────────────────────────────────────────────────┤
│              Service Layer                        │
│  ┌──────────────────────────────────────────────┐│
│  │  NotificationProcessorService                ││
│  │  @Transactional: validate → persist → send  ││
│  │  → DeliveryService                          ││
│  ├──────────────────────────────────────────────┤│
│  │  DeliveryService (Orchestrator)              ││
│  │  → MetricsDecorator → Sender.send()         ││
│  │  NotificationProviderRegistry (Strategy)    ││
│  └──────────────────────────────────────────────┘│
├──────────────────────────────────────────────────┤
│              Delivery Layer (Strategy Pattern)    │
│  ┌──────────┐ ┌────────────────┐ ┌─────────────┐│
│  │  Email   │ │   Telegram     │ │    SMS      ││
│  │  Sender  │ │   Sender       │ │   Sender    ││
│  │ @Retry   │ │ @Retry         │ │ @Retry      ││
│  │ @CB      │ │ @CB            │ │ @CB         ││
│  └──────────┘ └────────────────┘ └─────────────┘│
├──────────────────────────────────────────────────┤
│              Repository Layer (JPA)               │
│  UserRepository · TemplateRepository             │
│  NotificationLogRepository (partitioned)         │
├──────────────────────────────────────────────────┤
│              Database Layer (Flyway + PG)         │
│  Partitioned tables · GIN indexes · Covering idx │
└──────────────────────────────────────────────────┘
```

### SOLID в действии

| Принцип | Реализация |
|---|---|
| **S** — Single Responsibility | Каждый класс решает одну задачу (отдельный DTO, Entity, Service, Sender) |
| **O** — Open/Closed | Новая стратегия доставки = новый `@Component`. Registry подхватывает автоматически. **Ноль изменений** в существующем коде. |
| **L** — Liskov Substitution | Все `NotificationSender` взаимозаменяемы — контракт `send()` един |
| **I** — Interface Segregation | `NotificationSender` имеет ровно 2 метода: `send()` + `supportedType()` |
| **D** — Dependency Inversion | Сервисы зависят от `NotificationSender` (interface), не от конкретных реализаций |

---

## ✨ Возможности

### 📨 Мультиканальная доставка
- **Email** — REST API провайдера (RestClient), экстернализованные URL/token
- **Telegram** — Bot API через `/{token}/sendMessage`, HTML parse_mode, chatId из контекста
- **SMS** — SMS Gateway REST API, GSM-7 segmentation (153 chars/segment)

### 🔄 Отказоустойчивость (Resilience4j)
- **Retry** — до 3 попыток с экспоненциальной задержкой (transient exceptions)
- **Circuit Breaker** — OPEN при 50% ошибок (sliding window 10), 30s recovery
- **Fallback** — при исчерпании retry/CB → статус FAILED в БД
- **Dead Letter Topic (Kafka)** — 3 retries → DLT (необработанные сообщения не теряются)

### 📊 Мониторинг (Micrometer + Prometheus + Grafana)
- `notification.sent.total` — Counter по каналу + статус
- `notification.delivery.duration` — Timer (p50/p95/p99)
- `notification.processing.time` — end-to-end latency
- JVM Heap, GC, thread metrics
- Готовый Grafana dashboard (auto-provisioning)

### 🔒 Безопасность
- Все credentials в `@Value` / `.env` (не в коде)
- `@Valid` / `@NotBlank` / `@Email` / `@Pattern` на DTO
- `@ValidChannel` — кастомный валидатор (безопасная десериализация)
- LOG masking — email: `j***@example.com`, phone: `+7***90`
- Stacktrace не утекает через `GlobalExceptionHandler`
- `@JsonInclude(NON_NULL)` — без лишних данных в ответе

### 📦 База данных
- Partitioned tables (monthly RANGE) для `notification_logs`
- Partial indexes на `(status, retry_count)` — только PENDING+FAILED
- GIN indexes на JSONB `settings`
- Covering indexes (INCLUDE) для быстрых lookup-запросов
- Stored procedures: `create_next_month_partition()`, `archive_partition()`

---

## 📁 Структура проекта

```
notification-system/
├── src/
│   ├── main/java/com/notification/system/
│   │   ├── config/           # Kafka, Resilience4j, Jackson
│   │   ├── controller/       # REST endpoints
│   │   ├── dto/              # Request/Response records
│   │   ├── entity/           # JPA entities
│   │   ├── exception/        # GlobalExceptionHandler
│   │   ├── repository/       # Spring Data JPA
│   │   ├── service/
│   │   │   ├── delivery/     # Strategy Pattern (Email/TG/SMS)
│   │   │   ├── monitoring/   # Micrometer metrics
│   │   │   └── *Service.java # Business logic
│   │   └── validation/       # @ValidChannel
│   ├── main/resources/
│   │   ├── application.yml   # Externalized config
│   │   └── db/migration/     # Flyway migrations
│   └── test/                 # Testcontainers + JUnit 5
├── db/init/                  # DDL initialization
├── docker-compose.yml        # Full infra stack
├── monitoring/
│   └── prometheus.yml        # Prometheus scrape config
├── grafana/                  # Auto-provisioning
│   ├── datasources/
│   └── dashboards/
├── redis/                    # redis.conf (secure)
└── .env                      # (gitignored)
```

---

## 🚀 Быстрый старт

### 1. Клонировать

```bash
git clone https://github.com/nicatmemmedzade86ru-design/notification-system.git
cd notification-system
```

### 2. Настроить окружение

```bash
cp .env.example .env
# Отредактировать пароли PG_PASSWORD, REDIS_PASSWORD, GRAFANA_PASSWORD
```

### 3. Запустить инфраструктуру

```bash
docker compose up -d
```

Поднимает:
- PostgreSQL 16 Alpine
- Redis 7 Alpine
- Kafka Cluster (3 KRaft nodes)
- Prometheus 3.2
- Grafana 11.5

### 4. Запустить приложение

```bash
./gradlew bootRun
# или через Docker:
docker build -t notification-system .
docker run -p 8080:8080 --network notification-net notification-system
```

### 5. Проверить

```bash
curl -X POST http://localhost:8080/api/v1/notifications/send \
  -H "Content-Type: application/json" \
  -d '{
    "userId": "00000000-0000-0000-0000-000000000001",
    "templateCode": "WELCOME_EMAIL",
    "channel": "EMAIL",
    "templateContext": {"name": "World"}
  }'
```

---

## 🔌 API

### POST `/api/v1/notifications/send`

**Request:**
```json
{
  "userId": "uuid",
  "templateCode": "WELCOME_EMAIL",
  "channel": "EMAIL",
  "templateContext": { "name": "John" }
}
```

**Response (202 Accepted):**
```json
{
  "status": "queued",
  "eventId": "uuid"
}
```

**Error Response (400 Bad Request):**
```json
{
  "fieldErrors": {
    "templateCode": "Template code is required"
  }
}
```

Валидация каналов: `EMAIL`, `TELEGRAM`, `SMS`

---

## 📈 Мониторинг

| Сервис | URL | Назначение |
|---|---|---|
| **Prometheus** | http://localhost:9090 | Метрики |
| **Grafana** | http://localhost:3000 | Дашборды |
| **Actuator** | http://localhost:8080/actuator | Health/metrics |

### Доступные метрики (Prometheus)

```promql
# Rate отправленных уведомлений по каналу
sum(rate(notification_sent_total[5m])) by (channel, status)

# Processing time (p95)
notification_processing_time_seconds{quantile="0.95"}

# Delivery duration (p95) по каналу
notification_delivery_duration_seconds{quantile="0.95"}

# Kafka consumer lag
sum(kafka_consumer_lag) by (topic, partition)
```

---

## 🧪 Тестирование

```bash
# Unit + интеграционные тесты (Testcontainers)
./gradlew test

# Только delivery layer unit-тесты
./gradlew test --tests "com.notification.system.service.delivery.*"
```

### Что покрыто тестами

- **Strategy dispatch** — правильный sender для каждого NotificationType, дубликаты
- **Retry** — 3 попытки после ошибок, fallback после исчерпания
- **Circuit Breaker** — OPEN после 5 failures, мгновенное отклонение 6-го
- **E2E**: REST → Kafka → Consumer → Processor → DB (SENT/FAILED)
- **Kafka message verification** — ephemeral consumer читает топик
- **Validation** — 400 на невалидные запросы
- **Disabled user** — пропуск уведомления

---

## 📊 Оценка нагрузки

| Компонент | Метрика | Значение |
|---|---|---|
| Kafka | Partitions | 6 |
| Kafka | Replication | 3 |
| Kafka | min.insync.replicas | 2 |
| Consumer | Concurrency | 3 threads |
| HikariCP | Pool size | 50 |
| Tomcat | Threads | 200 |
| Tomcat | Max connections | 1000 |
| Resilience4j | Retry attempts | 3 |
| Resilience4j | Circuit Breaker | 50% / 10 window / 30s |

---

## 🔐 Безопасность

- `.env` в `.gitignore` (PG_PASSWORD, REDIS_PASSWORD, GRAFANA_PASSWORD)
- Redis: requirepass + rename-command (FLUSHALL, CONFIG, SHUTDOWN)
- Все API токены через `@Value` / `@ConfigurationProperties`
- `GlobalExceptionHandler` — без stacktrace в ответе
- Log masking: `j***@example.com`, `+7***90`
- `@ValidChannel` — безопасный enum-валидатор без crash при невалидном значении

---

## 🗺 TODO / Roadmap

- [x] DTO / Entity / Validation
- [x] Service Layer + Kafka integration
- [x] Delivery Layer (Strategy Pattern)
- [x] Resilience4j Retry + Circuit Breaker
- [x] Metrics (Micrometer + Prometheus)
- [x] Integration Tests (Testcontainers)
- [x] Grafana Dashboard
- [ ] WebSocket push для real-time статусов
- [ ] Rate Limiting (Redis + Bucket4j)
- [ ] Admin API (статистика, ручной retry)
- [ ] Kubernetes manifests
- [ ] GitHub Actions CI/CD

---

## 📄 Лицензия

[MIT](LICENSE)

---

<div align="center">
  <sub>Built with ❤️ by <a href="https://github.com/nicatmemmedzade86ru-design">nicatmemmedzade86ru-design</a></sub>
</div>
