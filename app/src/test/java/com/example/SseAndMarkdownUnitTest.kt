package com.example

import com.example.data.ai.SseParseResult
import com.example.data.ai.SseParser
import com.example.data.security.AndroidKeystoreCredentialStore
import com.example.data.security.InMemoryCredentialStore
import com.example.data.util.VoiceAndSpeechManager
import com.example.ui.components.MarkdownBlock
import com.example.ui.components.MarkdownParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SseAndMarkdownUnitTest {

    @Test
    fun `parseOpenAiDataLine extracts delta content and done signal`() {
        val deltaLine = """data: {"id":"1","choices":[{"delta":{"content":"Halo "}}]}"""
        val res1 = SseParser.parseOpenAiDataLine(deltaLine)
        assertEquals(SseParseResult.DeltaText("Halo "), res1)

        val doneLine = "data: [DONE]"
        assertEquals(SseParseResult.Done, SseParser.parseOpenAiDataLine(doneLine))

        val commentLine = ": keep-alive"
        assertEquals(SseParseResult.Ignore, SseParser.parseOpenAiDataLine(commentLine))
    }

    @Test
    fun `parseOpenAiResponsesDataLine extracts delta and completion`() {
        val deltaLine = """data: {"type":"response.output_text.delta","delta":"Selamat "}"""
        assertEquals(SseParseResult.DeltaText("Selamat "), SseParser.parseOpenAiResponsesDataLine(deltaLine))

        val completedLine = """data: {"type":"response.completed"}"""
        assertEquals(SseParseResult.Done, SseParser.parseOpenAiResponsesDataLine(completedLine))

        val failedLine = """data: {"type":"response.failed","response":{"error":{"message":"Quota exceeded"}}}"""
        assertEquals(SseParseResult.ErrorMessage("Quota exceeded"), SseParser.parseOpenAiResponsesDataLine(failedLine))
    }

    @Test
    fun `parseAnthropicDataLine extracts text_delta and message_stop`() {
        val deltaLine = """data: {"type":"content_block_delta","index":0,"delta":{"type":"text_delta","text":"Claude aktif"}}"""
        assertEquals(SseParseResult.DeltaText("Claude aktif"), SseParser.parseAnthropicDataLine(deltaLine))

        val stopLine = """data: {"type":"message_stop"}"""
        assertEquals(SseParseResult.Done, SseParser.parseAnthropicDataLine(stopLine))

        val errLine = """data: {"type":"error","error":{"type":"authentication_error","message":"Invalid x-api-key"}}"""
        assertEquals(SseParseResult.ErrorMessage("Invalid x-api-key"), SseParser.parseAnthropicDataLine(errLine))
    }

    @Test
    fun `parseOpenAiModelsJson and parseGeminiModelsJson extract sorted ids`() {
        val openAiJson = """{"data":[{"id":"gpt-4o"},{"id":"gpt-4o-mini"}]}"""
        assertEquals(listOf("gpt-4o", "gpt-4o-mini"), SseParser.parseOpenAiModelsJson(openAiJson))

        val geminiJson = """{"models":[{"name":"models/gemini-2.5-flash"},{"name":"models/gemini-2.5-pro"}]}"""
        assertEquals(listOf("gemini-2.5-flash", "gemini-2.5-pro"), SseParser.parseGeminiModelsJson(geminiJson))
    }

    @Test
    fun `parseOpenAiDataLine surfaces server error messages`() {
        val errLine = """data: {"error":{"message":"Invalid API key"}}"""
        val res = SseParser.parseOpenAiDataLine(errLine)
        assertEquals(SseParseResult.ErrorMessage("Invalid API key"), res)
    }

    @Test
    fun `parseGeminiDataLine extracts text parts`() {
        val line = """data: {"candidates":[{"content":{"parts":[{"text":"Bagian 1"},{"text":" Bagian 2"}]}}]}"""
        val res = SseParser.parseGeminiDataLine(line)
        assertEquals(SseParseResult.DeltaText("Bagian 1 Bagian 2"), res)
    }

    @Test
    fun `markdown parser handles headings code blocks lists tables and streaming fences`() {
        val md = """
            # Judul Utama
            Ini paragraf **tebal** dan `kode`.
            
            ```kotlin
            fun hello() = println("Hi")
            ```
            
            - Item satu
            - Item dua
            
            1. Langkah pertama
            
            > Kutipan penting
            
            | Kolom A | Kolom B |
            | --- | --- |
            | 1 | 2 |
            
            ---
            
            ```python
            print("streaming unclosed
        """.trimIndent()

        val blocks = MarkdownParser.parse(md)
        assertTrue(blocks.any { it is MarkdownBlock.Heading && it.level == 1 && it.text == "Judul Utama" })
        assertTrue(blocks.any { it is MarkdownBlock.CodeBlock && it.language == "kotlin" && it.isClosed })
        assertTrue(blocks.any { it is MarkdownBlock.BulletItem && it.text == "Item satu" })
        assertTrue(blocks.any { it is MarkdownBlock.OrderedItem && it.number == "1" })
        assertTrue(blocks.any { it is MarkdownBlock.Blockquote && it.text == "Kutipan penting" })
        assertTrue(blocks.any { it is MarkdownBlock.TableBlock && it.headers == listOf("Kolom A", "Kolom B") })
        assertTrue(blocks.any { it === MarkdownBlock.Divider })
        assertTrue(blocks.any { it is MarkdownBlock.CodeBlock && it.language == "python" && !it.isClosed })
    }

    @Test
    fun `credential store masks and deletes keys cleanly`() {
        val store = InMemoryCredentialStore()
        assertFalse(store.hasApiKey("openai"))
        store.saveApiKey("openai", "sk-proj-1234567890abcd")
        assertTrue(store.hasApiKey("openai"))
        assertEquals("sk-proj-1234567890abcd", store.getApiKey("openai"))
        assertEquals("sk-p••••abcd", store.maskedKey("openai"))
        assertEquals("••••", AndroidKeystoreCredentialStore.maskApiKey("short"))

        store.deleteApiKey("openai")
        assertNull(store.getApiKey("openai"))
    }

    @Test
    fun `stripMarkdownForSpeech removes code blocks and markdown markers`() {
        val cleaned = VoiceAndSpeechManager.stripMarkdownForSpeech(
            "## Ringkasan\nLihat **hasil** [ini](https://example.com) dan ```kotlin\nval x = 1\n```"
        )
        assertFalse(cleaned.contains("```"))
        assertFalse(cleaned.contains("https://"))
        assertTrue(cleaned.contains("Ringkasan"))
        assertTrue(cleaned.contains("hasil"))
    }
}
