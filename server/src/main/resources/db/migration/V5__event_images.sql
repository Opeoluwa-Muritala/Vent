CREATE TABLE event_images (
    event_id UUID NOT NULL REFERENCES events(id) ON DELETE CASCADE,
    subject VARCHAR(36) NOT NULL,
    object_key VARCHAR(300) NOT NULL,
    PRIMARY KEY (event_id, subject)
);
