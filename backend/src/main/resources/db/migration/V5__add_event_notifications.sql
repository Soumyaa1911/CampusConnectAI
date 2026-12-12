ALTER TABLE email_notifications MODIFY found_item_id BIGINT NULL;
ALTER TABLE email_notifications ADD COLUMN event_id BIGINT;
ALTER TABLE email_notifications ADD COLUMN event_title VARCHAR(150);
ALTER TABLE email_notifications ADD COLUMN event_date DATE;
ALTER TABLE events ADD COLUMN notification_version INT NOT NULL DEFAULT 0;
