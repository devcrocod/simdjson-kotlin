package io.github.devcrocod.simdjson

/**
 * Document-sized working memory of a JVM parser: the stage 1 structural indexes, the string
 * buffer, and a padded copy of inputs that lack [SimdJsonParser.SIMDJSON_PADDING].
 *
 * Follows simdjson (`dom::parser::ensure_capacity`, `ondemand::parser::allocate`): the parser
 * capacity only bounds the document size. Nothing is allocated up front; the buffers grow to fit
 * the largest document parsed so far and are reused for smaller ones.
 */
internal class ParserBuffers(private val maxCapacity: Int) {

    val bitIndexes = BitIndexes()

    /** The string buffer. Replaced, not resized, when the capacity grows. */
    var stringBuffer = ByteArray(0)
        private set

    /** Length of the largest document the buffers currently fit. */
    var capacity = 0
        private set

    private var paddedBuffer = ByteArray(0)

    /**
     * Makes the buffers fit a document of [length] bytes.
     *
     * @throws JsonParsingException if [length] exceeds the parser capacity
     */
    fun ensureCapacity(length: Int) {
        // Checked on every call: with a capacity below MINIMAL_DOCUMENT_CAPACITY, the buffers fit
        // documents that the capacity does not allow.
        if (length > maxCapacity) throw JsonParsingException(CAPACITY_ERROR_MESSAGE)
        // Like simdjson, allocate at least MINIMAL_DOCUMENT_CAPACITY, even for an empty document,
        // so the buffers always exist once a document is parsed.
        val newCapacity = maxOf(length, MINIMAL_DOCUMENT_CAPACITY)
        if (newCapacity <= capacity) return
        bitIndexes.ensureCapacity(newCapacity)
        // As in simdjson's document::allocate: a document of empty strings ("","",...) needs
        // 5 bytes per 3 input bytes there, which also covers the 4-byte length prefix used here.
        stringBuffer = ByteArray(arraySize(roundUpTo64(5L * (newCapacity / 3) + SimdJsonParser.SIMDJSON_PADDING)))
        capacity = newCapacity
    }

    /** Returns [buffer] if it is padded, otherwise a padded copy of its first [length] bytes. */
    fun padIfNeeded(buffer: ByteArray, length: Int): ByteArray {
        if (buffer.size - length >= SimdJsonParser.SIMDJSON_PADDING) {
            return buffer
        }
        if (paddedBuffer.size < length + SimdJsonParser.SIMDJSON_PADDING) {
            paddedBuffer = ByteArray(length + SimdJsonParser.SIMDJSON_PADDING)
        }
        buffer.copyInto(paddedBuffer, 0, 0, length)
        return paddedBuffer
    }
}

/** Smallest capacity the buffers are allocated for, as simdjson's `MINIMAL_DOCUMENT_CAPACITY`. */
internal const val MINIMAL_DOCUMENT_CAPACITY = 32

/** simdjson's message for the `CAPACITY` error, which the native backends report as is. */
internal const val CAPACITY_ERROR_MESSAGE = "This parser can't support a document that big"

/** Rounds [n] up to a multiple of 64, as simdjson's `SIMDJSON_ROUNDUP_N(n, 64)`. */
internal fun roundUpTo64(n: Long): Long = (n + 63) and 63L.inv()

/** Converts a computed buffer size to an array size, failing like simdjson when it is too large. */
internal fun arraySize(size: Long): Int {
    if (size > MAX_ARRAY_SIZE) throw JsonParsingException(CAPACITY_ERROR_MESSAGE)
    return size.toInt()
}

// The largest array size JVMs reliably allocate.
private const val MAX_ARRAY_SIZE = Int.MAX_VALUE - 8
