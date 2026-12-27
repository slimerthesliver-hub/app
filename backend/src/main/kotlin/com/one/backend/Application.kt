package com.one.backend

import com.one.backend.data.BadRequestException as StoreBadRequestException
import com.one.backend.data.BackendStore
import com.one.backend.data.DatabaseFactory
import com.one.backend.data.PostgresBackendStore
import com.one.backend.data.StoreException
import com.one.backend.model.ActivitySyncRequest
import com.one.backend.model.ActivitySyncResponse
import com.one.backend.model.AuthCredentialsRequest
import com.one.backend.model.AuthSessionResponse
import com.one.backend.model.CharacterUpsertRequest
import com.one.backend.model.CreateKingdomRequest
import com.one.backend.model.ErrorResponse
import com.one.backend.model.LogoutRequest
import com.one.backend.model.ProcessProgressionRequest
import com.one.backend.model.RefreshTokenRequest
import com.one.backend.model.UpdateAvatarLoadoutRequest
import com.one.backend.security.JwtConfig
import com.one.backend.security.PasswordHasher
import com.one.backend.security.TokenService
import io.ktor.http.HttpStatusCode
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.Application
import io.ktor.server.application.ApplicationCall
import io.ktor.server.application.call
import io.ktor.server.application.install
import io.ktor.server.application.log
import io.ktor.server.auth.Authentication
import io.ktor.server.auth.authenticate
import io.ktor.server.auth.jwt.JWTPrincipal
import io.ktor.server.auth.jwt.jwt
import io.ktor.server.auth.principal
import io.ktor.server.engine.embeddedServer
import io.ktor.server.netty.Netty
import io.ktor.server.plugins.BadRequestException as KtorBadRequestException
import io.ktor.server.plugins.callloging.CallLogging
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import io.ktor.server.plugins.statuspages.StatusPages
import io.ktor.server.request.httpMethod
import io.ktor.server.request.path
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.routing.delete
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.put
import io.ktor.server.routing.route
import io.ktor.server.routing.routing
import kotlinx.serialization.json.Json
import org.slf4j.event.Level
import java.io.File

data class BackendServerConfig(
    val port: Int,
    val databaseUrl: String,
    val databaseUser: String,
    val databasePassword: String,
    val jwtSecret: String,
    val jwtIssuer: String,
    val jwtAudience: String,
) {
    companion object {
        fun fromEnv(env: Map<String, String> = loadEnvWithDotEnvFallback()): BackendServerConfig {
            val jwtSecret = env["JWT_SECRET"]?.trim().orEmpty()
            require(jwtSecret.length >= 32) {
                "JWT_SECRET obrigatorio e precisa ter ao menos 32 caracteres. Configure via variavel de ambiente ou backend/.env."
            }
            return BackendServerConfig(
                port = env["PORT"]?.toIntOrNull() ?: 8080,
                databaseUrl = env["DATABASE_URL"]?.trim().takeUnless { it.isNullOrBlank() }
                    ?: "jdbc:postgresql://localhost:5432/one_app",
                databaseUser = env["DATABASE_USER"]?.trim().takeUnless { it.isNullOrBlank() }
                    ?: "postgres",
                databasePassword = env["DATABASE_PASSWORD"].orEmpty(),
                jwtSecret = jwtSecret,
                jwtIssuer = env["JWT_ISSUER"]?.trim().takeUnless { it.isNullOrBlank() }
                    ?: "one-app-backend",
                jwtAudience = env["JWT_AUDIENCE"]?.trim().takeUnless { it.isNullOrBlank() }
                    ?: "one-app-android",
            )
        }

        private fun loadEnvWithDotEnvFallback(): Map<String, String> {
            val merged = LinkedHashMap<String, String>()
            val candidateFiles = listOf(File(".env"), File("backend/.env"))
            for (file in candidateFiles) {
                if (!file.isFile) continue
                file.readLines()
                    .map { it.trim() }
                    .filter { it.isNotEmpty() && !it.startsWith("#") && it.contains("=") }
                    .forEach { line ->
                        val idx = line.indexOf('=')
                        val key = line.substring(0, idx).trim()
                        val value = line.substring(idx + 1).trim().removeSurrounding("\"").removeSurrounding("'")
                        if (key.isNotEmpty()) {
                            merged[key] = value
                        }
                    }
            }
            // Variaveis de ambiente do sistema sempre tem prioridade sobre arquivo .env local.
            merged.putAll(System.getenv())
            return merged
        }
    }
}

fun main() {
    val config = BackendServerConfig.fromEnv()
    val dataSource = DatabaseFactory.createDataSource(
        jdbcUrl = config.databaseUrl,
        user = config.databaseUser,
        password = config.databasePassword,
    )
    DatabaseFactory.runMigrations(dataSource)

    val store = PostgresBackendStore(dataSource)
    val tokenService = TokenService(
        JwtConfig(
            secret = config.jwtSecret,
            issuer = config.jwtIssuer,
            audience = config.jwtAudience,
        ),
    )

    Runtime.getRuntime().addShutdownHook(
        Thread {
            runCatching { dataSource.close() }
        },
    )

    embeddedServer(Netty, port = config.port, host = "0.0.0.0") {
        configureModule(store = store, tokenService = tokenService)
    }.start(wait = true)
}

fun Application.configureModule(
    store: BackendStore,
    tokenService: TokenService,
    clockSeconds: () -> Long = { System.currentTimeMillis() / 1_000L },
) {
    install(ContentNegotiation) {
        json(
            Json {
                ignoreUnknownKeys = true
                encodeDefaults = true
            },
        )
    }

    install(CallLogging) {
        level = Level.INFO
        // Registra apenas metodo, rota e status; nunca corpo, tokens, senhas ou coordenadas GPS.
        format { call ->
            val status = call.response.status()?.value ?: 0
            "${call.request.httpMethod.value} ${call.request.path()} -> $status"
        }
    }

    install(StatusPages) {
        exception<StoreException> { call, cause ->
            call.respond(
                HttpStatusCode.fromValue(cause.httpStatus),
                ErrorResponse(
                    error = cause.code,
                    message = cause.message ?: "Erro na requisição.",
                ),
            )
        }
        exception<KtorBadRequestException> { call, _ ->
            call.respond(
                HttpStatusCode.BadRequest,
                ErrorResponse(
                    error = "bad_request",
                    message = "Corpo da requisição inválido.",
                ),
            )
        }
        exception<Throwable> { call, cause ->
            this@configureModule.log.error("Unhandled backend error: ${cause::class.simpleName}", cause)
            call.respond(
                HttpStatusCode.InternalServerError,
                ErrorResponse(
                    error = "internal_error",
                    message = "Erro interno do servidor.",
                ),
            )
        }
    }

    install(Authentication) {
        jwt("auth-jwt") {
            verifier(tokenService.verifier)
            validate { credential ->
                if (!credential.payload.subject.isNullOrBlank()) {
                    JWTPrincipal(credential.payload)
                } else {
                    null
                }
            }
            challenge { _, _ ->
                call.respond(
                    HttpStatusCode.Unauthorized,
                    ErrorResponse(
                        error = "unauthorized",
                        message = "Token ausente, inválido ou expirado.",
                    ),
                )
            }
        }
    }

    routing {
        get("/health") {
            call.respond(HttpStatusCode.OK, mapOf("status" to "ok"))
        }

        route("/api/v1") {
            route("/auth") {
                post("/signup") {
                    val request = call.receive<AuthCredentialsRequest>()
                    val email = validateEmail(request.email)
                    validatePassword(request.password)

                    val passwordHash = PasswordHasher.hash(request.password)
                    val user = store.createUser(email = email, passwordHash = passwordHash)
                    val session = issueAndPersistSession(
                        store = store,
                        tokenService = tokenService,
                        userId = user.id,
                        email = user.email,
                    )
                    call.respond(HttpStatusCode.Created, session)
                }

                post("/signin") {
                    val request = call.receive<AuthCredentialsRequest>()
                    val email = request.email.trim().lowercase()
                    val user = store.findUserByEmail(email)
                    if (user == null || !PasswordHasher.verify(request.password, user.passwordHash)) {
                        call.respond(
                            HttpStatusCode.Unauthorized,
                            ErrorResponse(
                                error = "invalid_credentials",
                                message = "E-mail ou senha inválidos.",
                            ),
                        )
                        return@post
                    }

                    val session = issueAndPersistSession(
                        store = store,
                        tokenService = tokenService,
                        userId = user.id,
                        email = user.email,
                    )
                    call.respond(HttpStatusCode.OK, session)
                }

                post("/refresh") {
                    val request = call.receive<RefreshTokenRequest>()
                    val rawRefresh = request.refreshToken.trim()
                    if (rawRefresh.isBlank()) {
                        call.respond(
                            HttpStatusCode.Unauthorized,
                            ErrorResponse("invalid_refresh_token", "Refresh token obrigatório."),
                        )
                        return@post
                    }

                    val tokenHash = tokenService.hashRefreshToken(rawRefresh)
                    val stored = store.findRefreshToken(tokenHash)
                    if (stored == null || stored.revoked || stored.expiresAtEpochSeconds <= clockSeconds()) {
                        call.respond(
                            HttpStatusCode.Unauthorized,
                            ErrorResponse(
                                error = "invalid_refresh_token",
                                message = "Sessão expirada ou revogada. Faça login novamente.",
                            ),
                        )
                        return@post
                    }

                    // Rotacao de refresh token para limitar reutilizacao de tokens comprometidos.
                    store.revokeRefreshToken(tokenHash)
                    val session = issueAndPersistSession(
                        store = store,
                        tokenService = tokenService,
                        userId = stored.userId,
                        email = stored.email,
                    )
                    call.respond(HttpStatusCode.OK, session)
                }

                authenticate("auth-jwt") {
                    post("/logout") {
                        val userId = call.requireUserId()
                        val body = runCatching { call.receive<LogoutRequest>() }.getOrNull()
                        val rawRefresh = body?.refreshToken?.trim().orEmpty()
                        if (rawRefresh.isNotEmpty()) {
                            store.revokeRefreshToken(tokenService.hashRefreshToken(rawRefresh))
                        } else {
                            store.revokeAllRefreshTokensForUser(userId)
                        }
                        call.respond(HttpStatusCode.NoContent)
                    }
                }
            }

            authenticate("auth-jwt") {
                get("/character") {
                    val character = store.getCharacter(call.requireUserId())
                    if (character == null) {
                        call.respond(HttpStatusCode.NoContent)
                    } else {
                        call.respond(HttpStatusCode.OK, character)
                    }
                }

                put("/character") {
                    val request = call.receive<CharacterUpsertRequest>()
                    val saved = store.upsertCharacter(call.requireUserId(), request)
                    call.respond(HttpStatusCode.OK, saved)
                }

                post("/activities/sync") {
                    val request = call.receive<ActivitySyncRequest>()
                    val activityId = store.syncActivityWithPoints(call.requireUserId(), request)
                    call.respond(HttpStatusCode.OK, ActivitySyncResponse(activityId = activityId))
                }

                get("/activities") {
                    val activities = store.getActivitiesWithPoints(call.requireUserId())
                    call.respond(HttpStatusCode.OK, activities)
                }

                post("/activities/{clientId}/progression") {
                    val clientId = call.parameters["clientId"]?.trim().orEmpty()
                    if (clientId.isBlank()) {
                        throw StoreBadRequestException("missing_client_id", "clientId obrigatório.")
                    }
                    val body = runCatching { call.receive<ProcessProgressionRequest>() }
                        .getOrDefault(ProcessProgressionRequest())
                    val result = store.processActivityProgression(
                        userId = call.requireUserId(),
                        clientId = clientId,
                        tzOffsetMinutes = body.tzOffsetMinutes,
                    )
                    call.respond(HttpStatusCode.OK, result)
                }

                get("/progression") {
                    val tzOffsetMinutes = call.request.queryParameters["tzOffsetMinutes"]?.toIntOrNull() ?: 0
                    val snapshot = store.getProgressionSnapshot(
                        userId = call.requireUserId(),
                        tzOffsetMinutes = tzOffsetMinutes,
                    )
                    call.respond(HttpStatusCode.OK, snapshot)
                }

                delete("/account") {
                    store.deleteUser(call.requireUserId())
                    call.respond(HttpStatusCode.NoContent)
                }

                route("/avatar") {
                    get {
                        val overview = store.getAvatarOverview(call.requireUserId())
                        call.respond(HttpStatusCode.OK, overview)
                    }

                    put("/loadout") {
                        val request = call.receive<UpdateAvatarLoadoutRequest>()
                        val updated = store.updateAvatarLoadout(call.requireUserId(), request)
                        call.respond(HttpStatusCode.OK, updated)
                    }
                }

                route("/kingdoms") {
                    get {
                        val activityType = call.request.queryParameters["activityType"]
                        val tzOffsetMinutes = call.request.queryParameters["tzOffsetMinutes"]?.toIntOrNull() ?: 0
                        val overview = store.getKingdomOverview(
                            userId = call.requireUserId(),
                            activityType = activityType,
                            tzOffsetMinutes = tzOffsetMinutes,
                        )
                        call.respond(HttpStatusCode.OK, overview)
                    }

                    post {
                        val request = call.receive<CreateKingdomRequest>()
                        val created = store.createKingdom(call.requireUserId(), request)
                        call.respond(HttpStatusCode.Created, created)
                    }

                    get("/{kingdomId}") {
                        val kingdomId = call.parameters["kingdomId"]?.trim().orEmpty()
                        if (kingdomId.isBlank()) {
                            throw StoreBadRequestException("missing_kingdom_id", "kingdomId obrigatório.")
                        }
                        val detail = store.getKingdomDetail(call.requireUserId(), kingdomId)
                        call.respond(HttpStatusCode.OK, detail)
                    }

                    delete("/{kingdomId}") {
                        val kingdomId = call.parameters["kingdomId"]?.trim().orEmpty()
                        if (kingdomId.isBlank()) {
                            throw StoreBadRequestException("missing_kingdom_id", "kingdomId obrigatório.")
                        }
                        store.deleteKingdom(call.requireUserId(), kingdomId)
                        call.respond(HttpStatusCode.NoContent)
                    }
                }
            }
        }
    }
}

private fun issueAndPersistSession(
    store: BackendStore,
    tokenService: TokenService,
    userId: String,
    email: String,
): AuthSessionResponse {
    val (accessToken, accessExpiresAt) = tokenService.issueAccessToken(userId, email)
    val refreshToken = tokenService.generateOpaqueRefreshToken()
    val refreshHash = tokenService.hashRefreshToken(refreshToken)
    store.saveRefreshToken(
        tokenHash = refreshHash,
        userId = userId,
        expiresAtEpochSeconds = tokenService.refreshTokenExpiresAtEpochSeconds(),
    )
    return AuthSessionResponse(
        userId = userId,
        email = email,
        accessToken = accessToken,
        refreshToken = refreshToken,
        expiresAtEpochSeconds = accessExpiresAt,
    )
}

private fun ApplicationCall.requireUserId(): String =
    principal<JWTPrincipal>()?.subject?.takeIf { it.isNotBlank() }
        ?: throw StoreBadRequestException("missing_subject", "Usuário autenticado não identificado.")

private fun validateEmail(rawEmail: String): String {
    val email = rawEmail.trim().lowercase()
    if (email.length < 5 || email.length > 254 || !email.contains("@") || !email.substringAfter("@").contains(".")) {
        throw StoreBadRequestException("invalid_email", "Informe um e-mail válido.")
    }
    return email
}

private fun validatePassword(password: String) {
    if (password.length < 6 || password.length > 128) {
        throw StoreBadRequestException("invalid_password", "A senha precisa ter entre 6 e 128 caracteres.")
    }
}
