package com.one.app.data.remote

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Conversor ISO-8601 UTC compatível com minSdk 24 (sem dependência de java.time/desugaring).
 */
object IsoTimestampCodec {
    private val utcTimeZone: TimeZone = TimeZone.getTimeZone("UTC")

    fun formatEpochMillis(epochMillis: Long): String {
        val formatter = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US).apply {
            timeZone = utcTimeZone
        }
        return formatter.format(Date(epochMillis))
    }

    fun parseToEpochMillis(isoString: String?): Long? {
        if (isoString.isNullOrBlank()) return null
        val trimmed = isoString.trim()
        // Normaliza frações de segundos com mais de 3 dígitos (microssegundos do Postgres) e offset +00:00
        val normalized = normalizePostgresTimestamp(trimmed)
        val patterns = listOf(
            "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
            "yyyy-MM-dd'T'HH:mm:ss'Z'",
        )
        for (pattern in patterns) {
            val parsed = runCatching {
                SimpleDateFormat(pattern, Locale.US).apply {
                    timeZone = utcTimeZone
                    isLenient = false
                }.parse(normalized)?.time
            }.getOrNull()
            if (parsed != null) return parsed
        }
        return null
    }

    private fun normalizePostgresTimestamp(raw: String): String {
        val withT = raw.replace(' ', 'T')
        val withoutOffset = when {
            withT.endsWith("+00:00") -> withT.removeSuffix("+00:00") + "Z"
            withT.endsWith("+00") -> withT.removeSuffix("+00") + "Z"
            else -> withT
        }
        val dotIndex = withoutOffset.indexOf('.')
        if (dotIndex < 0) return withoutOffset
        val zIndex = withoutOffset.indexOf('Z', startIndex = dotIndex)
        if (zIndex < 0) return withoutOffset
        val fraction = withoutOffset.substring(dotIndex + 1, zIndex)
        val millis = fraction.padEnd(3, '0').take(3)
        return withoutOffset.substring(0, dotIndex + 1) + millis + "Z"
    }
}
