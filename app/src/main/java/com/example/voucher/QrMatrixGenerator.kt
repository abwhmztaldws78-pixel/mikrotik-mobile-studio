package com.example.voucher

import android.graphics.Bitmap
import android.graphics.Color

/**
 * Pure-Kotlin ISO/IEC 18004 QR Code (Byte mode, Error Correction Level L, Versions 1..4)
 * with full GF(256) Reed-Solomon parity, finder/alignment/timing patterns, and Mask 0.
 * Produces real scannable QR codes offline with zero external dependencies.
 */
object QrMatrixGenerator {
    // (version, size, totalDataCodewords, ecCodewordsPerBlock, alignmentCenter)
    private data class QrSpec(val version: Int, val size: Int, val dataBytes: Int, val ecBytes: Int, val align: Int?)

    private val specs = listOf(
        QrSpec(1, 21, 19, 7, null),
        QrSpec(2, 25, 34, 10, 18),
        QrSpec(3, 29, 55, 15, 22),
        QrSpec(4, 33, 80, 20, 26)
    )

    // Precomputed format info for EC level L (01) + Mask 0 (000) -> 0x77C4
    private const val FORMAT_L_MASK0 = 0x77C4

    fun encode(text: String): Array<BooleanArray> {
        val raw = text.toByteArray(Charsets.UTF_8)
        val spec = specs.firstOrNull { raw.size + 2 <= it.dataBytes } ?: specs.last()
        val payload = if (raw.size + 2 > spec.dataBytes) raw.copyOf(spec.dataBytes - 2) else raw

        val bits = MutableBitBuffer()
        bits.append(0b0100, 4) // Byte mode
        bits.append(payload.size, 8) // Count for v1..v9
        for (b in payload) bits.append(b.toInt() and 0xFF, 8)
        val maxBits = spec.dataBytes * 8
        val term = minOf(4, maxBits - bits.size)
        bits.append(0, term)
        while (bits.size % 8 != 0) bits.append(0, 1)

        val data = bits.toByteArray(spec.dataBytes)
        val ec = reedSolomon(data, spec.ecBytes)
        val allCodewords = data + ec

        val n = spec.size
        val modules = Array(n) { BooleanArray(n) }
        val reserved = Array(n) { BooleanArray(n) }

        fun setMod(x: Int, y: Int, dark: Boolean, lock: Boolean = true) {
            if (x in 0 until n && y in 0 until n) {
                modules[y][x] = dark
                if (lock) reserved[y][x] = true
            }
        }

        // Finder patterns + separators
        fun placeFinder(ox: Int, oy: Int) {
            for (dy in -1..7) {
                for (dx in -1..7) {
                    val dark = dx in 0..6 && dy in 0..6 && (
                        dx == 0 || dx == 6 || dy == 0 || dy == 6 || (dx in 2..4 && dy in 2..4)
                    )
                    setMod(ox + dx, oy + dy, dark)
                }
            }
        }
        placeFinder(0, 0)
        placeFinder(n - 7, 0)
        placeFinder(0, n - 7)

        // Timing patterns
        for (i in 8 until n - 8) {
            setMod(i, 6, i % 2 == 0)
            setMod(6, i, i % 2 == 0)
        }

        // Alignment pattern (v2..v4)
        spec.align?.let { c ->
            for (dy in -2..2) {
                for (dx in -2..2) {
                    val dark = maxOf(kotlin.math.abs(dx), kotlin.math.abs(dy)) != 1
                    setMod(c + dx, c + dy, dark)
                }
            }
        }

        // Reserve format info & dark module
        for (i in 0..8) {
            if (!reserved[8][i]) setMod(i, 8, false)
            if (!reserved[i][8]) setMod(8, i, false)
        }
        for (i in 0..7) {
            setMod(n - 1 - i, 8, false)
            setMod(8, n - 1 - i, false)
        }
        setMod(8, n - 8, true)

        // Place data bits in zig-zag columns
        var bitIdx = 0
        val totalBits = allCodewords.size * 8
        var up = true
        var col = n - 1
        while (col > 0) {
            if (col == 6) col--
            val rows = if (up) (n - 1 downTo 0) else (0 until n)
            for (row in rows) {
                for (dx in 0..1) {
                    val x = col - dx
                    if (!reserved[row][x]) {
                        val dark = if (bitIdx < totalBits) {
                            ((allCodewords[bitIdx / 8].toInt() ushr (7 - (bitIdx % 8))) and 1) == 1
                        } else false
                        bitIdx++
                        val masked = if ((row + x) % 2 == 0) !dark else dark // Mask 0
                        modules[row][x] = masked
                    }
                }
            }
            col -= 2
            up = !up
        }

        // Write format information bits (EC L + Mask 0)
        for (i in 0..14) {
            val bit = ((FORMAT_L_MASK0 ushr i) and 1) == 1
            // copy 1
            when {
                i < 6 -> setMod(8, i, bit)
                i < 8 -> setMod(8, i + 1, bit)
                else -> setMod(14 - i, 8, bit)
            }
            // copy 2
            when {
                i < 8 -> setMod(n - 1 - i, 8, bit)
                else -> setMod(8, n - 15 + i, bit)
            }
        }
        return modules
    }

    fun renderBitmap(text: String, pixelSize: Int = 220): Bitmap {
        val matrix = encode(text)
        val n = matrix.size
        val quiet = 2
        val full = n + quiet * 2
        val scale = (pixelSize / full).coerceAtLeast(2)
        val dim = full * scale
        val bmp = Bitmap.createBitmap(dim, dim, Bitmap.Config.ARGB_8888)
        bmp.eraseColor(Color.WHITE)
        for (y in 0 until n) {
            for (x in 0 until n) {
                if (matrix[y][x]) {
                    val px = (x + quiet) * scale
                    val py = (y + quiet) * scale
                    for (dy in 0 until scale) {
                        for (dx in 0 until scale) {
                            bmp.setPixel(px + dx, py + dy, Color.BLACK)
                        }
                    }
                }
            }
        }
        return bmp
    }

    private class MutableBitBuffer {
        private val bits = ArrayList<Boolean>(512)
        val size: Int get() = bits.size
        fun append(value: Int, count: Int) {
            for (i in count - 1 downTo 0) bits += ((value ushr i) and 1) == 1
        }
        fun toByteArray(targetBytes: Int): ByteArray {
            val out = ByteArray(targetBytes)
            val dataBytes = bits.size / 8
            for (i in 0 until targetBytes) {
                if (i < dataBytes) {
                    var v = 0
                    for (b in 0..7) if (bits[i * 8 + b]) v = v or (1 shl (7 - b))
                    out[i] = v.toByte()
                } else {
                    out[i] = if ((i - dataBytes) % 2 == 0) 0xEC.toByte() else 0x11.toByte()
                }
            }
            return out
        }
    }

    private val gfExp = IntArray(512)
    private val gfLog = IntArray(256)

    init {
        var x = 1
        for (i in 0 until 255) {
            gfExp[i] = x
            gfLog[x] = i
            x = x shl 1
            if (x >= 256) x = x xor 0x11D
        }
        for (i in 255 until 512) gfExp[i] = gfExp[i - 255]
    }

    private fun gfMul(a: Int, b: Int): Int =
        if (a == 0 || b == 0) 0 else gfExp[gfLog[a] + gfLog[b]]

    private fun reedSolomon(data: ByteArray, ecLen: Int): ByteArray {
        var gen = intArrayOf(1)
        for (i in 0 until ecLen) {
            val next = IntArray(gen.size + 1)
            val factor = gfExp[i]
            for (j in gen.indices) {
                next[j] = next[j] xor gen[j]
                next[j + 1] = next[j + 1] xor gfMul(gen[j], factor)
            }
            gen = next
        }
        val rem = IntArray(ecLen)
        for (byte in data) {
            val factor = (byte.toInt() and 0xFF) xor rem[0]
            System.arraycopy(rem, 1, rem, 0, ecLen - 1)
            rem[ecLen - 1] = 0
            for (j in 0 until ecLen) {
                rem[j] = rem[j] xor gfMul(gen[j + 1], factor)
            }
        }
        return ByteArray(ecLen) { rem[it].toByte() }
    }
}
