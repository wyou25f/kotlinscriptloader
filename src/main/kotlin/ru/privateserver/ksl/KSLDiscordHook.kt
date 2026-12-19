package ru.privateserver.ksl

import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.nio.charset.StandardCharsets
import java.util.concurrent.CompletableFuture
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.TimeUnit

private object KSLDiscordExecutor {
    val scheduler: ScheduledExecutorService = Executors.newScheduledThreadPool(2) { runnable ->
        Thread(runnable, "KSL-Discord-Webhook").apply { isDaemon = true }
    }
}

private data class KSLDiscordResponse(val statusCode: Int, val retryAfter: String?)

/** Reject malformed or non-Discord URLs before they can fail an async send call. */
internal fun isDiscordWebhookUrl(value: String): Boolean = try {
    val uri = URI(value)
    val host = uri.host?.toLowerCase(java.util.Locale.ROOT)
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
            else -> if (c < ' ') out.append(String.format("\\u%04x", c.toInt())) else out.append(c)
        }
    }
    return out.append('"').toString()
}

/** One Discord embed field. Discord limits each field name/value to 256/1024 characters. */
data class KSLDiscordEmbedField(val name: String, val value: String, val inline: Boolean = false)

class KSLDiscordHook(private val plugin: KotlinScriptLoaderPlugin) {

    private companion object {
        const val MAX_CONTENT = 2000
        const val MAX_TITLE = 256
        const val MAX_DESCRIPTION = 4096
        const val MAX_FOOTER = 2048
        const val MAX_FIELDS = 25
        const val MAX_RETRIES = 2
        const val NO_MENTIONS = ",\"allowed_mentions\":{\"parse\":[]}"
    }

    private val webhooks: Map<String, String> = run {
        val section = plugin.config.getConfigurationSection("discord.webhooks") ?: return@run emptyMap()
        section.getKeys(false)
            .associateWith { section.getString(it, "") ?: "" }
            .filterValues(::isDiscordWebhookUrl)
    }

    fun isConfigured(channel: String): Boolean = webhooks.containsKey(channel)

    fun channels(): Set<String> = webhooks.keys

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
    private fun post(channel: String, url: String, json: String, attempt: Int = 0): CompletableFuture<Boolean> {
        val result = CompletableFuture<Boolean>()
        KSLDiscordExecutor.scheduler.execute {
            val response = try {
                sendRequest(url, json)
            } catch (error: Exception) {
                if (attempt < MAX_RETRIES) {
                    scheduleRetry(result, channel, url, json, attempt, backoffMillis(attempt))
                } else {
                    plugin.logger.warning("[Discord] ${KSLError.DISCORD_SEND_FAILED.tag} Ошибка отправки в канал '$channel': ${error.javaClass.simpleName}")
                    result.complete(false)
                }
                return@execute
            }

            when {
                response.statusCode == 429 && attempt < MAX_RETRIES -> {
                    val seconds = response.retryAfter?.toDoubleOrNull() ?: 1.0
                    val delayMs = (seconds * 1000).toLong().coerceIn(100L, 10_000L)
                    scheduleRetry(result, channel, url, json, attempt, delayMs)
                }
                response.statusCode in 500..599 && attempt < MAX_RETRIES ->
                    scheduleRetry(result, channel, url, json, attempt, backoffMillis(attempt))
                response.statusCode in 200..299 -> result.complete(true)
                else -> {
                    plugin.logger.warning("[Discord] ${KSLError.DISCORD_HTTP_ERROR.tag} HTTP ${response.statusCode} при отправке в канал '$channel'")
                    result.complete(false)
                }
            }
        }
        return result
    }

    private fun sendRequest(url: String, json: String): KSLDiscordResponse {
        val connection = URL(url).openConnection() as HttpURLConnection
        try {
            connection.requestMethod = "POST"
            connection.instanceFollowRedirects = false
            connection.connectTimeout = 5_000
            connection.readTimeout = 10_000
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            connection.setRequestProperty("User-Agent", "KotlinScriptLoader/${plugin.description.version}")
            connection.outputStream.use { output ->
                output.write(json.toByteArray(StandardCharsets.UTF_8))
            }
            return KSLDiscordResponse(
                connection.responseCode,
                connection.getHeaderField("Retry-After")
            )
        } finally {
            connection.disconnect()
        }
    }

    private fun scheduleRetry(
        result: CompletableFuture<Boolean>,
        channel: String,
        url: String,
        json: String,
        attempt: Int,
        delayMs: Long
    ) {
        KSLDiscordExecutor.scheduler.schedule({
            post(channel, url, json, attempt + 1).whenComplete { value, error ->
                if (error != null) result.complete(false) else result.complete(value == true)
            }
        }, delayMs, TimeUnit.MILLISECONDS)
    }

    private fun backoffMillis(attempt: Int): Long =
        (500L shl attempt.coerceIn(0, 4)).coerceAtMost(5_000L)
}
