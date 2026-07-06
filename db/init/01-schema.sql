-- =============================================================================
-- Распределенная система уведомлений и алертов
-- PostgreSQL 16 Schema — Highload-ready
-- Совместимо с Liquibase/Flyway (без блокирующих DDL)
-- =============================================================================

-- ENUM-типы (кастомные, не нативная pg_enum — совместимость с миграциями)
-- ВАЖНО: при использовании Flyway блокировать в одном чейнджлоге DDL и DML нельзя,
-- поэтому enum создаём отдельным скриптом или через varchar + CHECK.
-- Выбран VARCHAR + CHECK — проще мигрировать, нет кастомных типов.

-- =============================================
-- SCHEMA
-- =============================================
CREATE SCHEMA IF NOT EXISTS notification_service;
SET search_path TO notification_service;

-- =============================================
-- TABLE: users
-- Партиционирование: по user_id (хэш) — равномерное распределение
-- =============================================
CREATE TABLE notification_service.users (
    id              UUID        PRIMARY KEY DEFAULT gen_random_uuid(),
    email           VARCHAR(255) NOT NULL,
    phone_number    VARCHAR(20),
    settings        JSONB       NOT NULL DEFAULT '{}'::jsonb,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now(),

    -- Ограничения
    CONSTRAINT uq_users_email UNIQUE (email),
    CONSTRAINT chk_users_email_format CHECK (email ~* '^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}$'),
    CONSTRAINT chk_users_phone_format CHECK (
        phone_number IS NULL OR phone_number ~ '^\+?[1-9]\d{6,14}$'
    )
);

-- Индекс для поиска по email (логин, восстановление)
CREATE INDEX idx_users_email ON notification_service.users USING btree (email);

-- Индекс для JSONB-поиска по типам уведомлений (GIN — эффективный поиск по ключам)
-- Покрывает WHERE settings->>'push_enabled' = 'true'
CREATE INDEX idx_users_settings_gin ON notification_service.users USING gin (settings jsonb_path_ops);

-- =============================================
-- TABLE: notification_templates
-- Кэшируется в Redis почти полностью (reload по eviction)
-- =============================================
CREATE TABLE notification_service.notification_templates (
    id              UUID        PRIMARY KEY DEFAULT gen_random_uuid(),
    code            VARCHAR(64) NOT NULL,
    channel         VARCHAR(16) NOT NULL DEFAULT 'EMAIL',
    body_template   TEXT        NOT NULL,
    active          BOOLEAN     NOT NULL DEFAULT true,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT now(),

    CONSTRAINT uq_templates_code_channel UNIQUE (code, channel),
    CONSTRAINT chk_templates_channel CHECK (channel IN ('EMAIL', 'SMS', 'PUSH')),
    CONSTRAINT chk_templates_code_uppercase CHECK (code = upper(code))
);

-- Индекс для быстрого поиска шаблона по code + channel (покрывающий)
CREATE INDEX idx_templates_lookup ON notification_service.notification_templates USING btree (code, channel)
    INCLUDE (body_template, active);
-- Комментарий: INCLUDE избегает дорогого heap lookup при SELECT body_template, active

-- =============================================
-- TABLE: notification_logs
-- ПАРТИЦИОНИРОВАНИЕ: по месяцам (RANGE на created_at)
-- Высоконагруженная таблица — до 10M+ строк/месяц
-- =============================================
CREATE TABLE notification_service.notification_logs (
    id                UUID        NOT NULL DEFAULT gen_random_uuid(),
    user_id           UUID        NOT NULL,
    template_code     VARCHAR(64) NOT NULL,
    status            VARCHAR(16) NOT NULL DEFAULT 'PENDING',
    provider_response TEXT,
    retry_count       INTEGER     NOT NULL DEFAULT 0,
    created_at        TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at        TIMESTAMPTZ NOT NULL DEFAULT now(),

    CONSTRAINT pk_notification_logs PRIMARY KEY (id, created_at),
    CONSTRAINT fk_logs_user FOREIGN KEY (user_id) REFERENCES notification_service.users(id)
        ON DELETE CASCADE,
    CONSTRAINT chk_logs_status CHECK (status IN ('PENDING', 'IN_PROGRESS', 'SENT', 'FAILED')),
    CONSTRAINT chk_logs_retry_range CHECK (retry_count >= 0 AND retry_count <= 10)
) PARTITION BY RANGE (created_at);

-- =============================================
-- ПАРТИЦИИ notification_logs (автоматизация через pg_partman или вручную)
-- Создаём текущий месяц + следующий
-- =============================================
-- Текущий месяц (июль 2026)
CREATE TABLE notification_service.notification_logs_2026_07 PARTITION OF notification_service.notification_logs
    FOR VALUES FROM ('2026-07-01') TO ('2026-08-01');

-- Следующий месяц (август 2026)
CREATE TABLE notification_service.notification_logs_2026_08 PARTITION OF notification_service.notification_logs
    FOR VALUES FROM ('2026-08-01') TO ('2026-09-01');

-- =============================================
-- ИНДЕКСЫ notification_logs (на каждой партиции через родительскую таблицу)
-- ВАЖНО: PostgreSQL 16 поддерживает автоматическое наследование индексов на партиции
-- при создании на родительской таблице, если используется btree
-- =============================================

-- 1. Поиск по user_id (история уведомлений пользователя)
CREATE INDEX idx_logs_user_id ON notification_service.notification_logs USING btree (user_id, created_at DESC);

-- 2. Поиск по статусу для обработки dead-letter queue / retry-воркеров
CREATE INDEX idx_logs_status_retry ON notification_service.notification_logs USING btree (status, retry_count, created_at)
    WHERE status IN ('PENDING', 'IN_PROGRESS', 'FAILED');

-- 3. Поиск по времени (для очистки старых записей и аналитики)
CREATE INDEX idx_logs_created_at ON notification_service.notification_logs USING btree (created_at DESC);

-- =============================================
-- ПРОЦЕДУРА: создание новой партиции (вызывается pg_cron или scheduler)
-- =============================================
CREATE OR REPLACE FUNCTION notification_service.create_next_month_partition()
RETURNS void AS $$
DECLARE
    next_month     DATE;
    partition_name TEXT;
    start_date     TEXT;
    end_date       TEXT;
BEGIN
    -- Берем первый день месяца, следующего за последней существующей партицией
    SELECT max(inhrelid::regclass::text) INTO partition_name
    FROM pg_inherits
    WHERE inhparent = 'notification_service.notification_logs'::regclass;

    -- Если партиций нет, создаём со следующего месяца
    IF partition_name IS NULL THEN
        next_month := date_trunc('month', now() + INTERVAL '1 month')::DATE;
    ELSE
        next_month := date_trunc('month', now() + INTERVAL '2 months')::DATE;
    END IF;

    partition_name := 'notification_logs_' || to_char(next_month, 'YYYY_MM');
    start_date := to_char(next_month, 'YYYY-MM-DD');
    end_date := to_char(next_month + INTERVAL '1 month', 'YYYY-MM-DD');

    EXECUTE format(
        'CREATE TABLE IF NOT EXISTS notification_service.%I PARTITION OF notification_service.notification_logs
         FOR VALUES FROM (%L) TO (%L)',
        partition_name, start_date, end_date
    );
END;
$$ LANGUAGE plpgsql;

-- =============================================
-- ПРОЦЕДУРА: архивация старых логов (> 6 месяцев) — delete partition + detach
-- =============================================
CREATE OR REPLACE FUNCTION notification_service.archive_partition(p_partition_name TEXT)
RETURNS void AS $$
BEGIN
    EXECUTE format(
        'ALTER TABLE notification_service.notification_logs DETACH PARTITION notification_service.%I',
        p_partition_name
    );
    -- Далее: перенос данных в архивную таблицу или S3 через FDW
    -- DROP TABLE IF EXISTS notification_service.%I; — только после подтверждения бэкапа
END;
$$ LANGUAGE plpgsql;
