package ru.privateserver.ksl

import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration
import java.util.Locale
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.ceil

private const val DISCORD_MAX_CONTENT = 2_000
private const val DISCORD_MAX_TITLE = 256
private const val DISCORD_MAX_DESCRIPTION = 4_096
private const val DISCORD_MAX_FOOTER = 2_048
private const val DISCORD_MAX_FIELDS = 25
private const val DISCORD_MAX_EMBED_TOTAL = 6_000
private const val DISCORD_NO_MENTIONS = ",\"allowed_mentions\":{\"parse\":[]}"

// Reject malformed, encoded-path and non-Discord URLs before they can reach the HTTP client.
internal fun isDiscordWebhookUrl(value: String): Boolean = try {
    val uri = URI(value)
    val host = uri.host?.lowercase(Locale.ROOT)
    val path = uri.path
    val rawPath = uri.rawPath
    uri.scheme.equals("https", ignoreCase = true) &&
        path != null &&
        rawPath != null &&
        (host == "discord.com" || host == "discordapp.com") &&
        (uri.port == -1 || uri.port == 443) &&
        uri.userInfo == null &&
        uri.fragment == null &&
        rawPath == path &&
        Regex("^/api/webhooks/[0-9]{1,24}/[A-Za-z0-9._-]{1,256}/?$").matches(path)
} catch (_: Exception) {
    false
}

// JSON string literal for webhook payloads. Control characters below 0x20 must be escaped too.
internal fun jsonString(value: String): String {
    val hex = "0123456789abcdef"
    val out = StringBuilder(value.length + 2).append('"')
    for (character in value) {
        when (character) {
            '"' -> out.append("\\\"")
            '\\' -> out.append("\\\\")
            '\n' -> out.append("\\n")
            '\r' -> out.append("\\r")
            '\t' -> out.append("\\t")
            else -> if (character < ' ') {
                val code = character.code
                out.append("\\u00").append(hex[code ushr 4]).append(hex[code and 0x0f])
            } else {
                out.append(character)
            }
        }
    }
    return out.append('"').toString()
}

internal fun discordMessagePayload(content: String, allowMentions: Boolean = false): String {
    val safeContent = content.take(DISCORD_MAX_CONTENT)
    return "{\"content\":${jsonString(safeContent)}${if (allowMentions) "" else DISCORD_NO_MENTIONS}}"
}

/** One Discord embed field. Discord limits each field name/value to 256/1024 characters. */
data class KSLDiscordEmbedField(val name: String, val value: String, val inline: Boolean = false)

/** Builds a Discord-compliant embed and enforces the aggregate 6,000-character budget. */
internal fun discordEmbedPayload(
    title: String,
    description: String,
    color: Int,
    footer: String,
    allowMentions: Boolean,
    fields: List<KSLDiscordEmbedField>
): String? {
    var remaining = DISCORD_MAX_EMBED_TOTAL
    fun bounded(value: String, fieldLimit: Int): String {
        val safe = value.take(minOf(fieldLimit, remaining))
        remaining -= safe.length
        return safe
    }

    val safeTitle = bounded(title, DISCORD_MAX_TITLE)
    val safeDescription = bounded(description, DISCORD_MAX_DESCRIPTION)
    val safeFooter = bounded(footer, DISCORD_MAX_FOOTER)
    val safeFields = fields.asSequence()
        .filter { it.name.isNotBlank() && it.value.isNotBlank() }
        .take(DISCORD_MAX_FIELDS)
        .mapNotNull { field ->
            if (remaining < 2) return@mapNotNull null
            val name = bounded(field.name, 256)
            if (name.isBlank() || remaining == 0) return@mapNotNull null
            val value = bounded(field.value, 1024)
            if (value.isBlank()) null else KSLDiscordEmbedField(name, value, field.inline)
        }
        .toList()

    if (safeTitle.isBlank() && safeDescription.isBlank() && safeFooter.isBlank() && safeFields.isEmpty()) {
        return null
    }

    val titleBlock = if (safeTitle.isNotBlank()) "\"title\":${jsonString(safeTitle)}," else ""
    val descriptionBlock = if (safeDescription.isNotBlank()) "\"description\":${jsonString(safeDescription)}," else ""
    val footerBlock = if (safeFooter.isNotBlank()) ",\"footer\":{\"text\":${jsonString(safeFooter)}}" else ""
    val fieldBlock = safeFields.takeIf { it.isNotEmpty() }?.joinToString(
        prefix = ",\"fields\":[", postfix = "]"
    ) { field ->
        "{\"name\":${jsonString(field.name)},\"value\":${jsonString(field.value)},\"inline\":${field.inline}}"
    } ?: ""
    val embed = "{${titleBlock}${descriptionBlock}\"color\":${color.coerceIn(0, 0xFFFFFF)}$footerBlock$fieldBlock}"
    return "{\"embeds\":[$embed]${if (allowMentions) "" else DISCORD_NO_MENTIONS}}"
}

class KSLDiscordHook(private val plugin: KotlinScriptLoaderPlugin) {

    private companion object {
        const val MAX_RETRIES = 2
        const val MAX_IN_FLIGHT = 64
        const val MAX_RETRY_AFTER_MILLIS = 30_000L
    }

    // Never follow redirects: webhook URLs contain bearer-like tokens in their path.
    private val client: HttpClient = HttpClient.newBuilder()
        .connectTimeout(Duration.ofSeconds(5))
        .followRedirects(HttpClient.Redirect.NEVER)
        .build()
    private val inFlight = AtomicInteger()
    private val closed = AtomicBoolean()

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
        if (content.isEmpty()) return CompletableFuture.completedFuture(false)
        val url = webhook(channel) ?: return CompletableFuture.completedFuture(false)
        return submit(channel, url, discordMessagePayload(content, allowMentions))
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

    /** Sends a validated embed. Oversized content is truncated to Discord's aggregate limits. */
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
        val payload = discordEmbedPayload(title, description, color, footer, allowMentions, fields)
            ?: return CompletableFuture.completedFuture(false)
        return submit(channel, url, payload)
    }

    /** Stops accepting new requests while allowing already-started sends to finish. */
    fun shutdown() {
        if (closed.compareAndSet(false, true)) {
            client.shutdown()
        }
    }

    /** Exposed for diagnostics without exposing webhook URLs or message contents. */
    fun pendingRequests(): Int = inFlight.get()

    private fun webhook(channel: String): String? = webhooks[channel] ?: run {
        plugin.logger.warning("[Discord] ${KSLError.DISCORD_NOT_CONFIGURED.tag} Канал '$channel' не настроен в config.yml")
        null
    }

    private fun submit(channel: String, url: String, payload: String): CompletableFuture<Boolean> {
        if (closed.get()) return CompletableFuture.completedFuture(false)
        val count = inFlight.incrementAndGet()
        if (count > MAX_IN_FLIGHT) {
            inFlight.decrementAndGet()
            return CompletableFuture.completedFuture(false)
        }
        val request = runCatching { post(channel, url, payload) }
            .getOrElse { CompletableFuture.completedFuture(false) }
        return request.handle { accepted, error -> error == null && accepted == true }
            .whenComplete { _, _ -> inFlight.decrementAndGet() }
    }

    // Never log webhook URLs, tokens, request bodies or remote response bodies.
    // Retry chains stay asynchronous and retain their single in-flight permit.
    private fun post(channel: String, url: String, json: String, attempt: Int = 0): CompletableFuture<Boolean> {
        val request = try {
            HttpRequest.newBuilder()
                .uri(URI.create(url))
                .header("Content-Type", "application/json")
                .header("User-Agent", "KotlinScriptLoader/${plugin.description.version}")
                .POST(HttpRequest.BodyPublishers.ofString(json))
                .timeout(Duration.ofSeconds(10))
                .build()
        } catch (ex: Exception) {
            plugin.logger.warning("[Discord] ${KSLError.DISCORD_SEND_FAILED.tag} Некорректный webhook для канала '$channel': ${ex.javaClass.simpleName}")
            return CompletableFuture.completedFuture(false)
        }

        return client.sendAsync(request, HttpResponse.BodyHandlers.discarding()).handle { response, error ->
            when {
                error != null && attempt < MAX_RETRIES ->
                    retry(channel, url, json, attempt, backoffMillis(attempt))
                error != null -> {
                    plugin.logger.warning("[Discord] ${KSLError.DISCORD_SEND_FAILED.tag} Ошибка отправки в канал '$channel': ${error.javaClass.simpleName}")
                    CompletableFuture.completedFuture(false)
                }
                response.statusCode() == 429 && attempt < MAX_RETRIES -> {
                    val retryAfter = response.headers().firstValue("retry-after").orElseGet {
                        response.headers().firstValue("x-ratelimit-reset-after").orElse("1")
                    }.toDoubleOrNull()
                    if (retryAfter == null || !retryAfter.isFinite() || retryAfter < 0.0) {
                        CompletableFuture.completedFuture(false)
                    } else {
                        val delayMs = ceil(retryAfter * 1_000.0).toLong()
                        if (delayMs > MAX_RETRY_AFTER_MILLIS) {
                            plugin.logger.warning("[Discord] HTTP 429 для канала '$channel'; retry-after exceeds the local retry window.")
                            CompletableFuture.completedFuture(false)
                        } else {
                            retry(channel, url, json, attempt, delayMs.coerceAtLeast(100L))
                        }
                    }
                }
                response.statusCode() in 500..599 && attempt < MAX_RETRIES ->
                    retry(channel, url, json, attempt, backoffMillis(attempt))
                response.statusCode() in 200..299 -> CompletableFuture.completedFuture(true)
                else -> {
                    plugin.logger.warning("[Discord] ${KSLError.DISCORD_HTTP_ERROR.tag} HTTP ${response.statusCode()} при отправке в канал '$channel'")
                    CompletableFuture.completedFuture(false)
                }
            }
        }.thenCompose { it }
    }

    private fun backoffMillis(attempt: Int): Long = (500L shl attempt.coerceIn(0, 4)).coerceAtMost(5_000L)

    private fun retry(
        channel: String,
        url: String,
        json: String,
        attempt: Int,
        delayMs: Long
    ): CompletableFuture<Boolean> =
        CompletableFuture.supplyAsync(
            { post(channel, url, json, attempt + 1) },
            CompletableFuture.delayedExecutor(delayMs, TimeUnit.MILLISECONDS)
        ).thenCompose { it }
}
