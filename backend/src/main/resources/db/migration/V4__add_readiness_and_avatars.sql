CREATE TABLE trip_readiness (
    id UUID PRIMARY KEY,
    room_id UUID NOT NULL UNIQUE REFERENCES trip_room(id) ON DELETE CASCADE,
    revision BIGINT NOT NULL DEFAULT 0,
    planning_input_version BIGINT NOT NULL DEFAULT 0,
    facts_hash VARCHAR(64) NOT NULL,
    final_destination_city_id UUID REFERENCES city(id),
    final_destination_match_round INTEGER,
    final_destination_fingerprint VARCHAR(128),
    approved_itinerary_id UUID REFERENCES itinerary_version(id) ON DELETE SET NULL,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    version BIGINT NOT NULL DEFAULT 0
);

CREATE INDEX idx_trip_readiness_final_destination
    ON trip_readiness(final_destination_city_id);

INSERT INTO trip_readiness (
    id,
    room_id,
    revision,
    planning_input_version,
    facts_hash,
    final_destination_city_id,
    final_destination_match_round,
    final_destination_fingerprint,
    approved_itinerary_id,
    created_at,
    updated_at,
    version
)
SELECT
    itinerary.room_id,
    itinerary.room_id,
    0,
    0,
    repeat('0', 64),
    itinerary.city_id,
    NULL,
    'legacy-active-itinerary',
    itinerary.id,
    itinerary.created_at,
    itinerary.updated_at,
    0
FROM itinerary_version itinerary
WHERE itinerary.status = 'ACTIVE'
ON CONFLICT (room_id) DO NOTHING;

CREATE TABLE readiness_profile (
    id UUID PRIMARY KEY,
    readiness_id UUID NOT NULL REFERENCES trip_readiness(id) ON DELETE CASCADE,
    member_id UUID NOT NULL REFERENCES trip_member(id) ON DELETE CASCADE,
    constraints_json JSONB NOT NULL DEFAULT '{}'::jsonb,
    updated_by_member_id UUID NOT NULL REFERENCES trip_member(id),
    updated_at TIMESTAMPTZ NOT NULL,
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT uk_readiness_profile_member UNIQUE (readiness_id, member_id)
);

CREATE INDEX idx_readiness_profile_readiness
    ON readiness_profile(readiness_id);

CREATE TABLE readiness_anchor (
    id UUID PRIMARY KEY,
    readiness_id UUID NOT NULL REFERENCES trip_readiness(id) ON DELETE CASCADE,
    kind VARCHAR(24) NOT NULL,
    status VARCHAR(24) NOT NULL,
    title VARCHAR(160) NOT NULL,
    starts_at TIMESTAMPTZ,
    ends_at TIMESTAMPTZ,
    location VARCHAR(240),
    booking_reference VARCHAR(160),
    remind_at TIMESTAMPTZ,
    notes VARCHAR(2000),
    details_json JSONB NOT NULL DEFAULT '{}'::jsonb,
    source VARCHAR(24) NOT NULL,
    created_by_member_id UUID NOT NULL REFERENCES trip_member(id),
    updated_by_member_id UUID NOT NULL REFERENCES trip_member(id),
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT ck_readiness_anchor_kind
        CHECK (kind IN ('TRANSPORT', 'LODGING', 'RESERVATION', 'OTHER')),
    CONSTRAINT ck_readiness_anchor_status
        CHECK (status IN ('PLANNED', 'CONFIRMED', 'CANCELLED')),
    CONSTRAINT ck_readiness_anchor_times
        CHECK (ends_at IS NULL OR starts_at IS NULL OR ends_at >= starts_at)
);

CREATE INDEX idx_readiness_anchor_readiness_status
    ON readiness_anchor(readiness_id, status);

CREATE TABLE readiness_task (
    id UUID PRIMARY KEY,
    readiness_id UUID NOT NULL REFERENCES trip_readiness(id) ON DELETE CASCADE,
    title VARCHAR(160) NOT NULL,
    notes VARCHAR(2000),
    assignee_member_id UUID REFERENCES trip_member(id) ON DELETE SET NULL,
    due_at TIMESTAMPTZ,
    anchor_id UUID REFERENCES readiness_anchor(id) ON DELETE SET NULL,
    status VARCHAR(24) NOT NULL DEFAULT 'OPEN',
    completed_at TIMESTAMPTZ,
    sort_order INTEGER NOT NULL DEFAULT 0,
    deleted_at TIMESTAMPTZ,
    created_by_member_id UUID NOT NULL REFERENCES trip_member(id),
    updated_by_member_id UUID NOT NULL REFERENCES trip_member(id),
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT ck_readiness_task_status
        CHECK (status IN ('OPEN', 'IN_PROGRESS', 'DONE', 'WAIVED'))
);

CREATE INDEX idx_readiness_task_readiness_order
    ON readiness_task(readiness_id, sort_order);

CREATE INDEX idx_readiness_task_assignee
    ON readiness_task(assignee_member_id);

CREATE INDEX idx_readiness_task_anchor
    ON readiness_task(anchor_id);

CREATE TABLE readiness_confirmation (
    id UUID PRIMARY KEY,
    readiness_id UUID NOT NULL REFERENCES trip_readiness(id) ON DELETE CASCADE,
    member_id UUID NOT NULL REFERENCES trip_member(id) ON DELETE CASCADE,
    target_kind VARCHAR(24) NOT NULL,
    target_id VARCHAR(80) NOT NULL,
    target_revision BIGINT NOT NULL,
    target_fingerprint VARCHAR(128) NOT NULL,
    confirmed_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT uk_readiness_confirmation_member_kind
        UNIQUE (readiness_id, member_id, target_kind),
    CONSTRAINT ck_readiness_confirmation_kind
        CHECK (target_kind IN ('DESTINATION', 'ITINERARY'))
);

CREATE INDEX idx_readiness_confirmation_target
    ON readiness_confirmation(readiness_id, target_kind, target_id);

CREATE TABLE readiness_command (
    id UUID PRIMARY KEY,
    readiness_id UUID NOT NULL REFERENCES trip_readiness(id) ON DELETE CASCADE,
    command_id UUID NOT NULL,
    payload_hash VARCHAR(64) NOT NULL,
    result_revision BIGINT NOT NULL,
    transition VARCHAR(40) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT uk_readiness_command UNIQUE (readiness_id, command_id)
);

CREATE INDEX idx_readiness_command_created
    ON readiness_command(readiness_id, created_at DESC);

CREATE TABLE readiness_prefill (
    id UUID PRIMARY KEY,
    readiness_id UUID NOT NULL REFERENCES trip_readiness(id) ON DELETE CASCADE,
    member_id UUID NOT NULL REFERENCES trip_member(id) ON DELETE CASCADE,
    status VARCHAR(24) NOT NULL,
    preview_json JSONB,
    proof_hash VARCHAR(64),
    failure TEXT,
    expires_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT ck_readiness_prefill_status
        CHECK (status IN ('READY', 'ACCEPTED', 'FAILED', 'EXPIRED'))
);

CREATE INDEX idx_readiness_prefill_member_created
    ON readiness_prefill(readiness_id, member_id, created_at DESC);

CREATE TABLE readiness_audit (
    id UUID PRIMARY KEY,
    readiness_id UUID NOT NULL REFERENCES trip_readiness(id) ON DELETE CASCADE,
    actor_member_id UUID REFERENCES trip_member(id) ON DELETE SET NULL,
    action VARCHAR(80) NOT NULL,
    target_type VARCHAR(40),
    target_id VARCHAR(160),
    details_json JSONB NOT NULL DEFAULT '{}'::jsonb,
    created_at TIMESTAMPTZ NOT NULL
);

CREATE INDEX idx_readiness_audit_created
    ON readiness_audit(readiness_id, created_at DESC);

CREATE TABLE readiness_outbox (
    id UUID PRIMARY KEY,
    readiness_id UUID NOT NULL REFERENCES trip_readiness(id) ON DELETE CASCADE,
    event_type VARCHAR(80) NOT NULL,
    aggregate_revision BIGINT NOT NULL,
    payload_json JSONB NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    published_at TIMESTAMPTZ,
    attempts INTEGER NOT NULL DEFAULT 0
);

CREATE INDEX idx_readiness_outbox_pending
    ON readiness_outbox(published_at, created_at)
    WHERE published_at IS NULL;

CREATE TABLE member_avatar (
    asset_id UUID PRIMARY KEY,
    member_id UUID NOT NULL UNIQUE REFERENCES trip_member(id) ON DELETE CASCADE,
    object_key VARCHAR(500) NOT NULL,
    content_type VARCHAR(80) NOT NULL DEFAULT 'image/jpeg',
    byte_size BIGINT NOT NULL,
    width INTEGER NOT NULL DEFAULT 512,
    height INTEGER NOT NULL DEFAULT 512,
    checksum_sha256 VARCHAR(64) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT ck_member_avatar_size CHECK (byte_size > 0),
    CONSTRAINT ck_member_avatar_dimensions CHECK (width > 0 AND height > 0)
);

CREATE INDEX idx_member_avatar_updated
    ON member_avatar(updated_at DESC);

ALTER TABLE itinerary_version
    ADD COLUMN source_planning_input_version BIGINT,
    ADD COLUMN source_readiness_fingerprint VARCHAR(64),
    ADD COLUMN readiness_status VARCHAR(30) NOT NULL DEFAULT 'CURRENT';

CREATE INDEX idx_itinerary_room_readiness_status
    ON itinerary_version(room_id, readiness_status);
