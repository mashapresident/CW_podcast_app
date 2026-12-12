# Podcast App — Backend

Серверна частина додатка для подкастів (Kotlin, Ktor, PostgreSQL).

## Запуск
```bash
cp .env.example .env        # задайте DB_PASSWORD і JWT_SECRET
docker compose up --build
curl http://localhost:8080/health
```
Для Android-емулятора адреса сервера: `http://10.0.2.2:8080/api/v1/`.

## Без Docker
Потрібні JDK 17 і PostgreSQL 15+ (база `podcasts`, користувач `podcasts`).
```bash
./gradlew run
```

## Тести
```bash
./gradlew test     # SecurityTest, RssParserTest, ApiFlowTest; ApiFlowTest потребує Docker (Testcontainers)
```

## Gradle Wrapper
Якщо в репозиторії немає `gradlew`, один раз виконайте `gradle wrapper --gradle-version 8.8`
(або створіть порожній Ktor-проєкт у IntelliJ IDEA і скопіюйте `gradle/` та `gradlew*`).

## API
Контракт — у `openapi.yaml` (відкрийте у Swagger Editor).

Прогрес прослуховування можна зберігати через `PUT /api/v1/episodes/{id}/progress` і читати через `GET /api/v1/episodes/{id}/progress`. Для епізоду без запису прогресу повертається `positionSec: 0` та `completed: false`. Обидва маршрути потребують JWT.

## Безпека імпорту RSS
Посилання має бути http/https і вказувати на публічну адресу; перенаправлення (до 5) проходять повторну перевірку; розмір стрічки до 10 МБ, тайм-аут 10 с.
