-- Schema PostgreSQL standalone do backend One (Sprints 1 a 5)
-- Compatível com PostgreSQL puro e com upgrade automático de colunas PostGIS quando a extensão estiver instalada.

CREATE TABLE IF NOT EXISTS users (
    id uuid PRIMARY KEY,
    email text NOT NULL UNIQUE,
    password_hash text NOT NULL,
    created_at timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS refresh_tokens (
    token_hash text PRIMARY KEY,
    user_id uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    expires_at timestamptz NOT NULL,
    revoked_at timestamptz,
    created_at timestamptz NOT NULL DEFAULT now()
);

CREATE INDEX IF NOT EXISTS refresh_tokens_user_idx ON refresh_tokens (user_id);

CREATE TABLE IF NOT EXISTS characters (
    id uuid PRIMARY KEY,
    user_id uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    client_id uuid NOT NULL,
    name text NOT NULL CHECK (char_length(btrim(name)) BETWEEN 1 AND 20),
    race_key text NOT NULL CHECK (race_key IN ('anao', 'elfo', 'orc', 'humano')),
    gender_key text NOT NULL DEFAULT 'masculino' CHECK (gender_key IN ('masculino', 'feminino')),
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT characters_user_id_unique UNIQUE (user_id),
    CONSTRAINT characters_user_client_unique UNIQUE (user_id, client_id)
);

ALTER TABLE characters
    ADD COLUMN IF NOT EXISTS gender_key text NOT NULL DEFAULT 'masculino'
    CHECK (gender_key IN ('masculino', 'feminino'));

CREATE TABLE IF NOT EXISTS activities (
    id uuid PRIMARY KEY,
    user_id uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    character_id uuid REFERENCES characters(id) ON DELETE SET NULL,
    client_id uuid NOT NULL,
    activity_type text NOT NULL CHECK (activity_type IN ('running', 'cycling')),
    status text NOT NULL CHECK (status IN ('completed')),
    started_at timestamptz NOT NULL,
    ended_at timestamptz NOT NULL,
    active_duration_ms bigint NOT NULL CHECK (active_duration_ms >= 0),
    total_distance_m double precision NOT NULL CHECK (total_distance_m >= 0),
    average_speed_mps double precision CHECK (average_speed_mps IS NULL OR average_speed_mps >= 0),
    max_speed_mps double precision CHECK (max_speed_mps IS NULL OR max_speed_mps >= 0),
    average_pace_sec_per_km double precision CHECK (average_pace_sec_per_km IS NULL OR average_pace_sec_per_km > 0),
    valid_point_count integer NOT NULL DEFAULT 0 CHECK (valid_point_count >= 0),
    route_wkt text,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT activities_user_client_unique UNIQUE (user_id, client_id)
);

CREATE INDEX IF NOT EXISTS activities_user_updated_idx ON activities (user_id, updated_at DESC);
CREATE INDEX IF NOT EXISTS activities_character_id_idx ON activities (character_id);

CREATE TABLE IF NOT EXISTS activity_track_points (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    activity_id uuid NOT NULL REFERENCES activities(id) ON DELETE CASCADE,
    user_id uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    point_index integer NOT NULL CHECK (point_index >= 0),
    segment_index integer NOT NULL CHECK (segment_index >= 0),
    latitude double precision NOT NULL CHECK (latitude BETWEEN -90 AND 90),
    longitude double precision NOT NULL CHECK (longitude BETWEEN -180 AND 180),
    recorded_at timestamptz NOT NULL,
    accuracy_m real NOT NULL CHECK (accuracy_m >= 0),
    speed_mps real CHECK (speed_mps IS NULL OR speed_mps >= 0),
    CONSTRAINT activity_track_points_activity_point_unique UNIQUE (activity_id, point_index)
);

CREATE INDEX IF NOT EXISTS activity_track_points_user_idx ON activity_track_points (user_id);
CREATE INDEX IF NOT EXISTS activity_track_points_activity_recorded_idx ON activity_track_points (activity_id, recorded_at ASC);

CREATE TABLE IF NOT EXISTS progression_config (
    id smallint PRIMARY KEY DEFAULT 1 CHECK (id = 1),
    effective_at timestamptz NOT NULL DEFAULT now()
);

INSERT INTO progression_config (id, effective_at)
VALUES (1, now())
ON CONFLICT (id) DO NOTHING;

CREATE TABLE IF NOT EXISTS character_progression (
    user_id uuid PRIMARY KEY REFERENCES users(id) ON DELETE CASCADE,
    total_xp integer NOT NULL DEFAULT 0 CHECK (total_xp >= 0),
    level integer NOT NULL DEFAULT 1 CHECK (level >= 1),
    updated_at timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS xp_ledger (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    user_id uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    source_type text NOT NULL CHECK (source_type IN ('activity', 'quest', 'achievement')),
    source_id text NOT NULL,
    xp_amount integer NOT NULL CHECK (xp_amount >= 0),
    reason_code text NOT NULL,
    activity_day date,
    created_at timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT xp_ledger_user_source_unique UNIQUE (user_id, source_type, source_id)
);

CREATE INDEX IF NOT EXISTS xp_ledger_user_day_idx ON xp_ledger (user_id, source_type, activity_day);

CREATE TABLE IF NOT EXISTS quest_catalog (
    code text PRIMARY KEY,
    title text NOT NULL,
    description text NOT NULL,
    target_value integer NOT NULL CHECK (target_value > 0),
    reward_xp integer NOT NULL CHECK (reward_xp >= 0),
    unit_label text NOT NULL,
    sort_order integer NOT NULL DEFAULT 0
);

INSERT INTO quest_catalog (code, title, description, target_value, reward_xp, unit_label, sort_order) VALUES
    ('weekly_3_days', 'Passos Constantes', 'Conclua 3 atividades elegíveis em dias diferentes na semana.', 3, 60, 'dias', 1),
    ('weekly_distance', 'Estrada do Viajante', 'Acumule 5 km de corrida ou 15 km de ciclismo na semana.', 100, 50, '%', 2),
    ('weekly_active_minutes', 'Tempo em Marcha', 'Acumule 60 minutos ativos na semana.', 60, 50, 'min', 3)
ON CONFLICT (code) DO NOTHING;

CREATE TABLE IF NOT EXISTS user_quests (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    user_id uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    quest_code text NOT NULL REFERENCES quest_catalog(code) ON DELETE CASCADE,
    week_start date NOT NULL,
    progress_value integer NOT NULL DEFAULT 0 CHECK (progress_value >= 0),
    target_value integer NOT NULL CHECK (target_value > 0),
    completed_at timestamptz,
    updated_at timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT user_quests_unique UNIQUE (user_id, quest_code, week_start)
);

CREATE INDEX IF NOT EXISTS user_quests_user_week_idx ON user_quests (user_id, week_start DESC);

CREATE TABLE IF NOT EXISTS achievement_catalog (
    code text PRIMARY KEY,
    title text NOT NULL,
    description text NOT NULL,
    reward_xp integer NOT NULL CHECK (reward_xp >= 0),
    sort_order integer NOT NULL DEFAULT 0
);

INSERT INTO achievement_catalog (code, title, description, reward_xp, sort_order) VALUES
    ('first_run', 'Primeira Corrida', 'Conclua sua primeira corrida elegível.', 30, 1),
    ('first_ride', 'Primeira Pedalada', 'Conclua sua primeira pedalada elegível.', 30, 2),
    ('versatile_explorer', 'Explorador Versátil', 'Conclua ao menos 1 corrida e 1 pedalada elegíveis.', 40, 3),
    ('steady_rhythm', 'Ritmo Firme', 'Conclua sua primeira missão semanal.', 40, 4),
    ('ten_leagues', 'Marco das 10 Léguas', 'Acumule 50 km totais válidos em atividades.', 75, 5)
ON CONFLICT (code) DO NOTHING;

CREATE TABLE IF NOT EXISTS user_achievements (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    user_id uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    achievement_code text NOT NULL REFERENCES achievement_catalog(code) ON DELETE CASCADE,
    unlocked_at timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT user_achievements_unique UNIQUE (user_id, achievement_code)
);

CREATE INDEX IF NOT EXISTS user_achievements_user_idx ON user_achievements (user_id);

-- Habilita colunas geoespaciais PostGIS automaticamente se a extensão estiver disponível neste PostgreSQL
DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM pg_available_extensions WHERE name = 'postgis') THEN
        CREATE EXTENSION IF NOT EXISTS postgis;
        ALTER TABLE activities ADD COLUMN IF NOT EXISTS route_geom geography(MultiLineString, 4326);
        CREATE INDEX IF NOT EXISTS activities_route_geom_gix ON activities USING GIST (route_geom);
    END IF;
END
$$;
