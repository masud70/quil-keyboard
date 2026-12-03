package com.masud.keyboard.core.suggest

import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.IntBuffer
import java.util.zip.CRC32

/**
 * The layout shared by the compiled suggestion files (`words.bin`, `next.bin`; docs/suggestions.md):
 * a 12-byte header (4-byte magic, version, and an id that is the CRC-32 of the rest), then
 * little-endian sections, each padded to 4 bytes so int sections can be read in place.
 */
internal object Binary {
    const val VERSION = 1

    class Writer {
        private val out = ByteArrayOutputStream()

        fun int(v: Int) {
            out.write(v and 0xFF)
            out.write(v ushr 8 and 0xFF)
            out.write(v ushr 16 and 0xFF)
            out.write(v ushr 24 and 0xFF)
        }

        fun ints(values: IntBuffer) {
            for (i in 0 until values.limit()) int(values.get(i))
        }

        fun bytes(values: ByteBuffer) {
            for (i in 0 until values.limit()) out.write(values.get(i).toInt())
            while (out.size() % 4 != 0) out.write(0)
        }

        fun toByteArray(): ByteArray = out.toByteArray()
    }

    /** Header plus [body]. */
    fun file(magic: String, body: ByteArray): ByteArray {
        val crc = CRC32().apply { update(body) }.value.toInt()
        return ByteBuffer.allocate(12 + body.size).order(ByteOrder.LITTLE_ENDIAN)
            .put(magic.toByteArray(Charsets.US_ASCII)).putInt(VERSION).putInt(crc).put(body).array()
    }

    class Reader(private val buffer: ByteBuffer, private var at: Int) {
        fun int(): Int = buffer.getInt(at).also { at += 4 }

        fun ints(n: Int): IntBuffer {
            val view = slice(n * 4).order(ByteOrder.LITTLE_ENDIAN).asIntBuffer()
            at += n * 4
            return view
        }

        fun bytes(n: Int): ByteBuffer {
            val view = slice(n)
            at += (n + 3) and 3.inv()
            return view
        }

        private fun slice(length: Int): ByteBuffer {
            require(at + length <= buffer.limit()) { "The file is shorter than its header says" }
            val d = buffer.duplicate()
            d.position(at)
            d.limit(at + length)
            return d.slice()
        }
    }

    /** Checks the header of [buffer] and returns the file's id and a reader for its body. */
    fun open(buffer: ByteBuffer, magic: String): Pair<Int, Reader> {
        val b = buffer.duplicate().order(ByteOrder.LITTLE_ENDIAN)
        require(b.limit() >= 12) { "Not a $magic file" }
        val found = String(ByteArray(4) { b.get(it) }, Charsets.US_ASCII)
        require(found == magic) { "Not a $magic file (found '$found')" }
        val version = b.getInt(4)
        require(version == VERSION) { "$magic version $version is not supported" }
        return b.getInt(8) to Reader(b, 12)
    }
}
