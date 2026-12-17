package com.one.app.domain.activity

/**
 * Ciclo de vida persistido de uma sessão de atividade.
 */
enum class ActivityStatus(val storageKey: String) {
    RECORDING("recording"),
    PAUSED("paused"),
    COMPLETED("completed"),
    INTERRUPTED("interrupted");

    val isOpen: Boolean
        get() = this == RECORDING || this == PAUSED || this == INTERRUPTED

    companion object {
        fun fromStorageKey(key: String): ActivityStatus =
            entries.firstOrNull { it.storageKey == key }
                ?: error("Unknown activity status storage key: $key")
    }
}

/**
 * Estado atual da recepção de sinal GPS durante uma gravação.
 */
enum class GpsSignalStatus {
    ACQUIRING,
    AVAILABLE,
    WEAK,
    LOST,
    PROVIDER_DISABLED,
}
