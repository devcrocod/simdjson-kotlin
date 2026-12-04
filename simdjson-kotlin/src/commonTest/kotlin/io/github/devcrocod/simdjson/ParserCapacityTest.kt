package io.github.devcrocod.simdjson

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import kotlin.test.Test

/**
 * Parser buffers are allocated on demand and sized to the document (as in simdjson), with the
 * parser capacity as the upper bound.
 */
class ParserCapacityTest {

    @Test
    fun `parse grows the parser for larger documents and keeps handling smaller ones`() {
        SimdJsonParser().use { parser ->
            for (count in listOf(1, 1_000, 100_000, 10, 50_000)) {
                val array = parser.parse(numberArray(count)).shouldBeInstanceOf<JsonArray>()
                array.size shouldBe count
                array[count - 1].shouldBeInstanceOf<JsonNumber>().toLong() shouldBe count - 1L
            }
        }
    }

    @Test
    fun `iterate grows the parser for larger documents and keeps handling smaller ones`() {
        SimdJsonParser().use { parser ->
            for (count in listOf(1, 1_000, 10_000, 10, 5_000)) {
                parser.iterate(numberArray(count)).use { doc ->
                    doc.getArray().use { array ->
                        array.sumOf { value -> value.use { it.getLong() } } shouldBe count.toLong() * (count - 1) / 2
                    }
                }
            }
        }
    }

    // A fresh parser sizes its buffers for exactly the document at hand. These inputs maximize,
    // per input byte, what simdjson sizes its buffers for: tape entries, string bytes and
    // structural indexes.
    @Test
    fun `fresh parser fits worst-case documents of any length`() {
        for (count in 0..130) {
            val numbers = "[" + "7,".repeat(count) + "7]"
            SimdJsonParser().use { parser ->
                parser.parse(numbers).shouldBeInstanceOf<JsonArray>().size shouldBe count + 1
            }

            val emptyStrings = "[" + "\"\",".repeat(count) + "\"\"]"
            SimdJsonParser().use { parser ->
                val array = parser.parse(emptyStrings).shouldBeInstanceOf<JsonArray>()
                array.size shouldBe count + 1
                array.all { it == JsonString("") } shouldBe true
            }
            SimdJsonParser().use { parser ->
                parser.iterate(emptyStrings).use { doc ->
                    doc.getArray().use { array ->
                        array.count { value -> value.use { it.getString() } == "" } shouldBe count + 1
                    }
                }
            }

            val emptyArrays = "[" + "[],".repeat(count) + "[]]"
            SimdJsonParser().use { parser ->
                parser.parse(emptyArrays).shouldBeInstanceOf<JsonArray>().size shouldBe count + 1
            }
        }
    }

    @Test
    fun `fresh parser fits root scalars`() {
        SimdJsonParser().use { it.parse("7") }.shouldBeInstanceOf<JsonNumber>().toLong() shouldBe 7L
        SimdJsonParser().use { it.parse("\"\"") } shouldBe JsonString("")
        SimdJsonParser().use { parser -> parser.iterate("\"\"").use { it.getString() } } shouldBe ""
    }

    @Test
    fun `document longer than the capacity is rejected`() {
        val fits = numberArray(20)
        val tooLong = numberArray(100)
        SimdJsonParser(capacity = fits.length).use { parser ->
            parser.parse(fits).shouldBeInstanceOf<JsonArray>().size shouldBe 20

            shouldThrow<JsonParsingException> { parser.parse(tooLong) }.message shouldBe CAPACITY_ERROR
            shouldThrow<JsonParsingException> { parser.iterate(tooLong) }.message shouldBe CAPACITY_ERROR

            // A rejected document leaves the parser usable.
            parser.parse(fits).shouldBeInstanceOf<JsonArray>().size shouldBe 20
        }
    }

    // Buffers are never allocated for less than 32 bytes, which must not raise a smaller capacity.
    // The first document goes through iterate: simdjson's DOM parser, used by the native backends,
    // rejects every document when the capacity is below 32.
    @Test
    fun `capacity below the minimal buffer size still limits the document`() {
        SimdJsonParser(capacity = 7).use { parser ->
            parser.iterate("[1,2,3]").use { doc ->
                doc.getArray().use { array -> array.sumOf { value -> value.use { it.getLong() } } shouldBe 6L }
            }

            shouldThrow<JsonParsingException> { parser.parse("[1,2,3,4]") }.message shouldBe CAPACITY_ERROR
            shouldThrow<JsonParsingException> { parser.iterate("[1,2,3,4]") }.message shouldBe CAPACITY_ERROR
        }
    }

    private fun numberArray(count: Int): String = (0 until count).joinToString(",", "[", "]")

    private companion object {
        // simdjson's message for its CAPACITY error.
        const val CAPACITY_ERROR = "This parser can't support a document that big"
    }
}
