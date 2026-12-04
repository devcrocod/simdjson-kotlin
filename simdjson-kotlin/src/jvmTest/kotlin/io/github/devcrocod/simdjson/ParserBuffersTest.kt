package io.github.devcrocod.simdjson

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.ints.shouldBeGreaterThan
import io.kotest.matchers.ints.shouldBeLessThan
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeSameInstanceAs
import kotlin.test.Test

class ParserBuffersTest {

    private val smallDocument = "[1,2,3]".encodeToByteArray()

    @Test
    fun `nothing is allocated before the first document`() {
        val buffers = ParserBuffers(SimdJsonParser.DEFAULT_CAPACITY)
        buffers.capacity shouldBe 0
        buffers.stringBuffer.size shouldBe 0
    }

    @Test
    fun `buffers fit the document, not the parser capacity`() {
        val buffers = ParserBuffers(SimdJsonParser.DEFAULT_CAPACITY)
        buffers.ensureCapacity(1000)
        buffers.capacity shouldBe 1000
        buffers.stringBuffer.size shouldBeGreaterThan 1000
        buffers.stringBuffer.size shouldBeLessThan 2000
    }

    @Test
    fun `buffers grow for larger documents and are reused for smaller ones`() {
        val buffers = ParserBuffers(SimdJsonParser.DEFAULT_CAPACITY)
        buffers.ensureCapacity(1000)
        val stringBuffer = buffers.stringBuffer

        buffers.ensureCapacity(10)
        buffers.capacity shouldBe 1000
        buffers.stringBuffer shouldBeSameInstanceAs stringBuffer

        buffers.ensureCapacity(5000)
        buffers.capacity shouldBe 5000
    }

    @Test
    fun `buffers are never smaller than the minimal document capacity`() {
        val buffers = ParserBuffers(SimdJsonParser.DEFAULT_CAPACITY)
        buffers.ensureCapacity(0)
        buffers.capacity shouldBe MINIMAL_DOCUMENT_CAPACITY
    }

    @Test
    fun `document longer than the capacity is rejected`() {
        val buffers = ParserBuffers(100)
        buffers.ensureCapacity(100)
        shouldThrow<JsonParsingException> { buffers.ensureCapacity(101) }.message shouldBe CAPACITY_ERROR_MESSAGE
        buffers.capacity shouldBe 100
    }

    @Test
    fun `capacity below the minimal document capacity still limits the document`() {
        val buffers = ParserBuffers(7)
        buffers.ensureCapacity(7)
        buffers.capacity shouldBe MINIMAL_DOCUMENT_CAPACITY
        shouldThrow<JsonParsingException> { buffers.ensureCapacity(8) }.message shouldBe CAPACITY_ERROR_MESSAGE
    }

    @Test
    fun `vector backend sizes its buffers to the document`() {
        val backend = VectorBackend(SimdJsonParser.DEFAULT_CAPACITY, SimdJsonParser.DEFAULT_MAX_DEPTH)
        backend.buffers.capacity shouldBe 0

        backend.parse(smallDocument, smallDocument.size)
        backend.buffers.capacity shouldBe MINIMAL_DOCUMENT_CAPACITY
    }

    @Test
    fun `jni backend allocates typed parsing buffers on the first typed parse`() {
        JniBackend(SimdJsonParser.DEFAULT_CAPACITY, SimdJsonParser.DEFAULT_MAX_DEPTH).use { backend ->
            backend.parse(smallDocument, smallDocument.size)
            backend.iterate(smallDocument, smallDocument.size).close()
            backend.typedBuffers.capacity shouldBe 0

            backend.parseTyped(smallDocument, smallDocument.size, IntArray::class.java).toList() shouldBe listOf(1, 2, 3)
            backend.typedBuffers.capacity shouldBe MINIMAL_DOCUMENT_CAPACITY
        }
    }

    @Test
    fun `jni backend rejects typed documents longer than the capacity`() {
        JniBackend(smallDocument.size - 1, SimdJsonParser.DEFAULT_MAX_DEPTH).use { backend ->
            shouldThrow<JsonParsingException> {
                backend.parseTyped(smallDocument, smallDocument.size, IntArray::class.java)
            }.message shouldBe CAPACITY_ERROR_MESSAGE
        }
    }
}
