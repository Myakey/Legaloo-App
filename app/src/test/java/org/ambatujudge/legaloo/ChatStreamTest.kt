package org.ambatujudge.legaloo

import org.ambatujudge.legaloo.data.ChatRepository
import org.ambatujudge.legaloo.data.ChatRequest
import org.ambatujudge.legaloo.data.Utf8ChunkDecoder
import org.ambatujudge.legaloo.data.remote.ApiClient
import org.ambatujudge.legaloo.viewmodel.appendChunk
import org.ambatujudge.legaloo.viewmodel.finishAnswer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatStreamTest {
    /** Feeds [bytes] to a decoder in pieces of [size] bytes and joins what comes out, like the chat screen does. */
    private fun streamed(bytes: ByteArray, size: Int): String {
        val decoder = Utf8ChunkDecoder()
        var answer = ""
        bytes.toList().chunked(size).forEach { piece -> answer = appendChunk(answer, decoder.decode(piece.toByteArray())) }
        return appendChunk(answer, decoder.finish())
    }

    @Test fun joinsChunksExactlyAsSent() {
        var answer = ""
        listOf("Hak anak ", "adalah ", "hal yang", " harus\n", "didapat.").forEach { answer = appendChunk(answer, it) }
        assertEquals("Hak anak adalah hal yang harus\ndidapat.", answer)
        assertEquals("**tidak** diubah", appendChunk("**tidak**", " diubah")) // no markdown processing
    }

    @Test fun multiByteCharactersSplitAcrossChunksStayIntact() {
        val text = "Pasal 28B ayat (2): anak berhak hidup 👧 — tumbuh & berkembang. Café ✓"
        val bytes = text.toByteArray(Charsets.UTF_8)
        for (size in 1..7) assertEquals("chunk size $size", text, streamed(bytes, size))
    }

    @Test fun incompleteCharacterAtTheEndBecomesAReplacement() {
        val bytes = "ok ".toByteArray() + "👧".toByteArray().copyOf(2)
        val decoder = Utf8ChunkDecoder()
        assertEquals("ok ", decoder.decode(bytes))
        assertEquals("�", decoder.finish())
    }

    @Test fun decodesOnlyTheBytesRead() {
        val buffer = ByteArray(16)
        "halo".toByteArray().copyInto(buffer)
        assertEquals("halo", Utf8ChunkDecoder().decode(buffer, 4))
    }

    @Test fun finishedAnswerIsTrimmedOrFallsBack() {
        assertEquals("Jawaban.", finishAnswer("Jawaban.\n\n"))
        assertTrue(finishAnswer("  ").startsWith("Maaf"))
    }

    @Test fun requestIsSnakeCase() {
        assertEquals("""{"query":"Apa itu hak anak?","voice_mode":false}""", ApiClient.json.encodeToString(ChatRequest.serializer(), ChatRequest("Apa itu hak anak?")))
    }

    @Test fun errorMessages() {
        assertTrue(ChatRepository.errorMessage(429).contains("Tunggu sebentar"))
        assertTrue(ChatRepository.errorMessage(503).contains("tidak bisa menjawab"))
        assertTrue(ChatRepository.errorMessage(418).contains("418"))
    }
}
