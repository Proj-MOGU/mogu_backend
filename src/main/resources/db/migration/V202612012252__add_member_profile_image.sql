ALTER TABLE member_profile ADD COLUMN profile_image_key VARCHAR(200);
ALTER TABLE member_profile ADD CONSTRAINT uk_member_profile_profile_image_key UNIQUE (profile_image_key);

CREATE TABLE member_profile_image_cleanup (
    object_key VARCHAR(200) PRIMARY KEY,
    member_id UUID NOT NULL,
    purpose VARCHAR(10) NOT NULL CHECK (purpose IN ('UPLOAD', 'DELETE')),
    confirm_until TIMESTAMPTZ,
    delete_after TIMESTAMPTZ NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    CHECK ((purpose = 'UPLOAD') = (confirm_until IS NOT NULL))
);

CREATE INDEX idx_member_profile_image_cleanup_delete_after ON member_profile_image_cleanup (delete_after);
CREATE INDEX idx_member_profile_image_cleanup_member_id ON member_profile_image_cleanup (member_id);
