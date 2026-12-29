package com.example.player

/**
 * Compact, zero-dependency pure-Kotlin QR Code generator (Byte mode, ECC Level L, Versions 1–4)
 * for offline local Wi-Fi CineBeam URLs (up to 78 ASCII/UTF-8 bytes).
 */
object QrCodeGenerator {

    private data class VersionSpec(
        val version: Int,
        val size: Int,
        val dataBytes: Int,
        val eccBytes: Int,
        val alignmentCenter: Int?
    )

    private val versions = listOf(
        VersionSpec(1, 21, 19, 7, null),
        VersionSpec(2, 25, 34, 10, 18),
        VersionSpec(3, 29, 55, 15, 22),
        VersionSpec(4, 33, 80, 20, 26)
    )

    // GF(256) exp/log tables with primitive polynomial 0x11D
    private val gfExp = IntArray(512)
    private val gfLog = IntArray(256)

    init {
        var x = 1
        for (i in 0 until 255) {
            gfExp[i] = x
            gfLog[x] = i
            x = x shl 1
            if ((x and 0x100) != 0) x = x xor 0x11D
        }
        for (i in 255 until 512) gfExp[i] = gfExp[i - 255]
    }

    /** Returns a square [size]x[size] BooleanMatrix where true = dark module. */
    fun encode(text: String): Array<BooleanArray> {
        val bytes = text.toByteArray(Charsets.UTF_8)
        val spec = versions.firstOrNull { bytes.size + 2 <= it.dataBytes } ?: versions.last()
        val payload = bytes.copyOf(minOf(bytes.size, spec.dataBytes - 2))

        val dataCodewords = buildDataCodewords(payload, spec.dataBytes)
        val eccCodewords = computeReedSolomon(dataCodewords, spec.eccBytes)
        val allCodewords = dataCodewords + eccCodewords

        val size = spec.size
        val modules = Array(size) { BooleanArray(size) }
        val isFunction = Array(size) { BooleanArray(size) }

        placeFinderPattern(modules, isFunction, 0, 0)
        placeFinderPattern(modules, isFunction, size - 7, 0)
        placeFinderPattern(modules, isFunction, 0, size - 7)

        spec.alignmentCenter?.let { c ->
            placeAlignmentPattern(modules, isFunction, c, c)
        }

        // Timing patterns
        for (i in 8 until size - 8) {
            val dark = (i % 2 == 0)
            modules[6][i] = dark
            isFunction[6][i] = true
            modules[i][6] = dark
            isFunction[i][6] = true
        }

        // Dark module
        modules[size - 8][8] = true
        isFunction[size - 8][8] = true

        // Reserve format info bits
        for (i in 0..8) {
            if (i != 6) {
                isFunction[8][i] = true
                isFunction[i][8] = true
            }
        }
        for (i in 0..7) {
            isFunction[8][size - 1 - i] = true
            isFunction[size - 1 - i][8] = true
        }

        // Place data + ECC bits in zigzag columns
        var bitIdx = 0
        val totalBits = allCodewords.size * 8
        var up = true
        var col = size - 1
        while (col > 0) {
            if (col == 6) col--
            for (step in 0 until size) {
                val r = if (up) size - 1 - step else step
                for (dx in 0..1) {
                    val c = col - dx
                    if (!isFunction[r][c]) {
                        val bit = if (bitIdx < totalBits) {
                            val byteVal = allCodewords[bitIdx ushr 3] and 0xFF
                            ((byteVal ushr (7 - (bitIdx and 7))) and 1) == 1
                        } else {
                            false
                        }
                        // Mask pattern 0: (r + c) % 2 == 0
                        modules[r][c] = bit xor ((r + c) % 2 == 0)
                        bitIdx++
                    }
                }
            }
            up = !up
            col -= 2
        }

        // Format info for ECC Level L (01) + Mask 0 (000) -> precomputed BCH-masked value 0x77C4
        writeFormatBits(modules, 0x77C4)
        return modules
    }

    private fun buildDataCodewords(payload: ByteArray, capacity: Int): IntArray {
        val bits = ArrayList<Int>(capacity * 8)
        fun append(value: Int, count: Int) {
            for (i in count - 1 downTo 0) bits.add((value ushr i) and 1)
        }
        append(0b0100, 4) // Byte mode
        append(payload.size, 8)
        payload.forEach { append(it.toInt() and 0xFF, 8) }

        val maxBits = capacity * 8
        val termLen = minOf(4, maxBits - bits.size)
        repeat(termLen) { bits.add(0) }
        while (bits.size % 8 != 0) bits.add(0)

        val out = IntArray(capacity)
        val written = bits.size / 8
        for (i in 0 until written) {
            var b = 0
            for (j in 0..7) b = (b shl 1) or bits[i * 8 + j]
            out[i] = b
        }
        val pads = intArrayOf(0xEC, 0x11)
        var p = 0
        for (i in written until capacity) {
            out[i] = pads[p % 2]
            p++
        }
        return out
    }

    private fun computeReedSolomon(data: IntArray, eccLen: Int): IntArray {
        var gen = intArrayOf(1)
        for (i in 0 until eccLen) {
            val next = IntArray(gen.size + 1)
            val root = gfExp[i]
            for (j in gen.indices) {
                next[j] = next[j] xor gen[j]
                next[j + 1] = next[j + 1] xor gfMul(gen[j], root)
            }
            gen = next
        }
        val rem = IntArray(eccLen)
        for (d in data) {
            val factor = d xor rem[0]
            System.arraycopy(rem, 1, rem, 0, eccLen - 1)
            rem[eccLen - 1] = 0
            for (i in 0 until eccLen) {
                rem[i] = rem[i] xor gfMul(gen[i + 1], factor)
            }
        }
        return rem
    }

    private fun gfMul(a: Int, b: Int): Int {
        if (a == 0 || b == 0) return 0
        return gfExp[gfLog[a] + gfLog[b]]
    }

    private fun placeFinderPattern(m: Array<BooleanArray>, f: Array<BooleanArray>, row: Int, col: Int) {
        val size = m.size
        for (dy in -1..7) {
            for (dx in -1..7) {
                val r = row + dy
                val c = col + dx
                if (r !in 0 until size || c !in 0 until size) continue
                val inOuter = dy in 0..6 && dx in 0..6
                val dark = inOuter && (
                    dy == 0 || dy == 6 || dx == 0 || dx == 6 ||
                        (dy in 2..4 && dx in 2..4)
                    )
                m[r][c] = dark
                f[r][c] = true
            }
        }
    }

    private fun placeAlignmentPattern(m: Array<BooleanArray>, f: Array<BooleanArray>, cr: Int, cc: Int) {
        for (dy in -2..2) {
            for (dx in -2..2) {
                val r = cr + dy
                val c = cc + dx
                val dark = kotlin.math.max(kotlin.math.abs(dy), kotlin.math.abs(dx)) != 1
                m[r][c] = dark
                f[r][c] = true
            }
        }
    }

    private fun writeFormatBits(m: Array<BooleanArray>, format: Int) {
        val size = m.size
        for (i in 0..5) m[8][i] = ((format ushr i) and 1) == 1
        m[8][7] = ((format ushr 6) and 1) == 1
        m[8][8] = ((format ushr 7) and 1) == 1
        m[7][8] = ((format ushr 8) and 1) == 1
        for (i in 9..14) m[14 - i][8] = ((format ushr i) and 1) == 1

        for (i in 0..6) m[size - 1 - i][8] = ((format ushr i) and 1) == 1
        for (i in 7..14) m[8][size - 15 + i] = ((format ushr i) and 1) == 1
    }
}
