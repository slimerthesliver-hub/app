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
    source_type text NOT NULL CHECK (source_type IN ('activity', 'quest', 'achievement', 'kingdom_dominion')),
    source_id text NOT NULL,
    xp_amount integer NOT NULL CHECK (xp_amount >= 0),
    reason_code text NOT NULL,
    activity_day date,
    created_at timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT xp_ledger_user_source_unique UNIQUE (user_id, source_type, source_id)
);

ALTER TABLE xp_ledger DROP CONSTRAINT IF EXISTS xp_ledger_source_type_check;
ALTER TABLE xp_ledger ADD CONSTRAINT xp_ledger_source_type_check
    CHECK (source_type IN ('activity', 'quest', 'achievement', 'kingdom_dominion'));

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

-- Sistema de Reinos (rotas competitivas, ranking Top 15 e domínio semanal com XP + gancho estético)
CREATE TABLE IF NOT EXISTS kingdoms (
    id uuid PRIMARY KEY,
    creator_user_id uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    source_activity_id uuid REFERENCES activities(id) ON DELETE SET NULL,
    name text NOT NULL CHECK (char_length(btrim(name)) BETWEEN 3 AND 40),
    description text NOT NULL DEFAULT '' CHECK (char_length(description) <= 160),
    activity_type text NOT NULL CHECK (activity_type IN ('running', 'cycling')),
    distance_m double precision NOT NULL CHECK (distance_m >= 300),
    start_lat double precision NOT NULL CHECK (start_lat BETWEEN -90 AND 90),
    start_lng double precision NOT NULL CHECK (start_lng BETWEEN -180 AND 180),
    end_lat double precision NOT NULL CHECK (end_lat BETWEEN -90 AND 90),
    end_lng double precision NOT NULL CHECK (end_lng BETWEEN -180 AND 180),
    master_user_id uuid REFERENCES users(id) ON DELETE SET NULL,
    master_best_time_ms bigint CHECK (master_best_time_ms IS NULL OR master_best_time_ms > 0),
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT kingdoms_creator_source_unique UNIQUE (creator_user_id, source_activity_id)
);

CREATE INDEX IF NOT EXISTS kingdoms_type_created_idx ON kingdoms (activity_type, created_at DESC);
CREATE INDEX IF NOT EXISTS kingdoms_master_idx ON kingdoms (master_user_id);

CREATE TABLE IF NOT EXISTS kingdom_route_points (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    kingdom_id uuid NOT NULL REFERENCES kingdoms(id) ON DELETE CASCADE,
    point_index integer NOT NULL CHECK (point_index >= 0),
    latitude double precision NOT NULL CHECK (latitude BETWEEN -90 AND 90),
    longitude double precision NOT NULL CHECK (longitude BETWEEN -180 AND 180),
    CONSTRAINT kingdom_route_points_unique UNIQUE (kingdom_id, point_index)
);

CREATE TABLE IF NOT EXISTS kingdom_attempts (
    kingdom_id uuid NOT NULL REFERENCES kingdoms(id) ON DELETE CASCADE,
    user_id uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    best_activity_id uuid REFERENCES activities(id) ON DELETE SET NULL,
    best_time_ms bigint NOT NULL CHECK (best_time_ms > 0),
    average_speed_mps double precision NOT NULL CHECK (average_speed_mps >= 0),
    achieved_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    PRIMARY KEY (kingdom_id, user_id)
);

CREATE INDEX IF NOT EXISTS kingdom_attempts_rank_idx ON kingdom_attempts (kingdom_id, best_time_ms ASC, achieved_at ASC);

CREATE TABLE IF NOT EXISTS kingdom_weekly_tributes (
    id uuid PRIMARY KEY,
    user_id uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    kingdom_id uuid NOT NULL REFERENCES kingdoms(id) ON DELETE CASCADE,
    kingdom_name text NOT NULL,
    week_start date NOT NULL,
    xp_awarded integer NOT NULL CHECK (xp_awarded >= 0),
    cosmetic_reward_code text,
    awarded_at timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT kingdom_weekly_tributes_unique UNIQUE (user_id, kingdom_id, week_start)
);

CREATE INDEX IF NOT EXISTS kingdom_weekly_tributes_user_week_idx ON kingdom_weekly_tributes (user_id, week_start DESC);

-- Sistema de Avatar e Cosméticos (100% estéticos; catálogo pronto para futura vinculação com missões/reinos)
CREATE TABLE IF NOT EXISTS cosmetic_catalog (
    code text PRIMARY KEY,
    slot text NOT NULL CHECK (slot IN ('road_bike', 'helmet', 'jersey', 'aura', 'frame', 'title')),
    name text NOT NULL,
    description text NOT NULL,
    rarity text NOT NULL DEFAULT 'starter',
    unlock_source text NOT NULL DEFAULT 'free_test',
    sort_order integer NOT NULL DEFAULT 0
);

INSERT INTO cosmetic_catalog (code, slot, name, description, rarity, unlock_source, sort_order) VALUES
    ('bike_alvorada_marfim', 'road_bike', 'Alvorada de Marfim', 'Quadro aero em carbono marfim com filigrana dourada élfica.', 'starter', 'free_test', 1),
    ('bike_obsidiana_forja', 'road_bike', 'Forja de Obsidiana', 'Carbono fosco preto e ouro forjado com runas anãs no garfo.', 'rare', 'free_test', 2),
    ('bike_esmeralda_vento', 'road_bike', 'Vento de Esmeralda', 'Road bike ultraleve verde-esmeralda e prata das estradas da floresta.', 'rare', 'free_test', 3),
    ('bike_carmesim_tormenta', 'road_bike', 'Tormenta Carmesim', 'Geometria aero de sprint em carmesim real e bronze antigo.', 'epic', 'free_test', 4),
    ('helmet_aero_marfim', 'helmet', 'Aero Marfim', 'Capacete aerodinâmico leve com acabamento marfim e dourado.', 'starter', 'free_test', 1),
    ('helmet_elmo_obsidiana', 'helmet', 'Elmo de Obsidiana', 'Casco aero preto-fosco gravado com linhas geométricas da montanha.', 'rare', 'free_test', 2),
    ('helmet_diadema_elfica', 'helmet', 'Diadema Élfica', 'Adorno prateado sutil inspirado nos viajantes das terras do norte.', 'rare', 'free_test', 3),
    ('helmet_coroa_tormenta', 'helmet', 'Coroa da Tormenta', 'Capacete aero carmesim com emblema de asas douradas.', 'epic', 'free_test', 4),
    ('helmet_astral_celeste', 'helmet', 'Capacete Astral', 'Pintura azul-noite com detalhes prateados de constelações.', 'epic', 'free_test', 5),
    ('jersey_viajante_turquesa', 'jersey', 'Manto Turquesa', 'Uniforme aero do viajante com capa leve turquesa e ouro.', 'starter', 'free_test', 1),
    ('jersey_forja_carmesim', 'jersey', 'Manto da Forja', 'Conjunto carmesim e marfim inspirado nas estradas alpinas.', 'rare', 'free_test', 2),
    ('jersey_floresta_esmeralda', 'jersey', 'Túnica Esmeralda', 'Paleta verde-esmeralda com detalhes prateados de folhas.', 'rare', 'free_test', 3),
    ('jersey_ouro_real', 'jersey', 'Uniforme Ouro Real', 'Traje cerimonial marfim e ouro digno de um Mestre de Reino.', 'epic', 'free_test', 4),
    ('jersey_noite_astral', 'jersey', 'Manto Noite Astral', 'Safira profunda com costura luminosa de estrelas do norte.', 'epic', 'free_test', 5),
    ('aura_ceu_limpo', 'aura', 'Céu Limpo', 'Visual limpo destacando a paisagem natural do personagem.', 'starter', 'free_test', 1),
    ('aura_petalas_frieren', 'aura', 'Pétalas ao Vento', 'Pétalas azuis e brancas flutuando suavemente pela estrada.', 'rare', 'free_test', 2),
    ('aura_fagulhas_forja', 'aura', 'Fagulhas da Forja', 'Brasas douradas sutis subindo em luz de fim de tarde.', 'rare', 'free_test', 3),
    ('aura_mana_celeste', 'aura', 'Brisa de Mana', 'Partículas luminosas azul-celeste dançando ao redor do ciclista.', 'epic', 'free_test', 4),
    ('aura_poeira_estelar', 'aura', 'Poeira Estelar', 'Brilho dourado crepuscular que envolve o cartão do herói.', 'epic', 'free_test', 5),
    ('frame_aprendiz', 'frame', 'Moldura do Aprendiz', 'Borda clássica discreta em pergaminho e bronze suave.', 'starter', 'free_test', 1),
    ('frame_filigrana_elfica', 'frame', 'Filigrana Élfica', 'Cantoneiras prateadas e turquesa com traços delicados.', 'rare', 'free_test', 2),
    ('frame_ouro_real', 'frame', 'Aro de Ouro Real', 'Moldura dupla em ouro polido com detalhes de brasão.', 'epic', 'free_test', 3),
    ('frame_runica_obsidiana', 'frame', 'Moldura Rúnica', 'Borda escura de obsidiana com brilho dourado geométrico.', 'epic', 'free_test', 4),
    ('frame_soberano_reino', 'frame', 'Soberano do Reino', 'Moldura imperial carmesim e ouro para grandes conquistadores.', 'legendary', 'free_test', 5),
    ('title_ciclista_errante', 'title', 'Ciclista Errante', 'Viajante das estradas abertas em busca de novos horizontes.', 'starter', 'free_test', 1),
    ('title_mensageiro_vento', 'title', 'Mensageiro do Vento', 'Conhecido pela cadência leve nos longos trechos planos.', 'rare', 'free_test', 2),
    ('title_escalador_montanhas', 'title', 'Escalador das Montanhas', 'Persistente nas subidas mais íngremes do continente.', 'rare', 'free_test', 3),
    ('title_cavaleiro_asfalto', 'title', 'Cavaleiro do Asfalto', 'Disciplina e ritmo constante em cada quilômetro percorrido.', 'rare', 'free_test', 4),
    ('title_guardiao_estradas', 'title', 'Guardião das Estradas', 'Protetor das rotas lendárias entre cidades e vilarejos.', 'epic', 'free_test', 5),
    ('title_mestre_reinos', 'title', 'Mestre dos Reinos', 'Título honorário dos grandes competidores de rotas.', 'legendary', 'free_test', 6)
ON CONFLICT (code) DO NOTHING;

CREATE TABLE IF NOT EXISTS user_cosmetics (
    user_id uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    cosmetic_code text NOT NULL REFERENCES cosmetic_catalog(code) ON DELETE CASCADE,
    unlocked_at timestamptz NOT NULL DEFAULT now(),
    PRIMARY KEY (user_id, cosmetic_code)
);

CREATE TABLE IF NOT EXISTS character_avatar_loadout (
    user_id uuid PRIMARY KEY REFERENCES users(id) ON DELETE CASCADE,
    road_bike_code text NOT NULL DEFAULT 'bike_alvorada_marfim',
    helmet_code text NOT NULL DEFAULT 'helmet_aero_marfim',
    jersey_code text NOT NULL DEFAULT 'jersey_viajante_turquesa',
    aura_code text NOT NULL DEFAULT 'aura_ceu_limpo',
    frame_code text NOT NULL DEFAULT 'frame_aprendiz',
    title_code text NOT NULL DEFAULT 'title_ciclista_errante',
    updated_at timestamptz NOT NULL DEFAULT now()
);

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
