package ru.privateserver.ksl

import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.contentOrNull
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import kotlinx.serialization.json.Json

class KSLDiscordJsonTest {
    @Test
    fun `webhook URLs must target exact Discord HTTPS webhook endpoints`() {
        assertTrue(isDiscordWebhookUrl("https://discord.com/api/webhooks/123/token"))
        assertTrue(isDiscordWebhookUrl("https://discordapp.com/api/webhooks/123/token?wait=true"))
        assertFalse(isDiscordWebhookUrl("http://discord.com/api/webhooks/123/token"))
        assertFalse(isDiscordWebhookUrl("https://example.com/api/webhooks/123/token"))
        assertFalse(isDiscordWebhookUrl("https://discord.com.evil.example/api/webhooks/123/token"))
        assertFalse(isDiscordWebhookUrl("https://discord.com:8443/api/webhooks/123/token"))
        assertFalse(isDiscordWebhookUrl("https://user@discord.com/api/webhooks/123/token"))
        assertFalse(isDiscordWebhookUrl("https://discord.com/api/webhooks/123%2Fother/token"))
        assertFalse(isDiscordWebhookUrl("https://discord.com/api/webhooks/123/token/../../other"))
        assertFalse(isDiscordWebhookUrl("not a URL"))
    }

    @Test
    fun `json strings escape quotes slashes and control characters`() {
        assertEquals("\"a\\\"b\\\\c\\n\\r\\t\"", jsonString("a\"b\\c\n\r\t"))
    }

    @Test
    fun `json strings escape remaining control characters`() {
        assertEquals("\"x\\u0001y\"", jsonString("x\u0001y"))
    }

    @Test
    fun `json strings preserve ordinary unicode`() {
        assertEquals("\"Привет 🌍\"", jsonString("Привет 🌍"))
    }

    @Test
    fun `message payload bounds content and disables mentions by default`() {
        val payload = Json.parseToJsonElement(discordMessagePayload("x".repeat(2_500))).jsonObject
        assertEquals(2_000, payload["content"]!!.jsonPrimitive.contentOrNull!!.length)
        assertEquals(emptyList<String>(), payload["allowed_mentions"]!!.jsonObject["parse"]!!.jsonArray.map { it.jsonPrimitive.content })
        val explicit = Json.parseToJsonElement(discordMessagePayload("hello", allowMentions = true)).jsonObject
        assertFalse("allowed_mentions" in explicit)
    }

    @Test
    fun `embed payload respects field and aggregate Discord limits`() {
        val payload = discordEmbedPayload(
            title = "t".repeat(300),
            description = "d".repeat(5_000),
            color = -1,
            footer = "f".repeat(3_000),
            allowMentions = false,
            fields = (0..30).map { KSLDiscordEmbedField("field-$it".repeat(40), "value-$it".repeat(200)) }
        )
        assertNotNull(payload)
        val embed = Json.parseToJsonElement(payload!!).jsonObject["embeds"]!!.jsonArray.single().jsonObject
        val title = embed["title"]!!.jsonPrimitive.content
        val description = embed["description"]!!.jsonPrimitive.content
        val footer = embed["footer"]!!.jsonObject["text"]!!.jsonPrimitive.content
        val fields = embed["fields"]?.jsonArray.orEmpty()
        val total = title.length + description.length + footer.length + fields.sumOf { field ->
            val values = field.jsonObject
            values["name"]!!.jsonPrimitive.content.length + values["value"]!!.jsonPrimitive.content.length
        }
        assertEquals(256, title.length)
        assertTrue(description.length <= 4_096)
        assertTrue(footer.length <= 2_048)
        assertTrue(fields.size <= 25)
        assertTrue(total <= 6_000)
        assertEquals(0xFFFFFF, embed["color"]!!.jsonPrimitive.content.toInt())
    }

    @Test
    fun `empty embed content is rejected and blank fields are discarded`() {
        assertNull(discordEmbedPayload("", "", 0x5865F2, "", false, emptyList()))
        val payload = discordEmbedPayload(
            title = "Status",
            description = "",
            color = 0x5865F2,
            footer = "",
            allowMentions = false,
            fields = listOf(KSLDiscordEmbedField("", "value"), KSLDiscordEmbedField("name", "ok"))
        )
        val embed = Json.parseToJsonElement(payload!!).jsonObject["embeds"]!!.jsonArray.single().jsonObject
        assertEquals(1, embed["fields"]!!.jsonArray.size)
    }
}
