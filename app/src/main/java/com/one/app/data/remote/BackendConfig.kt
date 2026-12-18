package com.one.app.data.remote

/**
 * Configuração da URL base do backend próprio (Ktor + PostgreSQL),
 * injetada em tempo de build via `local.properties` (`backend.baseUrl`) ou variável de ambiente `BACKEND_BASE_URL`.
 */
data class BackendConfig(
    val baseUrl: String,
) {
    val isConfigured: Boolean
        get() = baseUrl.isNotBlank()

    val normalizedBaseUrl: String
        get() = baseUrl.trim().trimEnd('/')
}
