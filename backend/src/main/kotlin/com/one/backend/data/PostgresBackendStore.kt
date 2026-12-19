package com.one.backend.data

import com.one.backend.model.AchievementProgressDto
import com.one.backend.model.ActivitySyncRequest
import com.one.backend.model.ActivityWithPointsResponse
import com.one.backend.model.CharacterProgressionDto
import com.one.backend.model.CharacterResponse
import com.one.backend.model.CharacterUpsertRequest
import com.one.backend.model.ProcessProgressionResponse
import com.one.backend.model.ProgressionSnapshotResponse
import com.one.backend.model.QuestProgressDto
import com.one.backend.model.TrackPointPayload
import com.one.backend.progression.ProgressionRules
import com.zaxxer.hikari.HikariConfig
import com.zaxxer.hikari.HikariDataSource
import java.sql.Connection
import java.sql.Date
import java.sql.Timestamp
import java.sql.Types
import java.time.Instant
import java.util.UUID
import javax.sql.DataSource
import kotlin.math.floor

object DatabaseFactory {
    fun createDataSource(
        jdbcUrl: String,
        user: String,
        password: String,
    ): HikariDataSource {
        val config = HikariConfig().apply {
            this.jdbcUrl = jdbcUrl
            this.username = user
            this.password = password
            maximumPoolSize = 10
            isAutoCommit = true
        }
        return HikariDataSource(config)
    }

    fun runMigrations(dataSource: DataSource) {
        val sql = DatabaseFactory::class.java.classLoader
            .getResourceAsStream("db/migration/V1__initial_schema.sql")
            ?.bufferedReader()
            ?.readText()
            ?: error("Missing db/migration/V1__initial_schema.sql")

        dataSource.connection.use { conn ->
            conn.createStatement().use { stmt ->
                stmt.execute(sql)
            }
        }
    }
}

/**
 * Implementação PostgreSQL (+ PostGIS quando disponível) de [BackendStore].
 */
class PostgresBackendStore(
    private val dataSource: DataSource,
    private val clockMillis: () -> Long = System::currentTimeMillis,
) : BackendStore {

    private val hasPostGis: Boolean by lazy {
        dataSource.connection.use { conn ->
            conn.createStatement().use { stmt ->
                stmt.executeQuery(
                    "SELECT EXISTS (SELECT 1 FROM information_schema.columns WHERE table_name = 'activities' AND column_name = 'route_geom')",
                ).use { rs -> rs.next() && rs.getBoolean(1) }
            }
        }
    }

    override fun createUser(email: String, passwordHash: String): StoredUser {
        val normalized = email.trim().lowercase()
        val id = UUID.randomUUID()
        dataSource.connection.use { conn ->
            val sql = """
                INSERT INTO users (id, email, password_hash)
                VALUES (?::uuid, ?, ?)
                ON CONFLICT (email) DO NOTHING
            """.trimIndent()
            conn.prepareStatement(sql).use { ps ->
                ps.setString(1, id.toString())
                ps.setString(2, normalized)
                ps.setString(3, passwordHash)
                val inserted = ps.executeUpdate()
                if (inserted == 0) {
                    throw ConflictException("email_already_exists", "Já existe uma conta cadastrada com este e-mail.")
                }
            }
        }
        return StoredUser(id = id.toString(), email = normalized, passwordHash = passwordHash)
    }

    override fun findUserByEmail(email: String): StoredUser? {
        val normalized = email.trim().lowercase()
        dataSource.connection.use { conn ->
            conn.prepareStatement("SELECT id::text, email, password_hash FROM users WHERE email = ? LIMIT 1").use { ps ->
                ps.setString(1, normalized)
                ps.executeQuery().use { rs ->
                    if (!rs.next()) return null
                    return StoredUser(
                        id = rs.getString(1),
                        email = rs.getString(2),
                        passwordHash = rs.getString(3),
                    )
                }
            }
        }
    }

    override fun saveRefreshToken(tokenHash: String, userId: String, expiresAtEpochSeconds: Long) {
        dataSource.connection.use { conn ->
            conn.prepareStatement(
                "INSERT INTO refresh_tokens (token_hash, user_id, expires_at) VALUES (?, ?::uuid, ?)",
            ).use { ps ->
                ps.setString(1, tokenHash)
                ps.setString(2, userId)
                ps.setTimestamp(3, Timestamp.from(Instant.ofEpochSecond(expiresAtEpochSeconds)))
                ps.executeUpdate()
            }
        }
    }

    override fun findRefreshToken(tokenHash: String): StoredRefreshToken? {
        dataSource.connection.use { conn ->
            val sql = """
                SELECT rt.token_hash, rt.user_id::text, u.email, rt.expires_at, rt.revoked_at
                FROM refresh_tokens rt
                JOIN users u ON u.id = rt.user_id
                WHERE rt.token_hash = ?
                LIMIT 1
            """.trimIndent()
            conn.prepareStatement(sql).use { ps ->
                ps.setString(1, tokenHash)
                ps.executeQuery().use { rs ->
                    if (!rs.next()) return null
                    return StoredRefreshToken(
                        tokenHash = rs.getString(1),
                        userId = rs.getString(2),
                        email = rs.getString(3),
                        expiresAtEpochSeconds = rs.getTimestamp(4).toInstant().epochSecond,
                        revoked = rs.getTimestamp(5) != null,
                    )
                }
            }
        }
    }

    override fun revokeRefreshToken(tokenHash: String) {
        dataSource.connection.use { conn ->
            conn.prepareStatement("UPDATE refresh_tokens SET revoked_at = now() WHERE token_hash = ?").use { ps ->
                ps.setString(1, tokenHash)
                ps.executeUpdate()
            }
        }
    }

    override fun revokeAllRefreshTokensForUser(userId: String) {
        dataSource.connection.use { conn ->
            conn.prepareStatement(
                "UPDATE refresh_tokens SET revoked_at = now() WHERE user_id = ?::uuid AND revoked_at IS NULL",
            ).use { ps ->
                ps.setString(1, userId)
                ps.executeUpdate()
            }
        }
    }

    override fun deleteUser(userId: String) {
        dataSource.connection.use { conn ->
            conn.prepareStatement("DELETE FROM users WHERE id = ?::uuid").use { ps ->
                ps.setString(1, userId)
                ps.executeUpdate()
            }
        }
    }

    override fun upsertCharacter(userId: String, request: CharacterUpsertRequest): CharacterResponse {
        val trimmedName = request.name.trim()
        if (trimmedName.isEmpty() || trimmedName.length > 20) {
            throw BadRequestException("invalid_character_name", "Nome do personagem deve ter entre 1 e 20 caracteres.")
        }
        if (request.raceKey !in setOf("anao", "elfo", "orc", "humano")) {
            throw BadRequestException("invalid_race", "Raça inválida.")
        }
        val normalizedGender = request.genderKey.trim().lowercase().ifEmpty { "masculino" }
        if (normalizedGender !in setOf("masculino", "feminino")) {
            throw BadRequestException("invalid_gender", "Gênero inválido.")
        }
        val clientUuid = parseUuidOrThrow(request.clientId, "clientId")
        val now = clockMillis()

        dataSource.connection.use { conn ->
            val sql = """
                INSERT INTO characters (id, user_id, client_id, name, race_key, gender_key, updated_at)
                VALUES (?::uuid, ?::uuid, ?::uuid, ?, ?, ?, ?)
                ON CONFLICT (user_id) DO UPDATE SET
                    name = EXCLUDED.name,
                    race_key = EXCLUDED.race_key,
                    gender_key = EXCLUDED.gender_key,
                    updated_at = EXCLUDED.updated_at
                RETURNING client_id::text, user_id::text, name, race_key, gender_key, updated_at
            """.trimIndent()
            conn.prepareStatement(sql).use { ps ->
                ps.setString(1, UUID.randomUUID().toString())
                ps.setString(2, userId)
                ps.setString(3, clientUuid.toString())
                ps.setString(4, trimmedName)
                ps.setString(5, request.raceKey)
                ps.setString(6, normalizedGender)
                ps.setTimestamp(7, Timestamp(if (request.updatedAtMillis > 0L) request.updatedAtMillis else now))
                ps.executeQuery().use { rs ->
                    rs.next()
                    return CharacterResponse(
                        clientId = rs.getString(1),
                        userId = rs.getString(2),
                        name = rs.getString(3),
                        raceKey = rs.getString(4),
                        genderKey = rs.getString(5),
                        updatedAtMillis = rs.getTimestamp(6).time,
                    )
                }
            }
        }
    }

    override fun getCharacter(userId: String): CharacterResponse? {
        dataSource.connection.use { conn ->
            conn.prepareStatement(
                "SELECT client_id::text, user_id::text, name, race_key, gender_key, updated_at FROM characters WHERE user_id = ?::uuid LIMIT 1",
            ).use { ps ->
                ps.setString(1, userId)
                ps.executeQuery().use { rs ->
                    if (!rs.next()) return null
                    return CharacterResponse(
                        clientId = rs.getString(1),
                        userId = rs.getString(2),
                        name = rs.getString(3),
                        raceKey = rs.getString(4),
                        genderKey = rs.getString(5),
                        updatedAtMillis = rs.getTimestamp(6).time,
                    )
                }
            }
        }
    }

    override fun syncActivityWithPoints(userId: String, request: ActivitySyncRequest): String {
        if (request.activityType !in setOf("running", "cycling")) {
            throw BadRequestException("invalid_activity_type", "Modalidade inválida.")
        }
        val clientUuid = parseUuidOrThrow(request.clientId, "clientId")

        return inTransaction { conn ->
            val characterId: String? = conn.prepareStatement(
                "SELECT id::text FROM characters WHERE user_id = ?::uuid LIMIT 1",
            ).use { ps ->
                ps.setString(1, userId)
                ps.executeQuery().use { rs -> if (rs.next()) rs.getString(1) else null }
            }

            val activityId: String = conn.prepareStatement(
                """
                INSERT INTO activities (
                    id, user_id, character_id, client_id, activity_type, status,
                    started_at, ended_at, active_duration_ms, total_distance_m,
                    average_speed_mps, max_speed_mps, average_pace_sec_per_km,
                    valid_point_count, route_wkt, updated_at
                ) VALUES (
                    ?::uuid, ?::uuid, ?::uuid, ?::uuid, ?, 'completed',
                    ?, ?, ?, ?, ?, ?, ?, ?, ?, now()
                )
                ON CONFLICT (user_id, client_id) DO UPDATE SET
                    character_id = COALESCE(EXCLUDED.character_id, activities.character_id),
                    ended_at = EXCLUDED.ended_at,
                    active_duration_ms = EXCLUDED.active_duration_ms,
                    total_distance_m = EXCLUDED.total_distance_m,
                    average_speed_mps = EXCLUDED.average_speed_mps,
                    max_speed_mps = EXCLUDED.max_speed_mps,
                    average_pace_sec_per_km = EXCLUDED.average_pace_sec_per_km,
                    valid_point_count = EXCLUDED.valid_point_count,
                    route_wkt = EXCLUDED.route_wkt,
                    updated_at = now()
                RETURNING id::text
                """.trimIndent(),
            ).use { ps ->
                ps.setString(1, UUID.randomUUID().toString())
                ps.setString(2, userId)
                if (characterId != null) ps.setString(3, characterId) else ps.setNull(3, Types.VARCHAR)
                ps.setString(4, clientUuid.toString())
                ps.setString(5, request.activityType)
                ps.setTimestamp(6, Timestamp(request.startedAtMillis))
                ps.setTimestamp(7, Timestamp(request.endedAtMillis))
                ps.setLong(8, request.activeDurationMillis.coerceAtLeast(0L))
                ps.setDouble(9, request.totalDistanceMeters.coerceAtLeast(0.0))
                ps.setNullableDouble(10, request.averageSpeedMps)
                ps.setNullableDouble(11, request.maxSpeedMps)
                ps.setNullableDouble(12, request.averagePaceSecondsPerKm)
                ps.setInt(13, request.validPointCount.coerceAtLeast(0))
                if (!request.routeWkt.isNullOrBlank()) ps.setString(14, request.routeWkt) else ps.setNull(14, Types.VARCHAR)
                ps.executeQuery().use { rs ->
                    rs.next()
                    rs.getString(1)
                }
            }

            if (hasPostGis && !request.routeWkt.isNullOrBlank()) {
                conn.prepareStatement(
                    "UPDATE activities SET route_geom = ST_GeogFromText('SRID=4326;' || ?) WHERE id = ?::uuid",
                ).use { ps ->
                    ps.setString(1, request.routeWkt)
                    ps.setString(2, activityId)
                    ps.executeUpdate()
                }
            }

            if (request.points.isNotEmpty()) {
                conn.prepareStatement(
                    """
                    INSERT INTO activity_track_points (
                        activity_id, user_id, point_index, segment_index,
                        latitude, longitude, recorded_at, accuracy_m, speed_mps
                    ) VALUES (?::uuid, ?::uuid, ?, ?, ?, ?, ?, ?, ?)
                    ON CONFLICT (activity_id, point_index) DO NOTHING
                    """.trimIndent(),
                ).use { ps ->
                    for (pt in request.points) {
                        ps.setString(1, activityId)
                        ps.setString(2, userId)
                        ps.setInt(3, pt.pointIndex)
                        ps.setInt(4, pt.segmentIndex)
                        ps.setDouble(5, pt.latitude)
                        ps.setDouble(6, pt.longitude)
                        ps.setTimestamp(7, Timestamp(pt.timestampMillis))
                        ps.setFloat(8, pt.accuracyMeters)
                        if (pt.speedMetersPerSecond != null) {
                            ps.setFloat(9, pt.speedMetersPerSecond)
                        } else {
                            ps.setNull(9, Types.REAL)
                        }
                        ps.addBatch()
                    }
                    ps.executeBatch()
                }
            }

            activityId
        }
    }

    override fun getActivitiesWithPoints(userId: String): List<ActivityWithPointsResponse> {
        dataSource.connection.use { conn ->
            val activities = mutableListOf<ActivityWithPointsResponse>()
            val pointsByActivityId = linkedMapOf<String, MutableList<TrackPointPayload>>()

            conn.prepareStatement(
                """
                SELECT activity_id::text, point_index, segment_index, latitude, longitude,
                       recorded_at, accuracy_m, speed_mps
                FROM activity_track_points
                WHERE user_id = ?::uuid
                ORDER BY activity_id, point_index ASC
                """.trimIndent(),
            ).use { ps ->
                ps.setString(1, userId)
                ps.executeQuery().use { rs ->
                    while (rs.next()) {
                        val actId = rs.getString(1)
                        val speedObj = rs.getObject(8)
                        pointsByActivityId.getOrPut(actId) { mutableListOf() }.add(
                            TrackPointPayload(
                                pointIndex = rs.getInt(2),
                                segmentIndex = rs.getInt(3),
                                latitude = rs.getDouble(4),
                                longitude = rs.getDouble(5),
                                timestampMillis = rs.getTimestamp(6).time,
                                accuracyMeters = rs.getFloat(7),
                                speedMetersPerSecond = (speedObj as? Number)?.toFloat(),
                            ),
                        )
                    }
                }
            }

            val sql = """
                SELECT a.id::text, a.client_id::text, a.user_id::text, a.activity_type, a.status,
                       a.started_at, a.ended_at, a.active_duration_ms, a.total_distance_m,
                       a.average_speed_mps, a.max_speed_mps, a.average_pace_sec_per_km,
                       a.valid_point_count, a.updated_at, l.xp_amount, l.reason_code
                FROM activities a
                LEFT JOIN xp_ledger l
                  ON l.user_id = a.user_id
                 AND l.source_type = 'activity'
                 AND l.source_id = a.id::text
                WHERE a.user_id = ?::uuid
                ORDER BY a.started_at DESC
            """.trimIndent()
            conn.prepareStatement(sql).use { ps ->
                ps.setString(1, userId)
                ps.executeQuery().use { rs ->
                    while (rs.next()) {
                        val id = rs.getString(1)
                        activities.add(
                            ActivityWithPointsResponse(
                                id = id,
                                clientId = rs.getString(2),
                                userId = rs.getString(3),
                                activityType = rs.getString(4),
                                status = rs.getString(5),
                                startedAtMillis = rs.getTimestamp(6).time,
                                endedAtMillis = rs.getTimestamp(7)?.time,
                                activeDurationMillis = rs.getLong(8),
                                totalDistanceMeters = rs.getDouble(9),
                                averageSpeedMps = (rs.getObject(10) as? Number)?.toDouble(),
                                maxSpeedMps = (rs.getObject(11) as? Number)?.toDouble(),
                                averagePaceSecondsPerKm = (rs.getObject(12) as? Number)?.toDouble(),
                                validPointCount = rs.getInt(13),
                                updatedAtMillis = rs.getTimestamp(14).time,
                                xpAwarded = (rs.getObject(15) as? Number)?.toInt(),
                                xpReasonCode = rs.getString(16),
                                points = pointsByActivityId[id].orEmpty(),
                            ),
                        )
                    }
                }
            }
            return activities
        }
    }

    override fun processActivityProgression(
        userId: String,
        clientId: String,
        tzOffsetMinutes: Int,
    ): ProcessProgressionResponse {
        val clientUuid = parseUuidOrThrow(clientId, "clientId")
        val nowMillis = clockMillis()

        return inTransaction { conn ->
            conn.prepareStatement(
                "INSERT INTO character_progression (user_id, total_xp, level, updated_at) VALUES (?::uuid, 0, 1, now()) ON CONFLICT (user_id) DO NOTHING",
            ).use { ps ->
                ps.setString(1, userId)
                ps.executeUpdate()
            }

            val (prevLevel, prevTotalXp) = conn.prepareStatement(
                "SELECT level, total_xp FROM character_progression WHERE user_id = ?::uuid FOR UPDATE",
            ).use { ps ->
                ps.setString(1, userId)
                ps.executeQuery().use { rs ->
                    rs.next()
                    rs.getInt(1) to rs.getInt(2)
                }
            }

            val act = conn.prepareStatement(
                """
                SELECT id::text, activity_type, started_at, ended_at, active_duration_ms,
                       total_distance_m, max_speed_mps
                FROM activities
                WHERE user_id = ?::uuid AND client_id = ?::uuid
                LIMIT 1
                """.trimIndent(),
            ).use { ps ->
                ps.setString(1, userId)
                ps.setString(2, clientUuid.toString())
                ps.executeQuery().use { rs ->
                    if (!rs.next()) throw NotFoundException("activity_not_found", "Atividade não encontrada.")
                    ActivityRow(
                        id = rs.getString(1),
                        type = rs.getString(2),
                        startedAtMillis = rs.getTimestamp(3).time,
                        endedAtMillis = rs.getTimestamp(4).time,
                        activeDurationMillis = rs.getLong(5),
                        totalDistanceMeters = rs.getDouble(6),
                        maxSpeedMps = (rs.getObject(7) as? Number)?.toDouble(),
                    )
                }
            }

            // Idempotência: se já processado, retorna resultado anterior
            conn.prepareStatement(
                "SELECT xp_amount, reason_code FROM xp_ledger WHERE user_id = ?::uuid AND source_type = 'activity' AND source_id = ? LIMIT 1",
            ).use { ps ->
                ps.setString(1, userId)
                ps.setString(2, act.id)
                ps.executeQuery().use { rs ->
                    if (rs.next()) {
                        return@inTransaction ProcessProgressionResponse(
                            alreadyProcessed = true,
                            activityXp = rs.getInt(1),
                            bonusXp = 0,
                            reasonCode = rs.getString(2),
                            previousLevel = prevLevel,
                            newLevel = prevLevel,
                            totalXp = prevTotalXp,
                            leveledUp = false,
                        )
                    }
                }
            }

            val effectiveAtMillis = conn.createStatement().use { st ->
                st.executeQuery("SELECT effective_at FROM progression_config WHERE id = 1").use { rs ->
                    if (rs.next()) rs.getTimestamp(1).time else 0L
                }
            }

            val pointCount = conn.prepareStatement(
                "SELECT count(*) FROM activity_track_points WHERE activity_id = ?::uuid AND user_id = ?::uuid",
            ).use { ps ->
                ps.setString(1, act.id)
                ps.setString(2, userId)
                ps.executeQuery().use { rs -> if (rs.next()) rs.getInt(1) else 0 }
            }

            val hasOverlap = conn.prepareStatement(
                """
                SELECT EXISTS (
                    SELECT 1 FROM activities a
                    JOIN xp_ledger l
                      ON l.user_id = a.user_id
                     AND l.source_type = 'activity'
                     AND l.source_id = a.id::text
                     AND l.reason_code IN ('AWARDED', 'AWARDED_CAPPED', 'DAILY_CAP_REACHED')
                    WHERE a.user_id = ?::uuid
                      AND a.id <> ?::uuid
                      AND a.started_at <= ?
                      AND a.ended_at >= ?
                )
                """.trimIndent(),
            ).use { ps ->
                ps.setString(1, userId)
                ps.setString(2, act.id)
                ps.setTimestamp(3, Timestamp(act.endedAtMillis))
                ps.setTimestamp(4, Timestamp(act.startedAtMillis))
                ps.executeQuery().use { rs -> rs.next() && rs.getBoolean(1) }
            }

            val localDay = ProgressionRules.localDayFor(act.startedAtMillis, tzOffsetMinutes)
            val weekStart = ProgressionRules.weekStartFor(localDay)

            val ineligibilityReason = ProgressionRules.validateEligibility(
                activityType = act.type,
                startedAtMillis = act.startedAtMillis,
                endedAtMillis = act.endedAtMillis,
                activeDurationMillis = act.activeDurationMillis,
                totalDistanceMeters = act.totalDistanceMeters,
                maxSpeedMps = act.maxSpeedMps,
                pointCount = pointCount,
                hasOverlappingEligibleActivity = hasOverlap,
                effectiveAtMillis = effectiveAtMillis,
                nowMillis = nowMillis,
            )

            if (ineligibilityReason != null) {
                insertLedgerEntry(conn, userId, "activity", act.id, 0, ineligibilityReason, localDay)
                return@inTransaction ProcessProgressionResponse(
                    alreadyProcessed = false,
                    activityXp = 0,
                    bonusXp = 0,
                    reasonCode = ineligibilityReason,
                    previousLevel = prevLevel,
                    newLevel = prevLevel,
                    totalXp = prevTotalXp,
                    leveledUp = false,
                )
            }

            val hadEligibleToday = conn.prepareStatement(
                """
                SELECT EXISTS (
                    SELECT 1 FROM xp_ledger
                    WHERE user_id = ?::uuid
                      AND source_type = 'activity'
                      AND activity_day = ?
                      AND reason_code IN ('AWARDED', 'AWARDED_CAPPED', 'DAILY_CAP_REACHED')
                )
                """.trimIndent(),
            ).use { ps ->
                ps.setString(1, userId)
                ps.setDate(2, Date.valueOf(localDay))
                ps.executeQuery().use { rs -> rs.next() && rs.getBoolean(1) }
            }

            val usedTodayXp = conn.prepareStatement(
                "SELECT COALESCE(sum(xp_amount), 0) FROM xp_ledger WHERE user_id = ?::uuid AND source_type = 'activity' AND activity_day = ?",
            ).use { ps ->
                ps.setString(1, userId)
                ps.setDate(2, Date.valueOf(localDay))
                ps.executeQuery().use { rs -> if (rs.next()) rs.getInt(1) else 0 }
            }

            val rawXp = ProgressionRules.calculateRawActivityXp(
                activityType = act.type,
                activeDurationMillis = act.activeDurationMillis,
                totalDistanceMeters = act.totalDistanceMeters,
                isFirstEligibleToday = !hadEligibleToday,
            )
            val (awardedActivityXp, reasonCode) = ProgressionRules.applyDailyCap(rawXp, usedTodayXp)
            insertLedgerEntry(conn, userId, "activity", act.id, awardedActivityXp, reasonCode, localDay)

            var bonusXp = 0
            val completedQuests = mutableListOf<String>()
            val unlockedAchievements = mutableListOf<String>()

            // Atualiza missões semanais
            val weekStats = conn.prepareStatement(
                """
                SELECT
                    count(DISTINCT l.activity_day),
                    COALESCE(sum(CASE WHEN a.activity_type = 'running' THEN a.total_distance_m ELSE 0.0 END), 0.0),
                    COALESCE(sum(CASE WHEN a.activity_type = 'cycling' THEN a.total_distance_m ELSE 0.0 END), 0.0),
                    COALESCE(floor(sum(a.active_duration_ms) / 60000.0)::integer, 0)
                FROM activities a
                JOIN xp_ledger l
                  ON l.user_id = a.user_id
                 AND l.source_type = 'activity'
                 AND l.source_id = a.id::text
                 AND l.reason_code IN ('AWARDED', 'AWARDED_CAPPED', 'DAILY_CAP_REACHED')
                WHERE a.user_id = ?::uuid
                  AND l.activity_day >= ?
                  AND l.activity_day < ?
                """.trimIndent(),
            ).use { ps ->
                ps.setString(1, userId)
                ps.setDate(2, Date.valueOf(weekStart))
                ps.setDate(3, Date.valueOf(weekStart.plusDays(7)))
                ps.executeQuery().use { rs ->
                    rs.next()
                    WeekStats(rs.getInt(1), rs.getDouble(2), rs.getDouble(3), rs.getInt(4))
                }
            }
            val weekDistPct = floor(((weekStats.runMeters / 5_000.0) + (weekStats.cycleMeters / 15_000.0)) * 100.0)
                .toInt()
                .coerceIn(0, 100)

            val questCatalog = loadQuestCatalog(conn)
            for (q in questCatalog) {
                val progress = when (q.code) {
                    "weekly_3_days" -> minOf(q.targetValue, weekStats.distinctDays)
                    "weekly_distance" -> minOf(q.targetValue, weekDistPct)
                    "weekly_active_minutes" -> minOf(q.targetValue, weekStats.activeMinutes)
                    else -> 0
                }
                val alreadyDone = conn.prepareStatement(
                    "SELECT completed_at IS NOT NULL FROM user_quests WHERE user_id = ?::uuid AND quest_code = ? AND week_start = ?",
                ).use { ps ->
                    ps.setString(1, userId)
                    ps.setString(2, q.code)
                    ps.setDate(3, Date.valueOf(weekStart))
                    ps.executeQuery().use { rs -> rs.next() && rs.getBoolean(1) }
                }

                conn.prepareStatement(
                    """
                    INSERT INTO user_quests (user_id, quest_code, week_start, progress_value, target_value, completed_at, updated_at)
                    VALUES (?::uuid, ?, ?, ?, ?, ?, now())
                    ON CONFLICT (user_id, quest_code, week_start) DO UPDATE SET
                        progress_value = GREATEST(user_quests.progress_value, EXCLUDED.progress_value),
                        completed_at = COALESCE(user_quests.completed_at, EXCLUDED.completed_at),
                        updated_at = now()
                    """.trimIndent(),
                ).use { ps ->
                    ps.setString(1, userId)
                    ps.setString(2, q.code)
                    ps.setDate(3, Date.valueOf(weekStart))
                    ps.setInt(4, progress)
                    ps.setInt(5, q.targetValue)
                    if (progress >= q.targetValue) ps.setTimestamp(6, Timestamp(nowMillis)) else ps.setNull(6, Types.TIMESTAMP)
                    ps.executeUpdate()
                }

                if (!alreadyDone && progress >= q.targetValue) {
                    val inserted = insertLedgerEntry(
                        conn, userId, "quest", "${q.code}:$weekStart", q.rewardXp, "QUEST_COMPLETED", localDay,
                    )
                    if (inserted) {
                        bonusXp += q.rewardXp
                        completedQuests.add(q.code)
                    }
                }
            }

            // Avalia conquistas permanentes com bônus de XP
            val totals = conn.prepareStatement(
                """
                SELECT
                    count(*) FILTER (WHERE a.activity_type = 'running'),
                    count(*) FILTER (WHERE a.activity_type = 'cycling'),
                    COALESCE(sum(a.total_distance_m), 0.0)
                FROM activities a
                JOIN xp_ledger l
                  ON l.user_id = a.user_id
                 AND l.source_type = 'activity'
                 AND l.source_id = a.id::text
                 AND l.reason_code IN ('AWARDED', 'AWARDED_CAPPED', 'DAILY_CAP_REACHED')
                WHERE a.user_id = ?::uuid
                """.trimIndent(),
            ).use { ps ->
                ps.setString(1, userId)
                ps.executeQuery().use { rs ->
                    rs.next()
                    Triple(rs.getInt(1), rs.getInt(2), rs.getDouble(3))
                }
            }
            val totalCompletedQuests = conn.prepareStatement(
                "SELECT count(*) FROM user_quests WHERE user_id = ?::uuid AND completed_at IS NOT NULL",
            ).use { ps ->
                ps.setString(1, userId)
                ps.executeQuery().use { rs -> if (rs.next()) rs.getInt(1) else 0 }
            }

            val achCatalog = loadAchievementCatalog(conn)
            for (ach in achCatalog) {
                val qualified = when (ach.code) {
                    "first_run" -> totals.first >= 1
                    "first_ride" -> totals.second >= 1
                    "versatile_explorer" -> totals.first >= 1 && totals.second >= 1
                    "steady_rhythm" -> totalCompletedQuests >= 1
                    "ten_leagues" -> totals.third >= 50_000.0
                    else -> false
                }
                if (qualified) {
                    val unlockedNow = conn.prepareStatement(
                        "INSERT INTO user_achievements (user_id, achievement_code, unlocked_at) VALUES (?::uuid, ?, now()) ON CONFLICT DO NOTHING",
                    ).use { ps ->
                        ps.setString(1, userId)
                        ps.setString(2, ach.code)
                        ps.executeUpdate() > 0
                    }
                    if (unlockedNow) {
                        val inserted = insertLedgerEntry(
                            conn, userId, "achievement", ach.code, ach.rewardXp, "ACHIEVEMENT_UNLOCKED", localDay,
                        )
                        if (inserted) {
                            bonusXp += ach.rewardXp
                            unlockedAchievements.add(ach.code)
                        }
                    }
                }
            }

            val newTotalXp = conn.prepareStatement(
                "SELECT COALESCE(sum(xp_amount), 0) FROM xp_ledger WHERE user_id = ?::uuid",
            ).use { ps ->
                ps.setString(1, userId)
                ps.executeQuery().use { rs -> if (rs.next()) rs.getInt(1) else 0 }
            }
            val newLevel = ProgressionRules.computeLevelForXp(newTotalXp)

            conn.prepareStatement(
                "UPDATE character_progression SET total_xp = ?, level = ?, updated_at = now() WHERE user_id = ?::uuid",
            ).use { ps ->
                ps.setInt(1, newTotalXp)
                ps.setInt(2, newLevel)
                ps.setString(3, userId)
                ps.executeUpdate()
            }

            ProcessProgressionResponse(
                alreadyProcessed = false,
                activityXp = awardedActivityXp,
                bonusXp = bonusXp,
                reasonCode = reasonCode,
                previousLevel = prevLevel,
                newLevel = newLevel,
                totalXp = newTotalXp,
                leveledUp = newLevel > prevLevel,
                completedQuests = completedQuests,
                unlockedAchievements = unlockedAchievements,
            )
        }
    }

    override fun getProgressionSnapshot(userId: String, tzOffsetMinutes: Int): ProgressionSnapshotResponse {
        val currentWeekStart = ProgressionRules.weekStartFor(
            ProgressionRules.localDayFor(clockMillis(), tzOffsetMinutes),
        )
        dataSource.connection.use { conn ->
            val progression = conn.prepareStatement(
                "SELECT total_xp, level, updated_at FROM character_progression WHERE user_id = ?::uuid LIMIT 1",
            ).use { ps ->
                ps.setString(1, userId)
                ps.executeQuery().use { rs ->
                    if (rs.next()) {
                        CharacterProgressionDto(rs.getInt(1), rs.getInt(2), rs.getTimestamp(3).time)
                    } else {
                        CharacterProgressionDto(0, 1, 0L)
                    }
                }
            }

            val userQuests = mutableMapOf<String, Pair<Int, Boolean>>()
            conn.prepareStatement(
                "SELECT quest_code, progress_value, completed_at IS NOT NULL FROM user_quests WHERE user_id = ?::uuid AND week_start = ?",
            ).use { ps ->
                ps.setString(1, userId)
                ps.setDate(2, Date.valueOf(currentWeekStart))
                ps.executeQuery().use { rs ->
                    while (rs.next()) {
                        userQuests[rs.getString(1)] = rs.getInt(2) to rs.getBoolean(3)
                    }
                }
            }

            val quests = loadQuestCatalog(conn).map { q ->
                val state = userQuests[q.code]
                QuestProgressDto(
                    code = q.code,
                    title = q.title,
                    description = q.description,
                    weekStartIso = currentWeekStart.toString(),
                    progressValue = state?.first ?: 0,
                    targetValue = q.targetValue,
                    rewardXp = q.rewardXp,
                    unitLabel = q.unitLabel,
                    isCompleted = state?.second ?: false,
                    sortOrder = q.sortOrder,
                )
            }

            val unlockedMap = mutableMapOf<String, Long>()
            conn.prepareStatement(
                "SELECT achievement_code, unlocked_at FROM user_achievements WHERE user_id = ?::uuid",
            ).use { ps ->
                ps.setString(1, userId)
                ps.executeQuery().use { rs ->
                    while (rs.next()) {
                        unlockedMap[rs.getString(1)] = rs.getTimestamp(2).time
                    }
                }
            }

            val achievements = loadAchievementCatalog(conn).map { a ->
                val unlockedAt = unlockedMap[a.code]
                AchievementProgressDto(
                    code = a.code,
                    title = a.title,
                    description = a.description,
                    rewardXp = a.rewardXp,
                    isUnlocked = unlockedAt != null,
                    unlockedAtMillis = unlockedAt,
                    sortOrder = a.sortOrder,
                )
            }

            return ProgressionSnapshotResponse(
                progression = progression,
                quests = quests,
                achievements = achievements,
            )
        }
    }

    private fun insertLedgerEntry(
        conn: Connection,
        userId: String,
        sourceType: String,
        sourceId: String,
        xpAmount: Int,
        reasonCode: String,
        activityDay: java.time.LocalDate,
    ): Boolean {
        return conn.prepareStatement(
            """
            INSERT INTO xp_ledger (user_id, source_type, source_id, xp_amount, reason_code, activity_day)
            VALUES (?::uuid, ?, ?, ?, ?, ?)
            ON CONFLICT (user_id, source_type, source_id) DO NOTHING
            """.trimIndent(),
        ).use { ps ->
            ps.setString(1, userId)
            ps.setString(2, sourceType)
            ps.setString(3, sourceId)
            ps.setInt(4, xpAmount)
            ps.setString(5, reasonCode)
            ps.setDate(6, Date.valueOf(activityDay))
            ps.executeUpdate() > 0
        }
    }

    private fun loadQuestCatalog(conn: Connection): List<QuestCatalogItem> {
        val list = mutableListOf<QuestCatalogItem>()
        conn.createStatement().use { st ->
            st.executeQuery(
                "SELECT code, title, description, target_value, reward_xp, unit_label, sort_order FROM quest_catalog ORDER BY sort_order ASC",
            ).use { rs ->
                while (rs.next()) {
                    list.add(
                        QuestCatalogItem(
                            code = rs.getString(1),
                            title = rs.getString(2),
                            description = rs.getString(3),
                            targetValue = rs.getInt(4),
                            rewardXp = rs.getInt(5),
                            unitLabel = rs.getString(6),
                            sortOrder = rs.getInt(7),
                        ),
                    )
                }
            }
        }
        return list
    }

    private fun loadAchievementCatalog(conn: Connection): List<AchievementCatalogItem> {
        val list = mutableListOf<AchievementCatalogItem>()
        conn.createStatement().use { st ->
            st.executeQuery(
                "SELECT code, title, description, reward_xp, sort_order FROM achievement_catalog ORDER BY sort_order ASC",
            ).use { rs ->
                while (rs.next()) {
                    list.add(
                        AchievementCatalogItem(
                            code = rs.getString(1),
                            title = rs.getString(2),
                            description = rs.getString(3),
                            rewardXp = rs.getInt(4),
                            sortOrder = rs.getInt(5),
                        ),
                    )
                }
            }
        }
        return list
    }

    private fun <T> inTransaction(block: (Connection) -> T): T {
        dataSource.connection.use { conn ->
            val previousAutoCommit = conn.autoCommit
            conn.autoCommit = false
            return try {
                val result = block(conn)
                conn.commit()
                result
            } catch (e: Throwable) {
                runCatching { conn.rollback() }
                throw e
            } finally {
                conn.autoCommit = previousAutoCommit
            }
        }
    }

    private fun parseUuidOrThrow(raw: String, field: String): UUID =
        runCatching { UUID.fromString(raw) }
            .getOrElse { throw BadRequestException("invalid_$field", "UUID inválido em $field.") }

    private fun java.sql.PreparedStatement.setNullableDouble(index: Int, value: Double?) {
        if (value != null && value.isFinite()) setDouble(index, value) else setNull(index, Types.DOUBLE)
    }

    private data class ActivityRow(
        val id: String,
        val type: String,
        val startedAtMillis: Long,
        val endedAtMillis: Long,
        val activeDurationMillis: Long,
        val totalDistanceMeters: Double,
        val maxSpeedMps: Double?,
    )

    private data class WeekStats(
        val distinctDays: Int,
        val runMeters: Double,
        val cycleMeters: Double,
        val activeMinutes: Int,
    )

    private data class QuestCatalogItem(
        val code: String,
        val title: String,
        val description: String,
        val targetValue: Int,
        val rewardXp: Int,
        val unitLabel: String,
        val sortOrder: Int,
    )

    private data class AchievementCatalogItem(
        val code: String,
        val title: String,
        val description: String,
        val rewardXp: Int,
        val sortOrder: Int,
    )
}
