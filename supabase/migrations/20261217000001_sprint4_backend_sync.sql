-- Sprint 4: Persistência remota de personagem, atividades (PostGIS) e pontos com RLS
CREATE SCHEMA IF NOT EXISTS extensions;
CREATE EXTENSION IF NOT EXISTS postgis WITH SCHEMA extensions;

CREATE TABLE IF NOT EXISTS public.characters (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id uuid NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
    client_id uuid NOT NULL,
    name text NOT NULL CHECK (char_length(btrim(name)) BETWEEN 1 AND 20),
    race_key text NOT NULL CHECK (race_key IN ('anao', 'elfo', 'orc', 'humano')),
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT characters_user_id_unique UNIQUE (user_id),
    CONSTRAINT characters_user_client_unique UNIQUE (user_id, client_id)
);

CREATE TABLE IF NOT EXISTS public.activities (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id uuid NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
    character_id uuid REFERENCES public.characters(id) ON DELETE SET NULL,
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
    route_geom extensions.geography(MultiLineString, 4326),
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT activities_user_client_unique UNIQUE (user_id, client_id)
);

CREATE INDEX IF NOT EXISTS activities_user_updated_idx
    ON public.activities (user_id, updated_at DESC);
CREATE INDEX IF NOT EXISTS activities_character_id_idx
    ON public.activities (character_id);
CREATE INDEX IF NOT EXISTS activities_route_geom_gix
    ON public.activities USING GIST (route_geom);

CREATE TABLE IF NOT EXISTS public.activity_track_points (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    activity_id uuid NOT NULL REFERENCES public.activities(id) ON DELETE CASCADE,
    user_id uuid NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
    point_index integer NOT NULL CHECK (point_index >= 0),
    segment_index integer NOT NULL CHECK (segment_index >= 0),
    latitude double precision NOT NULL CHECK (latitude BETWEEN -90 AND 90),
    longitude double precision NOT NULL CHECK (longitude BETWEEN -180 AND 180),
    location extensions.geography(Point, 4326) GENERATED ALWAYS AS (
        extensions.ST_SetSRID(extensions.ST_MakePoint(longitude, latitude), 4326)::extensions.geography
    ) STORED,
    recorded_at timestamptz NOT NULL,
    accuracy_m real NOT NULL CHECK (accuracy_m >= 0),
    speed_mps real CHECK (speed_mps IS NULL OR speed_mps >= 0),
    CONSTRAINT activity_track_points_activity_point_unique UNIQUE (activity_id, point_index)
);

CREATE INDEX IF NOT EXISTS activity_track_points_user_idx
    ON public.activity_track_points (user_id);
CREATE INDEX IF NOT EXISTS activity_track_points_activity_recorded_idx
    ON public.activity_track_points (activity_id, recorded_at ASC);
CREATE INDEX IF NOT EXISTS activity_track_points_location_gix
    ON public.activity_track_points USING GIST (location);

ALTER TABLE public.characters ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.activities ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.activity_track_points ENABLE ROW LEVEL SECURITY;

REVOKE ALL ON public.characters, public.activities, public.activity_track_points FROM anon;
GRANT SELECT, INSERT, UPDATE, DELETE ON public.characters, public.activities, public.activity_track_points TO authenticated;

CREATE POLICY "characters_select_own" ON public.characters
    FOR SELECT TO authenticated
    USING ((select auth.uid()) = user_id);

CREATE POLICY "characters_insert_own" ON public.characters
    FOR INSERT TO authenticated
    WITH CHECK ((select auth.uid()) = user_id);

CREATE POLICY "characters_update_own" ON public.characters
    FOR UPDATE TO authenticated
    USING ((select auth.uid()) = user_id)
    WITH CHECK ((select auth.uid()) = user_id);

CREATE POLICY "characters_delete_own" ON public.characters
    FOR DELETE TO authenticated
    USING ((select auth.uid()) = user_id);

CREATE POLICY "activities_select_own" ON public.activities
    FOR SELECT TO authenticated
    USING ((select auth.uid()) = user_id);

CREATE POLICY "activities_insert_own" ON public.activities
    FOR INSERT TO authenticated
    WITH CHECK ((select auth.uid()) = user_id);

CREATE POLICY "activities_update_own" ON public.activities
    FOR UPDATE TO authenticated
    USING ((select auth.uid()) = user_id)
    WITH CHECK ((select auth.uid()) = user_id);

CREATE POLICY "activities_delete_own" ON public.activities
    FOR DELETE TO authenticated
    USING ((select auth.uid()) = user_id);

CREATE POLICY "track_points_select_own" ON public.activity_track_points
    FOR SELECT TO authenticated
    USING ((select auth.uid()) = user_id);

CREATE POLICY "track_points_insert_own" ON public.activity_track_points
    FOR INSERT TO authenticated
    WITH CHECK ((select auth.uid()) = user_id);

CREATE POLICY "track_points_update_own" ON public.activity_track_points
    FOR UPDATE TO authenticated
    USING ((select auth.uid()) = user_id)
    WITH CHECK ((select auth.uid()) = user_id);

CREATE POLICY "track_points_delete_own" ON public.activity_track_points
    FOR DELETE TO authenticated
    USING ((select auth.uid()) = user_id);

CREATE OR REPLACE FUNCTION public.sync_activity_with_points(
    p_client_id uuid,
    p_activity_type text,
    p_started_at timestamptz,
    p_ended_at timestamptz,
    p_active_duration_ms bigint,
    p_total_distance_m double precision,
    p_average_speed_mps double precision,
    p_max_speed_mps double precision,
    p_average_pace_sec_per_km double precision,
    p_valid_point_count integer,
    p_route_wkt text,
    p_points jsonb DEFAULT '[]'::jsonb
)
RETURNS uuid
LANGUAGE plpgsql
SECURITY INVOKER
SET search_path = public, extensions
AS $$
DECLARE
    v_user_id uuid := auth.uid();
    v_character_id uuid;
    v_activity_id uuid;
    v_route_geom extensions.geography(MultiLineString, 4326);
BEGIN
    IF v_user_id IS NULL THEN
        RAISE EXCEPTION 'Authentication required';
    END IF;

    SELECT id INTO v_character_id
    FROM public.characters
    WHERE user_id = v_user_id
    LIMIT 1;

    IF p_route_wkt IS NOT NULL AND btrim(p_route_wkt) <> '' THEN
        v_route_geom := extensions.ST_GeogFromText('SRID=4326;' || p_route_wkt);
    ELSE
        v_route_geom := NULL;
    END IF;

    INSERT INTO public.activities (
        user_id,
        character_id,
        client_id,
        activity_type,
        status,
        started_at,
        ended_at,
        active_duration_ms,
        total_distance_m,
        average_speed_mps,
        max_speed_mps,
        average_pace_sec_per_km,
        valid_point_count,
        route_geom,
        updated_at
    ) VALUES (
        v_user_id,
        v_character_id,
        p_client_id,
        p_activity_type,
        'completed',
        p_started_at,
        p_ended_at,
        p_active_duration_ms,
        p_total_distance_m,
        p_average_speed_mps,
        p_max_speed_mps,
        p_average_pace_sec_per_km,
        p_valid_point_count,
        v_route_geom,
        now()
    )
    ON CONFLICT (user_id, client_id) DO UPDATE SET
        character_id = COALESCE(EXCLUDED.character_id, public.activities.character_id),
        ended_at = EXCLUDED.ended_at,
        active_duration_ms = EXCLUDED.active_duration_ms,
        total_distance_m = EXCLUDED.total_distance_m,
        average_speed_mps = EXCLUDED.average_speed_mps,
        max_speed_mps = EXCLUDED.max_speed_mps,
        average_pace_sec_per_km = EXCLUDED.average_pace_sec_per_km,
        valid_point_count = EXCLUDED.valid_point_count,
        route_geom = EXCLUDED.route_geom,
        updated_at = now()
    RETURNING id INTO v_activity_id;

    INSERT INTO public.activity_track_points (
        activity_id,
        user_id,
        point_index,
        segment_index,
        latitude,
        longitude,
        recorded_at,
        accuracy_m,
        speed_mps
    )
    SELECT
        v_activity_id,
        v_user_id,
        (elem->>'point_index')::integer,
        (elem->>'segment_index')::integer,
        (elem->>'latitude')::double precision,
        (elem->>'longitude')::double precision,
        (elem->>'recorded_at')::timestamptz,
        (elem->>'accuracy_m')::real,
        NULLIF(elem->>'speed_mps', '')::real
    FROM jsonb_array_elements(COALESCE(p_points, '[]'::jsonb)) AS elem
    ON CONFLICT (activity_id, point_index) DO NOTHING;

    RETURN v_activity_id;
END;
$$;

REVOKE EXECUTE ON FUNCTION public.sync_activity_with_points(
    uuid, text, timestamptz, timestamptz, bigint, double precision,
    double precision, double precision, double precision, integer, text, jsonb
) FROM PUBLIC, anon;

GRANT EXECUTE ON FUNCTION public.sync_activity_with_points(
    uuid, text, timestamptz, timestamptz, bigint, double precision,
    double precision, double precision, double precision, integer, text, jsonb
) TO authenticated;
