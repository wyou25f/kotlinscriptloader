package ru.privateserver.ksl

/** Keeps individually valid scripts from exhausting the Bukkit task registry in aggregate. */
internal fun canTrackBukkitTask(
    scriptTaskCount: Int,
    globalTaskCount: Int,
    perScriptLimit: Int,
    globalLimit: Int
): Boolean {
    require(scriptTaskCount >= 0) { "scriptTaskCount must not be negative" }
    require(globalTaskCount >= 0) { "globalTaskCount must not be negative" }
    require(perScriptLimit > 0) { "perScriptLimit must be positive" }
    require(globalLimit > 0) { "globalLimit must be positive" }
    return scriptTaskCount < perScriptLimit && globalTaskCount < globalLimit
}
