CREATE TABLE user_session (
    id UUID PRIMARY KEY,
    token_hash VARCHAR(64) NOT NULL UNIQUE,
    created_at TIMESTAMPTZ NOT NULL,
    last_seen_at TIMESTAMPTZ NOT NULL
);

CREATE TABLE trip_room (
    id UUID PRIMARY KEY,
    code VARCHAR(8) NOT NULL UNIQUE,
    name VARCHAR(120) NOT NULL,
    start_date DATE NOT NULL,
    end_date DATE NOT NULL,
    budget INTEGER NOT NULL,
    status VARCHAR(20) NOT NULL,
    created_by_session_id UUID NOT NULL,
    vote_round INTEGER NOT NULL DEFAULT 1,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT ck_room_dates CHECK (end_date >= start_date),
    CONSTRAINT ck_room_budget CHECK (budget >= 0)
);

CREATE TABLE trip_member (
    id UUID PRIMARY KEY,
    room_id UUID NOT NULL REFERENCES trip_room(id) ON DELETE CASCADE,
    session_id UUID NOT NULL REFERENCES user_session(id) ON DELETE CASCADE,
    display_name VARCHAR(40) NOT NULL,
    departure_city VARCHAR(80) NOT NULL,
    color VARCHAR(16) NOT NULL,
    role VARCHAR(20) NOT NULL,
    joined_at TIMESTAMPTZ NOT NULL,
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT uk_member_room_session UNIQUE (room_id, session_id)
);

CREATE INDEX idx_trip_member_session ON trip_member(session_id);

CREATE TABLE member_preference (
    id UUID PRIMARY KEY,
    member_id UUID NOT NULL UNIQUE REFERENCES trip_member(id) ON DELETE CASCADE,
    pace VARCHAR(20) NOT NULL,
    interests_json TEXT NOT NULL,
    completed BOOLEAN NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    version BIGINT NOT NULL DEFAULT 0
);

CREATE TABLE province (
    id UUID PRIMARY KEY,
    adcode VARCHAR(12) NOT NULL UNIQUE,
    name VARCHAR(40) NOT NULL,
    short_name VARCHAR(20) NOT NULL,
    sort_order INTEGER NOT NULL
);

CREATE TABLE city (
    id UUID PRIMARY KEY,
    province_id UUID NOT NULL REFERENCES province(id),
    adcode VARCHAR(12) NOT NULL UNIQUE,
    name VARCHAR(60) NOT NULL,
    description TEXT,
    image_url VARCHAR(1000),
    recommended_seasons VARCHAR(100),
    longitude NUMERIC(11, 7),
    latitude NUMERIC(10, 7),
    updated_at TIMESTAMPTZ NOT NULL,
    version BIGINT NOT NULL DEFAULT 0
);

CREATE INDEX idx_city_province ON city(province_id);
CREATE INDEX idx_city_name ON city(name);

CREATE TABLE place (
    id UUID PRIMARY KEY,
    city_id UUID NOT NULL REFERENCES city(id),
    provider VARCHAR(30) NOT NULL,
    provider_place_id VARCHAR(120) NOT NULL,
    name VARCHAR(160) NOT NULL,
    category VARCHAR(30) NOT NULL,
    address VARCHAR(500),
    longitude NUMERIC(11, 7),
    latitude NUMERIC(10, 7),
    summary TEXT,
    business_hours VARCHAR(500),
    ticket_price NUMERIC(10, 2),
    rating NUMERIC(3, 2),
    status VARCHAR(30) NOT NULL,
    source VARCHAR(40) NOT NULL,
    source_url VARCHAR(1000),
    fetched_at TIMESTAMPTZ NOT NULL,
    expires_at TIMESTAMPTZ NOT NULL,
    confidence NUMERIC(4, 3) NOT NULL,
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT uk_place_provider_id UNIQUE (provider, provider_place_id)
);

CREATE INDEX idx_place_city_category ON place(city_id, category);
CREATE INDEX idx_place_status ON place(status);
CREATE INDEX idx_place_expires_at ON place(expires_at);

CREATE TABLE place_photo (
    id UUID PRIMARY KEY,
    place_id UUID NOT NULL REFERENCES place(id) ON DELETE CASCADE,
    url VARCHAR(1000) NOT NULL,
    source VARCHAR(40) NOT NULL,
    sort_order INTEGER NOT NULL
);

CREATE INDEX idx_place_photo_place ON place_photo(place_id, sort_order);

CREATE TABLE place_source_snapshot (
    id UUID PRIMARY KEY,
    place_id UUID NOT NULL REFERENCES place(id) ON DELETE CASCADE,
    provider VARCHAR(40) NOT NULL,
    raw_payload JSONB NOT NULL,
    fetched_at TIMESTAMPTZ NOT NULL
);

CREATE INDEX idx_place_snapshot_place ON place_source_snapshot(place_id, fetched_at DESC);

CREATE TABLE place_content_revision (
    id UUID PRIMARY KEY,
    place_id UUID NOT NULL REFERENCES place(id) ON DELETE CASCADE,
    author_type VARCHAR(30) NOT NULL,
    status VARCHAR(30) NOT NULL,
    content_json JSONB NOT NULL,
    source_refs_json JSONB,
    created_at TIMESTAMPTZ NOT NULL
);

CREATE INDEX idx_place_revision_place ON place_content_revision(place_id, created_at DESC);

CREATE TABLE trusted_domain (
    id UUID PRIMARY KEY,
    domain VARCHAR(255) NOT NULL UNIQUE,
    city_id UUID REFERENCES city(id),
    enabled BOOLEAN NOT NULL,
    created_at TIMESTAMPTZ NOT NULL
);

CREATE TABLE destination_vote (
    id UUID PRIMARY KEY,
    room_id UUID NOT NULL REFERENCES trip_room(id) ON DELETE CASCADE,
    member_id UUID NOT NULL REFERENCES trip_member(id) ON DELETE CASCADE,
    city_id UUID NOT NULL REFERENCES city(id),
    vote_round INTEGER NOT NULL,
    preference VARCHAR(20) NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT uk_vote_round_member_city
        UNIQUE (room_id, member_id, city_id, vote_round)
);

CREATE INDEX idx_vote_room_round ON destination_vote(room_id, vote_round);

CREATE TABLE vote_submission (
    id UUID PRIMARY KEY,
    room_id UUID NOT NULL REFERENCES trip_room(id) ON DELETE CASCADE,
    member_id UUID NOT NULL REFERENCES trip_member(id) ON DELETE CASCADE,
    vote_round INTEGER NOT NULL,
    submitted_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT uk_submission_round_member UNIQUE (room_id, member_id, vote_round)
);

CREATE INDEX idx_vote_submission_room_round ON vote_submission(room_id, vote_round);

CREATE TABLE match_result (
    id UUID PRIMARY KEY,
    room_id UUID NOT NULL REFERENCES trip_room(id) ON DELETE CASCADE,
    vote_round INTEGER NOT NULL,
    ranked_json JSONB NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT uk_match_room_round UNIQUE (room_id, vote_round)
);

CREATE TABLE itinerary_version (
    id UUID PRIMARY KEY,
    room_id UUID NOT NULL REFERENCES trip_room(id) ON DELETE CASCADE,
    city_id UUID NOT NULL REFERENCES city(id),
    status VARCHAR(20) NOT NULL,
    summary TEXT,
    assumptions_json TEXT NOT NULL,
    risks_json TEXT NOT NULL,
    created_by VARCHAR(30) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    version BIGINT NOT NULL DEFAULT 0
);

CREATE INDEX idx_itinerary_room_created ON itinerary_version(room_id, created_at DESC);
CREATE UNIQUE INDEX uk_itinerary_one_active
    ON itinerary_version(room_id) WHERE status = 'ACTIVE';

CREATE TABLE itinerary_day (
    id UUID PRIMARY KEY,
    itinerary_id UUID NOT NULL REFERENCES itinerary_version(id) ON DELETE CASCADE,
    day_number INTEGER NOT NULL,
    date DATE NOT NULL,
    theme VARCHAR(160),
    estimated_cost NUMERIC(12, 2),
    rainy_day_alternative TEXT,
    CONSTRAINT uk_itinerary_day_number UNIQUE (itinerary_id, day_number)
);

CREATE TABLE itinerary_item (
    id UUID PRIMARY KEY,
    day_id UUID NOT NULL REFERENCES itinerary_day(id) ON DELETE CASCADE,
    place_id UUID NOT NULL REFERENCES place(id),
    start_time TIME NOT NULL,
    end_time TIME NOT NULL,
    suggested_duration_minutes INTEGER,
    transport_mode VARCHAR(80),
    travel_minutes INTEGER,
    estimated_cost NUMERIC(10, 2),
    reason TEXT,
    citations_json TEXT NOT NULL,
    risks_json TEXT NOT NULL,
    sort_order INTEGER NOT NULL,
    CONSTRAINT ck_itinerary_item_time CHECK (end_time > start_time)
);

CREATE INDEX idx_itinerary_item_day ON itinerary_item(day_id, sort_order);

CREATE TABLE ai_run (
    id UUID PRIMARY KEY,
    room_id UUID NOT NULL REFERENCES trip_room(id) ON DELETE CASCADE,
    member_id UUID NOT NULL REFERENCES trip_member(id) ON DELETE CASCADE,
    type VARCHAR(40) NOT NULL,
    status VARCHAR(20) NOT NULL,
    provider VARCHAR(40) NOT NULL,
    model VARCHAR(120),
    provider_request_id VARCHAR(160),
    progress INTEGER NOT NULL,
    message VARCHAR(500),
    error TEXT,
    itinerary_id UUID REFERENCES itinerary_version(id),
    input_tokens INTEGER,
    output_tokens INTEGER,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    started_at TIMESTAMPTZ,
    completed_at TIMESTAMPTZ,
    version BIGINT NOT NULL DEFAULT 0
);

CREATE INDEX idx_ai_run_room_created ON ai_run(room_id, created_at DESC);
CREATE INDEX idx_ai_run_status ON ai_run(status);

CREATE TABLE sync_job (
    id UUID PRIMARY KEY,
    type VARCHAR(60) NOT NULL,
    status VARCHAR(30) NOT NULL,
    payload_json TEXT NOT NULL,
    attempts INTEGER NOT NULL,
    max_attempts INTEGER NOT NULL,
    next_attempt_at TIMESTAMPTZ,
    last_error TEXT,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    version BIGINT NOT NULL DEFAULT 0
);

CREATE INDEX idx_sync_job_status_next_attempt ON sync_job(status, next_attempt_at);

CREATE TABLE admin_user (
    id UUID PRIMARY KEY,
    username VARCHAR(80) NOT NULL UNIQUE,
    password_hash VARCHAR(255) NOT NULL,
    role VARCHAR(20) NOT NULL,
    active BOOLEAN NOT NULL,
    created_at TIMESTAMPTZ NOT NULL
);

CREATE TABLE audit_log (
    id UUID PRIMARY KEY,
    actor_username VARCHAR(80) NOT NULL,
    action VARCHAR(80) NOT NULL,
    target_type VARCHAR(80) NOT NULL,
    target_id VARCHAR(160),
    details_json TEXT,
    created_at TIMESTAMPTZ NOT NULL
);

CREATE INDEX idx_audit_log_created ON audit_log(created_at DESC);
