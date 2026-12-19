package ru.privateserver.ksl

import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.nio.charset.StandardCharsets
import java.util.Collections
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.TimeUnit

// Reject malformed or non-Discord URLs before they can fail an async send call.
internal fun isDiscordWebhookUrl(value: String): Boolean = try {
    val uri = URI(value)
    val host = uri.host?.lowercase()
    uri.scheme.equals("https", ignoreCase = true) &&
        (host == "discord.com" || host == "discordapp.com") &&
        (uri.port == -1 || uri.port == 443) &&
        uri.userInfo == null &&
        uri.fragment == null &&
        uri.path.startsWith("/api/webhooks/") &&
        uri.path.removePrefix("/api/webhooks/").isNotBlank()
} catch (_: Exception) {
    false
}

// JSON string literal for the webhook payload. Control characters below 0x20 must be escaped too.
internal fun jsonString(value: String): String {
    val out = StringBuilder(value.length + 2).append('"')
    for (c in value) {
        when (c) {
            '"' -> out.append("\\\"")
            '\\' -> out.append("\\\\")
            '\n' -> out.append("\\n")
            '\r' -> out.append("\\r")
            '\t' -> out.append("\\t")
            else -> if (c < ' ') out.append(String.format("\\u%04x", c.code)) else out.append(c)
        }
    }
    return out.append('"').toString()
}

/** One Discord embed field. Discord limits each field name/value to 256/1024 characters. */
data class KSLDiscordEmbedField(val name: String, val value: String, val inline: Boolean = false)

class KSLDiscordHook(private val plugin: KotlinScriptLoaderPlugin) : AutoCloseable {

    private companion object {
        const val MAX_CONTENT = 2000
        const val MAX_TITLE = 256
        const val MAX_DESCRIPTION = 4096
        const val MAX_FOOTER = 2048
        const val MAX_FIELDS = 25
        const val MAX_RETRIES = 2
        const val NO_MENTIONS = ",\"allowed_mentions\":{\"parse\":[]}"
    }

    private val executor: ScheduledExecutorService = Executors.newScheduledThreadPool(2) { task ->
        Thread(task, "KSL-Discord-HTTP").apply { isDaemon = true }
    }
    private val pending = Collections.newSetFromMap(
        ConcurrentHashMap<CompletableFuture<Boolean>, Boolean>()
    )
    @Volatile
    private var closed = false

    private val webhooks: Map<String, String> = run {
        val section = plugin.config.getConfigurationSection("discord.webhooks") ?: return@run emptyMap()
        section.getKeys(false)
            .associateWith { section.getString(it, "") ?: "" }
            .filterValues(::isDiscordWebhookUrl)
    }

    fun isConfigured(channel: String): Boolean = webhooks.containsKey(channel)

    fun channels(): Set<String> = webhooks.keys

    /** Concise aliases for integrations that use message/embed terminology. */
    fun sendMessage(channel: String, content: String, allowMentions: Boolean = false) =
        send(channel, content, allowMentions)

    fun sendMessageAsync(channel: String, content: String, allowMentions: Boolean = false) =
        sendAsync(channel, content, allowMentions)

    fun embed(
        channel: String,
        title: String,
        description: String = "",
        color: Int = 0x5865F2,
        footer: String = "",
        allowMentions: Boolean = false,
        fields: List<KSLDiscordEmbedField> = emptyList()
    ) = sendEmbed(channel, title, description, color, footer, allowMentions, fields)

    fun embedAsync(
        channel: String,
        title: String,
        description: String = "",
        color: Int = 0x5865F2,
        footer: String = "",
        allowMentions: Boolean = false,
        fields: List<KSLDiscordEmbedField> = emptyList()
    ) = sendEmbedAsync(channel, title, description, color, footer, allowMentions, fields)

    /** Fire-and-forget compatibility API. */
    fun send(channel: String, content: String, allowMentions: Boolean = false) {
        sendAsync(channel, content, allowMentions)
    }

    /** Completes with true only when Discord accepted the message (2xx). */
    fun sendAsync(channel: String, content: String, allowMentions: Boolean = false): CompletableFuture<Boolean> {
        val url = webhook(channel) ?: return CompletableFuture.completedFuture(false)
        val payload = "{\"content\":${jsonString(content.take(MAX_CONTENT))}${if (allowMentions) "" else NO_MENTIONS}}"
        return post(channel, url, payload)
    }

    fun sendEmbed(
        channel: String,
        title: String,
        description: String = "",
        color: Int = 0x5865F2,
        footer: String = "",
        allowMentions: Boolean = false,
        fields: List<KSLDiscordEmbedField> = emptyList()
    ) {
        sendEmbedAsync(channel, title, description, color, footer, allowMentions, fields)
    }

    /** Sends an embed and reports whether Discord accepted it. Invalid/extra fields are safely truncated. */
    fun sendEmbedAsync(
        channel: String,
        title: String,
        description: String = "",
        color: Int = 0x5865F2,
        footer: String = "",
        allowMentions: Boolean = false,
        fields: List<KSLDiscordEmbedField> = emptyList()
    ): CompletableFuture<Boolean> {
        val url = webhook(channel) ?: return CompletableFuture.completedFuture(false)
        val footerBlock = if (footer.isNotBlank()) ",\"footer\":{\"text\":${jsonString(footer.take(MAX_FOOTER))}}" else ""
        val fieldBlock = fields.take(MAX_FIELDS).takeIf { it.isNotEmpty() }?.joinToString(
            prefix = ",\"fields\":[", postfix = "]"
        ) { field ->
            "{\"name\":${jsonString(field.name.take(256))},\"value\":${jsonString(field.value.take(1024))},\"inline\":${field.inline}}"
        } ?: ""
        val safeColor = color.coerceIn(0, 0xFFFFFF)
        val embed = "{\"title\":${jsonString(title.take(MAX_TITLE))},\"description\":${jsonString(description.take(MAX_DESCRIPTION))}," +
            "\"color\":$safeColor$footerBlock$fieldBlock}"
        val payload = "{\"embeds\":[$embed]${if (allowMentions) "" else NO_MENTIONS}}"
        return post(channel, url, payload)
    }

    private fun webhook(channel: String): String? = webhooks[channel] ?: run {
        plugin.logger.warning("[Discord] ${KSLError.DISCORD_NOT_CONFIGURED.tag} Канал '$channel' не настроен в config.yml")
        null
    }

    // Webhook URLs contain secret tokens: never include URLs or request bodies in logs.
    // Network I/O and retries stay off the server thread and use Java 8 APIs.
    private data class HttpResult(val statusCode: Int, val retryAfter: String?)

    private fun post(channel: String, url: String, json: String, attempt: Int = 0): CompletableFuture<Boolean> {
        val result = CompletableFuture<Boolean>()
        if (closed) return CompletableFuture.completedFuture(false)
        pending.add(result)
        result.whenComplete { _, _ -> pending.remove(result) }
        schedulePost(channel, url, json, attempt, 0L, result)
        return result
    }

    private fun schedulePost(
        channel: String,
        url: String,
        json: String,
        attempt: Int,
        delayMs: Long,
        result: CompletableFuture<Boolean>
    ) {
        if (result.isDone) return
        if (closed) {
            result.complete(false)
            return
        }

        val task = Runnable {
            if (result.isDone) return@Runnable
            if (closed) {
                result.complete(false)
                return@Runnable
            }

            val response = try {
                sendRequest(url, json)
            } catch (error: Exception) {
                if (attempt < MAX_RETRIES) {
                    schedulePost(channel, url, json, attempt + 1, backoffMillis(attempt), result)
                } else {
                    plugin.logger.warning(
                        "[Discord] ${KSLError.DISCORD_SEND_FAILED.tag} Ошибка отправки в канал '$channel': ${error.javaClass.simpleName}"
                    )
                    result.complete(false)
                }
                return@Runnable
            }

            when {
                response.statusCode == 429 && attempt < MAX_RETRIES -> {
                    val seconds = response.retryAfter?.toDoubleOrNull() ?: 1.0
                    val retryDelay = (seconds * 1000).toLong().coerceIn(100L, 10_000L)
                    schedulePost(channel, url, json, attempt + 1, retryDelay, result)
                }
                response.statusCode in 500..599 && attempt < MAX_RETRIES ->
                    schedulePost(channel, url, json, attempt + 1, backoffMillis(attempt), result)
                response.statusCode in 200..299 -> result.complete(true)
                else -> {
                    plugin.logger.warning(
                        "[Discord] ${KSLError.DISCORD_HTTP_ERROR.tag} HTTP ${response.statusCode} при отправке в канал '$channel'"
                    )
                    result.complete(false)
                }
            }
        }

        try {
            if (delayMs > 0L) {
                executor.schedule(task, delayMs, TimeUnit.MILLISECONDS)
            } else {
                executor.execute(task)
            }
        } catch (_: RejectedExecutionException) {
            result.complete(false)
        }
    }

    private fun sendRequest(url: String, json: String): HttpResult {
        val connection = URL(url).openConnection() as HttpURLConnection
        try {
            connection.requestMethod = "POST"
            connection.connectTimeout = 5_000
            connection.readTimeout = 10_000
            connection.instanceFollowRedirects = false
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            connection.setRequestProperty("User-Agent", "KotlinScriptLoader/${plugin.description.version}")

            val body = json.toByteArray(StandardCharsets.UTF_8)
            connection.setFixedLengthStreamingMode(body.size)
            connection.outputStream.use { it.write(body) }

            val status = connection.responseCode
            val retryAfter = connection.getHeaderField("Retry-After")
            val responseStream = if (status >= 400) connection.errorStream else connection.inputStream
            responseStream?.use { input ->
                val buffer = ByteArray(1024)
                while (input.read(buffer) != -1) {
                    // Drain the response so the connection can be released cleanly.
                }
            }
            return HttpResult(status, retryAfter)
        } finally {
            connection.disconnect()
        }
    }

    private fun backoffMillis(attempt: Int): Long =
        (500L shl attempt.coerceIn(0, 4)).coerceAtMost(5_000L)

    override fun close() {
        if (closed) return
        closed = true
        executor.shutdownNow()
        pending.toList().forEach { it.complete(false) }
        pending.clear()
    }
}
