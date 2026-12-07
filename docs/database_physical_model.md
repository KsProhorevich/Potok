# Физическая модель базы данных

Источник структуры — единственная миграция `server/src/main/resources/db/migration/V1__analytics_schema.sql`. Entity-классы пакета `kursach.server.domain` использованы для проверки имён, обязательности и типов. Hibernate работает в режиме `validate` и таблицы не создаёт (`spring.jpa.hibernate.ddl-auto=validate`). Других SQL-скриптов в `server` нет.

База приложения — PostgreSQL, имя базы `process_analytics`. Схема объектов — `public`. Отдельных схем, представлений, последовательностей и пользовательских типов `ENUM` миграция не создаёт. Перечисления Java хранятся в столбцах `VARCHAR` строковым именем константы.

Идентификаторы `UUID` в миграции не имеют `DEFAULT`. Их формирует приложение (`GenerationType.UUID`) до вставки. Исключение — `roles.id`: значение задаётся явно, генератора нет. `created_at` и аналогичные метки времени тоже не имеют значения по умолчанию в `CREATE TABLE`; время записывает приложение. `CURRENT_TIMESTAMP` встречается только в начальных `INSERT`, это не `DEFAULT` столбца.

Если у `REFERENCES` не указаны `ON DELETE` и `ON UPDATE`, PostgreSQL применяет `NO ACTION` для обоих действий. Ниже это отмечено как поведение СУБД по умолчанию, а не как текст, написанный в миграции.

В модели 15 таблиц приложения и 131 столбец. Связей «многие ко многим» и промежуточных таблиц нет.

## 1. Краткое описание структуры

Таблицы делятся на четыре группы.

Учётные записи: `roles`, `users`, `refresh_tokens`.

Предметная область потока: `business_processes`, `process_metrics`, `data_sources`, `stream_events`, `metric_buckets`.

Анализ: `analysis_jobs`, `analysis_results`, `anomalies`, `recommendations`, `anomaly_status_history`.

Служебные данные приложения: `audit_log`, `app_settings`.

Событие ссылается на источник, процесс и показатель. Минутный интервал относится к показателю. Задача анализа относится к показателю и необязательно к пользователю, который её запросил. Результат анализа ссылается на показатель обязательно и необязательно на задачу, интервал и событие. Отклонение обязательно связано ровно с одним результатом анализа и дополнительно хранит свои копии числовых полей. Рекомендации и история статуса ссылаются на отклонение.

Начальные строки миграции заполняют три роли, два процесса, восемь показателей, два источника и одиннадцать настроек. Процесс `library-circulation`, источник `readify-api` и показатели библиотеки в этой миграции не создаются: они добавляются позже через API и схемой не являются.

## 2. Перечень таблиц

| Таблица | Столбцов | Назначение |
|---|---:|---|
| `roles` | 3 | Справочник ролей: администратор, аналитик, наблюдатель |
| `users` | 8 | Учётные записи. Пароль хранится только как хеш |
| `refresh_tokens` | 6 | Сеансы обновления доступа. В столбце хранится хеш токена |
| `business_processes` | 6 | Бизнес-процессы, к которым относятся показатели и события |
| `process_metrics` | 17 | Числовые показатели процесса, правила агрегации и пороги анализа |
| `data_sources` | 8 | Источники событий: генератор, API и другие |
| `stream_events` | 13 | Одно измерение потока |
| `metric_buckets` | 9 | Агрегат показателя за интервал, в поставке — минута |
| `analysis_jobs` | 9 | Задача асинхронного анализа показателя |
| `analysis_results` | 16 | Оценка одной точки ряда одним алгоритмом |
| `anomalies` | 15 | Карточка отклонения, связанная с одним результатом анализа |
| `recommendations` | 4 | Текст рекомендации к отклонению |
| `anomaly_status_history` | 7 | История смены статуса отклонения |
| `audit_log` | 7 | Журнал действий пользователей |
| `app_settings` | 3 | Пары «ключ — значение» для генератора, анализа и срока хранения |

## 3. Описание полей

Обозначения столбца «Ключ»: `PK` — первичный ключ, `FK` — внешний ключ, `UNIQUE` — уникальность одного столбца. Составная уникальность помечена в описании именем ограничения. Прочерк в значении по умолчанию означает, что `DEFAULT` в `CREATE TABLE` нет.

### 3.1. `roles`

Справочник ролей. Первичный ключ задаётся приложением и начальной вставкой, не последовательностью.

| Поле | Тип данных | NULL | Ключ | Значение по умолчанию | Описание |
|---|---|---|---|---|---|
| `id` | `SMALLINT` | нет | PK | — | Код роли в виде числа. В начальных данных: 1, 2, 3 |
| `code` | `VARCHAR(32)` | нет | UNIQUE | — | Строковый код роли: `ADMIN`, `ANALYST`, `OBSERVER` |
| `name` | `VARCHAR(64)` | нет | — | — | Отображаемое название роли |

### 3.2. `users`

Учётная запись. На роль ссылается обязательно.

| Поле | Тип данных | NULL | Ключ | Значение по умолчанию | Описание |
|---|---|---|---|---|---|
| `id` | `UUID` | нет | PK | — | Идентификатор пользователя, назначается приложением |
| `email` | `VARCHAR(255)` | нет | UNIQUE | — | Адрес электронной почты, уникален |
| `password_hash` | `VARCHAR(100)` | нет | — | — | Хеш пароля BCrypt, не исходный пароль |
| `first_name` | `VARCHAR(100)` | нет | — | — | Имя |
| `last_name` | `VARCHAR(100)` | нет | — | — | Фамилия |
| `role_id` | `SMALLINT` | нет | FK | — | Ссылка на `roles.id` |
| `enabled` | `BOOLEAN` | нет | — | `TRUE` | Признак действующей учётной записи |
| `created_at` | `TIMESTAMPTZ` | нет | — | — | Момент создания записи |

### 3.3. `refresh_tokens`

Токен обновления сеанса. Удаление пользователя удаляет его токены.

| Поле | Тип данных | NULL | Ключ | Значение по умолчанию | Описание |
|---|---|---|---|---|---|
| `id` | `UUID` | нет | PK | — | Идентификатор записи токена |
| `user_id` | `UUID` | нет | FK | — | Ссылка на `users.id` |
| `token_hash` | `VARCHAR(64)` | нет | UNIQUE | — | Хеш токена обновления, не открытое значение |
| `expires_at` | `TIMESTAMPTZ` | нет | — | — | Момент истечения токена |
| `revoked` | `BOOLEAN` | нет | — | `FALSE` | Признак отзыва |
| `created_at` | `TIMESTAMPTZ` | нет | — | — | Момент выпуска |

### 3.4. `business_processes`

Бизнес-процесс. Удаление процесса, у которого есть показатели, блокируется каскадом удаления показателей; события процесса таким каскадом не охвачены и удерживают процесс правилом `NO ACTION`.

| Поле | Тип данных | NULL | Ключ | Значение по умолчанию | Описание |
|---|---|---|---|---|---|
| `id` | `UUID` | нет | PK | — | Идентификатор процесса |
| `code` | `VARCHAR(64)` | нет | UNIQUE | — | Машинный код, например `order-processing` |
| `name` | `VARCHAR(200)` | нет | — | — | Название |
| `description` | `TEXT` | да | — | — | Описание |
| `status` | `VARCHAR(32)` | нет | — | — | Статус строкой. Приложение пишет `ACTIVE`, `PAUSED`, `ARCHIVED`. Ограничения `CHECK` на набор значений нет |
| `created_at` | `TIMESTAMPTZ` | нет | — | — | Момент создания |

### 3.5. `process_metrics`

Показатель одного процесса. Код уникален внутри процесса, но не во всей таблице.

| Поле | Тип данных | NULL | Ключ | Значение по умолчанию | Описание |
|---|---|---|---|---|---|
| `id` | `UUID` | нет | PK | — | Идентификатор показателя |
| `process_id` | `UUID` | нет | FK, UNIQUE (составной) | — | Ссылка на `business_processes.id`. Входит в `uq_metric_process_code` |
| `code` | `VARCHAR(64)` | нет | UNIQUE (составной) | — | Код показателя внутри процесса. Входит в `uq_metric_process_code` |
| `name` | `VARCHAR(200)` | нет | — | — | Название |
| `description` | `TEXT` | да | — | — | Описание |
| `unit` | `VARCHAR(32)` | нет | — | — | Единица измерения |
| `value_kind` | `VARCHAR(32)` | нет | — | — | Вид значения. Приложение пишет `DURATION`, `RATE`, `COUNT`, `RATIO` |
| `aggregation` | `VARCHAR(16)` | нет | — | — | Агрегация интервалов. Приложение пишет `AVG`, `SUM`, `MIN`, `MAX` |
| `expected_min` | `NUMERIC(18, 6)` | да | — | — | Нижняя граница ожидаемого диапазона |
| `expected_max` | `NUMERIC(18, 6)` | да | — | — | Верхняя граница ожидаемого диапазона |
| `target_value` | `NUMERIC(18, 6)` | да | — | — | Целевое значение |
| `algorithm` | `VARCHAR(64)` | нет | — | — | Имя алгоритма или `AUTO` |
| `sensitivity` | `NUMERIC(8, 3)` | нет | — | — | Чувствительность |
| `window_size` | `INTEGER` | нет | — | — | Размер окна. `CHECK`: не меньше 2 |
| `min_observations` | `INTEGER` | нет | — | — | Минимум наблюдений. `CHECK`: не меньше 1 |
| `warning_threshold` | `NUMERIC(8, 3)` | нет | — | — | Порог предупреждения. `CHECK`: больше 0 |
| `critical_threshold` | `NUMERIC(8, 3)` | нет | — | — | Критический порог. `CHECK`: не ниже `warning_threshold` |

Составное ограничение: `CONSTRAINT uq_metric_process_code UNIQUE (process_id, code)`.

Проверки:

- `CONSTRAINT chk_metric_window CHECK (window_size >= 2 AND min_observations >= 1)`;
- `CONSTRAINT chk_metric_thresholds CHECK (warning_threshold > 0 AND critical_threshold >= warning_threshold)`.

Условия `min_observations <= window_size` в SQL нет. Его проверяет приложение.

### 3.6. `data_sources`

Источник событий.

| Поле | Тип данных | NULL | Ключ | Значение по умолчанию | Описание |
|---|---|---|---|---|---|
| `id` | `UUID` | нет | PK | — | Идентификатор источника |
| `code` | `VARCHAR(64)` | нет | UNIQUE | — | Машинный код источника |
| `name` | `VARCHAR(200)` | нет | — | — | Название |
| `source_type` | `VARCHAR(32)` | нет | — | — | Тип. Приложение пишет `GENERATOR`, `API`, `MANUAL` |
| `status` | `VARCHAR(32)` | нет | — | — | Состояние. Приложение пишет `ACTIVE`, `DISABLED` |
| `description` | `TEXT` | да | — | — | Описание |
| `last_event_at` | `TIMESTAMPTZ` | да | — | — | Время последнего принятого события |
| `created_at` | `TIMESTAMPTZ` | нет | — | — | Момент создания источника |

### 3.7. `stream_events`

Одно измерение. Повтор той же пары «источник + внешний идентификатор» запрещён.

| Поле | Тип данных | NULL | Ключ | Значение по умолчанию | Описание |
|---|---|---|---|---|---|
| `id` | `UUID` | нет | PK | — | Идентификатор события |
| `external_id` | `VARCHAR(128)` | нет | UNIQUE (составной) | — | Внешний идентификатор отправителя. Входит в `uq_event_source_external` |
| `source_id` | `UUID` | нет | FK, UNIQUE (составной) | — | Ссылка на `data_sources.id`. Входит в `uq_event_source_external` |
| `process_id` | `UUID` | нет | FK | — | Ссылка на `business_processes.id` |
| `metric_id` | `UUID` | нет | FK | — | Ссылка на `process_metrics.id` |
| `event_time` | `TIMESTAMPTZ` | нет | — | — | Время измерения, переданное отправителем |
| `event_type` | `VARCHAR(64)` | нет | — | — | Тип события строкой. Справочной таблицы типов нет |
| `numeric_value` | `NUMERIC(18, 6)` | нет | — | — | Числовое значение. `CHECK`: не меньше 0 |
| `unit` | `VARCHAR(32)` | да | — | — | Единица этой записи. Может отличаться от единицы показателя |
| `attributes` | `TEXT` | да | — | — | Дополнительные атрибуты текстом, обычно JSON |
| `processing_status` | `VARCHAR(32)` | нет | — | — | Статус обработки. Приложение пишет `STORED`, `ANALYZED`, `ANALYSIS_UNAVAILABLE` |
| `anomalous` | `BOOLEAN` | нет | — | `FALSE` | Признак того, что событие отнесено к отклонению |
| `created_at` | `TIMESTAMPTZ` | нет | — | — | Момент записи в базу |

Составное ограничение: `CONSTRAINT uq_event_source_external UNIQUE (source_id, external_id)`.

Проверка: `CONSTRAINT chk_event_value_non_negative CHECK (numeric_value >= 0)`.

### 3.8. `metric_buckets`

Один интервал одного показателя. Поля времени создания нет.

| Поле | Тип данных | NULL | Ключ | Значение по умолчанию | Описание |
|---|---|---|---|---|---|
| `id` | `UUID` | нет | PK | — | Идентификатор интервала |
| `metric_id` | `UUID` | нет | FK, UNIQUE (составной) | — | Ссылка на `process_metrics.id`. Входит в `uq_bucket` |
| `bucket_start` | `TIMESTAMPTZ` | нет | UNIQUE (составной) | — | Начало интервала. Входит в `uq_bucket` |
| `granularity_seconds` | `INTEGER` | нет | UNIQUE (составной) | — | Длина интервала в секундах. Входит в `uq_bucket`. В коде минута равна 60 |
| `sample_count` | `INTEGER` | нет | — | — | Число наблюдений в интервале |
| `sum_value` | `NUMERIC(18, 6)` | нет | — | — | Сумма значений |
| `min_value` | `NUMERIC(18, 6)` | нет | — | — | Минимум |
| `max_value` | `NUMERIC(18, 6)` | нет | — | — | Максимум |
| `avg_value` | `NUMERIC(18, 6)` | нет | — | — | Среднее, сохранённое в строке интервала |

Составное ограничение: `CONSTRAINT uq_bucket UNIQUE (metric_id, bucket_start, granularity_seconds)`.

### 3.9. `analysis_jobs`

Задача анализа. Удаление пользователя обнуляет `requested_by`, саму задачу не удаляет.

| Поле | Тип данных | NULL | Ключ | Значение по умолчанию | Описание |
|---|---|---|---|---|---|
| `id` | `UUID` | нет | PK | — | Идентификатор задачи |
| `metric_id` | `UUID` | нет | FK | — | Ссылка на `process_metrics.id` |
| `status` | `VARCHAR(32)` | нет | — | — | Статус. Приложение пишет `PENDING`, `RUNNING`, `COMPLETED`, `FAILED`, `UNAVAILABLE` |
| `trigger_type` | `VARCHAR(32)` | нет | — | — | Причина запуска, например `EVENT` или `MANUAL` |
| `requested_by` | `UUID` | да | FK | — | Ссылка на `users.id`. Пусто, если запуск без пользователя |
| `error_message` | `TEXT` | да | — | — | Текст ошибки |
| `result_summary` | `TEXT` | да | — | — | Краткая сводка результата |
| `created_at` | `TIMESTAMPTZ` | нет | — | — | Момент постановки |
| `finished_at` | `TIMESTAMPTZ` | да | — | — | Момент завершения |

### 3.10. `analysis_results`

Оценка точки. Одна и та же тройка «показатель + время точки + алгоритм» уникальна. Удаление задачи, интервала или события обнуляет соответствующую ссылку и сохраняет оценку.

| Поле | Тип данных | NULL | Ключ | Значение по умолчанию | Описание |
|---|---|---|---|---|---|
| `id` | `UUID` | нет | PK | — | Идентификатор результата |
| `job_id` | `UUID` | да | FK | — | Ссылка на `analysis_jobs.id` |
| `metric_id` | `UUID` | нет | FK, UNIQUE (составной) | — | Ссылка на `process_metrics.id`. Входит в `uq_analysis_point` |
| `bucket_id` | `UUID` | да | FK | — | Ссылка на `metric_buckets.id` |
| `event_id` | `UUID` | да | FK | — | Ссылка на `stream_events.id` |
| `point_time` | `TIMESTAMPTZ` | нет | UNIQUE (составной) | — | Время оцениваемой точки. Входит в `uq_analysis_point` |
| `algorithm` | `VARCHAR(160)` | нет | UNIQUE (составной) | — | Имя алгоритма. Входит в `uq_analysis_point` |
| `algorithm_version` | `VARCHAR(32)` | нет | — | — | Версия алгоритма |
| `parameters` | `TEXT` | да | — | — | Параметры расчёта текстом |
| `actual_value` | `NUMERIC(18, 6)` | нет | — | — | Фактическое значение |
| `expected_value` | `NUMERIC(18, 6)` | да | — | — | Ожидаемое значение, базовый уровень |
| `deviation_score` | `NUMERIC(12, 4)` | нет | — | — | Оценка отклонения |
| `severity` | `VARCHAR(16)` | нет | — | — | Серьёзность. Приложение пишет `WARNING`, `CRITICAL` |
| `anomaly` | `BOOLEAN` | нет | — | — | Признак отклонения у этой оценки. Значения по умолчанию в SQL нет |
| `explanation` | `TEXT` | да | — | — | Текст объяснения |
| `analyzed_at` | `TIMESTAMPTZ` | нет | — | — | Момент записи оценки |

Составное ограничение: `CONSTRAINT uq_analysis_point UNIQUE (metric_id, point_time, algorithm)`.

### 3.11. `anomalies`

Карточка отклонения. Столбец `analysis_result_id` одновременно внешний ключ и уникальный, поэтому у одного результата не больше одной карточки. Часть чисел повторяет поля `analysis_results`: это физическое дублирование, оно есть и в таблице, и в Entity.

| Поле | Тип данных | NULL | Ключ | Значение по умолчанию | Описание |
|---|---|---|---|---|---|
| `id` | `UUID` | нет | PK | — | Идентификатор отклонения |
| `analysis_result_id` | `UUID` | нет | FK, UNIQUE | — | Ссылка на `analysis_results.id`. Уникальна: связь 1:1 |
| `metric_id` | `UUID` | нет | FK | — | Ссылка на `process_metrics.id` |
| `event_id` | `UUID` | да | FK | — | Ссылка на `stream_events.id` |
| `bucket_id` | `UUID` | да | FK | — | Ссылка на `metric_buckets.id` |
| `detected_at` | `TIMESTAMPTZ` | нет | — | — | Время обнаружения |
| `actual_value` | `NUMERIC(18, 6)` | нет | — | — | Фактическое значение, копия для списка |
| `expected_value` | `NUMERIC(18, 6)` | да | — | — | Ожидаемое значение, копия для списка |
| `deviation_score` | `NUMERIC(12, 4)` | нет | — | — | Оценка отклонения, копия для списка |
| `severity` | `VARCHAR(16)` | нет | — | — | Серьёзность: `WARNING` или `CRITICAL` |
| `algorithm` | `VARCHAR(160)` | нет | — | — | Имя алгоритма |
| `algorithm_version` | `VARCHAR(32)` | нет | — | — | Версия алгоритма |
| `explanation` | `TEXT` | да | — | — | Текст объяснения |
| `status` | `VARCHAR(32)` | нет | — | — | Статус карточки. Приложение пишет `NEW`, `IN_REVIEW`, `RESOLVED` |
| `created_at` | `TIMESTAMPTZ` | нет | — | — | Момент создания карточки |

### 3.12. `recommendations`

Текст рекомендации. На одно отклонение физически можно сохранить несколько строк: уникальности по `anomaly_id` нет.

| Поле | Тип данных | NULL | Ключ | Значение по умолчанию | Описание |
|---|---|---|---|---|---|
| `id` | `UUID` | нет | PK | — | Идентификатор рекомендации |
| `anomaly_id` | `UUID` | нет | FK | — | Ссылка на `anomalies.id` |
| `body` | `TEXT` | нет | — | — | Текст рекомендации |
| `created_at` | `TIMESTAMPTZ` | нет | — | — | Момент создания |

### 3.13. `anomaly_status_history`

История статуса. Первая запись может не иметь прежнего статуса.

| Поле | Тип данных | NULL | Ключ | Значение по умолчанию | Описание |
|---|---|---|---|---|---|
| `id` | `UUID` | нет | PK | — | Идентификатор записи истории |
| `anomaly_id` | `UUID` | нет | FK | — | Ссылка на `anomalies.id` |
| `old_status` | `VARCHAR(32)` | да | — | — | Прежний статус. Пусто у первой записи |
| `new_status` | `VARCHAR(32)` | нет | — | — | Новый статус |
| `note` | `TEXT` | да | — | — | Комментарий к смене |
| `changed_by` | `UUID` | да | FK | — | Ссылка на `users.id`. Пусто, если пользователь не определён |
| `changed_at` | `TIMESTAMPTZ` | нет | — | — | Момент смены |

### 3.14. `audit_log`

Журнал действий. `entity_id` — текст до 64 символов, не внешний ключ на конкретную таблицу: в нём может лежать идентификатор процесса, показателя или другой сущности.

| Поле | Тип данных | NULL | Ключ | Значение по умолчанию | Описание |
|---|---|---|---|---|---|
| `id` | `UUID` | нет | PK | — | Идентификатор записи журнала |
| `user_id` | `UUID` | да | FK | — | Ссылка на `users.id`. Пусто для действия без пользователя |
| `action` | `VARCHAR(64)` | нет | — | — | Код действия |
| `entity_type` | `VARCHAR(64)` | нет | — | — | Тип сущности строкой, без внешнего ключа на справочник |
| `entity_id` | `VARCHAR(64)` | да | — | — | Идентификатор сущности текстом. Внешнего ключа нет |
| `details` | `TEXT` | да | — | — | Подробности |
| `created_at` | `TIMESTAMPTZ` | нет | — | — | Момент записи |

### 3.15. `app_settings`

Настройки ключ — значение. Первичный ключ — сам ключ настройки, отдельного `id` нет.

| Поле | Тип данных | NULL | Ключ | Значение по умолчанию | Описание |
|---|---|---|---|---|---|
| `setting_key` | `VARCHAR(64)` | нет | PK | — | Имя настройки |
| `setting_value` | `TEXT` | нет | — | — | Значение текстом |
| `updated_at` | `TIMESTAMPTZ` | нет | — | — | Момент последнего изменения |

Начальные ключи миграции: `generator.enabled`, `generator.intensity`, `generator.scenario`, `generator.initialized`, `analysis.algorithm`, `analysis.sensitivity`, `analysis.windowSize`, `analysis.minObservations`, `analysis.warningThreshold`, `analysis.criticalThreshold`, `retention.days`.

## 4. Первичные и внешние ключи

### 4.1. Первичные ключи

| Таблица | Поле | Тип |
|---|---|---|
| `roles` | `id` | `SMALLINT` |
| `users` | `id` | `UUID` |
| `refresh_tokens` | `id` | `UUID` |
| `business_processes` | `id` | `UUID` |
| `process_metrics` | `id` | `UUID` |
| `data_sources` | `id` | `UUID` |
| `stream_events` | `id` | `UUID` |
| `metric_buckets` | `id` | `UUID` |
| `analysis_jobs` | `id` | `UUID` |
| `analysis_results` | `id` | `UUID` |
| `anomalies` | `id` | `UUID` |
| `recommendations` | `id` | `UUID` |
| `anomaly_status_history` | `id` | `UUID` |
| `audit_log` | `id` | `UUID` |
| `app_settings` | `setting_key` | `VARCHAR(64)` |

Составных первичных ключей нет.

### 4.2. Внешние ключи

Имена ограничений `FOREIGN KEY` в миграции не заданы. PostgreSQL назначает их сам. В таблице ниже указаны столбцы и действия, которые реально записаны в SQL. Где действие не записано, стоит поведение по умолчанию `NO ACTION`. Отдельного `ON UPDATE` нет ни у одного ключа, поэтому обновление родительского ключа тоже идёт по `NO ACTION`.

| Исходная таблица и поле | Целевая таблица и поле | Обязательность | ON DELETE в миграции | Фактическое удаление | ON UPDATE |
|---|---|---|---|---|---|
| `users.role_id` | `roles.id` | обязательна | не указан | `NO ACTION` | `NO ACTION` |
| `refresh_tokens.user_id` | `users.id` | обязательна | `CASCADE` | `CASCADE` | `NO ACTION` |
| `process_metrics.process_id` | `business_processes.id` | обязательна | `CASCADE` | `CASCADE` | `NO ACTION` |
| `stream_events.source_id` | `data_sources.id` | обязательна | не указан | `NO ACTION` | `NO ACTION` |
| `stream_events.process_id` | `business_processes.id` | обязательна | не указан | `NO ACTION` | `NO ACTION` |
| `stream_events.metric_id` | `process_metrics.id` | обязательна | не указан | `NO ACTION` | `NO ACTION` |
| `metric_buckets.metric_id` | `process_metrics.id` | обязательна | `CASCADE` | `CASCADE` | `NO ACTION` |
| `analysis_jobs.metric_id` | `process_metrics.id` | обязательна | не указан | `NO ACTION` | `NO ACTION` |
| `analysis_jobs.requested_by` | `users.id` | необязательна | `SET NULL` | `SET NULL` | `NO ACTION` |
| `analysis_results.job_id` | `analysis_jobs.id` | необязательна | `SET NULL` | `SET NULL` | `NO ACTION` |
| `analysis_results.metric_id` | `process_metrics.id` | обязательна | не указан | `NO ACTION` | `NO ACTION` |
| `analysis_results.bucket_id` | `metric_buckets.id` | необязательна | `SET NULL` | `SET NULL` | `NO ACTION` |
| `analysis_results.event_id` | `stream_events.id` | необязательна | `SET NULL` | `SET NULL` | `NO ACTION` |
| `anomalies.analysis_result_id` | `analysis_results.id` | обязательна, столбец уникален | `CASCADE` | `CASCADE` | `NO ACTION` |
| `anomalies.metric_id` | `process_metrics.id` | обязательна | не указан | `NO ACTION` | `NO ACTION` |
| `anomalies.event_id` | `stream_events.id` | необязательна | `SET NULL` | `SET NULL` | `NO ACTION` |
| `anomalies.bucket_id` | `metric_buckets.id` | необязательна | `SET NULL` | `SET NULL` | `NO ACTION` |
| `recommendations.anomaly_id` | `anomalies.id` | обязательна | `CASCADE` | `CASCADE` | `NO ACTION` |
| `anomaly_status_history.anomaly_id` | `anomalies.id` | обязательна | `CASCADE` | `CASCADE` | `NO ACTION` |
| `anomaly_status_history.changed_by` | `users.id` | необязательна | `SET NULL` | `SET NULL` | `NO ACTION` |
| `audit_log.user_id` | `users.id` | необязательна | `SET NULL` | `SET NULL` | `NO ACTION` |

Всего внешних ключей: 21.

`audit_log.entity_id` внешним ключом не является.

## 5. Связи и кратности

Кратность указана со стороны родителя: одна родительская строка и сколько дочерних на неё допускается схемой. Обязательность — может ли дочерняя строка существовать без родителя.

| Родитель | Потомок | Кратность | Обязательность потомка | Внешний ключ |
|---|---|---|---|---|
| `roles` | `users` | 1:N | пользователь без роли невозможен | `users.role_id` |
| `users` | `refresh_tokens` | 1:N | токен без пользователя невозможен | `refresh_tokens.user_id` |
| `business_processes` | `process_metrics` | 1:N | показатель без процесса невозможен | `process_metrics.process_id` |
| `business_processes` | `stream_events` | 1:N | событие без процесса невозможно | `stream_events.process_id` |
| `data_sources` | `stream_events` | 1:N | событие без источника невозможно | `stream_events.source_id` |
| `process_metrics` | `stream_events` | 1:N | событие без показателя невозможно | `stream_events.metric_id` |
| `process_metrics` | `metric_buckets` | 1:N | интервал без показателя невозможен | `metric_buckets.metric_id` |
| `process_metrics` | `analysis_jobs` | 1:N | задача без показателя невозможна | `analysis_jobs.metric_id` |
| `users` | `analysis_jobs` | 1:N | задача может существовать без пользователя | `analysis_jobs.requested_by` |
| `analysis_jobs` | `analysis_results` | 1:N | результат может существовать без задачи | `analysis_results.job_id` |
| `process_metrics` | `analysis_results` | 1:N | результат без показателя невозможен | `analysis_results.metric_id` |
| `metric_buckets` | `analysis_results` | 1:N | результат может существовать без интервала | `analysis_results.bucket_id` |
| `stream_events` | `analysis_results` | 1:N | результат может существовать без события | `analysis_results.event_id` |
| `analysis_results` | `anomalies` | 1:1 | карточка без результата невозможна; у результата карточки может не быть | `anomalies.analysis_result_id`, уникальный |
| `process_metrics` | `anomalies` | 1:N | карточка без показателя невозможна | `anomalies.metric_id` |
| `stream_events` | `anomalies` | 1:N | карточка может существовать без события | `anomalies.event_id` |
| `metric_buckets` | `anomalies` | 1:N | карточка может существовать без интервала | `anomalies.bucket_id` |
| `anomalies` | `recommendations` | 1:N | рекомендация без карточки невозможна. Несколько рекомендаций на одну карточку схема допускает | `recommendations.anomaly_id` |
| `anomalies` | `anomaly_status_history` | 1:N | запись истории без карточки невозможна | `anomaly_status_history.anomaly_id` |
| `users` | `anomaly_status_history` | 1:N | запись истории может существовать без пользователя | `anomaly_status_history.changed_by` |
| `users` | `audit_log` | 1:N | запись журнала может существовать без пользователя | `audit_log.user_id` |

Связей M:N в базе нет.

Связи, которые есть в предметном смысле, но внешним ключом не закреплены:

- `audit_log.entity_type` и `audit_log.entity_id` указывают на разные таблицы только текстом. Ограничения SQL на пару «тип + идентификатор» нет.
- `stream_events.event_type`, статусы и имена алгоритмов не ссылаются на справочные таблицы. Допустимые наборы задаёт код `Codes.java`, а не `CHECK` и не `ENUM` PostgreSQL.
- Согласованность `stream_events.process_id` с процессом показателя `process_metrics.process_id` внешним ключом не проверяется. Событие может ссылаться на процесс и на показатель другого процесса: такого составного ограничения в миграции нет.
- Условие `min_observations <= window_size` проверяет сервис приложения, в `chk_metric_window` его нет.

Поля `analysis_jobs.requested_by`, `anomaly_status_history.changed_by` и `audit_log.user_id` в Entity объявлены как обычный `UUID` без `@ManyToOne`. Внешние ключи при этом есть в SQL. Это расхождение отображения JPA, а не отсутствие ограничения в базе.

## 6. Ограничения и индексы

### 6.1. Уникальность одного столбца

| Ограничение | Таблица | Столбец |
|---|---|---|
| уникальность кода роли | `roles` | `code` |
| уникальность почты | `users` | `email` |
| уникальность хеша токена | `refresh_tokens` | `token_hash` |
| уникальность кода процесса | `business_processes` | `code` |
| уникальность кода источника | `data_sources` | `code` |
| уникальность результата у карточки | `anomalies` | `analysis_result_id` |

Имена этих ограничений в миграции не заданы. PostgreSQL именует их по правилу `<таблица>_<столбец>_key` и создаёт под каждым уникальный индекс. Точное имя в репозитории не зафиксировано.

### 6.2. Составные ограничения UNIQUE

| Имя в миграции | Таблица | Столбцы |
|---|---|---|
| `uq_metric_process_code` | `process_metrics` | `process_id`, `code` |
| `uq_event_source_external` | `stream_events` | `source_id`, `external_id` |
| `uq_bucket` | `metric_buckets` | `metric_id`, `bucket_start`, `granularity_seconds` |
| `uq_analysis_point` | `analysis_results` | `metric_id`, `point_time`, `algorithm` |

Каждое из них также создаёт уникальный индекс с именем ограничения.

### 6.3. CHECK

| Имя | Таблица | Условие |
|---|---|---|
| `chk_metric_window` | `process_metrics` | `window_size >= 2 AND min_observations >= 1` |
| `chk_metric_thresholds` | `process_metrics` | `warning_threshold > 0 AND critical_threshold >= warning_threshold` |
| `chk_event_value_non_negative` | `stream_events` | `numeric_value >= 0` |

Других `CHECK` в миграции нет. Наборов значений для статусов, типов и алгоритмов база не ограничивает.

### 6.4. Явные индексы

Это индексы из `CREATE INDEX`, помимо индексов первичных и уникальных ключей. Направление `DESC` записано в миграции.

| Имя | Таблица | Столбцы |
|---|---|---|
| `idx_refresh_tokens_user` | `refresh_tokens` | `user_id` |
| `idx_metrics_process` | `process_metrics` | `process_id` |
| `idx_events_time` | `stream_events` | `event_time DESC` |
| `idx_events_metric_time` | `stream_events` | `metric_id`, `event_time DESC` |
| `idx_events_process_time` | `stream_events` | `process_id`, `event_time DESC` |
| `idx_events_status` | `stream_events` | `processing_status` |
| `idx_buckets_metric_time` | `metric_buckets` | `metric_id`, `bucket_start DESC` |
| `idx_jobs_metric_created` | `analysis_jobs` | `metric_id`, `created_at DESC` |
| `idx_analysis_metric_time` | `analysis_results` | `metric_id`, `point_time DESC` |
| `idx_anomalies_detected` | `anomalies` | `detected_at DESC` |
| `idx_anomalies_metric_time` | `anomalies` | `metric_id`, `detected_at DESC` |
| `idx_anomalies_status` | `anomalies` | `status`, `severity` |
| `idx_recommendations_anomaly` | `recommendations` | `anomaly_id` |
| `idx_anomaly_history_anomaly` | `anomaly_status_history` | `anomaly_id`, `changed_at DESC` |
| `idx_audit_created` | `audit_log` | `created_at DESC` |

Явных индексов: 15. В аннотациях `@Index` у Entity их нет: они существуют только в SQL.

Первичный ключ каждой таблицы дополнительно имеет собственный уникальный индекс. Для четырнадцати таблиц это индекс по `id`, для `app_settings` — по `setting_key`.

### 6.5. Значения по умолчанию

| Таблица | Столбец | DEFAULT |
|---|---|---|
| `users` | `enabled` | `TRUE` |
| `refresh_tokens` | `revoked` | `FALSE` |
| `stream_events` | `anomalous` | `FALSE` |

У остальных столбцов `DEFAULT` в `CREATE TABLE` нет.

## 7. DBML физической модели

Код ниже повторяет миграцию и рассчитан на dbdiagram.io. `delete: no action` и `update: no action` стоят там, где миграция не пишет действие: так ведёт себя PostgreSQL. Явно заданные `CASCADE` и `SET NULL` перенесены из SQL. Направление `DESC` у индексов dbdiagram в типе индекса не хранит; оно перечислено в разделе 6.4. Проверки `CHECK` вынесены в примечания таблиц.

```dbml
Table roles {
  id smallint [pk, not null]
  code varchar(32) [not null, unique]
  name varchar(64) [not null]
}

Table users {
  id uuid [pk, not null]
  email varchar(255) [not null, unique]
  password_hash varchar(100) [not null]
  first_name varchar(100) [not null]
  last_name varchar(100) [not null]
  role_id smallint [not null]
  enabled boolean [not null, default: true]
  created_at timestamptz [not null]
}

Table refresh_tokens {
  id uuid [pk, not null]
  user_id uuid [not null]
  token_hash varchar(64) [not null, unique]
  expires_at timestamptz [not null]
  revoked boolean [not null, default: false]
  created_at timestamptz [not null]

  indexes {
    user_id [name: 'idx_refresh_tokens_user']
  }
}

Table business_processes {
  id uuid [pk, not null]
  code varchar(64) [not null, unique]
  name varchar(200) [not null]
  description text
  status varchar(32) [not null]
  created_at timestamptz [not null]
}

Table process_metrics {
  id uuid [pk, not null]
  process_id uuid [not null]
  code varchar(64) [not null]
  name varchar(200) [not null]
  description text
  unit varchar(32) [not null]
  value_kind varchar(32) [not null]
  aggregation varchar(16) [not null]
  expected_min numeric(18,6)
  expected_max numeric(18,6)
  target_value numeric(18,6)
  algorithm varchar(64) [not null]
  sensitivity numeric(8,3) [not null]
  window_size integer [not null]
  min_observations integer [not null]
  warning_threshold numeric(8,3) [not null]
  critical_threshold numeric(8,3) [not null]

  indexes {
    (process_id, code) [unique, name: 'uq_metric_process_code']
    process_id [name: 'idx_metrics_process']
  }

  Note: 'CHECK chk_metric_window: window_size >= 2 AND min_observations >= 1. CHECK chk_metric_thresholds: warning_threshold > 0 AND critical_threshold >= warning_threshold.'
}

Table data_sources {
  id uuid [pk, not null]
  code varchar(64) [not null, unique]
  name varchar(200) [not null]
  source_type varchar(32) [not null]
  status varchar(32) [not null]
  description text
  last_event_at timestamptz
  created_at timestamptz [not null]
}

Table stream_events {
  id uuid [pk, not null]
  external_id varchar(128) [not null]
  source_id uuid [not null]
  process_id uuid [not null]
  metric_id uuid [not null]
  event_time timestamptz [not null]
  event_type varchar(64) [not null]
  numeric_value numeric(18,6) [not null]
  unit varchar(32)
  attributes text
  processing_status varchar(32) [not null]
  anomalous boolean [not null, default: false]
  created_at timestamptz [not null]

  indexes {
    (source_id, external_id) [unique, name: 'uq_event_source_external']
    event_time [name: 'idx_events_time']
    (metric_id, event_time) [name: 'idx_events_metric_time']
    (process_id, event_time) [name: 'idx_events_process_time']
    processing_status [name: 'idx_events_status']
  }

  Note: 'CHECK chk_event_value_non_negative: numeric_value >= 0. Индексы по времени в SQL созданы с DESC.'
}

Table metric_buckets {
  id uuid [pk, not null]
  metric_id uuid [not null]
  bucket_start timestamptz [not null]
  granularity_seconds integer [not null]
  sample_count integer [not null]
  sum_value numeric(18,6) [not null]
  min_value numeric(18,6) [not null]
  max_value numeric(18,6) [not null]
  avg_value numeric(18,6) [not null]

  indexes {
    (metric_id, bucket_start, granularity_seconds) [unique, name: 'uq_bucket']
    (metric_id, bucket_start) [name: 'idx_buckets_metric_time']
  }

  Note: 'Индекс idx_buckets_metric_time в SQL имеет bucket_start DESC.'
}

Table analysis_jobs {
  id uuid [pk, not null]
  metric_id uuid [not null]
  status varchar(32) [not null]
  trigger_type varchar(32) [not null]
  requested_by uuid
  error_message text
  result_summary text
  created_at timestamptz [not null]
  finished_at timestamptz

  indexes {
    (metric_id, created_at) [name: 'idx_jobs_metric_created']
  }

  Note: 'Индекс idx_jobs_metric_created в SQL имеет created_at DESC.'
}

Table analysis_results {
  id uuid [pk, not null]
  job_id uuid
  metric_id uuid [not null]
  bucket_id uuid
  event_id uuid
  point_time timestamptz [not null]
  algorithm varchar(160) [not null]
  algorithm_version varchar(32) [not null]
  parameters text
  actual_value numeric(18,6) [not null]
  expected_value numeric(18,6)
  deviation_score numeric(12,4) [not null]
  severity varchar(16) [not null]
  anomaly boolean [not null]
  explanation text
  analyzed_at timestamptz [not null]

  indexes {
    (metric_id, point_time, algorithm) [unique, name: 'uq_analysis_point']
    (metric_id, point_time) [name: 'idx_analysis_metric_time']
  }

  Note: 'Индекс idx_analysis_metric_time в SQL имеет point_time DESC.'
}

Table anomalies {
  id uuid [pk, not null]
  analysis_result_id uuid [not null, unique]
  metric_id uuid [not null]
  event_id uuid
  bucket_id uuid
  detected_at timestamptz [not null]
  actual_value numeric(18,6) [not null]
  expected_value numeric(18,6)
  deviation_score numeric(12,4) [not null]
  severity varchar(16) [not null]
  algorithm varchar(160) [not null]
  algorithm_version varchar(32) [not null]
  explanation text
  status varchar(32) [not null]
  created_at timestamptz [not null]

  indexes {
    detected_at [name: 'idx_anomalies_detected']
    (metric_id, detected_at) [name: 'idx_anomalies_metric_time']
    (status, severity) [name: 'idx_anomalies_status']
  }

  Note: 'Индексы idx_anomalies_detected и idx_anomalies_metric_time в SQL имеют detected_at DESC.'
}

Table recommendations {
  id uuid [pk, not null]
  anomaly_id uuid [not null]
  body text [not null]
  created_at timestamptz [not null]

  indexes {
    anomaly_id [name: 'idx_recommendations_anomaly']
  }
}

Table anomaly_status_history {
  id uuid [pk, not null]
  anomaly_id uuid [not null]
  old_status varchar(32)
  new_status varchar(32) [not null]
  note text
  changed_by uuid
  changed_at timestamptz [not null]

  indexes {
    (anomaly_id, changed_at) [name: 'idx_anomaly_history_anomaly']
  }

  Note: 'Индекс idx_anomaly_history_anomaly в SQL имеет changed_at DESC.'
}

Table audit_log {
  id uuid [pk, not null]
  user_id uuid
  action varchar(64) [not null]
  entity_type varchar(64) [not null]
  entity_id varchar(64)
  details text
  created_at timestamptz [not null]

  indexes {
    created_at [name: 'idx_audit_created']
  }

  Note: 'entity_id не является внешним ключом. Индекс idx_audit_created в SQL имеет created_at DESC.'
}

Table app_settings {
  setting_key varchar(64) [pk, not null]
  setting_value text [not null]
  updated_at timestamptz [not null]
}

Ref: users.role_id > roles.id [delete: no action, update: no action]
Ref: refresh_tokens.user_id > users.id [delete: cascade, update: no action]
Ref: process_metrics.process_id > business_processes.id [delete: cascade, update: no action]
Ref: stream_events.source_id > data_sources.id [delete: no action, update: no action]
Ref: stream_events.process_id > business_processes.id [delete: no action, update: no action]
Ref: stream_events.metric_id > process_metrics.id [delete: no action, update: no action]
Ref: metric_buckets.metric_id > process_metrics.id [delete: cascade, update: no action]
Ref: analysis_jobs.metric_id > process_metrics.id [delete: no action, update: no action]
Ref: analysis_jobs.requested_by > users.id [delete: set null, update: no action]
Ref: analysis_results.job_id > analysis_jobs.id [delete: set null, update: no action]
Ref: analysis_results.metric_id > process_metrics.id [delete: no action, update: no action]
Ref: analysis_results.bucket_id > metric_buckets.id [delete: set null, update: no action]
Ref: analysis_results.event_id > stream_events.id [delete: set null, update: no action]
Ref: anomalies.analysis_result_id - analysis_results.id [delete: cascade, update: no action]
Ref: anomalies.metric_id > process_metrics.id [delete: no action, update: no action]
Ref: anomalies.event_id > stream_events.id [delete: set null, update: no action]
Ref: anomalies.bucket_id > metric_buckets.id [delete: set null, update: no action]
Ref: recommendations.anomaly_id > anomalies.id [delete: cascade, update: no action]
Ref: anomaly_status_history.anomaly_id > anomalies.id [delete: cascade, update: no action]
Ref: anomaly_status_history.changed_by > users.id [delete: set null, update: no action]
Ref: audit_log.user_id > users.id [delete: set null, update: no action]
```

Знак `-` у `anomalies.analysis_result_id - analysis_results.id` в DBML означает связь один к одному. Уникальность столбца задана отдельно атрибутом `unique`. Остальные `Ref` со знаком `>` — многие к одному.

## 8. Проверка полноты

Таблиц в миграции приложения: **15**. Столбцов: **131**.

| Таблица | Число полей |
|---|---:|
| `roles` | 3 |
| `users` | 8 |
| `refresh_tokens` | 6 |
| `business_processes` | 6 |
| `process_metrics` | 17 |
| `data_sources` | 8 |
| `stream_events` | 13 |
| `metric_buckets` | 9 |
| `analysis_jobs` | 9 |
| `analysis_results` | 16 |
| `anomalies` | 15 |
| `recommendations` | 4 |
| `anomaly_status_history` | 7 |
| `audit_log` | 7 |
| `app_settings` | 3 |

Первичные ключи: `roles.id`, `users.id`, `refresh_tokens.id`, `business_processes.id`, `process_metrics.id`, `data_sources.id`, `stream_events.id`, `metric_buckets.id`, `analysis_jobs.id`, `analysis_results.id`, `anomalies.id`, `recommendations.id`, `anomaly_status_history.id`, `audit_log.id`, `app_settings.setting_key`.

Внешние ключи: 21, перечень в разделе 4.2.

Составные `UNIQUE`: `uq_metric_process_code`, `uq_event_source_external`, `uq_bucket`, `uq_analysis_point`.

Явные индексы: 15, перечень в разделе 6.4.

### Таблицы вне основной миграции

Других файлов `.sql` в сервере нет. Hibernate при `ddl-auto=validate` таблицы не создаёт.

При старте Flyway создаёт служебную таблицу истории миграций. В типовой настройке Spring Boot это `flyway_schema_history` в схеме `public`. Её определение в репозитории отсутствует, Entity для неё нет, поэтому столбцы этой таблицы в DBML не включены. Состав служебной таблицы задаёт Flyway, а не миграция `V1`.

Строки процессов, показателей, источников и настроек из `INSERT` в конце `V1` — начальные данные, не дополнительные таблицы. Записи `library-circulation`, `readify-api` и пяти показателей библиотеки в миграции нет.

### Расхождения SQL и Entity

Состав столбцов, типы, обязательность, уникальность и имена таблиц у Entity совпадают с миграцией. Имена полей Java переводятся в столбцы стратегией Spring: `passwordHash` → `password_hash`, `requestedBy` → `requested_by`, `settingKey` → `setting_key`.

Отличия отображения, которые не меняют физическую таблицу:

1. `analysis_jobs.requested_by`, `anomaly_status_history.changed_by` и `audit_log.user_id` в Java объявлены как `UUID` без `@ManyToOne`. В PostgreSQL это внешние ключи на `users.id` с `ON DELETE SET NULL`.
2. `ON DELETE CASCADE` и `ON DELETE SET NULL` есть только в SQL. Аннотаций `@OnDelete` у Entity нет.
3. `DEFAULT TRUE` у `users.enabled` и `DEFAULT FALSE` у `refresh_tokens.revoked` и `stream_events.anomalous` заданы в SQL. В `@Column` эти значения по умолчанию не повторены. Для `enabled` в поле Java есть начальное `true`; для двух логических примитивов начальное значение Java — `false`.
4. Ограничения `chk_metric_window`, `chk_metric_thresholds` и `chk_event_value_non_negative` есть только в SQL.
5. Пятнадцать явных индексов есть только в SQL. В `@Table` Entity индексы не объявлены. Составные `UNIQUE`, которые есть и в Entity: `process_metrics (process_id, code)`, `stream_events (source_id, external_id)`, `metric_buckets (metric_id, bucket_start, granularity_seconds)`, `analysis_results (metric_id, point_time, algorithm)`.
6. Перечисления хранятся как `VARCHAR`, а не как тип `ENUM` PostgreSQL. Набор допустимых строк ограничивает Java-класс `Codes`, не база.
7. `GenerationType.UUID` назначает идентификатор в приложении. В `CREATE TABLE` у столбцов `UUID` нет `DEFAULT gen_random_uuid()`. `roles.id` генератора не имеет ни в SQL, ни в Entity.

Неподтверждённых таблиц и столбцов в эту модель не добавлено.
