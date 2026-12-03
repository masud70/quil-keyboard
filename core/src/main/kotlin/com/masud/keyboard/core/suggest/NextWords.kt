package com.masud.keyboard.core.suggest

import java.nio.ByteBuffer
import java.nio.IntBuffer
import kotlin.math.log10
import kotlin.math.pow

/**
 * Which words tend to follow which (FR-32): for each word, its most common next words with
 * their costs, -10 × log10 P(next | word). The start of a sentence counts as a word,
 * [SENTENCE_START].
 *
 * The cost of a word in context mixes this with the word's own cost, so a word never seen after
 * the previous one is still possible: P = λ·P(next | word) + (1 − λ)·P(next).
 *
 * Like [WordList], the data lives in buffers, so a compiled file can be mapped ([read], [toBytes]).
 */
class NextWords private constructor(
    private val words: WordList,
    /** The previous words that have followers, sorted (word indexes; -1 is a sentence start). */
    private val previous: IntBuffer,
    /** Where each previous word's followers start in [followers]; one more entry than [previous]. */
    private val starts: IntBuffer,
    private val followers: IntBuffer,
    private val costs: ByteBuffer,
    private val lambda: Float,
) {
    private fun slot(word: Int): Int {
        var lo = 0
        var hi = previous.limit()
        while (lo < hi) {
            val mid = (lo + hi) ushr 1
            val v = previous.get(mid)
            when {
                v < word -> lo = mid + 1
                v > word -> hi = mid
                else -> return mid
            }
        }
        return -1
    }

    /** The words that follow [previous] (a word index or [SENTENCE_START]), commonest first. */
    fun followers(previous: Int): List<Int> {
        val slot = slot(previous)
        if (slot < 0) return emptyList()
        return (starts.get(slot) until starts.get(slot + 1)).map { followers.get(it) }
    }

    /** The cost of word [index] after [previous]; null [previous] means no context. */
    fun cost(previous: Int?, index: Int): Float {
        val slot = previous?.let { slot(it) } ?: -1
        if (slot < 0) return words.cost(index).toFloat()
        var bigram = 0f
        for (k in starts.get(slot) until starts.get(slot + 1)) {
            if (followers.get(k) == index) {
                bigram = 10f.pow(-costs.get(k) / 10f)
                break
            }
        }
        return mixed(bigram, index)
    }

    private fun mixed(bigram: Float, index: Int): Float {
        val unigram = 10f.pow(-words.cost(index) / 10f)
        return -10f * log10(lambda * bigram + (1 - lambda) * unigram)
    }

    /** The compiled file for [read], tied to [words]'s compiled file by its id. */
    fun toBytes(wordsId: Int): ByteArray {
        val body = Binary.Writer().apply {
            int(wordsId)
            int(java.lang.Float.floatToIntBits(lambda))
            int(previous.limit())
            int(followers.limit())
            ints(previous)
            ints(starts)
            ints(followers)
            bytes(costs)
        }.toByteArray()
        return Binary.file(MAGIC, body)
    }

    companion object {
        const val SENTENCE_START = -1
        private const val SENTENCE_START_TOKEN = "<s>"
        private const val MAGIC = "KBNW"

        /**
         * A compiled file ([toBytes]) for [words], usually memory-mapped. Throws
         * [IllegalArgumentException] if it was compiled for a different word list.
         */
        fun read(buffer: ByteBuffer, words: WordList): NextWords {
            val (_, r) = Binary.open(buffer, MAGIC)
            val wordsId = r.int()
            require(wordsId == words.id) { "next.bin was compiled for a different words.bin" }
            val lambda = java.lang.Float.intBitsToFloat(r.int())
            val slots = r.int()
            val pairs = r.int()
            return NextWords(words, r.ints(slots), r.ints(slots + 1), r.ints(pairs), r.bytes(pairs), lambda)
        }

        /**
         * Reads lines `previous<TAB>next cost<TAB>next cost...`, followers commonest first.
         * `<s>` stands for the start of a sentence. Words not in [words] are skipped.
         */
        fun parse(
            text: String,
            words: WordList,
            lambda: Float = 0.6f,
            /** Finds a word in [words]; phonetic languages find it by its key. */
            lookup: (String) -> Int? = { lookup(words, it) },
        ): NextWords {
            val slots = HashMap<Int, Int>()
            val starts = ArrayList<Int>()
            val followers = ArrayList<Int>()
            val costs = ArrayList<Byte>()
            // The same common words follow many others; look each up once.
            val indexes = HashMap<String, Int?>()
            fun index(word: String) = indexes.getOrPut(word) { lookup(word) }
            text.lineSequence().forEachIndexed { n, line ->
                if (line.isBlank() || line.startsWith("#")) return@forEachIndexed
                val parts = line.split('\t')
                val previous = if (parts[0] == SENTENCE_START_TOKEN) SENTENCE_START else (index(parts[0]) ?: return@forEachIndexed)
                if (previous in slots) return@forEachIndexed
                slots[previous] = starts.size
                starts += followers.size
                for (p in parts.drop(1)) {
                    val space = p.lastIndexOf(' ')
                    require(space > 0) { "line ${n + 1}: expected 'word cost', got '$p'" }
                    val cost = requireNotNull(p.substring(space + 1).toIntOrNull()) { "line ${n + 1}: bad cost in '$p'" }
                    followers += index(p.substring(0, space)) ?: continue
                    costs += cost.coerceIn(0, WordList.MAX_COST).toByte()
                }
            }
            starts += followers.size
            // Sorted by previous word, for binary search; each keeps its own followers.
            val order = slots.keys.sorted()
            val sortedStarts = IntArray(order.size + 1)
            val sortedFollowers = IntArray(followers.size)
            val sortedCosts = ByteArray(followers.size)
            var at = 0
            order.forEachIndexed { k, prev ->
                val slot = slots.getValue(prev)
                sortedStarts[k] = at
                for (j in starts[slot] until starts[slot + 1]) {
                    sortedFollowers[at] = followers[j]
                    sortedCosts[at] = costs[j]
                    at++
                }
            }
            sortedStarts[order.size] = at
            return NextWords(
                words, IntBuffer.wrap(order.toIntArray()), IntBuffer.wrap(sortedStarts),
                IntBuffer.wrap(sortedFollowers), ByteBuffer.wrap(sortedCosts), lambda,
            )
        }

        /** The index of [word] as spelt, or of the commonest word with its key. */
        fun lookup(words: WordList, word: String): Int? {
            val range = words.find(word.lowercase())
            if (range.isEmpty()) return null
            return range.firstOrNull { words.word(it) == word } ?: range.first
        }
    }
}
