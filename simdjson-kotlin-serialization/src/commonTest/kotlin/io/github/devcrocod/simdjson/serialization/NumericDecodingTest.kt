package io.github.devcrocod.simdjson.serialization

import io.kotest.assertions.throwables.shouldThrow
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlin.test.Test

class NumericDecodingTest {

    @Serializable
    private data class IntHolder(val value: Int)

    @Serializable
    private data class LongHolder(val value: Long)

    @Serializable
    private data class ByteHolder(val value: Byte)

    @Serializable
    private data class ShortHolder(val value: Short)

    private val simdjson = SimdJson { }

    @Test
    fun `int decode from a double reports a decoding exception`() {
        shouldThrow<SimdJsonDecodingException> {
            simdjson.decodeFromString<IntHolder>("""{"value": 1.5}""")
        }
    }

    @Test
    fun `int decode overflow reports a decoding exception`() {
        shouldThrow<SimdJsonDecodingException> {
            simdjson.decodeFromString<IntHolder>("""{"value": 2147483648}""")
        }
    }

    @Test
    fun `long decode from a double reports a decoding exception`() {
        shouldThrow<SimdJsonDecodingException> {
            simdjson.decodeFromString<LongHolder>("""{"value": 1.5}""")
        }
    }

    @Test
    fun `long decode overflow reports a decoding exception`() {
        shouldThrow<SimdJsonDecodingException> {
            simdjson.decodeFromString<LongHolder>("""{"value": 9223372036854775808}""")
        }
    }

    @Test
    fun `byte decode from a double reports a decoding exception`() {
        shouldThrow<SimdJsonDecodingException> {
            simdjson.decodeFromString<ByteHolder>("""{"value": 1.5}""")
        }
    }

    @Test
    fun `short decode overflow reports a decoding exception`() {
        shouldThrow<SimdJsonDecodingException> {
            simdjson.decodeFromString<ShortHolder>("""{"value": 2147483648}""")
        }
    }
}
