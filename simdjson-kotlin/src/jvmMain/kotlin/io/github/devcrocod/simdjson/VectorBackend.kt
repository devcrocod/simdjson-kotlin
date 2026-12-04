package io.github.devcrocod.simdjson

internal class VectorBackend(capacity: Int, maxDepth: Int) : ParserBackend {
    internal val buffers = ParserBuffers(capacity)
    private val bitIndexes = buffers.bitIndexes
    private val indexer = StructuralIndexer(bitIndexes)
    private val jsonIterator = JsonIterator(bitIndexes, maxDepth, SimdJsonParser.SIMDJSON_PADDING)
    private val onDemandIterator = OnDemandJsonIterator(bitIndexes, SimdJsonParser.SIMDJSON_PADDING)
    private val schemaBasedJsonIterator = SchemaBasedJsonIterator(bitIndexes, SimdJsonParser.SIMDJSON_PADDING)

    private fun reset() {
        bitIndexes.reset()
        jsonIterator.reset()
    }

    override fun parse(data: ByteArray, length: Int): JsonValue {
        buffers.ensureCapacity(length)
        val padded = buffers.padIfNeeded(data, length)
        reset()
        indexer.index(padded, length)
        return jsonIterator.walkDocument(padded, length, buffers.stringBuffer)
    }

    override fun iterate(data: ByteArray, length: Int): JsonDocument {
        buffers.ensureCapacity(length)
        val padded = buffers.padIfNeeded(data, length)
        reset()
        indexer.index(padded, length)
        onDemandIterator.init(padded, length)
        return JsonDocument().also {
            it.impl = VectorDocumentImpl(onDemandIterator, buffers.stringBuffer)
        }
    }

    override fun <T> parseTyped(data: ByteArray, length: Int, javaClass: Class<T>): T {
        buffers.ensureCapacity(length)
        val padded = buffers.padIfNeeded(data, length)
        reset()
        indexer.index(padded, length)
        return schemaBasedJsonIterator.walkDocument(padded, length, buffers.stringBuffer, javaClass)
    }

    override fun close() {}
}
