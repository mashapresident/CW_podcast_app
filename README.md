# Podcast App

Мобільний застосунок для прослуховування подкастів (курсова робота з дисципліни
«Розробка програмного забезпечення мобільних пристроїв», КПІ ім. Ігоря Сікорського, група ТВ-31).

| Частина | Каталог    | Технології                                              | Авторка            |
|---------|------------|---------------------------------------------------------|--------------------|
| Backend | `backend/` | Kotlin, Ktor, Exposed, PostgreSQL, Flyway, Rome, Docker | Марія Коновалова   |
| Android | `android/` | Kotlin, Jetpack Compose, Media3, Retrofit, Room, Hilt   | Анастасія Ященко   |

Контракт між частинами — `backend/openapi.yaml`.

## Швидкий старт

1. Сервер:
   ```bash
   cd backend
   cp .env.example .env      # задайте DB_PASSWORD та JWT_SECRET
   docker compose up --build
   curl http://localhost:8080/health   # {"status":"ok"}
   ```
2. Клієнт: відкрийте каталог `android/` в Android Studio (Koala або новіша, JDK 17) і запустіть на емуляторі.
   Адреса сервера для емулятора — `http://10.0.2.2:8080/api/v1/` (`API_BASE_URL` у `android/app/build.gradle.kts`).

## Gradle Wrapper

У репозиторії немає `gradlew`/`gradle-wrapper.jar` (бінарні файли). Android Studio створює wrapper автоматично;
для backend виконайте один раз `cd backend && gradle wrapper --gradle-version 8.8`.

## Тести

```bash
cd backend && ./gradlew test    # SecurityTest, RssParserTest, ApiFlowTest (потрібен Docker)
cd android && ./gradlew test    # ValidatorsAndDtoTest
```

## Документація

Діаграми проєкту — у каталозі `docs/diagrams/`.
