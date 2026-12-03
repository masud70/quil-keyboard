package com.masud.keyboard.core.suggest

import java.io.File

/**
 * Compiles suggestion data for the app (docs/suggestions.md): for each `<source>/<id>/`, writes
 * `<out>/<id>/` with `words.txt` and `next.txt` compiled to `words.bin` and `next.bin`, and the
 * other files (keys, corrections, notices) copied as they are. The app maps the compiled files
 * instead of parsing text when the keyboard starts.
 *
 * Run by the app's build (`compileSuggestionData`): `SuggestionCompiler <source> <out>`.
 */
object SuggestionCompiler {
    private val compiled = setOf(WordSuggesterLoader.WORDS, WordSuggesterLoader.NEXT)

    fun compile(source: File, out: File) {
        val dirs = source.listFiles { f -> f.isDirectory }.orEmpty().sortedBy { it.name }
        require(dirs.isNotEmpty()) { "No suggestion data in $source" }
        for (dir in dirs) {
            val target = File(out, dir.name).apply { mkdirs() }
            val wordsText = File(dir, WordSuggesterLoader.WORDS).readText()
            val nextText = File(dir, WordSuggesterLoader.NEXT).takeIf { it.isFile }?.readText()
            val keysFile = File(dir, PhoneticWordSuggesterLoader.KEYS)
            val words: WordList
            val next: NextWords?
            if (keysFile.isFile) {
                val keys = PhoneticKeys.load(keysFile.readText())
                words = WordList.parseKeyed(wordsText, PhoneticWordSuggesterLoader.BANGLA_BASE)
                next = nextText?.let { PhoneticWordSuggesterLoader.parseNext(it, words, keys) }
            } else {
                words = WordList.parse(wordsText)
                next = nextText?.let { NextWords.parse(it, words) }
            }
            val wordsBin = words.toBytes()
            File(target, WordSuggesterLoader.WORDS_BIN).writeBytes(wordsBin)
            // The id ties next.bin to this words.bin.
            next?.let { File(target, WordSuggesterLoader.NEXT_BIN).writeBytes(it.toBytes(WordList.read(java.nio.ByteBuffer.wrap(wordsBin)).id)) }
            dir.listFiles { f -> f.isFile && f.name !in compiled }.orEmpty().forEach { it.copyTo(File(target, it.name), overwrite = true) }
            println("suggest/${dir.name}: ${words.size} words, ${wordsBin.size / 1024} KB")
        }
    }

    @JvmStatic
    fun main(args: Array<String>) {
        require(args.size == 2) { "usage: SuggestionCompiler <source-dir> <out-dir>" }
        compile(File(args[0]), File(args[1]))
    }
}
