ALTER TABLE reminders
    ADD COLUMN type VARCHAR(20) NOT NULL DEFAULT 'EVENT',
    ADD CONSTRAINT ck_reminders_type CHECK (type IN ('EVENT', 'SETTLEMENT')),
    ADD CONSTRAINT uk_reminders_event_type UNIQUE (event_id, type);

ALTER TABLE reminders DROP INDEX uk_reminders_event_id;

ALTER TABLE reminders
    DROP CHECK ck_reminders_dispatch_result,
    ADD CONSTRAINT ck_reminders_dispatch_result
        CHECK (dispatch_result IN ('PROCESSED', 'NO_TARGETS', 'EVENT_STARTED', 'EVENT_EXPIRED'));

ALTER TABLE reminder_deliveries
    DROP CHECK ck_deliveries_failure_code,
    ADD CONSTRAINT ck_deliveries_failure_code
        CHECK (failure_code IN ('SEND_FAILED', 'EVENT_STARTED', 'LEASE_EXPIRED', 'EVENT_EXPIRED'));
