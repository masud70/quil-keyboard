package com.masud.keyboard.core.suggest

import java.nio.ByteBuffer
import java.nio.IntBuffer

/**
 * A language's words with their costs (FR-30): a cost is -10 × log10 of how often the word is
 * used, so common words cost little ("the" about 13, a rare word 60 or more).
 *
 * Keys are the words in lower case, kept as Latin-1 bytes and sorted. All words that start with
 * the same letters then lie in one range of the array, so it works as a trie without any extra
 * memory: a range's words sharing [depth] letters split into children by their next letter.
 *
 * The data lives in buffers, so the keyboard can map a compiled file ([read], [toBytes]) instead
 * of parsing text: nothing to parse at start-up, and the pages belong to the file, not the Java
 * heap. Text ([parse], [parseKeyed]) gives the same structure, for tests, tools and learned words.
 */
class WordList private constructor(
    private val keyBytes: ByteBuffer,
    private val offsets: IntBuffer,
    private val costs: ByteBuffer,
    private val flags: ByteBuffer,
    /** Spellings that are neither the key nor the key with a capital first letter (iPhone, NASA): sorted word indexes, and their UTF-8 text. */
    private val spellingIndexes: IntBuffer,
    private val spellingOffsets: IntBuffer,
    private val spellingBytes: ByteBuffer,
    /** For a keyed list ([parseKeyed]): every word, one byte per character above [writtenBase]. */
    private val writtenOffsets: IntBuffer?,
    private val writtenBytes: ByteBuffer?,
    private val writtenBase: Int,
    /** Identifies a compiled file, so [NextWords] data is only used with the list it was made for. */
    val id: Int,
) {
    val size: Int get() = costs.limit()

    /** Per block of [BLOCK] words, the lowest cost in it, for [minCost]. */
    private val blockMin = ByteArray((size + BLOCK - 1) / BLOCK) { b ->
        var m = Byte.MAX_VALUE
        for (i in b * BLOCK until minOf(size, (b + 1) * BLOCK)) if (costs.get(i) < m) m = costs.get(i)
        m
    }

    fun keyLength(i: Int): Int = offsets.get(i + 1) - offsets.get(i)

    /** The [d]-th letter of word [i]'s key; the key must be longer than [d]. */
    fun keyChar(i: Int, d: Int): Char = (keyBytes.get(offsets.get(i) + d).toInt() and 0xFF).toChar()

    fun key(i: Int): String {
        val from = offsets.get(i)
        return String(CharArray(keyLength(i)) { (keyBytes.get(from + it).toInt() and 0xFF).toChar() })
    }

    /** The word as it is written: [key], with a capital, or its own spelling. */
    fun word(i: Int): String {
        if (writtenOffsets != null && writtenBytes != null) {
            val from = writtenOffsets.get(i)
            return String(CharArray(writtenOffsets.get(i + 1) - from) { (writtenBase + (writtenBytes.get(from + it).toInt() and 0xFF)).toChar() })
        }
        spelling(i)?.let { return it }
        val k = key(i)
        return if (flags.get(i).toInt() and CAPITALISED != 0) k.replaceFirstChar { it.uppercaseChar() } else k
    }

    private fun spelling(i: Int): String? {
        var lo = 0
        var hi = spellingIndexes.limit()
        while (lo < hi) {
            val mid = (lo + hi) ushr 1
            val v = spellingIndexes.get(mid)
            when {
                v < i -> lo = mid + 1
                v > i -> hi = mid
                else -> {
                    val from = spellingOffsets.get(mid)
                    val bytes = ByteArray(spellingOffsets.get(mid + 1) - from) { spellingBytes.get(from + it) }
                    return String(bytes, Charsets.UTF_8)
                }
            }
        }
        return null
    }

    fun cost(i: Int): Int = costs.get(i).toInt()

    /** False for words that are known (never "corrected") but never offered, such as swear words. */
    fun isSuggestible(i: Int): Boolean = flags.get(i).toInt() and HIDDEN == 0

    /** The lowest cost among words [from] until [to]. */
    fun minCost(from: Int, to: Int): Int {
        var m = Int.MAX_VALUE
        var i = from
        while (i < to) {
            if (i % BLOCK == 0 && i + BLOCK <= to) {
                m = minOf(m, blockMin[i / BLOCK].toInt())
                i += BLOCK
            } else {
                m = minOf(m, costs.get(i).toInt())
                i++
            }
        }
        return m
    }

    /** The words whose key is exactly [key] (its, it's are different keys; Will and will are not). */
    fun find(key: String): IntRange {
        var lo = 0
        var hi = size
        for ((d, c) in key.withIndex()) {
            if (c.code > 0xFF) return IntRange.EMPTY
            lo = firstWithCharAtLeast(lo, hi, d, c)
            hi = firstWithCharAtLeast(lo, hi, d, c + 1)
            if (lo >= hi) return IntRange.EMPTY
        }
        var end = lo
        while (end < hi && keyLength(end) == key.length) end++
        return lo until end
    }

    /**
     * Within [from] until [to], whose keys all share their first [depth] letters, the first word
     * whose letter at [depth] is [c] or later. Keys that end at [depth] come first.
     */
    fun firstWithCharAtLeast(from: Int, to: Int, depth: Int, c: Char): Int {
        var lo = from
        var hi = to
        while (lo < hi) {
            val mid = (lo + hi) ushr 1
            if (keyLength(mid) > depth && keyChar(mid, depth) >= c) hi = mid else lo = mid + 1
        }
        return lo
    }

    /** The compiled file for [read] (format in docs/suggestions.md). */
    fun toBytes(): ByteArray {
        val keyed = writtenOffsets != null
        val body = Binary.Writer().apply {
            int(size)
            int(keyBytes.limit())
            int(spellingIndexes.limit())
            int(spellingBytes.limit())
            int(writtenBase)
            int(writtenBytes?.limit() ?: 0)
            int(if (keyed) KEYED else 0)
            ints(offsets)
            bytes(costs)
            bytes(flags)
            bytes(keyBytes)
            ints(spellingIndexes)
            ints(spellingOffsets)
            bytes(spellingBytes)
            if (keyed) {
                ints(writtenOffsets!!)
                bytes(writtenBytes!!)
            }
        }.toByteArray()
        return Binary.file(MAGIC, body)
    }

    companion object {
        const val CAPITALISED = 1
        const val HIDDEN = 2
        private const val BLOCK = 64
        private const val MAGIC = "KBWL"
        private const val KEYED = 1

        /** The largest cost a word can have; costs above it are stored as this. */
        const val MAX_COST = 127

        /** A compiled file ([toBytes]), usually memory-mapped; the buffer must stay unchanged. */
        fun read(buffer: ByteBuffer): WordList {
            val (id, r) = Binary.open(buffer, MAGIC)
            val n = r.int()
            val keyLength = r.int()
            val spellingCount = r.int()
            val spellingLength = r.int()
            val base = r.int()
            val writtenLength = r.int()
            val keyed = r.int() and KEYED != 0
            val offsets = r.ints(n + 1)
            val costs = r.bytes(n)
            val flags = r.bytes(n)
            val keyBytes = r.bytes(keyLength)
            val spellingIndexes = r.ints(spellingCount)
            val spellingOffsets = r.ints(spellingCount + 1)
            val spellingBytes = r.bytes(spellingLength)
            val writtenOffsets = if (keyed) r.ints(n + 1) else null
            val writtenBytes = if (keyed) r.bytes(writtenLength) else null
            return WordList(keyBytes, offsets, costs, flags, spellingIndexes, spellingOffsets, spellingBytes, writtenOffsets, writtenBytes, base, id)
        }

        private fun ofArrays(
            keyBytes: ByteArray,
            offsets: IntArray,
            costs: ByteArray,
            flags: ByteArray,
            spellings: Map<Int, String> = emptyMap(),
            writtenOffsets: IntArray? = null,
            writtenBytes: ByteArray? = null,
            writtenBase: Int = 0,
        ): WordList {
            val sorted = spellings.keys.sorted()
            val encoded = sorted.map { spellings.getValue(it).toByteArray(Charsets.UTF_8) }
            val spellingOffsets = IntArray(sorted.size + 1)
            encoded.forEachIndexed { k, b -> spellingOffsets[k + 1] = spellingOffsets[k] + b.size }
            val spellingBytes = ByteArray(spellingOffsets.last())
            var at = 0
            for (b in encoded) {
                b.copyInto(spellingBytes, at)
                at += b.size
            }
            return WordList(
                ByteBuffer.wrap(keyBytes), IntBuffer.wrap(offsets), ByteBuffer.wrap(costs), ByteBuffer.wrap(flags),
                IntBuffer.wrap(sorted.toIntArray()), IntBuffer.wrap(spellingOffsets), ByteBuffer.wrap(spellingBytes),
                writtenOffsets?.let(IntBuffer::wrap), writtenBytes?.let(ByteBuffer::wrap), writtenBase, id = 0,
            )
        }

        /**
         * Reads `word<TAB>cost[<TAB>flags]` lines, where flags may contain `h` (hidden). Words
         * that aren't Latin-1 are skipped. Throws [IllegalArgumentException] on a malformed line.
         */
        fun parse(text: String): WordList {
            val entries = ArrayList<Entry>(text.length / 12)
            var lineStart = 0
            var lineNumber = 0
            while (lineStart < text.length) {
                var lineEnd = text.indexOf('\n', lineStart)
                if (lineEnd < 0) lineEnd = text.length
                lineNumber++
                val line = lineStart
                lineStart = lineEnd + 1
                if (lineEnd == line || text[line] == '#' || (text[line].isWhitespace() && text.substring(line, lineEnd).isBlank())) continue
                val tab = text.indexOf('\t', line)
                require(tab in (line + 1) until lineEnd) { "line $lineNumber: expected word<TAB>cost[<TAB>flags]" }
                var tab2 = text.indexOf('\t', tab + 1)
                if (tab2 < 0 || tab2 > lineEnd) tab2 = lineEnd
                val cost = requireNotNull(text.substring(tab + 1, tab2).trimEnd('\r').toIntOrNull()) { "line $lineNumber: bad cost" }
                val hidden = tab2 < lineEnd && text.indexOf('h', tab2) in tab2 until lineEnd
                var latin1 = true
                var lower = true
                for (i in line until tab) {
                    val c = text[i]
                    if (c.code > 0xFF) latin1 = false
                    if (c != c.lowercaseChar()) lower = false
                }
                if (!latin1) continue
                val word = text.substring(line, tab)
                entries += Entry(if (lower) word else word.lowercase(), word, cost.coerceIn(0, MAX_COST), hidden)
            }
            // Data files come sorted; check rather than sort.
            if ((1 until entries.size).any { entries[it - 1] > entries[it] }) entries.sort()
            var total = 0
            for (e in entries) total += e.key.length
            val bytes = ByteArray(total)
            val offsets = IntArray(entries.size + 1)
            val costs = ByteArray(entries.size)
            val flags = ByteArray(entries.size)
            val spellings = HashMap<Int, String>()
            var at = 0
            for ((i, e) in entries.withIndex()) {
                for (c in e.key) bytes[at++] = c.code.toByte()
                offsets[i + 1] = at
                costs[i] = e.cost.toByte()
                var f = if (e.hidden) HIDDEN else 0
                if (e.word !== e.key && e.word != e.key) {
                    val capitalised = e.word[0] == e.key[0].uppercaseChar() && e.word.regionMatches(1, e.key, 1, e.key.length - 1)
                    if (capitalised) f = f or CAPITALISED else spellings[i] = e.word
                }
                flags[i] = f.toByte()
            }
            return ofArrays(bytes, offsets, costs, flags, spellings)
        }

        /**
         * Reads `key<TAB>word<TAB>cost` lines, for a phonetically typed language whose words are
         * found by a Roman key ([PhoneticKeys]). Every character of a word must be within 256 of
         * [base] (for Bangla, U+0980), so it takes one byte; other words are skipped.
         */
        fun parseKeyed(text: String, base: Int): WordList {
            class Keyed(val key: String, val word: String, val cost: Int)
            val entries = ArrayList<Keyed>(text.length / 24)
            var lineStart = 0
            var lineNumber = 0
            while (lineStart < text.length) {
                var lineEnd = text.indexOf('\n', lineStart)
                if (lineEnd < 0) lineEnd = text.length
                lineNumber++
                val line = lineStart
                lineStart = lineEnd + 1
                if (lineEnd == line || text[line] == '#') continue
                val tab = text.indexOf('\t', line)
                val tab2 = if (tab < 0) -1 else text.indexOf('\t', tab + 1)
                require(tab > line && tab2 > tab + 1 && tab2 < lineEnd) { "line $lineNumber: expected key<TAB>word<TAB>cost" }
                val cost = requireNotNull(text.substring(tab2 + 1, lineEnd).trimEnd('\r').toIntOrNull()) { "line $lineNumber: bad cost" }
                if ((tab + 1 until tab2).any { text[it].code - base !in 0..0xFF }) continue
                entries += Keyed(text.substring(line, tab), text.substring(tab + 1, tab2), cost.coerceIn(0, MAX_COST))
            }
            val order = compareBy<Keyed> { it.key }.thenBy { it.cost }
            if ((1 until entries.size).any { order.compare(entries[it - 1], entries[it]) > 0 }) entries.sortWith(order)
            val keyBytes = ByteArray(entries.sumOf { it.key.length })
            val wordBytes = ByteArray(entries.sumOf { it.word.length })
            val offsets = IntArray(entries.size + 1)
            val wordOffsets = IntArray(entries.size + 1)
            var k = 0
            var w = 0
            for ((i, e) in entries.withIndex()) {
                for (c in e.key) keyBytes[k++] = c.code.toByte()
                for (c in e.word) wordBytes[w++] = (c.code - base).toByte()
                offsets[i + 1] = k
                wordOffsets[i + 1] = w
            }
            return ofArrays(
                keyBytes, offsets, ByteArray(entries.size) { entries[it].cost.toByte() }, ByteArray(entries.size),
                writtenOffsets = wordOffsets, writtenBytes = wordBytes, writtenBase = base,
            )
        }

        /** Sorted by key (UTF-16 order, which for Latin-1 is byte order), then cost. */
        private class Entry(val key: String, val word: String, val cost: Int, val hidden: Boolean) : Comparable<Entry> {
            override fun compareTo(other: Entry): Int = key.compareTo(other.key).let { if (it != 0) it else cost.compareTo(other.cost) }
        }
    }
}
