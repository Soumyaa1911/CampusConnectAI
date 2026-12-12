ALTER TABLE lost_complaints RENAME TO lost_reports;
ALTER TABLE expired_complaints RENAME TO expired_reports;
ALTER TABLE found_items RENAME COLUMN complaint_id TO report_id;
ALTER TABLE email_notifications RENAME COLUMN complaint_id TO report_id;
