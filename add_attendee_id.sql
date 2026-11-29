-- Run once on an existing event_db database if registrations lacks attendee_id.
ALTER TABLE event_db.registrations
    ADD COLUMN attendee_id VARCHAR(50) AFTER registration_id;
