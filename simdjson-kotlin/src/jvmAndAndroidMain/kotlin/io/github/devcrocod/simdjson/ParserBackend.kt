package io.github.devcrocod.simdjson

internal interface ParserBackend : AutoCloseable {
    fun parse(data: ByteArray, length: Int): JsonValue
    fun iterate(data: ByteArray, length: Int): JsonDocument
    fun <T> parseTyped(data: ByteArray, length: Int, javaClass: Class<T>): T
}

internal class JniBackend(capacity: Int, maxDepth: Int) : ParserBackend {
    private var parserHandle: Long = SimdjsonJni.nativeParserCreate(capacity.toLong(), maxDepth.toLong())

    // Only parseTyped() needs JVM-side buffers: it runs stage 1 natively and walks the document
    // on the JVM. They stay empty until the first parseTyped() call.
    internal val typedBuffers = ParserBuffers(capacity)
    private val schemaBasedJsonIterator = SchemaBasedJsonIterator(typedBuffers.bitIndexes, SimdJsonParser.SIMDJSON_PADDING)

    override fun parse(data: ByteArray, length: Int): JsonValue {
        val docHandle = SimdjsonJni.nativeDomParse(parserHandle, data, length)
        try {
            return jniMaterializeDocument(docHandle)
        } finally {
            SimdjsonJni.nativeDocumentDestroy(docHandle)
        }
    }

    override fun iterate(data: ByteArray, length: Int): JsonDocument {
        val docHandle = SimdjsonJni.nativeIterate(parserHandle, data, length)
        return JsonDocument().also {
            it.impl = JniDocumentImpl(docHandle)
        }
    }

    override fun <T> parseTyped(data: ByteArray, length: Int, javaClass: Class<T>): T {
        typedBuffers.ensureCapacity(length)
        val indices = SimdjsonJni.nativeGetStructuralIndices(parserHandle, data, length)
        typedBuffers.bitIndexes.loadFromArray(indices, indices.size)
        val padded = typedBuffers.padIfNeeded(data, length)
        return schemaBasedJsonIterator.walkDocument(padded, length, typedBuffers.stringBuffer, javaClass)
    }

    override fun close() {
        if (parserHandle != 0L) {
            SimdjsonJni.nativeParserDestroy(parserHandle)
            parserHandle = 0L
        }
    }
}
