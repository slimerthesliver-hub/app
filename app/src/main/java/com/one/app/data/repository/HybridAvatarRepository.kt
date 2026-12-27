package com.one.app.data.repository

import com.one.app.data.local.AvatarDao
import com.one.app.data.local.AvatarLoadoutEntity
import com.one.app.data.remote.BackendConfig
import com.one.app.domain.auth.AuthRepository
import com.one.app.domain.avatar.AvatarCatalogDefaults
import com.one.app.domain.avatar.AvatarCosmeticItem
import com.one.app.domain.avatar.AvatarLoadout
import com.one.app.domain.avatar.AvatarOverview
import com.one.app.domain.avatar.AvatarRepository
import com.one.app.domain.avatar.AvatarSyncResult
import com.one.app.domain.avatar.CosmeticRarity
import com.one.app.domain.avatar.CosmeticSlot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException

/**
 * Repositório híbrido (Room local + sincronização com `/api/v1/avatar`).
 * Garante funcionamento instantâneo offline e sincroniza o loadout com PostgreSQL quando autenticado.
 */
class HybridAvatarRepository(
    private val avatarDao: AvatarDao,
    private val config: BackendConfig? = null,
    private val httpClient: OkHttpClient? = null,
    private val authRepository: AuthRepository? = null,
    private val clockMillis: () -> Long = System::currentTimeMillis,
) : AvatarRepository {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val remoteCatalogFlow = MutableStateFlow(AvatarCatalogDefaults.items)
    private val freeTestModeFlow = MutableStateFlow(AvatarCatalogDefaults.FREE_TEST_MODE)

    override fun observeLoadout(): Flow<AvatarLoadout> =
        avatarDao.observeLoadout().map { it?.toDomain() ?: AvatarLoadout.DEFAULT }

    override suspend fun getLoadout(): AvatarLoadout =
        avatarDao.getLoadout()?.toDomain() ?: AvatarLoadout.DEFAULT

    override fun observeOverview(): Flow<AvatarOverview> =
        combine(
            observeLoadout(),
            remoteCatalogFlow,
            freeTestModeFlow,
        ) { loadout, catalog, freeTestMode ->
            AvatarOverview(
                freeTestMode = freeTestMode,
                loadout = loadout,
                catalog = catalog,
            )
        }

    override suspend fun saveLoadout(loadout: AvatarLoadout): AvatarSyncResult {
        val now = clockMillis()
        val stamped = loadout.copy(updatedAtMillis = now)
        avatarDao.upsertLoadout(stamped.toEntity(pendingSync = true))

        val remoteResult = pushLoadoutToRemote(stamped)
        return when (remoteResult) {
            is RemoteCallOutcome.Success -> {
                applyRemoteOverview(remoteResult.value)
                AvatarSyncResult.Synced
            }

            RemoteCallOutcome.OfflineOrUnauthenticated,
            RemoteCallOutcome.Unauthorized,
            -> AvatarSyncResult.SavedLocallyOnly
            is RemoteCallOutcome.Error -> AvatarSyncResult.Error(remoteResult.message)
        }
    }

    override suspend fun refreshFromRemote(): AvatarSyncResult {
        val local = avatarDao.getLoadout()
        if (local != null && local.pendingSync) {
            val pushed = pushLoadoutToRemote(local.toDomain())
            if (pushed is RemoteCallOutcome.Success) {
                applyRemoteOverview(pushed.value)
                return AvatarSyncResult.Synced
            }
        }

        val fetched = fetchRemoteOverview()
        return when (fetched) {
            is RemoteCallOutcome.Success -> {
                applyRemoteOverview(fetched.value)
                AvatarSyncResult.Synced
            }

            RemoteCallOutcome.OfflineOrUnauthenticated,
            RemoteCallOutcome.Unauthorized,
            -> AvatarSyncResult.SavedLocallyOnly
            is RemoteCallOutcome.Error -> AvatarSyncResult.Error(fetched.message)
        }
    }

    override suspend fun clearLocalAvatar() {
        avatarDao.clearLoadout()
        remoteCatalogFlow.value = AvatarCatalogDefaults.items
        freeTestModeFlow.value = AvatarCatalogDefaults.FREE_TEST_MODE
    }

    private suspend fun applyRemoteOverview(payload: AvatarOverviewPayload) {
        freeTestModeFlow.value = payload.freeTestMode
        val mappedCatalog = payload.catalog.mapNotNull { it.toDomainOrNull() }
        if (mappedCatalog.isNotEmpty()) {
            remoteCatalogFlow.value = mappedCatalog
        }
        val remoteLoadout = payload.loadout.toDomain()
        avatarDao.upsertLoadout(remoteLoadout.toEntity(pendingSync = false))
    }

    private suspend fun fetchRemoteOverview(): RemoteCallOutcome<AvatarOverviewPayload> =
        executeAuthenticated(
            buildRequest = { baseUrl, token ->
                Request.Builder()
                    .url("$baseUrl/api/v1/avatar")
                    .header("Authorization", "Bearer $token")
                    .get()
                    .build()
            },
        )

    private suspend fun pushLoadoutToRemote(loadout: AvatarLoadout): RemoteCallOutcome<AvatarOverviewPayload> {
        val body = json.encodeToString(
            UpdateAvatarLoadoutPayload(
                roadBikeCode = loadout.roadBikeCode,
                helmetCode = loadout.helmetCode,
                jerseyCode = loadout.jerseyCode,
                auraCode = loadout.auraCode,
                frameCode = loadout.frameCode,
                titleCode = loadout.titleCode,
            ),
        )
        return executeAuthenticated(
            buildRequest = { baseUrl, token ->
                Request.Builder()
                    .url("$baseUrl/api/v1/avatar/loadout")
                    .header("Authorization", "Bearer $token")
                    .put(body.toRequestBody(JSON_MEDIA_TYPE))
                    .build()
            },
        )
    }

    private suspend fun executeAuthenticated(
        buildRequest: (baseUrl: String, token: String) -> Request,
    ): RemoteCallOutcome<AvatarOverviewPayload> {
        val cfg = config ?: return RemoteCallOutcome.OfflineOrUnauthenticated
        val client = httpClient ?: return RemoteCallOutcome.OfflineOrUnauthenticated
        val auth = authRepository ?: return RemoteCallOutcome.OfflineOrUnauthenticated
        if (!cfg.isConfigured) return RemoteCallOutcome.OfflineOrUnauthenticated

        val token = auth.getValidAccessToken(forceRefresh = false)
            ?: return RemoteCallOutcome.OfflineOrUnauthenticated
        val first = executeOnce(client, buildRequest(cfg.normalizedBaseUrl, token))
        if (first != RemoteCallOutcome.Unauthorized) return first

        val refreshed = auth.getValidAccessToken(forceRefresh = true)
            ?: return RemoteCallOutcome.OfflineOrUnauthenticated
        return executeOnce(client, buildRequest(cfg.normalizedBaseUrl, refreshed))
    }

    private suspend fun executeOnce(
        client: OkHttpClient,
        request: Request,
    ): RemoteCallOutcome<AvatarOverviewPayload> = withContext(Dispatchers.IO) {
        try {
            client.newCall(request).execute().use { response ->
                val raw = response.body?.string().orEmpty()
                if (response.isSuccessful) {
                    val parsed = runCatching { json.decodeFromString<AvatarOverviewPayload>(raw) }.getOrNull()
                        ?: return@withContext RemoteCallOutcome.Error("Resposta inesperada do servidor de avatar.")
                    return@withContext RemoteCallOutcome.Success(parsed)
                }
                when (response.code) {
                    401, 403 -> RemoteCallOutcome.Unauthorized
                    408, 429, in 500..599 -> RemoteCallOutcome.OfflineOrUnauthenticated
                    else -> {
                        val err = runCatching { json.decodeFromString<ErrorPayload>(raw) }.getOrNull()
                        RemoteCallOutcome.Error(err?.message ?: "Não foi possível salvar o avatar (${response.code}).")
                    }
                }
            }
        } catch (_: IOException) {
            RemoteCallOutcome.OfflineOrUnauthenticated
        }
    }

    private sealed interface RemoteCallOutcome<out T> {
        data class Success<T>(val value: T) : RemoteCallOutcome<T>
        data object OfflineOrUnauthenticated : RemoteCallOutcome<Nothing>
        data object Unauthorized : RemoteCallOutcome<Nothing>
        data class Error(val message: String) : RemoteCallOutcome<Nothing>
    }

    @Serializable
    private data class ErrorPayload(
        val error: String? = null,
        val message: String? = null,
    )

    @Serializable
    private data class UpdateAvatarLoadoutPayload(
        val roadBikeCode: String,
        val helmetCode: String,
        val jerseyCode: String,
        val auraCode: String,
        val frameCode: String,
        val titleCode: String,
    )

    @Serializable
    private data class AvatarLoadoutPayload(
        val roadBikeCode: String = AvatarCatalogDefaults.DEFAULT_ROAD_BIKE,
        val helmetCode: String = AvatarCatalogDefaults.DEFAULT_HELMET,
        val jerseyCode: String = AvatarCatalogDefaults.DEFAULT_JERSEY,
        val auraCode: String = AvatarCatalogDefaults.DEFAULT_AURA,
        val frameCode: String = AvatarCatalogDefaults.DEFAULT_FRAME,
        val titleCode: String = AvatarCatalogDefaults.DEFAULT_TITLE,
        val updatedAtMillis: Long = 0L,
    ) {
        fun toDomain(): AvatarLoadout = AvatarLoadout(
            roadBikeCode = roadBikeCode,
            helmetCode = helmetCode,
            jerseyCode = jerseyCode,
            auraCode = auraCode,
            frameCode = frameCode,
            titleCode = titleCode,
            updatedAtMillis = updatedAtMillis,
        )
    }

    @Serializable
    private data class AvatarCosmeticItemPayload(
        val code: String,
        val slot: String,
        val name: String,
        val description: String,
        val rarity: String = "starter",
        val unlockSource: String = "free_test",
        val isUnlocked: Boolean = true,
        val sortOrder: Int = 0,
    ) {
        fun toDomainOrNull(): AvatarCosmeticItem? {
            val parsedSlot = CosmeticSlot.fromStorageKey(slot) ?: return null
            return AvatarCosmeticItem(
                code = code,
                slot = parsedSlot,
                name = name,
                description = description,
                rarity = CosmeticRarity.fromStorageKey(rarity),
                unlockSource = unlockSource,
                isUnlocked = isUnlocked,
                sortOrder = sortOrder,
            )
        }
    }

    @Serializable
    private data class AvatarOverviewPayload(
        val freeTestMode: Boolean = true,
        val loadout: AvatarLoadoutPayload = AvatarLoadoutPayload(),
        val catalog: List<AvatarCosmeticItemPayload> = emptyList(),
    )

    private fun AvatarLoadoutEntity.toDomain(): AvatarLoadout = AvatarLoadout(
        roadBikeCode = roadBikeCode,
        helmetCode = helmetCode,
        jerseyCode = jerseyCode,
        auraCode = auraCode,
        frameCode = frameCode,
        titleCode = titleCode,
        updatedAtMillis = updatedAtMillis,
    )

    private fun AvatarLoadout.toEntity(pendingSync: Boolean): AvatarLoadoutEntity = AvatarLoadoutEntity(
        id = AvatarLoadoutEntity.SINGLETON_ID,
        roadBikeCode = roadBikeCode,
        helmetCode = helmetCode,
        jerseyCode = jerseyCode,
        auraCode = auraCode,
        frameCode = frameCode,
        titleCode = titleCode,
        updatedAtMillis = updatedAtMillis,
        pendingSync = pendingSync,
    )

    companion object {
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
    }
}
