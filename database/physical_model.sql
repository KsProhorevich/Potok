-- Физическая модель базы данных программного средства «Поток».
-- Источник структуры: server/src/main/resources/db/migration/V1__analytics_schema.sql
-- и классы kursach.server.domain.
--
-- Скрипт предназначен для пустой базы в pgAdmin 4 Query Tool.
-- Команду CREATE DATABASE в этот файл не включать: её выполняют отдельно,
-- вне транзакции, и только после этого подключаются к новой базе.
--
-- Пример (выполнить в базе postgres, не в process_analytics):
--   CREATE DATABASE process_analytics_model
--       WITH ENCODING 'UTF8' TEMPLATE template0;
--
-- Не запускать на рабочей базе process_analytics: в скрипте нет DROP,
-- но повторное создание таблиц завершится ошибкой.
-- Идентификаторы UUID задаёт приложение (GenerationType.UUID).
-- В PostgreSQL для них нет DEFAULT gen_random_uuid().
-- Идентификатор роли — SMALLINT, его задают явно. SERIAL и IDENTITY не используются.
-- Таблица flyway_schema_history создаётся Flyway и в модель приложения не входит.
-- Связей многие-ко-многим в схеме нет.

BEGIN;

CREATE TABLE roles (
    id SMALLINT PRIMARY KEY,
    code VARCHAR(32) NOT NULL UNIQUE,
    name VARCHAR(64) NOT NULL
);

CREATE TABLE users (
    id UUID PRIMARY KEY,
    email VARCHAR(255) NOT NULL UNIQUE,
    password_hash VARCHAR(100) NOT NULL,
    first_name VARCHAR(100) NOT NULL,
    last_name VARCHAR(100) NOT NULL,
    role_id SMALLINT NOT NULL REFERENCES roles (id),
    enabled BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL
);

CREATE TABLE refresh_tokens (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    token_hash VARCHAR(64) NOT NULL UNIQUE,
    expires_at TIMESTAMPTZ NOT NULL,
    revoked BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ NOT NULL
);
CREATE INDEX idx_refresh_tokens_user ON refresh_tokens (user_id);

CREATE TABLE business_processes (
    id UUID PRIMARY KEY,
    code VARCHAR(64) NOT NULL UNIQUE,
    name VARCHAR(200) NOT NULL,
    description TEXT,
    status VARCHAR(32) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL
);

CREATE TABLE process_metrics (
    id UUID PRIMARY KEY,
    process_id UUID NOT NULL REFERENCES business_processes (id) ON DELETE CASCADE,
    code VARCHAR(64) NOT NULL,
    name VARCHAR(200) NOT NULL,
    description TEXT,
    unit VARCHAR(32) NOT NULL,
    value_kind VARCHAR(32) NOT NULL,
    aggregation VARCHAR(16) NOT NULL,
    expected_min NUMERIC(18, 6),
    expected_max NUMERIC(18, 6),
    target_value NUMERIC(18, 6),
    algorithm VARCHAR(64) NOT NULL,
    sensitivity NUMERIC(8, 3) NOT NULL,
    window_size INTEGER NOT NULL,
    min_observations INTEGER NOT NULL,
    warning_threshold NUMERIC(8, 3) NOT NULL,
    critical_threshold NUMERIC(8, 3) NOT NULL,
    CONSTRAINT uq_metric_process_code UNIQUE (process_id, code),
    CONSTRAINT chk_metric_window CHECK (window_size >= 2 AND min_observations >= 1),
    CONSTRAINT chk_metric_thresholds CHECK (warning_threshold > 0 AND critical_threshold >= warning_threshold)
);
CREATE INDEX idx_metrics_process ON process_metrics (process_id);

CREATE TABLE data_sources (
    id UUID PRIMARY KEY,
    code VARCHAR(64) NOT NULL UNIQUE,
    name VARCHAR(200) NOT NULL,
    source_type VARCHAR(32) NOT NULL,
    status VARCHAR(32) NOT NULL,
    description TEXT,
    last_event_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL
);

CREATE TABLE stream_events (
    id UUID PRIMARY KEY,
    external_id VARCHAR(128) NOT NULL,
    source_id UUID NOT NULL REFERENCES data_sources (id),
    process_id UUID NOT NULL REFERENCES business_processes (id),
    metric_id UUID NOT NULL REFERENCES process_metrics (id),
    event_time TIMESTAMPTZ NOT NULL,
    event_type VARCHAR(64) NOT NULL,
    numeric_value NUMERIC(18, 6) NOT NULL,
    unit VARCHAR(32),
    attributes TEXT,
    processing_status VARCHAR(32) NOT NULL,
    anomalous BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT uq_event_source_external UNIQUE (source_id, external_id),
    CONSTRAINT chk_event_value_non_negative CHECK (numeric_value >= 0)
);
CREATE INDEX idx_events_time ON stream_events (event_time DESC);
CREATE INDEX idx_events_metric_time ON stream_events (metric_id, event_time DESC);
CREATE INDEX idx_events_process_time ON stream_events (process_id, event_time DESC);
CREATE INDEX idx_events_status ON stream_events (processing_status);

CREATE TABLE metric_buckets (
    id UUID PRIMARY KEY,
    metric_id UUID NOT NULL REFERENCES process_metrics (id) ON DELETE CASCADE,
    bucket_start TIMESTAMPTZ NOT NULL,
    granularity_seconds INTEGER NOT NULL,
    sample_count INTEGER NOT NULL,
    sum_value NUMERIC(18, 6) NOT NULL,
    min_value NUMERIC(18, 6) NOT NULL,
    max_value NUMERIC(18, 6) NOT NULL,
    avg_value NUMERIC(18, 6) NOT NULL,
    CONSTRAINT uq_bucket UNIQUE (metric_id, bucket_start, granularity_seconds)
);
CREATE INDEX idx_buckets_metric_time ON metric_buckets (metric_id, bucket_start DESC);

CREATE TABLE analysis_jobs (
    id UUID PRIMARY KEY,
    metric_id UUID NOT NULL REFERENCES process_metrics (id),
    status VARCHAR(32) NOT NULL,
    trigger_type VARCHAR(32) NOT NULL,
    requested_by UUID REFERENCES users (id) ON DELETE SET NULL,
    error_message TEXT,
    result_summary TEXT,
    created_at TIMESTAMPTZ NOT NULL,
    finished_at TIMESTAMPTZ
);
CREATE INDEX idx_jobs_metric_created ON analysis_jobs (metric_id, created_at DESC);

CREATE TABLE analysis_results (
    id UUID PRIMARY KEY,
    job_id UUID REFERENCES analysis_jobs (id) ON DELETE SET NULL,
    metric_id UUID NOT NULL REFERENCES process_metrics (id),
    bucket_id UUID REFERENCES metric_buckets (id) ON DELETE SET NULL,
    event_id UUID REFERENCES stream_events (id) ON DELETE SET NULL,
    point_time TIMESTAMPTZ NOT NULL,
    algorithm VARCHAR(160) NOT NULL,
    algorithm_version VARCHAR(32) NOT NULL,
    parameters TEXT,
    actual_value NUMERIC(18, 6) NOT NULL,
    expected_value NUMERIC(18, 6),
    deviation_score NUMERIC(12, 4) NOT NULL,
    severity VARCHAR(16) NOT NULL,
    anomaly BOOLEAN NOT NULL,
    explanation TEXT,
    analyzed_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT uq_analysis_point UNIQUE (metric_id, point_time, algorithm)
);
CREATE INDEX idx_analysis_metric_time ON analysis_results (metric_id, point_time DESC);

CREATE TABLE anomalies (
    id UUID PRIMARY KEY,
    analysis_result_id UUID NOT NULL UNIQUE REFERENCES analysis_results (id) ON DELETE CASCADE,
    metric_id UUID NOT NULL REFERENCES process_metrics (id),
    event_id UUID REFERENCES stream_events (id) ON DELETE SET NULL,
    bucket_id UUID REFERENCES metric_buckets (id) ON DELETE SET NULL,
    detected_at TIMESTAMPTZ NOT NULL,
    actual_value NUMERIC(18, 6) NOT NULL,
    expected_value NUMERIC(18, 6),
    deviation_score NUMERIC(12, 4) NOT NULL,
    severity VARCHAR(16) NOT NULL,
    algorithm VARCHAR(160) NOT NULL,
    algorithm_version VARCHAR(32) NOT NULL,
    explanation TEXT,
    status VARCHAR(32) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL
);
CREATE INDEX idx_anomalies_detected ON anomalies (detected_at DESC);
CREATE INDEX idx_anomalies_metric_time ON anomalies (metric_id, detected_at DESC);
CREATE INDEX idx_anomalies_status ON anomalies (status, severity);

CREATE TABLE recommendations (
    id UUID PRIMARY KEY,
    anomaly_id UUID NOT NULL REFERENCES anomalies (id) ON DELETE CASCADE,
    body TEXT NOT NULL,
    created_at TIMESTAMPTZ NOT NULL
);
CREATE INDEX idx_recommendations_anomaly ON recommendations (anomaly_id);

CREATE TABLE anomaly_status_history (
    id UUID PRIMARY KEY,
    anomaly_id UUID NOT NULL REFERENCES anomalies (id) ON DELETE CASCADE,
    old_status VARCHAR(32),
    new_status VARCHAR(32) NOT NULL,
    note TEXT,
    changed_by UUID REFERENCES users (id) ON DELETE SET NULL,
    changed_at TIMESTAMPTZ NOT NULL
);
CREATE INDEX idx_anomaly_history_anomaly ON anomaly_status_history (anomaly_id, changed_at DESC);

CREATE TABLE audit_log (
    id UUID PRIMARY KEY,
    user_id UUID REFERENCES users (id) ON DELETE SET NULL,
    action VARCHAR(64) NOT NULL,
    entity_type VARCHAR(64) NOT NULL,
    entity_id VARCHAR(64),
    details TEXT,
    created_at TIMESTAMPTZ NOT NULL
);
CREATE INDEX idx_audit_created ON audit_log (created_at DESC);

CREATE TABLE app_settings (
    setting_key VARCHAR(64) PRIMARY KEY,
    setting_value TEXT NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL
);

COMMENT ON TABLE roles IS 'Роли доступа: администратор, аналитик, наблюдатель.';
COMMENT ON COLUMN roles.id IS 'Явно назначаемый идентификатор. Не SERIAL.';
COMMENT ON COLUMN roles.code IS 'Код роли: ADMIN, ANALYST, OBSERVER. В базе хранится как строка.';

COMMENT ON TABLE users IS 'Учётные записи приложения «Поток». Это не читатели библиотеки.';
COMMENT ON COLUMN users.password_hash IS 'Хеш пароля BCrypt.';
COMMENT ON COLUMN users.role_id IS 'Роль пользователя. Связь роли с пользователями — 1:N.';
COMMENT ON COLUMN users.enabled IS 'Признак активности. Отдельной операции блокировки в API нет.';

COMMENT ON TABLE refresh_tokens IS 'Хеши токенов обновления сессии. Связь с пользователем — 1:N.';
COMMENT ON COLUMN refresh_tokens.token_hash IS 'Хеш токена, не сам токен.';

COMMENT ON TABLE business_processes IS 'Бизнес-процессы, показатели которых анализирует «Поток».';
COMMENT ON COLUMN business_processes.code IS 'Машинный код, уникальный во всей системе.';
COMMENT ON COLUMN business_processes.status IS 'ACTIVE, PAUSED или ARCHIVED. Проверяется приложением, не ограничением CHECK.';

COMMENT ON TABLE process_metrics IS 'Аналитические показатели процесса. Связь процесса с показателями — 1:N.';
COMMENT ON COLUMN process_metrics.code IS 'Код уникален в пределах процесса, не глобально.';
COMMENT ON COLUMN process_metrics.value_kind IS 'DURATION, RATE, COUNT или RATIO.';
COMMENT ON COLUMN process_metrics.aggregation IS 'AVG, SUM, MIN или MAX для минутного агрегата.';
COMMENT ON COLUMN process_metrics.algorithm IS 'AUTO, ROLLING_ZSCORE, MEDIAN_MAD, CHANGE_POINT или ISOLATION_FOREST.';

COMMENT ON TABLE data_sources IS 'Источники событий. Прямой связи с процессом нет: их соединяет событие.';
COMMENT ON COLUMN data_sources.source_type IS 'GENERATOR, API или MANUAL.';
COMMENT ON COLUMN data_sources.status IS 'ACTIVE или DISABLED.';

COMMENT ON TABLE stream_events IS 'Исходные события. Одно событие относится к одному процессу, одному показателю и одному источнику.';
COMMENT ON COLUMN stream_events.external_id IS 'Идентификатор во внешней системе. Вместе с source_id защищает от повтора.';
COMMENT ON COLUMN stream_events.numeric_value IS 'Числовое значение показателя. Неотрицательное.';
COMMENT ON COLUMN stream_events.attributes IS 'Дополнительные сведения в текстовом JSON.';
COMMENT ON COLUMN stream_events.processing_status IS 'STORED, ANALYZED или ANALYSIS_UNAVAILABLE.';
COMMENT ON COLUMN stream_events.anomalous IS 'Признак того, что событие попало в интервал с обнаруженным отклонением.';

COMMENT ON TABLE metric_buckets IS 'Агрегат показателя за временной интервал. В приложении интервал равен 60 секундам.';
COMMENT ON COLUMN metric_buckets.granularity_seconds IS 'Длина интервала в секундах. Для записи события используется 60.';

COMMENT ON TABLE analysis_jobs IS 'Задания анализа одного показателя. Пользователь-инициатор необязателен.';
COMMENT ON COLUMN analysis_jobs.status IS 'PENDING, RUNNING, COMPLETED, FAILED или UNAVAILABLE.';
COMMENT ON COLUMN analysis_jobs.trigger_type IS 'EVENT, MANUAL или RETRY.';
COMMENT ON COLUMN analysis_jobs.requested_by IS 'Пользователь, запустивший ручной анализ. Связь 1:N, удаление пользователя обнуляет ссылку.';

COMMENT ON TABLE analysis_results IS 'Результат анализа одной точки ряда. Точка — минутный интервал, а не отдельное событие.';
COMMENT ON COLUMN analysis_results.event_id IS 'Необязательная ссылка на событие. Анализ строится по агрегату.';
COMMENT ON COLUMN analysis_results.anomaly IS 'Признак отклонения в данной точке.';

COMMENT ON TABLE anomalies IS 'Обнаруженное отклонение. С результатом анализа связана один к одному.';
COMMENT ON COLUMN anomalies.analysis_result_id IS 'Ровно один результат на одно отклонение. UNIQUE задаёт кардинальность 1:1.';
COMMENT ON COLUMN anomalies.status IS 'NEW, IN_REVIEW или RESOLVED.';

COMMENT ON TABLE recommendations IS 'Текстовая рекомендация к отклонению. Связь отклонения с рекомендациями — 1:N.';
COMMENT ON TABLE anomaly_status_history IS 'История смены статуса отклонения. Связь 1:N.';
COMMENT ON COLUMN anomaly_status_history.changed_by IS 'Пользователь, сменивший статус. Ссылка обнуляется при удалении пользователя.';

COMMENT ON TABLE audit_log IS 'Журнал действий пользователей. Ошибки компонентов сюда не записываются.';
COMMENT ON COLUMN audit_log.user_id IS 'Пользователь действия. Для неуспешного входа может быть пустым.';

COMMENT ON TABLE app_settings IS 'Параметры анализа, генератора и срока хранения. Отдельной связи с показателем нет.';

INSERT INTO roles (id, code, name) VALUES
    (1, 'ADMIN', 'Администратор'),
    (2, 'ANALYST', 'Аналитик'),
    (3, 'OBSERVER', 'Наблюдатель');

INSERT INTO business_processes (id, code, name, description, status, created_at) VALUES
    ('11111111-1111-4111-8111-111111111111', 'order-processing', 'Обработка заказов',
     'Демонстрационный процесс: приём, обработка и завершение заказов.', 'ACTIVE', CURRENT_TIMESTAMP),
    ('22222222-2222-4222-8222-222222222222', 'warehouse-ops', 'Складские операции',
     'Отбор и сверка остатков. Показывает, что процессы добавляются без смены архитектуры.', 'ACTIVE', CURRENT_TIMESTAMP);

INSERT INTO process_metrics (
    id, process_id, code, name, description, unit, value_kind, aggregation,
    expected_min, expected_max, target_value, algorithm, sensitivity, window_size,
    min_observations, warning_threshold, critical_threshold
) VALUES
    ('11111111-1111-4111-8111-111111111101', '11111111-1111-4111-8111-111111111111',
     'order_processing_time', 'Время обработки заказа', 'Длительность обработки одного заказа.',
     'с', 'DURATION', 'AVG', 5, 90, 40, 'AUTO', 3.0, 20, 12, 3.0, 5.0),
    ('11111111-1111-4111-8111-111111111102', '11111111-1111-4111-8111-111111111111',
     'orders_per_minute', 'Заказы в минуту', 'Число заказов, поступивших за минуту.',
     'шт/мин', 'RATE', 'AVG', 5, 40, 14, 'AUTO', 3.0, 20, 12, 3.0, 5.0),
    ('11111111-1111-4111-8111-111111111103', '11111111-1111-4111-8111-111111111111',
     'error_count', 'Количество ошибок', 'Число ошибок обработки за интервал.',
     'шт', 'COUNT', 'SUM', 0, 3, 0, 'AUTO', 3.0, 20, 12, 3.0, 5.0),
    ('11111111-1111-4111-8111-111111111104', '11111111-1111-4111-8111-111111111111',
     'failed_ratio', 'Доля неуспешных операций', 'Доля операций, завершившихся ошибкой.',
     'доля', 'RATIO', 'AVG', 0, 0.08, 0.02, 'AUTO', 3.0, 20, 12, 3.0, 5.0),
    ('11111111-1111-4111-8111-111111111105', '11111111-1111-4111-8111-111111111111',
     'delayed_orders', 'Задержанные заказы', 'Число заказов, превысивших нормативный срок.',
     'шт', 'COUNT', 'SUM', 0, 8, 1, 'AUTO', 3.0, 20, 12, 3.0, 5.0),
    ('11111111-1111-4111-8111-111111111106', '11111111-1111-4111-8111-111111111111',
     'processing_load', 'Загрузка обработки', 'Доля занятой мощности обработки.',
     'доля', 'RATIO', 'AVG', 0, 0.9, 0.55, 'AUTO', 3.0, 20, 12, 3.0, 5.0),
    ('22222222-2222-4222-8222-222222222201', '22222222-2222-4222-8222-222222222222',
     'picking_time', 'Время отбора', 'Длительность складского отбора.',
     'с', 'DURATION', 'AVG', 20, 150, 80, 'AUTO', 3.0, 20, 12, 3.0, 5.0),
    ('22222222-2222-4222-8222-222222222202', '22222222-2222-4222-8222-222222222222',
     'stock_discrepancy', 'Расхождения остатков', 'Число позиций с расхождением остатка.',
     'шт', 'COUNT', 'SUM', 0, 2, 0, 'AUTO', 3.0, 20, 12, 3.0, 5.0);

INSERT INTO data_sources (id, code, name, source_type, status, description, created_at) VALUES
    ('33333333-3333-4333-8333-333333333331', 'demo-generator', 'Демонстрационный генератор', 'GENERATOR', 'ACTIVE',
     'Встроенный источник синтетических событий. Не обращается к внешним системам.', CURRENT_TIMESTAMP),
    ('33333333-3333-4333-8333-333333333332', 'ingest-api', 'API приёма событий', 'API', 'ACTIVE',
     'Локальная точка POST /api/events для пакетной и одиночной загрузки.', CURRENT_TIMESTAMP);

INSERT INTO app_settings (setting_key, setting_value, updated_at) VALUES
    ('generator.enabled', 'false', CURRENT_TIMESTAMP),
    ('generator.intensity', 'MEDIUM', CURRENT_TIMESTAMP),
    ('generator.scenario', 'NORMAL', CURRENT_TIMESTAMP),
    ('generator.initialized', 'false', CURRENT_TIMESTAMP),
    ('analysis.algorithm', 'AUTO', CURRENT_TIMESTAMP),
    ('analysis.sensitivity', '3.0', CURRENT_TIMESTAMP),
    ('analysis.windowSize', '20', CURRENT_TIMESTAMP),
    ('analysis.minObservations', '12', CURRENT_TIMESTAMP),
    ('analysis.warningThreshold', '3.0', CURRENT_TIMESTAMP),
    ('analysis.criticalThreshold', '5.0', CURRENT_TIMESTAMP),
    ('retention.days', '90', CURRENT_TIMESTAMP);

COMMIT;
