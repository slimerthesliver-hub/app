package com.one.app.domain.sync

/**
 * Estado local de sincronização de entidades persistidas no Room.
 */
enum class SyncStatus(val storageKey: String) {
    PENDING("pending"),
    SYNCING("syncing"),
    SYNCED("synced"),
    FAILED("failed");

    companion object {
        fun fromStorageKey(key: String): SyncStatus =
            entries.firstOrNull { it.storageKey == key } ?: PENDING
    }
}
