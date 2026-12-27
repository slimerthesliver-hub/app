package com.one.backend

import com.one.backend.model.ActivitySyncRequest
import com.one.backend.model.ActivitySyncResponse
import com.one.backend.model.ActivityWithPointsResponse
import com.one.backend.model.AuthCredentialsRequest
import com.one.backend.model.AuthSessionResponse
import com.one.backend.model.AvatarOverviewResponse
import com.one.backend.model.CharacterResponse
import com.one.backend.model.CharacterUpsertRequest
import com.one.backend.model.CreateKingdomRequest
import com.one.backend.model.KingdomDetailResponse
import com.one.backend.model.KingdomOverviewResponse
import com.one.backend.model.LogoutRequest
import com.one.backend.model.ProcessProgressionRequest
import com.one.backend.model.ProcessProgressionResponse
import com.one.backend.model.ProgressionSnapshotResponse
import com.one.backend.model.RefreshTokenRequest
import com.one.backend.model.TrackPointPayload
import com.one.backend.model.UpdateAvatarLoadoutRequest
import com.one.backend.security.JwtConfig
import com.one.backend.security.TokenService
import io.ktor.client.call.body
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.post
import io.ktor.client.request.put
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.testing.testApplication
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.UUID

class BackendApiTest {

    private val fixedNowMillis = System.currentTimeMillis()
    private val fixedEffectiveMillis = fixedNowMillis - 24L * 3_600_000L
    private val testJwtConfig = JwtConfig(
        secret = "test-secret-key-with-at-least-32-characters-123456",
        issuer = "one-app-backend-test",
        audience = "one-app-android-test",
    )

    private fun samplePoints(startMillis: Long, count: Int = 6): List<TrackPointPayload> =
        (0 until count).map { idx ->
            TrackPointPayload(
                pointIndex = idx,
                segmentIndex = 0,
                latitude = -23.5505 + idx * 0.0005,
                longitude = -46.6333 + idx * 0.0005,
                timestampMillis = startMillis + idx * 10_000L,
                accuracyMeters = 6f,
                speedMetersPerSecond = 2.5f,
            )
        }

    @Test
    fun `health signup signin refresh rotation logout and unauthorized guard work end to end`() = testApplication {
        val store = InMemoryBackendStore(effectiveAtMillis = fixedEffectiveMillis, clockMillis = { fixedNowMillis })
        val tokenService = TokenService(testJwtConfig, clockSeconds = { fixedNowMillis / 1_000L })
        application {
            configureModule(store = store, tokenService = tokenService, clockSeconds = { fixedNowMillis / 1_000L })
        }

        val http = createClient {
            install(ContentNegotiation) {
                json(Json { ignoreUnknownKeys = true })
            }
        }

        // Health
        val health = http.get("/health")
        assertEquals(HttpStatusCode.OK, health.status)

        // Unauthenticated protected route -> 401
        val unauth = http.get("/api/v1/character")
        assertEquals(HttpStatusCode.Unauthorized, unauth.status)

        // Signup
        val signupRes = http.post("/api/v1/auth/signup") {
            contentType(ContentType.Application.Json)
            setBody(AuthCredentialsRequest("thorin@example.com", "segredo123"))
        }
        assertEquals(HttpStatusCode.Created, signupRes.status)
        val signupSession = signupRes.body<AuthSessionResponse>()
        assertEquals("thorin@example.com", signupSession.email)
        assertTrue(signupSession.accessToken.isNotBlank())
        assertTrue(signupSession.refreshToken.isNotBlank())

        // Duplicate email -> 409
        val dupRes = http.post("/api/v1/auth/signup") {
            contentType(ContentType.Application.Json)
            setBody(AuthCredentialsRequest("THORIN@example.com", "outrasenha"))
        }
        assertEquals(HttpStatusCode.Conflict, dupRes.status)

        // Wrong password -> 401
        val badLogin = http.post("/api/v1/auth/signin") {
            contentType(ContentType.Application.Json)
            setBody(AuthCredentialsRequest("thorin@example.com", "errada"))
        }
        assertEquals(HttpStatusCode.Unauthorized, badLogin.status)

        // Refresh rotation: old token becomes invalid after rotation
        val refreshRes = http.post("/api/v1/auth/refresh") {
            contentType(ContentType.Application.Json)
            setBody(RefreshTokenRequest(signupSession.refreshToken))
        }
        assertEquals(HttpStatusCode.OK, refreshRes.status)
        val rotatedSession = refreshRes.body<AuthSessionResponse>()
        assertNotEquals(signupSession.refreshToken, rotatedSession.refreshToken)

        val reuseOldRefresh = http.post("/api/v1/auth/refresh") {
            contentType(ContentType.Application.Json)
            setBody(RefreshTokenRequest(signupSession.refreshToken))
        }
        assertEquals(HttpStatusCode.Unauthorized, reuseOldRefresh.status)

        // Logout revokes current refresh token
        val logoutRes = http.post("/api/v1/auth/logout") {
            bearerAuth(rotatedSession.accessToken)
            contentType(ContentType.Application.Json)
            setBody(LogoutRequest(rotatedSession.refreshToken))
        }
        assertEquals(HttpStatusCode.NoContent, logoutRes.status)

        val refreshAfterLogout = http.post("/api/v1/auth/refresh") {
            contentType(ContentType.Application.Json)
            setBody(RefreshTokenRequest(rotatedSession.refreshToken))
        }
        assertEquals(HttpStatusCode.Unauthorized, refreshAfterLogout.status)
    }

    @Test
    fun `character sync activity idempotency and multi-user isolation work properly`() = testApplication {
        val store = InMemoryBackendStore(effectiveAtMillis = fixedEffectiveMillis, clockMillis = { fixedNowMillis })
        val tokenService = TokenService(testJwtConfig, clockSeconds = { fixedNowMillis / 1_000L })
        application {
            configureModule(store = store, tokenService = tokenService, clockSeconds = { fixedNowMillis / 1_000L })
        }

        val http = createClient {
            install(ContentNegotiation) {
                json(Json { ignoreUnknownKeys = true })
            }
        }

        val userA = http.post("/api/v1/auth/signup") {
            contentType(ContentType.Application.Json)
            setBody(AuthCredentialsRequest("usera@example.com", "senha123"))
        }.body<AuthSessionResponse>()

        val userB = http.post("/api/v1/auth/signup") {
            contentType(ContentType.Application.Json)
            setBody(AuthCredentialsRequest("userb@example.com", "senha123"))
        }.body<AuthSessionResponse>()

        // No character yet -> 204
        assertEquals(
            HttpStatusCode.NoContent,
            http.get("/api/v1/character") { bearerAuth(userA.accessToken) }.status,
        )

        val charClientId = UUID.randomUUID().toString()
        val putRes = http.put("/api/v1/character") {
            bearerAuth(userA.accessToken)
            contentType(ContentType.Application.Json)
            setBody(CharacterUpsertRequest(charClientId, "Freya", "anao", fixedNowMillis, genderKey = "feminino"))
        }
        assertEquals(HttpStatusCode.OK, putRes.status)
        val savedChar = putRes.body<CharacterResponse>()
        assertEquals("Freya", savedChar.name)
        assertEquals("feminino", savedChar.genderKey)

        // User B must not see User A's character
        assertEquals(
            HttpStatusCode.NoContent,
            http.get("/api/v1/character") { bearerAuth(userB.accessToken) }.status,
        )

        // Sync activity twice with same clientId -> idempotent single row
        val actClientId = UUID.randomUUID().toString()
        val syncReq = ActivitySyncRequest(
            clientId = actClientId,
            activityType = "running",
            startedAtMillis = fixedNowMillis - 1_500_000L,
            endedAtMillis = fixedNowMillis - 300_000L,
            activeDurationMillis = 1_200_000L,
            totalDistanceMeters = 3_000.0,
            averageSpeedMps = 2.5,
            maxSpeedMps = 3.2,
            averagePaceSecondsPerKm = 400.0,
            validPointCount = 6,
            points = samplePoints(fixedNowMillis - 1_500_000L),
        )

        val firstSync = http.post("/api/v1/activities/sync") {
            bearerAuth(userA.accessToken)
            contentType(ContentType.Application.Json)
            setBody(syncReq)
        }.body<ActivitySyncResponse>()

        val secondSync = http.post("/api/v1/activities/sync") {
            bearerAuth(userA.accessToken)
            contentType(ContentType.Application.Json)
            setBody(syncReq)
        }.body<ActivitySyncResponse>()

        assertEquals(firstSync.activityId, secondSync.activityId)

        val userAActivities = http.get("/api/v1/activities") {
            bearerAuth(userA.accessToken)
        }.body<List<ActivityWithPointsResponse>>()
        assertEquals(1, userAActivities.size)
        assertEquals(6, userAActivities.first().points.size)

        val userBActivities = http.get("/api/v1/activities") {
            bearerAuth(userB.accessToken)
        }.body<List<ActivityWithPointsResponse>>()
        assertTrue(userBActivities.isEmpty())
    }

    @Test
    fun `progression enforces race equality idempotency overlap daily cap and quests`() = testApplication {
        val store = InMemoryBackendStore(effectiveAtMillis = fixedEffectiveMillis, clockMillis = { fixedNowMillis })
        val tokenService = TokenService(testJwtConfig, clockSeconds = { fixedNowMillis / 1_000L })
        application {
            configureModule(store = store, tokenService = tokenService, clockSeconds = { fixedNowMillis / 1_000L })
        }

        val http = createClient {
            install(ContentNegotiation) {
                json(Json { ignoreUnknownKeys = true })
            }
        }

        val dwarfUser = http.post("/api/v1/auth/signup") {
            contentType(ContentType.Application.Json)
            setBody(AuthCredentialsRequest("dwarf@example.com", "senha123"))
        }.body<AuthSessionResponse>()

        val elfUser = http.post("/api/v1/auth/signup") {
            contentType(ContentType.Application.Json)
            setBody(AuthCredentialsRequest("elf@example.com", "senha123"))
        }.body<AuthSessionResponse>()

        http.put("/api/v1/character") {
            bearerAuth(dwarfUser.accessToken)
            contentType(ContentType.Application.Json)
            setBody(CharacterUpsertRequest(UUID.randomUUID().toString(), "Thorin", "anao", fixedNowMillis))
        }
        http.put("/api/v1/character") {
            bearerAuth(elfUser.accessToken)
            contentType(ContentType.Application.Json)
            setBody(CharacterUpsertRequest(UUID.randomUUID().toString(), "Legolas", "elfo", fixedNowMillis))
        }

        val utcHour = java.time.Instant.ofEpochMilli(fixedNowMillis).atOffset(java.time.ZoneOffset.UTC).hour
        val safeTzOffsetMinutes = if (utcHour >= 3) 0 else 360

        // 1. Eligible 20-min / 3 km run -> 40 + 60 + 25 = 125 XP + first_run (30 XP) = 155 XP (Level 2)
        val run1ClientId = UUID.randomUUID().toString()
        val run1Start = fixedNowMillis - 1_800_000L
        val run1Req = ActivitySyncRequest(
            clientId = run1ClientId,
            activityType = "running",
            startedAtMillis = run1Start,
            endedAtMillis = run1Start + 1_200_000L,
            activeDurationMillis = 1_200_000L,
            totalDistanceMeters = 3_000.0,
            averageSpeedMps = 2.5,
            maxSpeedMps = 3.1,
            averagePaceSecondsPerKm = 400.0,
            validPointCount = 6,
            points = samplePoints(run1Start),
        )
        http.post("/api/v1/activities/sync") {
            bearerAuth(dwarfUser.accessToken)
            contentType(ContentType.Application.Json)
            setBody(run1Req)
        }
        val dwarfProg1 = http.post("/api/v1/activities/$run1ClientId/progression") {
            bearerAuth(dwarfUser.accessToken)
            contentType(ContentType.Application.Json)
            setBody(ProcessProgressionRequest(tzOffsetMinutes = safeTzOffsetMinutes))
        }.body<ProcessProgressionResponse>()

        assertFalse(dwarfProg1.alreadyProcessed)
        assertEquals(125, dwarfProg1.activityXp)
        assertEquals(30, dwarfProg1.bonusXp)
        assertEquals("AWARDED", dwarfProg1.reasonCode)
        assertEquals(2, dwarfProg1.newLevel)
        assertEquals(155, dwarfProg1.totalXp)
        assertTrue(dwarfProg1.leveledUp)
        assertEquals(listOf("first_run"), dwarfProg1.unlockedAchievements)

        // 2. Idempotent repeat call
        val dwarfProg1Repeat = http.post("/api/v1/activities/$run1ClientId/progression") {
            bearerAuth(dwarfUser.accessToken)
            contentType(ContentType.Application.Json)
            setBody(ProcessProgressionRequest(tzOffsetMinutes = safeTzOffsetMinutes))
        }.body<ProcessProgressionResponse>()
        assertTrue(dwarfProg1Repeat.alreadyProcessed)
        assertEquals(155, dwarfProg1Repeat.totalXp)

        // 3. Race equality: Elf gets identical XP for identical run
        val elfRunId = UUID.randomUUID().toString()
        http.post("/api/v1/activities/sync") {
            bearerAuth(elfUser.accessToken)
            contentType(ContentType.Application.Json)
            setBody(run1Req.copy(clientId = elfRunId))
        }
        val elfProg1 = http.post("/api/v1/activities/$elfRunId/progression") {
            bearerAuth(elfUser.accessToken)
            contentType(ContentType.Application.Json)
            setBody(ProcessProgressionRequest(tzOffsetMinutes = safeTzOffsetMinutes))
        }.body<ProcessProgressionResponse>()
        assertEquals(dwarfProg1.activityXp, elfProg1.activityXp)
        assertEquals(dwarfProg1.bonusXp, elfProg1.bonusXp)
        assertEquals(dwarfProg1.totalXp, elfProg1.totalXp)

        // 4. Too short activity -> TOO_SHORT
        val shortId = UUID.randomUUID().toString()
        http.post("/api/v1/activities/sync") {
            bearerAuth(dwarfUser.accessToken)
            contentType(ContentType.Application.Json)
            setBody(
                run1Req.copy(
                    clientId = shortId,
                    startedAtMillis = fixedNowMillis - 120_000L,
                    endedAtMillis = fixedNowMillis - 60_000L,
                    activeDurationMillis = 60_000L,
                    totalDistanceMeters = 300.0,
                ),
            )
        }
        val shortProg = http.post("/api/v1/activities/$shortId/progression") {
            bearerAuth(dwarfUser.accessToken)
            contentType(ContentType.Application.Json)
            setBody(ProcessProgressionRequest(tzOffsetMinutes = safeTzOffsetMinutes))
        }.body<ProcessProgressionResponse>()
        assertEquals("TOO_SHORT", shortProg.reasonCode)
        assertEquals(0, shortProg.activityXp)

        // 5. Overlapping activity -> OVERLAPPING_TIME
        val overlapId = UUID.randomUUID().toString()
        http.post("/api/v1/activities/sync") {
            bearerAuth(dwarfUser.accessToken)
            contentType(ContentType.Application.Json)
            setBody(
                run1Req.copy(
                    clientId = overlapId,
                    startedAtMillis = run1Start + 300_000L,
                    endedAtMillis = run1Start + 1_500_000L,
                ),
            )
        }
        val overlapProg = http.post("/api/v1/activities/$overlapId/progression") {
            bearerAuth(dwarfUser.accessToken)
            contentType(ContentType.Application.Json)
            setBody(ProcessProgressionRequest(tzOffsetMinutes = safeTzOffsetMinutes))
        }.body<ProcessProgressionResponse>()
        assertEquals("OVERLAPPING_TIME", overlapProg.reasonCode)
        assertEquals(0, overlapProg.activityXp)

        // 6. Second large cycling session same day -> capped at 125 remaining XP (250/day cap) + bonuses
        val rideId = UUID.randomUUID().toString()
        val rideStart = fixedNowMillis - 4_800_000L
        http.post("/api/v1/activities/sync") {
            bearerAuth(dwarfUser.accessToken)
            contentType(ContentType.Application.Json)
            setBody(
                ActivitySyncRequest(
                    clientId = rideId,
                    activityType = "cycling",
                    startedAtMillis = rideStart,
                    endedAtMillis = rideStart + 2_700_000L, // 45 min, ends before run1Start
                    activeDurationMillis = 2_700_000L, // 90 XP time
                    totalDistanceMeters = 15_000.0, // 120 XP distance -> raw 210 XP, capped to 125 XP
                    averageSpeedMps = 5.5,
                    maxSpeedMps = 8.0,
                    validPointCount = 6,
                    points = samplePoints(rideStart),
                ),
            )
        }
        val rideProg = http.post("/api/v1/activities/$rideId/progression") {
            bearerAuth(dwarfUser.accessToken)
            contentType(ContentType.Application.Json)
            setBody(ProcessProgressionRequest(tzOffsetMinutes = safeTzOffsetMinutes))
        }.body<ProcessProgressionResponse>()
        assertEquals("AWARDED_CAPPED", rideProg.reasonCode)
        assertEquals(125, rideProg.activityXp)
        assertTrue("weekly_60_minutes" in rideProg.completedQuests)
        assertTrue("weekly_both_modalities" in rideProg.completedQuests)
        assertTrue("first_ride" in rideProg.unlockedAchievements)

        // 7. Snapshot reflects progression, quests, and achievements
        val snapshot = http.get("/api/v1/progression?tzOffsetMinutes=$safeTzOffsetMinutes") {
            bearerAuth(dwarfUser.accessToken)
        }.body<ProgressionSnapshotResponse>()
        assertEquals(rideProg.totalXp, snapshot.progression.totalXp)
        assertEquals(3, snapshot.quests.size)
        assertEquals(5, snapshot.achievements.size)
        assertTrue(snapshot.achievements.first { it.code == "first_run" }.isUnlocked)
        assertTrue(snapshot.achievements.first { it.code == "first_ride" }.isUnlocked)
    }

    @Test
    fun `delete account removes user data and revokes credentials`() = testApplication {
        val store = InMemoryBackendStore(effectiveAtMillis = fixedEffectiveMillis, clockMillis = { fixedNowMillis })
        val tokenService = TokenService(testJwtConfig, clockSeconds = { fixedNowMillis / 1_000L })
        application {
            configureModule(store = store, tokenService = tokenService, clockSeconds = { fixedNowMillis / 1_000L })
        }

        val http = createClient {
            install(ContentNegotiation) {
                json(Json { ignoreUnknownKeys = true })
            }
        }

        val session = http.post("/api/v1/auth/signup") {
            contentType(ContentType.Application.Json)
            setBody(AuthCredentialsRequest("delete_me@example.com", "senha123"))
        }.body<AuthSessionResponse>()

        http.put("/api/v1/character") {
            bearerAuth(session.accessToken)
            contentType(ContentType.Application.Json)
            setBody(CharacterUpsertRequest(UUID.randomUUID().toString(), "Borin", "anao", fixedNowMillis))
        }

        val deleteRes = http.delete("/api/v1/account") {
            bearerAuth(session.accessToken)
        }
        assertEquals(HttpStatusCode.NoContent, deleteRes.status)

        // Login with deleted credentials must fail with 401
        val loginAfterDelete = http.post("/api/v1/auth/signin") {
            contentType(ContentType.Application.Json)
            setBody(AuthCredentialsRequest("delete_me@example.com", "senha123"))
        }
        assertEquals(HttpStatusCode.Unauthorized, loginAfterDelete.status)

        // Refresh token from deleted account must fail with 401
        val refreshAfterDelete = http.post("/api/v1/auth/refresh") {
            contentType(ContentType.Application.Json)
            setBody(RefreshTokenRequest(session.refreshToken))
        }
        assertEquals(HttpStatusCode.Unauthorized, refreshAfterDelete.status)
    }

    @Test
    fun `kingdom creation route matching master dethrone top 15 and idempotent weekly tribute work end to end`() = testApplication {
        val store = InMemoryBackendStore(effectiveAtMillis = fixedEffectiveMillis, clockMillis = { fixedNowMillis })
        val tokenService = TokenService(testJwtConfig, clockSeconds = { fixedNowMillis / 1_000L })
        application {
            configureModule(store = store, tokenService = tokenService, clockSeconds = { fixedNowMillis / 1_000L })
        }

        val http = createClient {
            install(ContentNegotiation) {
                json(Json { ignoreUnknownKeys = true })
            }
        }

        val founder = http.post("/api/v1/auth/signup") {
            contentType(ContentType.Application.Json)
            setBody(AuthCredentialsRequest("founder@example.com", "senha123"))
        }.body<AuthSessionResponse>()

        val challenger = http.post("/api/v1/auth/signup") {
            contentType(ContentType.Application.Json)
            setBody(AuthCredentialsRequest("challenger@example.com", "senha123"))
        }.body<AuthSessionResponse>()

        http.put("/api/v1/character") {
            bearerAuth(founder.accessToken)
            contentType(ContentType.Application.Json)
            setBody(CharacterUpsertRequest(UUID.randomUUID().toString(), "Thorin", "anao", fixedNowMillis, "masculino"))
        }
        http.put("/api/v1/character") {
            bearerAuth(challenger.accessToken)
            contentType(ContentType.Application.Json)
            setBody(CharacterUpsertRequest(UUID.randomUUID().toString(), "Arwen", "elfo", fixedNowMillis, "feminino"))
        }

        // Trilha linear de ~600m (10 pontos, ~66m cada)
        fun track(startMillis: Long, stepMillis: Long): List<TrackPointPayload> =
            (0 until 10).map { idx ->
                TrackPointPayload(
                    pointIndex = idx,
                    segmentIndex = 0,
                    latitude = -23.5505 + idx * 0.0006,
                    longitude = -46.6333,
                    timestampMillis = startMillis + idx * stepMillis,
                    accuracyMeters = 6f,
                    speedMetersPerSecond = 2.5f,
                )
            }

        // Fundador faz em 225s (9 passos * 25s)
        val founderActId = UUID.randomUUID().toString()
        val founderStart = fixedNowMillis - 600_000L
        http.post("/api/v1/activities/sync") {
            bearerAuth(founder.accessToken)
            contentType(ContentType.Application.Json)
            setBody(
                ActivitySyncRequest(
                    clientId = founderActId,
                    activityType = "running",
                    startedAtMillis = founderStart,
                    endedAtMillis = founderStart + 225_000L,
                    activeDurationMillis = 225_000L,
                    totalDistanceMeters = 600.0,
                    averageSpeedMps = 2.66,
                    maxSpeedMps = 3.2,
                    validPointCount = 10,
                    points = track(founderStart, 25_000L),
                ),
            )
        }

        val createRes = http.post("/api/v1/kingdoms") {
            bearerAuth(founder.accessToken)
            contentType(ContentType.Application.Json)
            setBody(CreateKingdomRequest(founderActId, "Reino da Colina", "Rota oficial do parque"))
        }
        assertEquals(HttpStatusCode.Created, createRes.status)
        val created = createRes.body<KingdomDetailResponse>()
        assertEquals("Reino da Colina", created.kingdom.name)
        assertTrue(created.kingdom.isCurrentUserMaster)
        assertEquals("Thorin", created.kingdom.masterCharacterName)
        assertEquals(1, created.leaderboard.size)

        // Desafiante percorre a mesma rota em 162s (9 passos * 18s) -> assume automaticamente o posto de Mestre!
        val challengerStart = fixedNowMillis - 300_000L
        http.post("/api/v1/activities/sync") {
            bearerAuth(challenger.accessToken)
            contentType(ContentType.Application.Json)
            setBody(
                ActivitySyncRequest(
                    clientId = UUID.randomUUID().toString(),
                    activityType = "running",
                    startedAtMillis = challengerStart,
                    endedAtMillis = challengerStart + 162_000L,
                    activeDurationMillis = 162_000L,
                    totalDistanceMeters = 600.0,
                    averageSpeedMps = 3.7,
                    maxSpeedMps = 4.2,
                    validPointCount = 10,
                    points = track(challengerStart, 18_000L),
                ),
            )
        }

        val detailAfterDethrone = http.get("/api/v1/kingdoms/${created.kingdom.id}") {
            bearerAuth(challenger.accessToken)
        }.body<KingdomDetailResponse>()
        assertEquals("Arwen", detailAfterDethrone.kingdom.masterCharacterName)
        assertTrue(detailAfterDethrone.kingdom.isCurrentUserMaster)
        assertEquals(2, detailAfterDethrone.leaderboard.size)
        assertEquals("Arwen", detailAfterDethrone.leaderboard[0].characterName)
        assertEquals(162_000L, detailAfterDethrone.leaderboard[0].bestTimeMillis)
        assertEquals("Thorin", detailAfterDethrone.leaderboard[1].characterName)

        // Tributo semanal automático e idempotente para a nova Mestre (+40 XP)
        val overview1 = http.get("/api/v1/kingdoms?tzOffsetMinutes=0") {
            bearerAuth(challenger.accessToken)
        }.body<KingdomOverviewResponse>()
        assertEquals(1, overview1.dominatedKingdomCount)
        assertEquals(40, overview1.newlyAwardedTributeXp)
        assertEquals(1, overview1.weeklyTributes.size)

        val overview2 = http.get("/api/v1/kingdoms?tzOffsetMinutes=0") {
            bearerAuth(challenger.accessToken)
        }.body<KingdomOverviewResponse>()
        assertEquals(0, overview2.newlyAwardedTributeXp)
        assertEquals(1, overview2.weeklyTributes.size)

        val challengerProg = http.get("/api/v1/progression?tzOffsetMinutes=0") {
            bearerAuth(challenger.accessToken)
        }.body<ProgressionSnapshotResponse>()
        assertEquals(40, challengerProg.progression.totalXp)

        // Não-criador não pode excluir o reino; criador pode
        val forbiddenDelete = http.delete("/api/v1/kingdoms/${created.kingdom.id}") {
            bearerAuth(challenger.accessToken)
        }
        assertEquals(HttpStatusCode.BadRequest, forbiddenDelete.status)

        val ownerDelete = http.delete("/api/v1/kingdoms/${created.kingdom.id}") {
            bearerAuth(founder.accessToken)
        }
        assertEquals(HttpStatusCode.NoContent, ownerDelete.status)
    }

    @Test
    fun `avatar overview and loadout update work in free test mode and validate slots`() = testApplication {
        val store = InMemoryBackendStore(effectiveAtMillis = fixedEffectiveMillis, clockMillis = { fixedNowMillis })
        val tokenService = TokenService(testJwtConfig, clockSeconds = { fixedNowMillis / 1_000L })
        application {
            configureModule(store = store, tokenService = tokenService, clockSeconds = { fixedNowMillis / 1_000L })
        }

        val http = createClient {
            install(ContentNegotiation) {
                json(Json { ignoreUnknownKeys = true })
            }
        }

        val user = http.post("/api/v1/auth/signup") {
            contentType(ContentType.Application.Json)
            setBody(AuthCredentialsRequest("cyclist@example.com", "senha123"))
        }.body<AuthSessionResponse>()

        val initial = http.get("/api/v1/avatar") {
            bearerAuth(user.accessToken)
        }.body<AvatarOverviewResponse>()

        assertTrue(initial.freeTestMode)
        assertEquals("bike_alvorada_marfim", initial.loadout.roadBikeCode)
        assertTrue(initial.catalog.isNotEmpty())
        assertTrue(initial.catalog.all { it.isUnlocked })

        val updated = http.put("/api/v1/avatar/loadout") {
            bearerAuth(user.accessToken)
            contentType(ContentType.Application.Json)
            setBody(
                UpdateAvatarLoadoutRequest(
                    roadBikeCode = "bike_obsidiana_forja",
                    helmetCode = "helmet_diadema_elfica",
                    jerseyCode = "jersey_ouro_real",
                    auraCode = "aura_petalas_frieren",
                    frameCode = "frame_soberano_reino",
                    titleCode = "title_mestre_reinos",
                ),
            )
        }.body<AvatarOverviewResponse>()

        assertEquals("bike_obsidiana_forja", updated.loadout.roadBikeCode)
        assertEquals("helmet_diadema_elfica", updated.loadout.helmetCode)
        assertEquals("jersey_ouro_real", updated.loadout.jerseyCode)
        assertEquals("aura_petalas_frieren", updated.loadout.auraCode)
        assertEquals("frame_soberano_reino", updated.loadout.frameCode)
        assertEquals("title_mestre_reinos", updated.loadout.titleCode)

        // Código de outro slot deve ser rejeitado com 400
        val invalidRes = http.put("/api/v1/avatar/loadout") {
            bearerAuth(user.accessToken)
            contentType(ContentType.Application.Json)
            setBody(
                UpdateAvatarLoadoutRequest(
                    roadBikeCode = "helmet_aero_marfim",
                    helmetCode = "helmet_aero_marfim",
                    jerseyCode = "jersey_viajante_turquesa",
                    auraCode = "aura_ceu_limpo",
                    frameCode = "frame_aprendiz",
                    titleCode = "title_ciclista_errante",
                ),
            )
        }
        assertEquals(HttpStatusCode.BadRequest, invalidRes.status)
    }
}
