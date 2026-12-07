# API

Базовый адрес в Docker совпадает с интерфейсом: `http://localhost:3001`. Nginx перенаправляет `/api`, `/actuator`, `/swagger-ui` и `/v3` на backend. Интерактивное описание: `/swagger-ui.html`.

Защищённые методы требуют заголовок `Authorization: Bearer <accessToken>`. Время в запросах и ответах — ISO-8601 в UTC.

## Ошибки

Тело ошибки:

```json
{
  "timestamp": "2026-01-01T00:00:00Z",
  "status": 400,
  "error": "Bad Request",
  "message": "Проверьте введённые данные",
  "path": "/api/events",
  "fields": { "value": "must be greater than or equal to 0" }
}
```

Типичные коды: 400 — данные не прошли проверку, 401 — нет или неверен токен, 403 — роль не позволяет операцию, 404 — объект не найден, 409 — конфликт состояния.

## Авторизация

| Метод | Путь | Доступ | Назначение |
| --- | --- | --- | --- |
| POST | `/api/auth/register` | открыт | Регистрация наблюдателя |
| POST | `/api/auth/login` | открыт | Выдача access и refresh токенов |
| POST | `/api/auth/refresh` | открыт | Обновление пары токенов |
| POST | `/api/auth/logout` | токен | Отзыв refresh-токена |
| GET | `/api/auth/me` | токен | Текущий пользователь |

Вход:

```json
{ "email": "admin@localhost", "password": "секрет" }
```

Ответ: `accessToken`, `refreshToken`, `user` (`id`, `email`, `firstName`, `lastName`, `role`, `enabled`, `createdAt`).

## Пользователи и журнал

Только администратор.

| Метод | Путь | Назначение |
| --- | --- | --- |
| GET | `/api/users` | Страница пользователей |
| PATCH | `/api/users/{id}/role` | Тело `{ "role": "ANALYST" }` |
| GET | `/api/admin/audit` | Журнал действий |

Роли: `ADMIN`, `ANALYST`, `OBSERVER`.

## Процессы, показатели, источники

Чтение доступно любой роли. Создание и изменение процесса, создание источника и смена его статуса — администратор. Создание и изменение показателя — администратор и аналитик.

| Метод | Путь |
| --- | --- |
| GET, POST | `/api/processes` |
| GET, PUT, DELETE | `/api/processes/{id}` |
| GET, POST | `/api/metrics` |
| GET, PUT | `/api/metrics/{id}` |
| GET | `/api/metrics/{id}/series?from&to&step` |
| GET | `/api/metrics/{id}/events` |
| POST | `/api/metrics/{id}/analyze` |
| GET, POST | `/api/sources` |
| GET | `/api/sources/{id}` |
| PUT | `/api/sources/{id}/status` |
| POST | `/api/sources/{id}/test-event` |

`step` для ряда: 60, 300, 900 или 3600 секунд. Ответ ряда содержит точки, отметки аномалий, среднее, минимум, максимум и счётчики.

Повторный анализ возвращает `{ "jobId": "..." }`. Состояние задачи: `GET /api/analytics/jobs/{id}`.

## События

`POST /api/events` и `POST /api/events/batch` — администратор и аналитик. Пакет содержит от 1 до 500 событий. Библиотека Readify вызывает одиночный приём от имени отдельной учётки с ролью аналитика. Повтор пары «источник + externalId» возвращает HTTP 200 и статус `DUPLICATE`, значение не меняется.

```json
{
  "externalId": "order-100",
  "processCode": "order-processing",
  "metricCode": "order_processing_time",
  "sourceCode": "ingest-api",
  "eventTime": "2026-01-01T12:00:00Z",
  "eventType": "ORDER_COMPLETED",
  "value": 42.5,
  "unit": "с",
  "attributes": { "orderId": "100" }
}
```

Новое событие — ответ 201 и `status: "CREATED"`. Повтор того же `externalId` у того же источника — ответ 200 и `status: "DUPLICATE"`. Отрицательное значение отклоняется.

`GET /api/events` принимает `from`, `to`, `processId`, `metricId`, `status`, `page`, `size`, `sort` (`eventTime` или `numericValue`), `direction`.

## Аналитика и отклонения

| Метод | Путь | Кто меняет |
| --- | --- | --- |
| GET | `/api/analytics/dashboard` | чтение для всех ролей |
| GET | `/api/analytics/compare` | чтение для всех ролей |
| GET | `/api/anomalies` | чтение для всех ролей |
| GET | `/api/anomalies/{id}` | чтение, включая историю статусов |
| PATCH | `/api/anomalies/{id}/status` | администратор и аналитик |

Тело смены статуса: `{ "status": "IN_REVIEW", "note": "проверяем источник" }`. Допустимые статусы: `NEW`, `IN_REVIEW`, `RESOLVED`.

Обзор возвращает счётчики, долю событий с отклонениями, среднее время обработки заказа, сумму ошибок, `aiStatus`, время последнего события, ряды, последние отклонения, распределение по серьёзности и ряд числа отклонений.

## Настройки и состояние

| Метод | Путь | Доступ |
| --- | --- | --- |
| GET | `/api/settings` | любая роль |
| PUT | `/api/settings/analysis` | администратор и аналитик |
| PUT | `/api/settings/generator` | администратор и аналитик |
| GET | `/api/health` | без токена |
| GET | `/actuator/health` | без токена, для проверки контейнера |

Генератор: `enabled`, `intensity` (`LOW`, `MEDIUM`, `HIGH`), `scenario` (`NORMAL`, `SPIKE_LATENCY`, `ERROR_BURST`, `PERF_DROP`, `GRADUAL_DELAY`, `THRESHOLD_BREACH`).

`/api/health` возвращает `status` (`UP`, `DEGRADED`, `DOWN`), состояние базы, анализа и генератора. `DEGRADED` означает, что база доступна, а анализ в данный момент нет.

## Интеллектуальный сервис

Сервис не публикуется на хост. Backend вызывает `http://ai:8090`.

`GET /health` — `{ "status": "UP", "service": "anomaly-analysis", "version": "1.0.0" }`.

`POST /internal/analyze` принимает код показателя, имя алгоритма, чувствительность, окно, минимум наблюдений, пороги, ожидаемый диапазон и точки `{ id, timestamp, value }`. Ответ содержит алгоритм, версию, параметры, признак нехватки данных, текст, рекомендации и наблюдения: идентификатор точки, фактическое и ожидаемое значения, оценку, серьёзность, имя алгоритма, версию и объяснение.

Некорректные параметры возвращают 422. Пустой или слишком короткий ряд возвращает 200 и `insufficientData: true`.
