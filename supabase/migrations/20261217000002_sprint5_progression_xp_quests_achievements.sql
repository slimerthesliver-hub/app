-- Sprint 5: XP, níveis, missões semanais e conquistas validadas no backend
CREATE SCHEMA IF NOT EXISTS private;
REVOKE ALL ON SCHEMA private FROM PUBLIC, anon, authenticated;

CREATE TABLE IF NOT EXISTS private.progression_config (
    id smallint PRIMARY KEY DEFAULT 1 CHECK (id = 1),
    effective_at timestamptz NOT NULL DEFAULT now()
);

INSERT INTO private.progression_config (id, effective_at)
VALUES (1, now())
ON CONFLICT (id) DO NOTHING;

CREATE TABLE IF NOT EXISTS public.character_progression (
    user_id uuid PRIMARY KEY REFERENCES auth.users(id) ON DELETE CASCADE,
    total_xp integer NOT NULL DEFAULT 0 CHECK (total_xp >= 0),
    level integer NOT NULL DEFAULT 1 CHECK (level >= 1),
    updated_at timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS public.xp_ledger (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    user_id uuid NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
    source_type text NOT NULL CHECK (source_type IN ('activity', 'quest', 'achievement')),
    source_id text NOT NULL,
    xp_amount integer NOT NULL CHECK (xp_amount >= 0),
    reason_code text NOT NULL,
    activity_day date,
    created_at timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT xp_ledger_user_source_unique UNIQUE (user_id, source_type, source_id)
);

CREATE INDEX IF NOT EXISTS xp_ledger_user_day_idx
    ON public.xp_ledger (user_id, source_type, activity_day);

CREATE TABLE IF NOT EXISTS public.quest_catalog (
    code text PRIMARY KEY,
    title text NOT NULL,
    description text NOT NULL,
    target_value integer NOT NULL CHECK (target_value > 0),
    reward_xp integer NOT NULL CHECK (reward_xp >= 0),
    unit_label text NOT NULL,
    sort_order integer NOT NULL DEFAULT 0
);

INSERT INTO public.quest_catalog (code, title, description, target_value, reward_xp, unit_label, sort_order) VALUES
    ('weekly_3_days', 'Passos Constantes', 'Conclua 3 atividades elegíveis em dias diferentes na semana.', 3, 60, 'dias', 1),
    ('weekly_distance', 'Estrada do Viajante', 'Acumule 5 km de corrida ou 15 km de ciclismo na semana.', 100, 50, '%', 2),
    ('weekly_active_minutes', 'Tempo em Marcha', 'Acumule 60 minutos ativos na semana.', 60, 50, 'min', 3)
ON CONFLICT (code) DO NOTHING;

CREATE TABLE IF NOT EXISTS public.user_quests (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    user_id uuid NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
    quest_code text NOT NULL REFERENCES public.quest_catalog(code) ON DELETE CASCADE,
    week_start date NOT NULL,
    progress_value integer NOT NULL DEFAULT 0 CHECK (progress_value >= 0),
    target_value integer NOT NULL CHECK (target_value > 0),
    completed_at timestamptz,
    updated_at timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT user_quests_unique UNIQUE (user_id, quest_code, week_start)
);

CREATE INDEX IF NOT EXISTS user_quests_user_week_idx
    ON public.user_quests (user_id, week_start DESC);
CREATE INDEX IF NOT EXISTS user_quests_quest_code_idx
    ON public.user_quests (quest_code);

CREATE TABLE IF NOT EXISTS public.achievement_catalog (
    code text PRIMARY KEY,
    title text NOT NULL,
    description text NOT NULL,
    reward_xp integer NOT NULL CHECK (reward_xp >= 0),
    sort_order integer NOT NULL DEFAULT 0
);

INSERT INTO public.achievement_catalog (code, title, description, reward_xp, sort_order) VALUES
    ('first_run', 'Primeira Corrida', 'Conclua sua primeira corrida elegível.', 30, 1),
    ('first_ride', 'Primeira Pedalada', 'Conclua sua primeira pedalada elegível.', 30, 2),
    ('versatile_explorer', 'Explorador Versátil', 'Conclua ao menos 1 corrida e 1 pedalada elegíveis.', 40, 3),
    ('steady_rhythm', 'Ritmo Firme', 'Conclua sua primeira missão semanal.', 40, 4),
    ('ten_leagues', 'Marco das 10 Léguas', 'Acumule 50 km totais válidos em atividades.', 75, 5)
ON CONFLICT (code) DO NOTHING;

CREATE TABLE IF NOT EXISTS public.user_achievements (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    user_id uuid NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
    achievement_code text NOT NULL REFERENCES public.achievement_catalog(code) ON DELETE CASCADE,
    unlocked_at timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT user_achievements_unique UNIQUE (user_id, achievement_code)
);

CREATE INDEX IF NOT EXISTS user_achievements_user_idx
    ON public.user_achievements (user_id);
CREATE INDEX IF NOT EXISTS user_achievements_code_idx
    ON public.user_achievements (achievement_code);

ALTER TABLE public.character_progression ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.xp_ledger ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.quest_catalog ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.user_quests ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.achievement_catalog ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.user_achievements ENABLE ROW LEVEL SECURITY;

REVOKE ALL ON public.character_progression, public.xp_ledger, public.quest_catalog,
    public.user_quests, public.achievement_catalog, public.user_achievements FROM anon;
REVOKE INSERT, UPDATE, DELETE ON public.character_progression, public.xp_ledger, public.quest_catalog,
    public.user_quests, public.achievement_catalog, public.user_achievements FROM authenticated;
GRANT SELECT ON public.character_progression, public.xp_ledger, public.quest_catalog,
    public.user_quests, public.achievement_catalog, public.user_achievements TO authenticated;

CREATE POLICY "character_progression_select_own" ON public.character_progression
    FOR SELECT TO authenticated
    USING ((select auth.uid()) = user_id);

CREATE POLICY "xp_ledger_select_own" ON public.xp_ledger
    FOR SELECT TO authenticated
    USING ((select auth.uid()) = user_id);

CREATE POLICY "quest_catalog_select_authenticated" ON public.quest_catalog
    FOR SELECT TO authenticated
    USING (true);

CREATE POLICY "user_quests_select_own" ON public.user_quests
    FOR SELECT TO authenticated
    USING ((select auth.uid()) = user_id);

CREATE POLICY "achievement_catalog_select_authenticated" ON public.achievement_catalog
    FOR SELECT TO authenticated
    USING (true);

CREATE POLICY "user_achievements_select_own" ON public.user_achievements
    FOR SELECT TO authenticated
    USING ((select auth.uid()) = user_id);

CREATE OR REPLACE FUNCTION private.compute_level_for_xp(p_total_xp integer)
RETURNS integer
LANGUAGE plpgsql
IMMUTABLE
SET search_path = ''
AS $$
DECLARE
    v_level integer := 1;
    v_remaining integer := GREATEST(0, COALESCE(p_total_xp, 0));
    v_required integer;
BEGIN
    LOOP
        v_required := 100 + (v_level - 1) * 50;
        EXIT WHEN v_remaining < v_required;
        v_remaining := v_remaining - v_required;
        v_level := v_level + 1;
    END LOOP;
    RETURN v_level;
END;
$$;

CREATE OR REPLACE FUNCTION private.award_progression_for_activity(
    p_user_id uuid,
    p_activity_id uuid,
    p_tz_offset_minutes integer DEFAULT 0
)
RETURNS jsonb
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, private, extensions
AS $$
DECLARE
    v_act public.activities%ROWTYPE;
    v_effective_at timestamptz;
    v_tz integer := LEAST(840, GREATEST(-720, COALESCE(p_tz_offset_minutes, 0)));
    v_local_day date;
    v_week_start date;
    v_prev_level integer := 1;
    v_new_level integer := 1;
    v_new_total_xp integer := 0;
    v_existing_ledger public.xp_ledger%ROWTYPE;
    v_point_count integer := 0;
    v_avg_speed_mps double precision := 0.0;
    v_has_overlap boolean := false;
    v_reason text := 'AWARDED';
    v_minutes integer := 0;
    v_distance_rate double precision := 0.0;
    v_raw_xp integer := 0;
    v_had_eligible_today boolean := false;
    v_used_today integer := 0;
    v_remaining_cap integer := 0;
    v_activity_xp integer := 0;
    v_bonus_xp integer := 0;
    v_completed_quests text[] := ARRAY[]::text[];
    v_unlocked_achievements text[] := ARRAY[]::text[];
    v_week_days integer := 0;
    v_week_run_m double precision := 0.0;
    v_week_cycle_m double precision := 0.0;
    v_week_dist_pct integer := 0;
    v_week_minutes integer := 0;
    v_quest_row public.quest_catalog%ROWTYPE;
    v_quest_progress integer;
    v_quest_already_done boolean;
    v_total_runs integer := 0;
    v_total_rides integer := 0;
    v_total_completed_quests integer := 0;
    v_total_valid_distance_m double precision := 0.0;
    v_ach_row public.achievement_catalog%ROWTYPE;
    v_ach_qualified boolean;
    v_ach_inserted integer;
BEGIN
    IF p_user_id IS NULL OR p_user_id <> auth.uid() THEN
        RAISE EXCEPTION 'Unauthorized';
    END IF;

    INSERT INTO public.character_progression (user_id, total_xp, level, updated_at)
    VALUES (p_user_id, 0, 1, now())
    ON CONFLICT (user_id) DO NOTHING;

    SELECT level, total_xp INTO v_prev_level, v_new_total_xp
    FROM public.character_progression
    WHERE user_id = p_user_id
    FOR UPDATE;

    SELECT * INTO v_act
    FROM public.activities
    WHERE id = p_activity_id AND user_id = p_user_id;

    IF NOT FOUND THEN
        RAISE EXCEPTION 'Activity not found';
    END IF;

    SELECT * INTO v_existing_ledger
    FROM public.xp_ledger
    WHERE user_id = p_user_id
      AND source_type = 'activity'
      AND source_id = p_activity_id::text;

    IF FOUND THEN
        RETURN jsonb_build_object(
            'already_processed', true,
            'activity_xp', v_existing_ledger.xp_amount,
            'bonus_xp', 0,
            'reason_code', v_existing_ledger.reason_code,
            'previous_level', v_prev_level,
            'new_level', v_prev_level,
            'total_xp', v_new_total_xp,
            'leveled_up', false,
            'completed_quests', '[]'::jsonb,
            'unlocked_achievements', '[]'::jsonb
        );
    END IF;

    SELECT effective_at INTO v_effective_at
    FROM private.progression_config
    WHERE id = 1;

    v_local_day := ((v_act.started_at AT TIME ZONE 'UTC') + make_interval(mins => v_tz))::date;
    v_week_start := date_trunc('week', v_local_day::timestamp)::date;

    IF v_act.ended_at < v_effective_at THEN
        v_reason := 'PRE_PROGRESSION_ACTIVITY';
    ELSIF v_act.ended_at < (now() - interval '7 days') OR v_act.ended_at > (now() + interval '15 minutes') THEN
        v_reason := 'OUTSIDE_RETROACTIVE_WINDOW';
    ELSIF v_act.ended_at <= v_act.started_at OR v_act.active_duration_ms < 180000 THEN
        v_reason := 'TOO_SHORT';
    ELSE
        SELECT count(*) INTO v_point_count
        FROM public.activity_track_points
        WHERE activity_id = p_activity_id AND user_id = p_user_id;

        v_avg_speed_mps := v_act.total_distance_m / GREATEST(1.0, v_act.active_duration_ms / 1000.0);

        IF v_point_count < 5 OR v_act.total_distance_m < 200.0 THEN
            v_reason := 'INSUFFICIENT_DATA';
        ELSIF (v_act.activity_type = 'running' AND (v_avg_speed_mps > 9.0 OR COALESCE(v_act.max_speed_mps, 0.0) > 13.0))
           OR (v_act.activity_type = 'cycling' AND (v_avg_speed_mps > 22.0 OR COALESCE(v_act.max_speed_mps, 0.0) > 28.0)) THEN
            v_reason := 'IMPLAUSIBLE_SPEED';
        ELSE
            SELECT EXISTS (
                SELECT 1
                FROM public.activities a
                JOIN public.xp_ledger l
                  ON l.user_id = a.user_id
                 AND l.source_type = 'activity'
                 AND l.source_id = a.id::text
                 AND l.reason_code IN ('AWARDED', 'AWARDED_CAPPED', 'DAILY_CAP_REACHED')
                WHERE a.user_id = p_user_id
                  AND a.id <> p_activity_id
                  AND tstzrange(a.started_at, a.ended_at, '[]') && tstzrange(v_act.started_at, v_act.ended_at, '[]')
            ) INTO v_has_overlap;

            IF v_has_overlap THEN
                v_reason := 'OVERLAPPING_TIME';
            END IF;
        END IF;
    END IF;

    IF v_reason <> 'AWARDED' THEN
        INSERT INTO public.xp_ledger (user_id, source_type, source_id, xp_amount, reason_code, activity_day)
        VALUES (p_user_id, 'activity', p_activity_id::text, 0, v_reason, v_local_day);

        RETURN jsonb_build_object(
            'already_processed', false,
            'activity_xp', 0,
            'bonus_xp', 0,
            'reason_code', v_reason,
            'previous_level', v_prev_level,
            'new_level', v_prev_level,
            'total_xp', v_new_total_xp,
            'leveled_up', false,
            'completed_quests', '[]'::jsonb,
            'unlocked_achievements', '[]'::jsonb
        );
    END IF;

    v_minutes := floor(v_act.active_duration_ms / 60000.0)::integer;
    v_distance_rate := CASE WHEN v_act.activity_type = 'running' THEN 20.0 ELSE 8.0 END;
    v_raw_xp := (v_minutes * 2) + floor((v_act.total_distance_m / 1000.0) * v_distance_rate)::integer;

    SELECT EXISTS (
        SELECT 1
        FROM public.xp_ledger
        WHERE user_id = p_user_id
          AND source_type = 'activity'
          AND activity_day = v_local_day
          AND reason_code IN ('AWARDED', 'AWARDED_CAPPED', 'DAILY_CAP_REACHED')
    ) INTO v_had_eligible_today;

    IF NOT v_had_eligible_today THEN
        v_raw_xp := v_raw_xp + 25;
    END IF;

    SELECT COALESCE(sum(xp_amount), 0) INTO v_used_today
    FROM public.xp_ledger
    WHERE user_id = p_user_id
      AND source_type = 'activity'
      AND activity_day = v_local_day;

    v_remaining_cap := GREATEST(0, 250 - v_used_today);
    v_activity_xp := LEAST(v_raw_xp, v_remaining_cap);

    IF v_remaining_cap = 0 THEN
        v_reason := 'DAILY_CAP_REACHED';
    ELSIF v_activity_xp < v_raw_xp THEN
        v_reason := 'AWARDED_CAPPED';
    ELSE
        v_reason := 'AWARDED';
    END IF;

    INSERT INTO public.xp_ledger (user_id, source_type, source_id, xp_amount, reason_code, activity_day)
    VALUES (p_user_id, 'activity', p_activity_id::text, v_activity_xp, v_reason, v_local_day);

    SELECT
        count(DISTINCT l.activity_day),
        COALESCE(sum(CASE WHEN a.activity_type = 'running' THEN a.total_distance_m ELSE 0.0 END), 0.0),
        COALESCE(sum(CASE WHEN a.activity_type = 'cycling' THEN a.total_distance_m ELSE 0.0 END), 0.0),
        COALESCE(floor(sum(a.active_duration_ms) / 60000.0)::integer, 0)
    INTO v_week_days, v_week_run_m, v_week_cycle_m, v_week_minutes
    FROM public.activities a
    JOIN public.xp_ledger l
      ON l.user_id = a.user_id
     AND l.source_type = 'activity'
     AND l.source_id = a.id::text
     AND l.reason_code IN ('AWARDED', 'AWARDED_CAPPED', 'DAILY_CAP_REACHED')
    WHERE a.user_id = p_user_id
      AND l.activity_day >= v_week_start
      AND l.activity_day < (v_week_start + 7);

    v_week_dist_pct := LEAST(100, floor(((v_week_run_m / 5000.0) + (v_week_cycle_m / 15000.0)) * 100.0)::integer);

    FOR v_quest_row IN SELECT * FROM public.quest_catalog ORDER BY sort_order LOOP
        v_quest_progress := CASE v_quest_row.code
            WHEN 'weekly_3_days' THEN LEAST(v_quest_row.target_value, v_week_days)
            WHEN 'weekly_distance' THEN LEAST(v_quest_row.target_value, v_week_dist_pct)
            WHEN 'weekly_active_minutes' THEN LEAST(v_quest_row.target_value, v_week_minutes)
            ELSE 0
        END;

        SELECT (completed_at IS NOT NULL) INTO v_quest_already_done
        FROM public.user_quests
        WHERE user_id = p_user_id AND quest_code = v_quest_row.code AND week_start = v_week_start;

        v_quest_already_done := COALESCE(v_quest_already_done, false);

        INSERT INTO public.user_quests (user_id, quest_code, week_start, progress_value, target_value, completed_at, updated_at)
        VALUES (
            p_user_id,
            v_quest_row.code,
            v_week_start,
            v_quest_progress,
            v_quest_row.target_value,
            CASE WHEN v_quest_progress >= v_quest_row.target_value THEN now() ELSE NULL END,
            now()
        )
        ON CONFLICT (user_id, quest_code, week_start) DO UPDATE SET
            progress_value = GREATEST(public.user_quests.progress_value, EXCLUDED.progress_value),
            completed_at = COALESCE(public.user_quests.completed_at, EXCLUDED.completed_at),
            updated_at = now();

        IF NOT v_quest_already_done AND v_quest_progress >= v_quest_row.target_value THEN
            INSERT INTO public.xp_ledger (user_id, source_type, source_id, xp_amount, reason_code, activity_day)
            VALUES (p_user_id, 'quest', v_quest_row.code || ':' || v_week_start::text, v_quest_row.reward_xp, 'QUEST_COMPLETED', v_local_day)
            ON CONFLICT (user_id, source_type, source_id) DO NOTHING;

            IF FOUND THEN
                v_bonus_xp := v_bonus_xp + v_quest_row.reward_xp;
                v_completed_quests := array_append(v_completed_quests, v_quest_row.code);
            END IF;
        END IF;
    END LOOP;

    SELECT
        count(*) FILTER (WHERE a.activity_type = 'running'),
        count(*) FILTER (WHERE a.activity_type = 'cycling'),
        COALESCE(sum(a.total_distance_m), 0.0)
    INTO v_total_runs, v_total_rides, v_total_valid_distance_m
    FROM public.activities a
    JOIN public.xp_ledger l
      ON l.user_id = a.user_id
     AND l.source_type = 'activity'
     AND l.source_id = a.id::text
     AND l.reason_code IN ('AWARDED', 'AWARDED_CAPPED', 'DAILY_CAP_REACHED')
    WHERE a.user_id = p_user_id;

    SELECT count(*) INTO v_total_completed_quests
    FROM public.user_quests
    WHERE user_id = p_user_id AND completed_at IS NOT NULL;

    FOR v_ach_row IN SELECT * FROM public.achievement_catalog ORDER BY sort_order LOOP
        v_ach_qualified := CASE v_ach_row.code
            WHEN 'first_run' THEN v_total_runs >= 1
            WHEN 'first_ride' THEN v_total_rides >= 1
            WHEN 'versatile_explorer' THEN (v_total_runs >= 1 AND v_total_rides >= 1)
            WHEN 'steady_rhythm' THEN v_total_completed_quests >= 1
            WHEN 'ten_leagues' THEN v_total_valid_distance_m >= 50000.0
            ELSE false
        END;

        IF v_ach_qualified THEN
            INSERT INTO public.user_achievements (user_id, achievement_code, unlocked_at)
            VALUES (p_user_id, v_ach_row.code, now())
            ON CONFLICT (user_id, achievement_code) DO NOTHING;

            GET DIAGNOSTICS v_ach_inserted = ROW_COUNT;
            IF v_ach_inserted > 0 THEN
                INSERT INTO public.xp_ledger (user_id, source_type, source_id, xp_amount, reason_code, activity_day)
                VALUES (p_user_id, 'achievement', v_ach_row.code, v_ach_row.reward_xp, 'ACHIEVEMENT_UNLOCKED', v_local_day)
                ON CONFLICT (user_id, source_type, source_id) DO NOTHING;

                IF FOUND THEN
                    v_bonus_xp := v_bonus_xp + v_ach_row.reward_xp;
                    v_unlocked_achievements := array_append(v_unlocked_achievements, v_ach_row.code);
                END IF;
            END IF;
        END IF;
    END LOOP;

    SELECT COALESCE(sum(xp_amount), 0) INTO v_new_total_xp
    FROM public.xp_ledger
    WHERE user_id = p_user_id;

    v_new_level := private.compute_level_for_xp(v_new_total_xp);

    UPDATE public.character_progression
    SET total_xp = v_new_total_xp,
        level = v_new_level,
        updated_at = now()
    WHERE user_id = p_user_id;

    RETURN jsonb_build_object(
        'already_processed', false,
        'activity_xp', v_activity_xp,
        'bonus_xp', v_bonus_xp,
        'reason_code', v_reason,
        'previous_level', v_prev_level,
        'new_level', v_new_level,
        'total_xp', v_new_total_xp,
        'leveled_up', (v_new_level > v_prev_level),
        'completed_quests', to_jsonb(v_completed_quests),
        'unlocked_achievements', to_jsonb(v_unlocked_achievements)
    );
END;
$$;

REVOKE EXECUTE ON FUNCTION private.compute_level_for_xp(integer) FROM PUBLIC, anon, authenticated;
REVOKE EXECUTE ON FUNCTION private.award_progression_for_activity(uuid, uuid, integer) FROM PUBLIC, anon;
GRANT USAGE ON SCHEMA private TO authenticated;
GRANT EXECUTE ON FUNCTION private.award_progression_for_activity(uuid, uuid, integer) TO authenticated;

CREATE OR REPLACE FUNCTION public.process_activity_progression(
    p_client_id uuid,
    p_tz_offset_minutes integer DEFAULT 0
)
RETURNS jsonb
LANGUAGE plpgsql
SECURITY INVOKER
SET search_path = public, private, extensions
AS $$
DECLARE
    v_user_id uuid := auth.uid();
    v_activity_id uuid;
BEGIN
    IF v_user_id IS NULL THEN
        RAISE EXCEPTION 'Authentication required';
    END IF;

    SELECT id INTO v_activity_id
    FROM public.activities
    WHERE user_id = v_user_id AND client_id = p_client_id
    LIMIT 1;

    IF v_activity_id IS NULL THEN
        RAISE EXCEPTION 'Activity not found';
    END IF;

    RETURN private.award_progression_for_activity(v_user_id, v_activity_id, p_tz_offset_minutes);
END;
$$;

REVOKE EXECUTE ON FUNCTION public.process_activity_progression(uuid, integer) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.process_activity_progression(uuid, integer) TO authenticated;
GRANT USAGE ON SCHEMA private TO postgres;
