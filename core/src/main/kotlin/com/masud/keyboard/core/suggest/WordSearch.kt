package com.masud.keyboard.core.suggest

import java.text.Normalizer
import java.util.PriorityQueue

/**
 * Finds the words closest to what was typed (FR-30): corrections (`teh` → the) and completions
 * (`keyb` → keyboard) in one search.
 *
 * Each word is scored by its error, the weighted edit distance between the typed letters and the
 * word (or, for a completion, the start of the word), times [Weights.errorCost], plus the word's
 * cost. The search walks the [WordList] trie best first, keeping one edit-distance row per
 * branch, and stops as soon as the best [limit] words are certain, so it rarely looks at more
 * than a few hundred branches.
 */
class WordSearch(
    private val words: WordList,
    private val proximity: KeyProximity,
    private val weights: Weights = Weights(),
) {
    /** Edit costs, in edits; [errorCost] turns them into word-cost units. */
    data class Weights(
        val errorCost: Float = 20f,
        /** A typed letter that isn't in the word. */
        val extra: Float = 1f,
        /** A letter of the word that wasn't typed. */
        val missing: Float = 1f,
        /** A missing letter that doubles the one before it (`leter` → letter). */
        val missingDouble: Float = 0.5f,
        val wrong: Float = 1f,
        /** A wrong letter on a key next to the right one. */
        val wrongNeighbour: Float = 0.5f,
        /** Two letters typed the wrong way round. */
        val swapped: Float = 0.75f,
        /** Added to completions (in word-cost units); 0 measured best (docs/suggestions.md). */
        val completion: Float = 0f,
        /** Cheaper [extra] costs for some letters, such as a typed inherent vowel `o` ([PhoneticKeys]). */
        val extraCosts: Map<Char, Float> = emptyMap(),
        /** Cheaper [missing] costs for some letters, such as a dropped `h`. */
        val missingCosts: Map<Char, Float> = emptyMap(),
    )

    private val extraCost = FloatArray(128) { c -> weights.extraCosts[c.toChar()] ?: weights.extra }
    private val missingCost = FloatArray(128) { c -> weights.missingCosts[c.toChar()] ?: weights.missing }

    class Match(val index: Int, val error: Float, val isCompletion: Boolean, val score: Float)

    /**
     * Up to [limit] suggestible words within [maxError] of [typed] (lower case), best first.
     * Gives up after [maxBranches] branches, keeping what it found.
     */
    fun search(typed: String, maxError: Float, limit: Int, maxBranches: Int = 4000): List<Match> {
        val input = CharArray(typed.length) { fold(typed[it]) }
        val n = input.size
        val queue = PriorityQueue<Item>(64, compareBy { it.score })
        val root = FloatArray(n + 1)
        for (j in 1..n) root[j] = root[j - 1] + if (input[j - 1].code < 128) extraCost[input[j - 1].code] else weights.extra
        queue += Branch(0, words.size, 0, root, null, NONE, Float.MAX_VALUE, root.min() * weights.errorCost + words.minCost(0, words.size))
        val found = ArrayList<Match>(limit)
        var branches = 0
        while (found.size < limit && branches < maxBranches) {
            val item = queue.poll() ?: break
            if (item is Found) {
                found += item.match
                continue
            }
            val b = item as Branch
            branches++
            var i = b.from
            // Words that end here.
            while (i < b.to && words.keyLength(i) == b.depth) {
                if (b.depth > 0 && words.isSuggestible(i)) {
                    val whole = b.row[n]
                    val asCompletion = b.bestPrefix + weights.completion / weights.errorCost
                    val isCompletion = asCompletion < whole
                    val error = if (isCompletion) b.bestPrefix else whole
                    if (error <= maxError) {
                        val score = minOf(whole, asCompletion) * weights.errorCost + words.cost(i)
                        queue += Found(Match(i, error, isCompletion, score), score)
                    }
                }
                i++
            }
            // Longer words, one branch per next letter.
            val bestPrefix = if (b.depth > 0) minOf(b.bestPrefix, b.row[n]) else b.bestPrefix
            while (i < b.to) {
                val c = words.keyChar(i, b.depth)
                val end = words.firstWithCharAtLeast(i, b.to, b.depth, c + 1)
                val child = nextRow(input, b, c)
                val lowest = minOf(bestPrefix, child.min())
                if (lowest <= maxError) {
                    val score = lowest * weights.errorCost + words.minCost(i, end)
                    // An apostrophe is transparent: the letters around it count as neighbours.
                    queue += if (c == '\'') {
                        Branch(i, end, b.depth + 1, child, b.prevRow, b.char, bestPrefix, score)
                    } else {
                        Branch(i, end, b.depth + 1, child, b.row, fold(c), bestPrefix, score)
                    }
                }
                i = end
            }
        }
        return found
    }

    private sealed class Item(val score: Float)
    private class Found(val match: Match, score: Float) : Item(score)
    private class Branch(
        val from: Int,
        val to: Int,
        val depth: Int,
        /** row[j]: the error between the first [depth] letters of these words and the first j typed letters. */
        val row: FloatArray,
        val prevRow: FloatArray?,
        /** The last letter of the branch (folded), for swaps and doubles; [prevRow] is the row before it. */
        val char: Char,
        /** The lowest error of the typed letters against any shorter start of these words. */
        val bestPrefix: Float,
        score: Float,
    ) : Item(score)

    private fun nextRow(input: CharArray, b: Branch, keyChar: Char): FloatArray {
        val row = b.row
        val n = input.size
        val next = FloatArray(n + 1)
        if (keyChar == '\'') {
            // Apostrophes are optional: `dont` matches don't at no cost.
            for (j in 0..n) next[j] = if (j > 0 && input[j - 1] == '\'') minOf(row[j], row[j - 1]) else row[j]
            return next
        }
        val c = fold(keyChar)
        next[0] = row[0] + missingCost(c, b.char)
        for (j in 1..n) {
            val t = input[j - 1]
            var best = row[j - 1] + when {
                t == c -> 0f
                proximity.areNeighbours(t, c) -> weights.wrongNeighbour
                else -> weights.wrong
            }
            best = minOf(best, row[j] + missingCost(c, b.char))
            best = minOf(best, next[j - 1] + if (t.code < 128) extraCost[t.code] else weights.extra)
            val prev = b.prevRow
            if (j >= 2 && prev != null && t == b.char && input[j - 2] == c && t != c) {
                best = minOf(best, prev[j - 2] + weights.swapped)
            }
            next[j] = best
        }
        return next
    }

    private fun missingCost(c: Char, before: Char): Float {
        val cost = if (c.code < 128) missingCost[c.code] else weights.missing
        return if (c == before) minOf(cost, weights.missingDouble) else cost
    }

    companion object {
        private const val NONE = '\u0000'

        /** Latin-1 letters without their accents (é → e), so `cafe` finds café. */
        private val FOLDED = CharArray(256) { code ->
            val c = code.toChar().lowercaseChar()
            val base = Normalizer.normalize(c.toString(), Normalizer.Form.NFD)[0]
            if (base.code < 0x80 && base.isLetter()) base else c
        }

        fun fold(c: Char): Char = if (c.code < 256) FOLDED[c.code] else c.lowercaseChar()
    }
}
