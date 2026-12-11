CREATE TABLE auth_rate_limit_mutex (
    id SMALLINT PRIMARY KEY CHECK (id = 1),
    active_entries INTEGER NOT NULL DEFAULT 0 CHECK (active_entries >= 0)
);

INSERT INTO auth_rate_limit_mutex (id, active_entries) VALUES (1, 0);

CREATE TABLE auth_rate_limit_state (
    scope VARCHAR(24) NOT NULL,
    subject_hash CHAR(64) NOT NULL,
    window_started_at TIMESTAMP WITH TIME ZONE NOT NULL,
    attempt_count INTEGER NOT NULL CHECK (attempt_count > 0),
    blocked_until TIMESTAMP WITH TIME ZONE,
    expires_at TIMESTAMP WITH TIME ZONE NOT NULL,
    PRIMARY KEY (scope, subject_hash),
    CONSTRAINT ck_auth_rate_limit_scope CHECK (
        scope IN ('LOGIN_ACCOUNT', 'LOGIN_IP', 'SIGNUP_IP')
    )
);

CREATE INDEX idx_auth_rate_limit_expiration
    ON auth_rate_limit_state (expires_at);