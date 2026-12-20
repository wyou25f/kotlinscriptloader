package ru.privateserver.ksl

/** Keeps aggregate Bukkit listener registrations bounded across all active scripts. */
internal fun canTrackBukkitListener(
    scriptListenerCount: Int,
    globalListenerCount: Int,
    perScriptLimit: Int,
    globalLimit: Int
): Boolean {
    require(scriptListenerCount >= 0) { "scriptListenerCount must not be negative" }
    require(globalListenerCount >= 0) { "globalListenerCount must not be negative" }
    require(perScriptLimit > 0) { "perScriptLimit must be positive" }
    require(globalLimit > 0) { "globalLimit must be positive" }
    return scriptListenerCount < perScriptLimit && globalListenerCount < globalLimit
}
