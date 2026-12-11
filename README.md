# Event Manager Platform

[![Java CI with Maven](https://github.com/Kapatbl4/event-manager/actions/workflows/maven.yml/badge.svg)](https://github.com/Kapatbl4/event-manager/actions/workflows/maven.yml)

Микросервисное приложение для управления мероприятиями (событиями), локациями и регистрациями пользователей.

## 🚀 Технологический стек
*   **Java 21**, Spring Boot 4.0.3
*   **PostgreSQL** (основная БД)
*   **Apache Kafka** (асинхронное взаимодействие, паттерн Outbox)
*   **Redis** (кэширование и счетчики)
*   **Spring Security + JWT** (аутентификация и авторизация)
*   **Docker / Docker Compose** (локальная инфраструктура)
*   **MapStruct** (маппинг DTO)

## 🏗 Архитектура
Проект представляет собой мультимодульный Maven-проект и состоит из трёх частей:
1.  **`event-manager`** — управление событиями, локациями и пользователями.
2.  **`event-notificator`** — обработка событий из Kafka и отправка уведомлений.
3.  **`event-common`** — общая библиотека (shared module) с доменными моделями и DTO, используемыми в обоих микросервисах (например, для контрактов Kafka-сообщений).

### Ключевые архитектурные решения:
*   **Cache-Aside (Redis):** Кэширование чтения локаций и событий. При падении Redis сервис мягко деградирует к PostgreSQL (настроен `CacheErrorHandler`).
*   **Инвалидация кэша:** Любые изменения (CRUD, регистрация на событие, смена статуса планировщиком) инвалидируют соответствующие ключи.
*   **Outbox Pattern:** Гарантированная доставка сообщений в Kafka (события сначала пишутся в БД в таблицу `outbox`, затем отправляются шедулером).
*   **Счетчик непрочитанных (Redis):** В `event-notificator` реализован быстрый счетчик уведомлений (с пересчетом из БД после mark-as-read).

## 🛠 Запуск проекта

### 1. Инфраструктура
Убедитесь, что у вас установлен Docker и Docker Compose.
```bash
docker compose \
  -f infra/docker-compose.base.yml \
  -f infra/docker-compose.kafka.yml \
  -f infra/docker-compose.redis.yml \
  up -d
```
(Это поднимет PostgreSQL, Kafka, Zookeeper и Redis)


### 🗺 Карта портов (Port Map)

| Компонент | Порт | Описание |
| :--- | :--- | :--- |
| **event-manager** | `8080` | API управления событиями, локациями и пользователями |
| **event-notificator** | `8081` | API уведомлений |
| **PostgreSQL (manager)** | `5432` | БД для event-manager |
| **PostgreSQL (notificator)** | `5433` | БД для event-notificator |
| **Kafka** | `9092` | Брокер сообщений |
| **Redis** | `6389` | Кэш и счетчики |

### 2. Запуск сервисов

Запустите EventManagerApplication и EventNotificatorApplication через IntelliJ IDEA или из консоли:

```bash
mvn -pl event-manager clean spring-boot:run
mvn -pl event-notificator clean spring-boot:run
```
### 3. Документация API (Swagger)

После запуска event-manager документация доступна по адресу:
👉 http://localhost:8080/swagger-ui/index.html

## 🧪 Тестирование
В проекте написаны юнит-тесты для сервисного слоя (`EventService`, `EventLocationService`) с использованием JUnit 5 и Mockito.
```bash
mvn test
```

### 📌 Принятые решения (Trade-offs)

- Полная инвалидация списков: При изменении одной локации очищается весь кэш списка локаций (allEntries = true), так как списки пагинированы и точечно обновить их сложно. 

- Очистка Redis при переподключении: Если Redis падал, при восстановлении кэш мгновенно очищается (через слушатель событий переподключения Lettuce), чтобы избежать выдачи устаревших данных.