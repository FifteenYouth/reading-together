package com.readingtogether.reader.data

/** The preference is the user's intention, never the currently resolved device brightness. */
enum class AppThemeMode(val wireKey: String, val label: String) {
    SYSTEM("system", "跟随系统"),
    LIGHT("light", "浅色"),
    DARK("dark", "深色");

    fun resolve(systemDark: Boolean): Boolean = when (this) {
        SYSTEM -> systemDark
        LIGHT -> false
        DARK -> true
    }

    companion object {
        fun fromWireKey(raw: String?): AppThemeMode? =
            entries.firstOrNull { it.wireKey.equals(raw?.trim(), ignoreCase = true) }

        // A missing Boolean is different from an explicitly persisted false.
        fun savedMode(canonical: String?, legacyDark: Boolean?): AppThemeMode? =
            fromWireKey(canonical) ?: legacyDark?.let { if (it) DARK else LIGHT }

        fun restore(canonical: String?, legacyDark: Boolean?): AppThemeMode =
            savedMode(canonical, legacyDark) ?: SYSTEM

        /**
         * Re-login must not undo a local selection. A fresh device can use an
         * existing account's mode; a newly created account starts from device
         * settings (system by default), including against older servers.
         */
        fun forAccount(saved: AppThemeMode?, remoteWireKey: String?, registering: Boolean): AppThemeMode =
            saved ?: if (registering) SYSTEM else fromWireKey(remoteWireKey) ?: SYSTEM
    }
}
