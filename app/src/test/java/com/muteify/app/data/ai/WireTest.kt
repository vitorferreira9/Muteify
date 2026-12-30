package com.muteify.app.data.ai

import com.muteify.app.core.common.UserFacingException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class WireTest {
    private fun read(provider: AiProvider, vararg events: Any): Pair<String, Turn> {
        val reader = StreamReader(provider)
        val shown = StringBuilder()
        events.forEach { event -> reader.line("data: ${json(event)}") { shown.append(it) } }
        return shown.toString() to reader.finish()
    }

    private fun delta(vararg fields: Pair<String, Any?>) = obj("choices" to listOf(obj("delta" to obj(*fields))))

    @Test
    fun openAiCallsComeInPieces() {
        val (shown, turn) = read(
            AiProvider.OPENAI,
            delta("content" to "Vou "),
            delta("content" to "tocar"),
            delta("tool_calls" to listOf(obj("index" to 0, "id" to "a", "function" to obj("name" to "play", "arguments" to "{\"refs\":")))),
            delta("tool_calls" to listOf(obj("index" to 0, "function" to obj("arguments" to "[\"s1\"]}")))),
            obj("choices" to listOf(obj("delta" to obj(), "finish_reason" to "tool_calls"))),
        )
        assertEquals("Vou tocar", shown)
        assertEquals(listOf(Call("a", "play", obj("refs" to listOf("s1")))), turn.calls)
        assertEquals("{\"refs\":[\"s1\"]}", turn.message["tool_calls"].list[0]["function"]["arguments"].string)
    }

    @Test
    fun geminiCallsWithoutIndexKeepTheirSignature() {
        fun call(id: String, name: String) = obj(
            "id" to id,
            "function" to obj("name" to name, "arguments" to "{}"),
            "extra_content" to obj("google" to obj("thought_signature" to id)),
        )
        val (_, turn) = read(
            AiProvider.GEMINI,
            obj("choices" to listOf(obj("delta" to obj("tool_calls" to listOf(call("x", "get_state"), call("y", "get_taste"))), "finish_reason" to "stop"))),
        )
        assertEquals(2, turn.calls.size)
        assertEquals("y", turn.message["tool_calls"].list[1]["extra_content"]["google"]["thought_signature"].string)
    }

    @Test
    fun anthropicBlocksGoBackAsTheyCame() {
        fun start(i: Int, block: Any) = obj("type" to "content_block_start", "index" to i, "content_block" to block)
        fun piece(i: Int, vararg fields: Pair<String, Any?>) = obj("type" to "content_block_delta", "index" to i, "delta" to obj(*fields))
        fun stop(i: Int) = obj("type" to "content_block_stop", "index" to i)
        val (shown, turn) = read(
            AiProvider.ANTHROPIC,
            start(0, obj("type" to "thinking", "thinking" to "", "signature" to "")),
            piece(0, "type" to "signature_delta", "signature" to "abc"),
            stop(0),
            start(1, obj("type" to "text", "text" to "")),
            piece(1, "type" to "text_delta", "text" to "Pronto"),
            stop(1),
            start(2, obj("type" to "tool_use", "id" to "t1", "name" to "play", "input" to obj())),
            piece(2, "type" to "input_json_delta", "partial_json" to "{\"shuffle\":true}"),
            stop(2),
            obj("type" to "message_delta", "delta" to obj("stop_reason" to "tool_use")),
            obj("type" to "message_stop"),
        )
        assertEquals("Pronto", shown)
        assertEquals("abc", turn.message["content"].list[0]["signature"].string)
        assertEquals(obj("shuffle" to true), turn.calls.single().input)
    }

    @Test
    fun aStreamCutShortIsAnError() {
        val reader = StreamReader(AiProvider.OPENAI)
        reader.line("data: ${delta("content" to "a")}") {}
        assertThrows(UserFacingException::class.java) { reader.finish() }
    }

    @Test
    fun listsOnlyModelsThatCanChat() {
        val body = obj(
            "data" to listOf(
                obj("id" to "models/gemini-b"),
                obj("id" to "text-embedding-1"),
                obj("id" to "a"),
                obj("id" to "c", "supported_parameters" to listOf("temperature")),
            ),
        )
        assertEquals(listOf("a", "gemini-b"), modelIds(AiProvider.GEMINI, body))
    }

    @Test
    fun plainHttpOnlyInsideTheUsersNetwork() {
        assertEquals("http://192.168.0.5:11434/v1", localUrl("192.168.0.5:11434"))
        assertEquals("http://pc.local:1234/v1", localUrl(" http://pc.local:1234/v1/ "))
        assertEquals("https://models.example.com/v1", localUrl("https://models.example.com"))
        assertNull(localUrl("http://example.com:11434"))
        assertNull(localUrl("8.8.8.8:11434"))
        assertNull(localUrl("ftp://192.168.0.5"))
        assertNull(localUrl(""))
    }

    @Test
    fun anOrderNamesEveryPositionOnce() {
        assertTrue(isOrder(listOf(2, 0, 1), 3))
        assertFalse(isOrder(listOf(0, 1), 3))
        assertFalse(isOrder(listOf(0, 0, 1), 3))
        assertFalse(isOrder(listOf(0, 1, 3), 3))
    }
}
