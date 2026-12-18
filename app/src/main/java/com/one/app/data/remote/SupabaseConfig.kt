package com.one.app.data.remote

/**
 * Configuração pública do cliente Supabase injetada em tempo de build via local.properties.
 * Nunca armazena service_role key ou credenciais administrativas.
 */
data class SupabaseConfig(
    val url: String,
    val publishableKey: String,
) {
    val isConfigured: Boolean
        get() = url.isNotBlank() && publishableKey.isNotBlank()

    val normalizedBaseUrl: String
        get() = url.trimEnd('/')
}
