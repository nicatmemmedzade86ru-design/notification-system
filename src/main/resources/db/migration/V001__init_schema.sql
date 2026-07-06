-- =============================================
-- Flyway Migration V001: Initial Schema
-- =============================================

CREATE SCHEMA IF NOT EXISTS notification_service;
SET search_path TO notification_service;

CREATE TABLE notification_service.users (
    id              UUID        PRIMARY KEY DEFAULT gen_random_uuid(),
    email           VARCHAR(255) NOT NULL,
    phone_number    VARCHAR(20),
    enabled         BOOLEAN     NOT NULL DEFAULT true,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT now(),

    CONSTRAINT uq_users_email UNIQUE (email),
    CONSTRAINT chk_users_email CHECK (email ~* '^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}$'),
    CONSTRAINT chk_users_phone CHECK (phone_number IS NULL OR phone_number ~ '^\+?[1-9]\d{6,14}$')
);

CREATE INDEX idx_users_email ON notification_service.users (email);

CREATE TABLE notification_service.notification_templates (
    id              UUID        PRIMARY KEY DEFAULT gen_random_uuid(),
    code            VARCHAR(64) NOT NULL,
    title           VARCHAR(255),
    body_template   TEXT        NOT NULL,
    channel         VARCHAR(16) NOT NULL DEFAULT 'EMAIL',
    active          BOOLEAN     NOT NULL DEFAULT true,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT now(),

    CONSTRAINT uq_templates_code_channel UNIQUE (code, channel),
    CONSTRAINT chk_templates_channel CHECK (channel IN ('EMAIL', 'SMS', 'PUSH')),
    CONSTRAINT chk_templates_code_uppercase CHECK (code = upper(code))
);

CREATE INDEX idx_templates_lookup ON notification_service.notification_templates (code, channel)
    INCLUDE (body_template, active);

CREATE TABLE notification_service.notification_logs (
    id                UUID        PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id           UUID        NOT NULL,
    template_id       UUID        NOT NULL,
    template_code     VARCHAR(64) NOT NULL,
    channel           VARCHAR(16) NOT NULL,
    status            VARCHAR(16) NOT NULL DEFAULT 'PENDING',
    error_message     TEXT,
    provider_response TEXT,
    retry_count       INTEGER     NOT NULL DEFAULT 0,
    priority          INTEGER     NOT NULL DEFAULT 5,
    created_at        TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at        TIMESTAMPTZ NOT NULL DEFAULT now(),

    CONSTRAINT fk_logs_user FOREIGN KEY (user_id) REFERENCES notification_service.users(id) ON DELETE CASCADE,
    CONSTRAINT fk_logs_template FOREIGN KEY (template_id) REFERENCES notification_service.notification_templates(id),
    CONSTRAINT chk_logs_status CHECK (status IN ('PENDING', 'IN_PROGRESS', 'SENT', 'FAILED')),
    CONSTRAINT chk_logs_retry CHECK (retry_count >= 0 AND retry_count <= 10),
    CONSTRAINT chk_logs_channel CHECK (channel IN ('EMAIL', 'SMS', 'PUSH'))
);

CREATE INDEX idx_logs_user_id ON notification_service.notification_logs (user_id, created_at DESC);
CREATE INDEX idx_logs_status_retry ON notification_service.notification_logs (status, retry_count, created_at)
    WHERE status IN ('PENDING', 'IN_PROGRESS', 'FAILED');
CREATE INDEX idx_logs_created_at ON notification_service.notification_logs (created_at DESC);
