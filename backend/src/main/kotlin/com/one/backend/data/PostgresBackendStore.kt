package com.one.backend.data

import com.one.backend.avatar.AvatarCosmeticCatalog
import com.one.backend.kingdom.KingdomRules
import com.one.backend.model.AchievementProgressDto
import com.one.backend.model.ActivitySyncRequest
import com.one.backend.model.ActivityWithPointsResponse
import com.one.backend.model.AvatarCosmeticItemDto
import com.one.backend.model.AvatarLoadoutDto
import com.one.backend.model.AvatarOverviewResponse
import com.one.backend.model.CharacterProgressionDto
import com.one.backend.model.CharacterResponse
import com.one.backend.model.CharacterUpsertRequest
import com.one.backend.model.CreateKingdomRequest
import com.one.backend.model.KingdomDetailResponse
import com.one.backend.model.KingdomLeaderboardEntryDto
import com.one.backend.model.KingdomOverviewResponse
import com.one.backend.model.KingdomRoutePointDto
import com.one.backend.model.KingdomSummaryDto
import com.one.backend.model.KingdomTributeDto
import com.one.backend.model.ProcessProgressionResponse
import com.one.backend.model.ProgressionSnapshotResponse
import com.one.backend.model.QuestProgressDto
import com.one.backend.model.TrackPointPayload
import com.one.backend.model.UpdateAvatarLoadoutRequest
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

            if (request.points.size >= KingdomRules.MIN_KINGDOM_POINTS) {
                evaluateActivityAgainstKingdoms(
                    conn = conn,
                    userId = userId,
                    activityId = activityId,
                    activityType = request.activityType,
                    points = request.points,
                )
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
        inTransaction { conn ->
            settleWeeklyKingdomTributes(conn = conn, userId = userId, tzOffsetMinutes = tzOffsetMinutes)
        }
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

    override fun createKingdom(userId: String, request: CreateKingdomRequest): KingdomDetailResponse {
        val trimmedName = request.name.trim()
        if (trimmedName.length < KingdomRules.NAME_MIN_LENGTH ||
            trimmedName.length > KingdomRules.NAME_MAX_LENGTH ||
            trimmedName.contains('\n') ||
            trimmedName.contains('\r')
        ) {
            throw BadRequestException(
                "invalid_kingdom_name",
                "O nome do reino deve ter entre ${KingdomRules.NAME_MIN_LENGTH} e ${KingdomRules.NAME_MAX_LENGTH} caracteres.",
            )
        }
        val trimmedDesc = request.description.trim()
        if (trimmedDesc.length > KingdomRules.DESCRIPTION_MAX_LENGTH) {
            throw BadRequestException(
                "invalid_kingdom_description",
                "A descrição deve ter no máximo ${KingdomRules.DESCRIPTION_MAX_LENGTH} caracteres.",
            )
        }
        val sourceClientUuid = parseUuidOrThrow(request.sourceActivityClientId, "sourceActivityClientId")

        val createdKingdomId = inTransaction { conn ->
            val createdCount = conn.prepareStatement(
                "SELECT count(*) FROM kingdoms WHERE creator_user_id = ?::uuid",
            ).use { ps ->
                ps.setString(1, userId)
                ps.executeQuery().use { rs -> if (rs.next()) rs.getInt(1) else 0 }
            }
            if (createdCount >= KingdomRules.MAX_KINGDOMS_PER_USER) {
                throw ConflictException(
                    "kingdom_limit_reached",
                    "Você atingiu o limite de ${KingdomRules.MAX_KINGDOMS_PER_USER} reinos criados.",
                )
            }

            val activity = conn.prepareStatement(
                """
                SELECT id::text, activity_type, started_at, ended_at, active_duration_ms, total_distance_m
                FROM activities
                WHERE user_id = ?::uuid AND client_id = ?::uuid
                LIMIT 1
                """.trimIndent(),
            ).use { ps ->
                ps.setString(1, userId)
                ps.setString(2, sourceClientUuid.toString())
                ps.executeQuery().use { rs ->
                    if (!rs.next()) null
                    else ActivityRow(
                        id = rs.getString(1),
                        type = rs.getString(2),
                        startedAtMillis = rs.getTimestamp(3).time,
                        endedAtMillis = rs.getTimestamp(4).time,
                        activeDurationMillis = rs.getLong(5),
                        totalDistanceMeters = rs.getDouble(6),
                        maxSpeedMps = null,
                    )
                }
            } ?: throw NotFoundException("activity_not_found", "Atividade sincronizada não encontrada.")

            if (activity.totalDistanceMeters < KingdomRules.MIN_KINGDOM_DISTANCE_METERS) {
                throw BadRequestException(
                    "kingdom_route_too_short",
                    "A rota precisa ter pelo menos ${KingdomRules.MIN_KINGDOM_DISTANCE_METERS.toInt()} metros para formar um reino.",
                )
            }

            val duplicateExists = conn.prepareStatement(
                "SELECT 1 FROM kingdoms WHERE creator_user_id = ?::uuid AND source_activity_id = ?::uuid LIMIT 1",
            ).use { ps ->
                ps.setString(1, userId)
                ps.setString(2, activity.id)
                ps.executeQuery().use { rs -> rs.next() }
            }
            if (duplicateExists) {
                throw ConflictException(
                    "kingdom_already_exists",
                    "Esta atividade já foi usada para criar um reino.",
                )
            }

            val points = mutableListOf<TrackPointPayload>()
            conn.prepareStatement(
                """
                SELECT point_index, segment_index, latitude, longitude, recorded_at, accuracy_m, speed_mps
                FROM activity_track_points
                WHERE activity_id = ?::uuid
                ORDER BY point_index ASC
                """.trimIndent(),
            ).use { ps ->
                ps.setString(1, activity.id)
                ps.executeQuery().use { rs ->
                    while (rs.next()) {
                        points += TrackPointPayload(
                            pointIndex = rs.getInt(1),
                            segmentIndex = rs.getInt(2),
                            latitude = rs.getDouble(3),
                            longitude = rs.getDouble(4),
                            timestampMillis = rs.getTimestamp(5).time,
                            accuracyMeters = rs.getFloat(6),
                            speedMetersPerSecond = rs.getObject(7)?.let { (it as Number).toFloat() },
                        )
                    }
                }
            }
            if (points.size < KingdomRules.MIN_KINGDOM_POINTS) {
                throw BadRequestException(
                    "kingdom_insufficient_points",
                    "A atividade precisa ter pelo menos ${KingdomRules.MIN_KINGDOM_POINTS} pontos GPS válidos.",
                )
            }

            val foundingTimeMs = activity.activeDurationMillis
                .takeIf { it >= KingdomRules.MIN_MATCH_DURATION_MS }
                ?: (activity.endedAtMillis - activity.startedAtMillis)
            if (foundingTimeMs < KingdomRules.MIN_MATCH_DURATION_MS) {
                throw BadRequestException("kingdom_duration_too_short", "Duração insuficiente para fundar um reino.")
            }
            val avgSpeedMps = activity.totalDistanceMeters / (foundingTimeMs / 1_000.0)
            if (!KingdomRules.isPlausibleSpeed(activity.type, avgSpeedMps)) {
                throw BadRequestException(
                    "kingdom_implausible_speed",
                    "A velocidade média desta atividade não é compatível com a modalidade.",
                )
            }

            val checkpoints = KingdomRules.sampleCheckpoints(points)
            val startCp = checkpoints.first()
            val endCp = checkpoints.last()
            val kingdomId = UUID.randomUUID().toString()

            conn.prepareStatement(
                """
                INSERT INTO kingdoms (
                    id, creator_user_id, source_activity_id, name, description,
                    activity_type, distance_m, start_lat, start_lng, end_lat, end_lng,
                    master_user_id, master_best_time_ms, created_at, updated_at
                ) VALUES (
                    ?::uuid, ?::uuid, ?::uuid, ?, ?,
                    ?, ?, ?, ?, ?, ?,
                    ?::uuid, ?, now(), now()
                )
                """.trimIndent(),
            ).use { ps ->
                ps.setString(1, kingdomId)
                ps.setString(2, userId)
                ps.setString(3, activity.id)
                ps.setString(4, trimmedName)
                ps.setString(5, trimmedDesc)
                ps.setString(6, activity.type)
                ps.setDouble(7, activity.totalDistanceMeters)
                ps.setDouble(8, startCp.latitude)
                ps.setDouble(9, startCp.longitude)
                ps.setDouble(10, endCp.latitude)
                ps.setDouble(11, endCp.longitude)
                ps.setString(12, userId)
                ps.setLong(13, foundingTimeMs)
                ps.executeUpdate()
            }

            conn.prepareStatement(
                "INSERT INTO kingdom_route_points (kingdom_id, point_index, latitude, longitude) VALUES (?::uuid, ?, ?, ?)",
            ).use { ps ->
                for (cp in checkpoints) {
                    ps.setString(1, kingdomId)
                    ps.setInt(2, cp.pointIndex)
                    ps.setDouble(3, cp.latitude)
                    ps.setDouble(4, cp.longitude)
                    ps.addBatch()
                }
                ps.executeBatch()
            }

            conn.prepareStatement(
                """
                INSERT INTO kingdom_attempts (
                    kingdom_id, user_id, best_activity_id, best_time_ms, average_speed_mps, achieved_at, updated_at
                ) VALUES (?::uuid, ?::uuid, ?::uuid, ?, ?, ?, now())
                """.trimIndent(),
            ).use { ps ->
                ps.setString(1, kingdomId)
                ps.setString(2, userId)
                ps.setString(3, activity.id)
                ps.setLong(4, foundingTimeMs)
                ps.setDouble(5, avgSpeedMps)
                ps.setTimestamp(6, Timestamp(activity.endedAtMillis))
                ps.executeUpdate()
            }

            kingdomId
        }

        return getKingdomDetail(userId = userId, kingdomId = createdKingdomId)
    }

    override fun getKingdomOverview(
        userId: String,
        activityType: String?,
        tzOffsetMinutes: Int,
    ): KingdomOverviewResponse {
        val normalizedType = activityType?.trim()?.lowercase()?.takeIf { it.isNotEmpty() }
        if (normalizedType != null && normalizedType !in setOf("running", "cycling")) {
            throw BadRequestException("invalid_activity_type", "Modalidade de filtro inválida.")
        }

        val newlyAwardedXp = inTransaction { conn ->
            settleWeeklyKingdomTributes(conn = conn, userId = userId, tzOffsetMinutes = tzOffsetMinutes)
        }

        dataSource.connection.use { conn ->
            val kingdoms = loadKingdomSummaries(conn = conn, userId = userId, activityType = normalizedType)
            val dominatedCount = conn.prepareStatement(
                "SELECT count(*) FROM kingdoms WHERE master_user_id = ?::uuid",
            ).use { ps ->
                ps.setString(1, userId)
                ps.executeQuery().use { rs -> if (rs.next()) rs.getInt(1) else 0 }
            }

            val tributes = mutableListOf<KingdomTributeDto>()
            conn.prepareStatement(
                """
                SELECT kingdom_id::text, kingdom_name, week_start, xp_awarded, cosmetic_reward_code, awarded_at
                FROM kingdom_weekly_tributes
                WHERE user_id = ?::uuid
                ORDER BY week_start DESC, awarded_at DESC
                LIMIT 20
                """.trimIndent(),
            ).use { ps ->
                ps.setString(1, userId)
                ps.executeQuery().use { rs ->
                    while (rs.next()) {
                        tributes += KingdomTributeDto(
                            kingdomId = rs.getString(1),
                            kingdomName = rs.getString(2),
                            weekStartIso = rs.getDate(3).toLocalDate().toString(),
                            xpAwarded = rs.getInt(4),
                            cosmeticRewardCode = rs.getString(5),
                            awardedAtMillis = rs.getTimestamp(6).time,
                        )
                    }
                }
            }

            return KingdomOverviewResponse(
                kingdoms = kingdoms,
                weeklyDominionXpPerKingdom = KingdomRules.WEEKLY_DOMINION_XP_PER_KINGDOM,
                weeklyDominionMaxKingdoms = KingdomRules.WEEKLY_DOMINION_MAX_KINGDOMS,
                dominatedKingdomCount = dominatedCount,
                newlyAwardedTributeXp = newlyAwardedXp,
                weeklyTributes = tributes,
            )
        }
    }

    override fun getKingdomDetail(userId: String, kingdomId: String): KingdomDetailResponse {
        val kingdomUuid = parseUuidOrThrow(kingdomId, "kingdomId")
        dataSource.connection.use { conn ->
            val summary = loadKingdomSummaries(
                conn = conn,
                userId = userId,
                activityType = null,
                onlyKingdomId = kingdomUuid.toString(),
            ).firstOrNull() ?: throw NotFoundException("kingdom_not_found", "Reino não encontrado.")

            val routePoints = mutableListOf<KingdomRoutePointDto>()
            conn.prepareStatement(
                """
                SELECT point_index, latitude, longitude
                FROM kingdom_route_points
                WHERE kingdom_id = ?::uuid
                ORDER BY point_index ASC
                """.trimIndent(),
            ).use { ps ->
                ps.setString(1, kingdomUuid.toString())
                ps.executeQuery().use { rs ->
                    while (rs.next()) {
                        routePoints += KingdomRoutePointDto(
                            pointIndex = rs.getInt(1),
                            latitude = rs.getDouble(2),
                            longitude = rs.getDouble(3),
                        )
                    }
                }
            }

            val leaderboard = mutableListOf<KingdomLeaderboardEntryDto>()
            conn.prepareStatement(
                """
                SELECT ka.user_id::text, COALESCE(c.name, 'Viajante'), COALESCE(c.race_key, 'humano'),
                       COALESCE(c.gender_key, 'masculino'), ka.best_time_ms, ka.average_speed_mps, ka.achieved_at
                FROM kingdom_attempts ka
                LEFT JOIN characters c ON c.user_id = ka.user_id
                WHERE ka.kingdom_id = ?::uuid
                ORDER BY ka.best_time_ms ASC, ka.achieved_at ASC
                LIMIT ?
                """.trimIndent(),
            ).use { ps ->
                ps.setString(1, kingdomUuid.toString())
                ps.setInt(2, KingdomRules.LEADERBOARD_LIMIT)
                ps.executeQuery().use { rs ->
                    var rank = 1
                    while (rs.next()) {
                        val rowUserId = rs.getString(1)
                        leaderboard += KingdomLeaderboardEntryDto(
                            rank = rank,
                            characterName = rs.getString(2),
                            raceKey = rs.getString(3),
                            genderKey = rs.getString(4),
                            bestTimeMillis = rs.getLong(5),
                            averageSpeedMps = rs.getDouble(6),
                            achievedAtMillis = rs.getTimestamp(7).time,
                            isCurrentUser = rowUserId == userId,
                            isMaster = rank == 1,
                        )
                        rank++
                    }
                }
            }

            return KingdomDetailResponse(
                kingdom = summary,
                routePoints = routePoints,
                leaderboard = leaderboard,
            )
        }
    }

    override fun deleteKingdom(userId: String, kingdomId: String) {
        val kingdomUuid = parseUuidOrThrow(kingdomId, "kingdomId")
        inTransaction { conn ->
            val ownerId = conn.prepareStatement(
                "SELECT creator_user_id::text FROM kingdoms WHERE id = ?::uuid LIMIT 1",
            ).use { ps ->
                ps.setString(1, kingdomUuid.toString())
                ps.executeQuery().use { rs -> if (rs.next()) rs.getString(1) else null }
            } ?: throw NotFoundException("kingdom_not_found", "Reino não encontrado.")

            if (ownerId != userId) {
                throw BadRequestException("not_kingdom_creator", "Apenas o criador pode excluir este reino.")
            }

            conn.prepareStatement("DELETE FROM kingdoms WHERE id = ?::uuid").use { ps ->
                ps.setString(1, kingdomUuid.toString())
                ps.executeUpdate()
            }
        }
    }

    private fun loadKingdomSummaries(
        conn: Connection,
        userId: String,
        activityType: String?,
        onlyKingdomId: String? = null,
    ): List<KingdomSummaryDto> {
        val whereClauses = mutableListOf<String>()
        if (activityType != null) whereClauses += "k.activity_type = ?"
        if (onlyKingdomId != null) whereClauses += "k.id = ?::uuid"
        val whereSql = if (whereClauses.isEmpty()) "" else "WHERE " + whereClauses.joinToString(" AND ")

        val sql = """
            SELECT
                k.id::text,
                k.name,
                k.description,
                k.activity_type,
                k.distance_m,
                (k.creator_user_id = ?::uuid) AS is_creator,
                mc.name AS master_name,
                mc.race_key AS master_race,
                mc.gender_key AS master_gender,
                k.master_best_time_ms,
                (k.master_user_id = ?::uuid) AS is_user_master,
                ua.best_time_ms AS user_best_time_ms,
                CASE
                    WHEN ua.user_id IS NULL THEN NULL
                    ELSE (
                        SELECT count(*) + 1
                        FROM kingdom_attempts other_a
                        WHERE other_a.kingdom_id = k.id
                          AND (
                              other_a.best_time_ms < ua.best_time_ms
                              OR (other_a.best_time_ms = ua.best_time_ms AND other_a.achieved_at < ua.achieved_at)
                          )
                    )
                END AS user_rank,
                (SELECT count(*) FROM kingdom_attempts all_a WHERE all_a.kingdom_id = k.id) AS participant_count,
                k.created_at
            FROM kingdoms k
            LEFT JOIN characters mc ON mc.user_id = k.master_user_id
            LEFT JOIN kingdom_attempts ua ON ua.kingdom_id = k.id AND ua.user_id = ?::uuid
            $whereSql
            ORDER BY (k.master_user_id = ?::uuid) DESC, k.created_at DESC
        """.trimIndent()

        val result = mutableListOf<KingdomSummaryDto>()
        conn.prepareStatement(sql).use { ps ->
            var idx = 1
            ps.setString(idx++, userId)
            ps.setString(idx++, userId)
            ps.setString(idx++, userId)
            if (activityType != null) ps.setString(idx++, activityType)
            if (onlyKingdomId != null) ps.setString(idx++, onlyKingdomId)
            ps.setString(idx, userId)

            ps.executeQuery().use { rs ->
                while (rs.next()) {
                    result += KingdomSummaryDto(
                        id = rs.getString(1),
                        name = rs.getString(2),
                        description = rs.getString(3),
                        activityType = rs.getString(4),
                        distanceMeters = rs.getDouble(5),
                        isCreator = rs.getBoolean(6),
                        masterCharacterName = rs.getString(7),
                        masterRaceKey = rs.getString(8),
                        masterGenderKey = rs.getString(9),
                        masterBestTimeMillis = rs.getObject(10)?.let { (it as Number).toLong() },
                        isCurrentUserMaster = rs.getBoolean(11),
                        currentUserBestTimeMillis = rs.getObject(12)?.let { (it as Number).toLong() },
                        currentUserRank = rs.getObject(13)?.let { (it as Number).toInt() },
                        participantCount = rs.getInt(14),
                        createdAtMillis = rs.getTimestamp(15).time,
                    )
                }
            }
        }
        return result
    }

    private fun evaluateActivityAgainstKingdoms(
        conn: Connection,
        userId: String,
        activityId: String,
        activityType: String,
        points: List<TrackPointPayload>,
    ) {
        val candidateKingdoms = mutableListOf<Pair<String, Double>>()
        conn.prepareStatement(
            "SELECT id::text, distance_m FROM kingdoms WHERE activity_type = ?",
        ).use { ps ->
            ps.setString(1, activityType)
            ps.executeQuery().use { rs ->
                while (rs.next()) {
                    candidateKingdoms += rs.getString(1) to rs.getDouble(2)
                }
            }
        }
        if (candidateKingdoms.isEmpty()) return

        for ((kingdomId, distanceMeters) in candidateKingdoms) {
            val checkpoints = mutableListOf<KingdomRoutePointDto>()
            conn.prepareStatement(
                "SELECT point_index, latitude, longitude FROM kingdom_route_points WHERE kingdom_id = ?::uuid ORDER BY point_index ASC",
            ).use { ps ->
                ps.setString(1, kingdomId)
                ps.executeQuery().use { rs ->
                    while (rs.next()) {
                        checkpoints += KingdomRoutePointDto(
                            pointIndex = rs.getInt(1),
                            latitude = rs.getDouble(2),
                            longitude = rs.getDouble(3),
                        )
                    }
                }
            }

            val match = KingdomRules.matchActivityAgainstKingdom(
                activityType = activityType,
                kingdomDistanceMeters = distanceMeters,
                checkpoints = checkpoints,
                activityPoints = points,
            ) ?: continue

            conn.prepareStatement(
                """
                INSERT INTO kingdom_attempts (
                    kingdom_id, user_id, best_activity_id, best_time_ms, average_speed_mps, achieved_at, updated_at
                ) VALUES (?::uuid, ?::uuid, ?::uuid, ?, ?, now(), now())
                ON CONFLICT (kingdom_id, user_id) DO UPDATE SET
                    best_activity_id = CASE
                        WHEN EXCLUDED.best_time_ms < kingdom_attempts.best_time_ms THEN EXCLUDED.best_activity_id
                        ELSE kingdom_attempts.best_activity_id
                    END,
                    average_speed_mps = CASE
                        WHEN EXCLUDED.best_time_ms < kingdom_attempts.best_time_ms THEN EXCLUDED.average_speed_mps
                        ELSE kingdom_attempts.average_speed_mps
                    END,
                    achieved_at = CASE
                        WHEN EXCLUDED.best_time_ms < kingdom_attempts.best_time_ms THEN EXCLUDED.achieved_at
                        ELSE kingdom_attempts.achieved_at
                    END,
                    best_time_ms = LEAST(kingdom_attempts.best_time_ms, EXCLUDED.best_time_ms),
                    updated_at = now()
                """.trimIndent(),
            ).use { ps ->
                ps.setString(1, kingdomId)
                ps.setString(2, userId)
                ps.setString(3, activityId)
                ps.setLong(4, match.elapsedTimeMillis)
                ps.setDouble(5, match.averageSpeedMps)
                ps.executeUpdate()
            }

            refreshKingdomMaster(conn = conn, kingdomId = kingdomId)
        }
    }

    private fun refreshKingdomMaster(conn: Connection, kingdomId: String) {
        val topAttempt = conn.prepareStatement(
            """
            SELECT user_id::text, best_time_ms
            FROM kingdom_attempts
            WHERE kingdom_id = ?::uuid
            ORDER BY best_time_ms ASC, achieved_at ASC
            LIMIT 1
            """.trimIndent(),
        ).use { ps ->
            ps.setString(1, kingdomId)
            ps.executeQuery().use { rs ->
                if (rs.next()) rs.getString(1) to rs.getLong(2) else null
            }
        }

        conn.prepareStatement(
            "UPDATE kingdoms SET master_user_id = ?::uuid, master_best_time_ms = ?, updated_at = now() WHERE id = ?::uuid",
        ).use { ps ->
            if (topAttempt != null) {
                ps.setString(1, topAttempt.first)
                ps.setLong(2, topAttempt.second)
            } else {
                ps.setNull(1, Types.VARCHAR)
                ps.setNull(2, Types.BIGINT)
            }
            ps.setString(3, kingdomId)
            ps.executeUpdate()
        }
    }

    private fun settleWeeklyKingdomTributes(
        conn: Connection,
        userId: String,
        tzOffsetMinutes: Int,
    ): Int {
        val localDay = ProgressionRules.localDayFor(clockMillis(), tzOffsetMinutes)
        val weekStart = ProgressionRules.weekStartFor(localDay)
        val weekStartDate = Date.valueOf(weekStart)

        val alreadyAwardedCount = conn.prepareStatement(
            "SELECT count(*) FROM kingdom_weekly_tributes WHERE user_id = ?::uuid AND week_start = ?",
        ).use { ps ->
            ps.setString(1, userId)
            ps.setDate(2, weekStartDate)
            ps.executeQuery().use { rs -> if (rs.next()) rs.getInt(1) else 0 }
        }
        val remainingSlots = (KingdomRules.WEEKLY_DOMINION_MAX_KINGDOMS - alreadyAwardedCount).coerceAtLeast(0)
        if (remainingSlots == 0) return 0

        val eligibleMastered = mutableListOf<Pair<String, String>>()
        conn.prepareStatement(
            """
            SELECT k.id::text, k.name
            FROM kingdoms k
            WHERE k.master_user_id = ?::uuid
              AND NOT EXISTS (
                  SELECT 1 FROM kingdom_weekly_tributes t
                  WHERE t.user_id = ?::uuid AND t.kingdom_id = k.id AND t.week_start = ?
              )
            ORDER BY k.created_at ASC
            LIMIT ?
            """.trimIndent(),
        ).use { ps ->
            ps.setString(1, userId)
            ps.setString(2, userId)
            ps.setDate(3, weekStartDate)
            ps.setInt(4, remainingSlots)
            ps.executeQuery().use { rs ->
                while (rs.next()) {
                    eligibleMastered += rs.getString(1) to rs.getString(2)
                }
            }
        }

        if (eligibleMastered.isEmpty()) return 0

        var addedXp = 0
        for ((kingdomId, kingdomName) in eligibleMastered) {
            val insertedTribute = conn.prepareStatement(
                """
                INSERT INTO kingdom_weekly_tributes (
                    id, user_id, kingdom_id, kingdom_name, week_start, xp_awarded, cosmetic_reward_code, awarded_at
                ) VALUES (?::uuid, ?::uuid, ?::uuid, ?, ?, ?, NULL, now())
                ON CONFLICT (user_id, kingdom_id, week_start) DO NOTHING
                """.trimIndent(),
            ).use { ps ->
                ps.setString(1, UUID.randomUUID().toString())
                ps.setString(2, userId)
                ps.setString(3, kingdomId)
                ps.setString(4, kingdomName)
                ps.setDate(5, weekStartDate)
                ps.setInt(6, KingdomRules.WEEKLY_DOMINION_XP_PER_KINGDOM)
                ps.executeUpdate() > 0
            }
            if (insertedTribute) {
                val ledgerInserted = insertLedgerEntry(
                    conn = conn,
                    userId = userId,
                    sourceType = "kingdom_dominion",
                    sourceId = "$kingdomId:$weekStart",
                    xpAmount = KingdomRules.WEEKLY_DOMINION_XP_PER_KINGDOM,
                    reasonCode = "KINGDOM_DOMINION",
                    activityDay = localDay,
                )
                if (ledgerInserted) {
                    addedXp += KingdomRules.WEEKLY_DOMINION_XP_PER_KINGDOM
                }
            }
        }

        if (addedXp > 0) {
            conn.prepareStatement(
                "INSERT INTO character_progression (user_id, total_xp, level, updated_at) VALUES (?::uuid, 0, 1, now()) ON CONFLICT (user_id) DO NOTHING",
            ).use { ps ->
                ps.setString(1, userId)
                ps.executeUpdate()
            }
            val currentTotalXp = conn.prepareStatement(
                "SELECT total_xp FROM character_progression WHERE user_id = ?::uuid FOR UPDATE",
            ).use { ps ->
                ps.setString(1, userId)
                ps.executeQuery().use { rs -> if (rs.next()) rs.getInt(1) else 0 }
            }
            val newTotalXp = currentTotalXp + addedXp
            val newLevel = ProgressionRules.computeLevelForXp(newTotalXp)
            conn.prepareStatement(
                "UPDATE character_progression SET total_xp = ?, level = ?, updated_at = now() WHERE user_id = ?::uuid",
            ).use { ps ->
                ps.setInt(1, newTotalXp)
                ps.setInt(2, newLevel)
                ps.setString(3, userId)
                ps.executeUpdate()
            }
        }

        return addedXp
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

    override fun getAvatarOverview(userId: String): AvatarOverviewResponse {
        val userUuid = parseUuidOrThrow(userId, "userId")
        dataSource.connection.use { conn ->
            return loadAvatarOverview(conn, userUuid)
        }
    }

    override fun updateAvatarLoadout(userId: String, request: UpdateAvatarLoadoutRequest): AvatarOverviewResponse {
        val userUuid = parseUuidOrThrow(userId, "userId")
        validateAvatarLoadoutRequest(request)
        val nowMillis = clockMillis()

        return inTransaction { conn ->
            if (!AvatarCosmeticCatalog.FREE_TEST_MODE) {
                val unlocked = loadUnlockedCosmeticCodes(conn, userUuid)
                val requested = listOf(
                    request.roadBikeCode,
                    request.helmetCode,
                    request.jerseyCode,
                    request.auraCode,
                    request.frameCode,
                    request.titleCode,
                )
                val starters = AvatarCosmeticCatalog.items.filter { it.rarity == "starter" }.map { it.code }.toSet()
                if (requested.any { it !in unlocked && it !in starters }) {
                    throw BadRequestException("cosmetic_locked", "Um ou mais cosméticos selecionados ainda estão bloqueados.")
                }
            }

            conn.prepareStatement(
                """
                INSERT INTO character_avatar_loadout (
                    user_id, road_bike_code, helmet_code, jersey_code, aura_code, frame_code, title_code, updated_at
                )
                VALUES (?::uuid, ?, ?, ?, ?, ?, ?, ?)
                ON CONFLICT (user_id) DO UPDATE SET
                    road_bike_code = EXCLUDED.road_bike_code,
                    helmet_code = EXCLUDED.helmet_code,
                    jersey_code = EXCLUDED.jersey_code,
                    aura_code = EXCLUDED.aura_code,
                    frame_code = EXCLUDED.frame_code,
                    title_code = EXCLUDED.title_code,
                    updated_at = EXCLUDED.updated_at
                """.trimIndent(),
            ).use { ps ->
                ps.setString(1, userUuid.toString())
                ps.setString(2, request.roadBikeCode.trim())
                ps.setString(3, request.helmetCode.trim())
                ps.setString(4, request.jerseyCode.trim())
                ps.setString(5, request.auraCode.trim())
                ps.setString(6, request.frameCode.trim())
                ps.setString(7, request.titleCode.trim())
                ps.setTimestamp(8, Timestamp.from(Instant.ofEpochMilli(nowMillis)))
                ps.executeUpdate()
            }

            loadAvatarOverview(conn, userUuid)
        }
    }

    private fun validateAvatarLoadoutRequest(request: UpdateAvatarLoadoutRequest) {
        if (!AvatarCosmeticCatalog.isValidForSlot(request.roadBikeCode.trim(), AvatarCosmeticCatalog.SLOT_ROAD_BIKE)) {
            throw BadRequestException("invalid_road_bike", "Road bike cosmética inválida.")
        }
        if (!AvatarCosmeticCatalog.isValidForSlot(request.helmetCode.trim(), AvatarCosmeticCatalog.SLOT_HELMET)) {
            throw BadRequestException("invalid_helmet", "Capacete cosmético inválido.")
        }
        if (!AvatarCosmeticCatalog.isValidForSlot(request.jerseyCode.trim(), AvatarCosmeticCatalog.SLOT_JERSEY)) {
            throw BadRequestException("invalid_jersey", "Uniforme cosmético inválido.")
        }
        if (!AvatarCosmeticCatalog.isValidForSlot(request.auraCode.trim(), AvatarCosmeticCatalog.SLOT_AURA)) {
            throw BadRequestException("invalid_aura", "Aura cosmética inválida.")
        }
        if (!AvatarCosmeticCatalog.isValidForSlot(request.frameCode.trim(), AvatarCosmeticCatalog.SLOT_FRAME)) {
            throw BadRequestException("invalid_frame", "Moldura cosmética inválida.")
        }
        if (!AvatarCosmeticCatalog.isValidForSlot(request.titleCode.trim(), AvatarCosmeticCatalog.SLOT_TITLE)) {
            throw BadRequestException("invalid_title", "Título cosmético inválido.")
        }
    }

    private fun loadUnlockedCosmeticCodes(conn: Connection, userUuid: UUID): Set<String> {
        val codes = LinkedHashSet<String>()
        conn.prepareStatement("SELECT cosmetic_code FROM user_cosmetics WHERE user_id = ?::uuid").use { ps ->
            ps.setString(1, userUuid.toString())
            ps.executeQuery().use { rs ->
                while (rs.next()) {
                    codes.add(rs.getString(1))
                }
            }
        }
        return codes
    }

    private fun loadAvatarOverview(conn: Connection, userUuid: UUID): AvatarOverviewResponse {
        val unlocked = loadUnlockedCosmeticCodes(conn, userUuid)
        val loadout = conn.prepareStatement(
            """
            SELECT road_bike_code, helmet_code, jersey_code, aura_code, frame_code, title_code, updated_at
            FROM character_avatar_loadout
            WHERE user_id = ?::uuid
            LIMIT 1
            """.trimIndent(),
        ).use { ps ->
            ps.setString(1, userUuid.toString())
            ps.executeQuery().use { rs ->
                if (!rs.next()) {
                    AvatarCosmeticCatalog.defaultLoadout()
                } else {
                    AvatarLoadoutDto(
                        roadBikeCode = rs.getString(1),
                        helmetCode = rs.getString(2),
                        jerseyCode = rs.getString(3),
                        auraCode = rs.getString(4),
                        frameCode = rs.getString(5),
                        titleCode = rs.getString(6),
                        updatedAtMillis = rs.getTimestamp(7)?.time ?: 0L,
                    )
                }
            }
        }

        val catalogFromDb = mutableListOf<AvatarCosmeticItemDto>()
        conn.createStatement().use { st ->
            st.executeQuery(
                """
                SELECT code, slot, name, description, rarity, unlock_source, sort_order
                FROM cosmetic_catalog
                ORDER BY slot ASC, sort_order ASC
                """.trimIndent(),
            ).use { rs ->
                while (rs.next()) {
                    val code = rs.getString(1)
                    val rarity = rs.getString(5)
                    catalogFromDb.add(
                        AvatarCosmeticItemDto(
                            code = code,
                            slot = rs.getString(2),
                            name = rs.getString(3),
                            description = rs.getString(4),
                            rarity = rarity,
                            unlockSource = rs.getString(6),
                            isUnlocked = AvatarCosmeticCatalog.FREE_TEST_MODE || rarity == "starter" || code in unlocked,
                            sortOrder = rs.getInt(7),
                        ),
                    )
                }
            }
        }

        return AvatarOverviewResponse(
            freeTestMode = AvatarCosmeticCatalog.FREE_TEST_MODE,
            loadout = loadout,
            catalog = catalogFromDb.ifEmpty { AvatarCosmeticCatalog.toCatalogDtos(unlocked) },
        )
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
