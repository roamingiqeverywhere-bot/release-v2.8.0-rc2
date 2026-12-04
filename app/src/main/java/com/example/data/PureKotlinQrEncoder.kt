package com.example.data

/**
 * Pure-Kotlin ISO/IEC 18004 QR Code Generator (Byte Mode, Error Correction Level L, Versions 1..10).
 * Generates a scannable boolean matrix (`true` = dark module, `false` = light module) for dynamic
 * `upi://pay` payment URIs without external third-party dependencies.
 */
object PureKotlinQrEncoder {

    private data class VersionSpec(
        val version: Int,
        val totalCodewords: Int,
        val ecCodewordsPerBlock: Int,
        val numBlocksGroup1: Int,
        val dataCodewordsGroup1: Int,
        val numBlocksGroup2: Int,
        val dataCodewordsGroup2: Int,
        val alignmentCenters: IntArray
    ) {
        val totalDataCodewords: Int
            get() = numBlocksGroup1 * dataCodewordsGroup1 + numBlocksGroup2 * dataCodewordsGroup2
        val size: Int
            get() = version * 4 + 17
    }

    // Level L specifications for QR Versions 1 through 10 (supports up to 271 UTF-8 bytes)
    private val VERSION_SPECS_L = listOf(
        VersionSpec(1, 26, 7, 1, 19, 0, 0, intArrayOf()),
        VersionSpec(2, 44, 10, 1, 34, 0, 0, intArrayOf(6, 18)),
        VersionSpec(3, 70, 15, 1, 55, 0, 0, intArrayOf(6, 22)),
        VersionSpec(4, 100, 20, 1, 80, 0, 0, intArrayOf(6, 26)),
        VersionSpec(5, 134, 26, 1, 108, 0, 0, intArrayOf(6, 30)),
        VersionSpec(6, 172, 18, 2, 68, 0, 0, intArrayOf(6, 34)),
        VersionSpec(7, 196, 20, 2, 78, 0, 0, intArrayOf(6, 22, 38)),
        VersionSpec(8, 242, 24, 2, 97, 0, 0, intArrayOf(6, 24, 42)),
        VersionSpec(9, 292, 30, 2, 116, 0, 0, intArrayOf(6, 26, 46)),
        VersionSpec(10, 346, 18, 2, 68, 2, 69, intArrayOf(6, 28, 50))
    )

    fun encodeByteModeLevelL(payload: String): Array<BooleanArray> {
        val bytes = payload.encodeToByteArray()
        val spec = VERSION_SPECS_L.firstOrNull { s ->
            val lenBits = if (s.version <= 9) 8 else 16
            val maxBytes = (s.totalDataCodewords * 8 - 4 - lenBits) / 8
            bytes.size <= maxBytes
        } ?: VERSION_SPECS_L.last()

        val lenBits = if (spec.version <= 9) 8 else 16
        val maxBytes = (spec.totalDataCodewords * 8 - 4 - lenBits) / 8
        val dataBytes = if (bytes.size <= maxBytes) bytes else bytes.copyOf(maxBytes)

        // 1. Build bit stream: Mode 0100 (Byte), Character Count, Payload Bytes, Terminator, Pad
        val bits = ArrayList<Int>(spec.totalDataCodewords * 8)
        appendBits(bits, 0b0100, 4)
        appendBits(bits, dataBytes.size, lenBits)
        for (b in dataBytes) {
            appendBits(bits, b.toInt() and 0xFF, 8)
        }
        val capacityBits = spec.totalDataCodewords * 8
        val terminatorLen = minOf(4, capacityBits - bits.size)
        appendBits(bits, 0, terminatorLen)
        while (bits.size % 8 != 0) {
            bits.add(0)
        }
        val padBytes = intArrayOf(0xEC, 0x11)
        var padIdx = 0
        while (bits.size < capacityBits) {
            appendBits(bits, padBytes[padIdx % 2], 8)
            padIdx++
        }

        val dataCodewords = IntArray(spec.totalDataCodewords)
        for (i in dataCodewords.indices) {
            var b = 0
            for (bit in 0 until 8) {
                b = (b shl 1) or bits[i * 8 + bit]
            }
            dataCodewords[i] = b
        }

        // 2. Split into blocks and compute Reed-Solomon EC codewords
        val dataBlocks = ArrayList<IntArray>()
        val ecBlocks = ArrayList<IntArray>()
        var offset = 0
        repeat(spec.numBlocksGroup1) {
            val block = dataCodewords.copyOfRange(offset, offset + spec.dataCodewordsGroup1)
            offset += spec.dataCodewordsGroup1
            dataBlocks.add(block)
            ecBlocks.add(computeReedSolomon(block, spec.ecCodewordsPerBlock))
        }
        repeat(spec.numBlocksGroup2) {
            val block = dataCodewords.copyOfRange(offset, offset + spec.dataCodewordsGroup2)
            offset += spec.dataCodewordsGroup2
            dataBlocks.add(block)
            ecBlocks.add(computeReedSolomon(block, spec.ecCodewordsPerBlock))
        }

        // 3. Interleave data and EC codewords
        val finalCodewords = ArrayList<Int>(spec.totalCodewords)
        val maxDataBlockLen = maxOf(spec.dataCodewordsGroup1, spec.dataCodewordsGroup2)
        for (i in 0 until maxDataBlockLen) {
            for (b in dataBlocks) {
                if (i < b.size) finalCodewords.add(b[i])
            }
        }
        for (i in 0 until spec.ecCodewordsPerBlock) {
            for (b in ecBlocks) {
                if (i < b.size) finalCodewords.add(b[i])
            }
        }

        // 4. Construct matrix and draw function patterns
        val size = spec.size
        val modules = Array(size) { BooleanArray(size) }
        val isFunction = Array(size) { BooleanArray(size) }

        drawFinderPattern(modules, isFunction, 3, 3)
        drawFinderPattern(modules, isFunction, size - 4, 3)
        drawFinderPattern(modules, isFunction, 3, size - 4)

        // Timing patterns
        for (i in 0 until size) {
            if (!isFunction[6][i]) {
                isFunction[6][i] = true
                modules[6][i] = (i % 2 == 0)
            }
            if (!isFunction[i][6]) {
                isFunction[i][6] = true
                modules[i][6] = (i % 2 == 0)
            }
        }

        // Alignment patterns
        val centers = spec.alignmentCenters
        for (cy in centers) {
            for (cx in centers) {
                if ((cx == 6 && cy == 6) || (cx == 6 && cy == size - 7) || (cx == size - 7 && cy == 6)) continue
                drawAlignmentPattern(modules, isFunction, cx, cy)
            }
        }

        // Reserve format info & dark module
        reserveFormatAreas(modules, isFunction, size)
        if (spec.version >= 7) {
            drawVersionInfo(modules, isFunction, spec.version, size)
        }

        // 5. Place data bits in zig-zag scan
        val allBits = ArrayList<Int>(finalCodewords.size * 8)
        for (cw in finalCodewords) {
            appendBits(allBits, cw, 8)
        }
        placeDataBits(modules, isFunction, allBits)

        // 6. Apply Mask 0 ((row + col) % 2 == 0) and write format info for Level L (01), Mask 0 (000)
        for (r in 0 until size) {
            for (c in 0 until size) {
                if (!isFunction[r][c] && ((r + c) % 2 == 0)) {
                    modules[r][c] = !modules[r][c]
                }
            }
        }
        writeFormatBits(modules, size, mask = 0)

        return modules
    }

    private fun appendBits(out: MutableList<Int>, value: Int, bitCount: Int) {
        for (i in bitCount - 1 downTo 0) {
            out.add((value ushr i) and 1)
        }
    }

    private fun drawFinderPattern(
        modules: Array<BooleanArray>,
        isFunction: Array<BooleanArray>,
        cx: Int,
        cy: Int
    ) {
        val size = modules.size
        for (dy in -4..4) {
            for (dx in -4..4) {
                val x = cx + dx
                val y = cy + dy
                if (x in 0 until size && y in 0 until size) {
                    val dist = maxOf(kotlin.math.abs(dx), kotlin.math.abs(dy))
                    modules[y][x] = (dist != 2 && dist != 4)
                    isFunction[y][x] = true
                }
            }
        }
    }

    private fun drawAlignmentPattern(
        modules: Array<BooleanArray>,
        isFunction: Array<BooleanArray>,
        cx: Int,
        cy: Int
    ) {
        for (dy in -2..2) {
            for (dx in -2..2) {
                val dist = maxOf(kotlin.math.abs(dx), kotlin.math.abs(dy))
                modules[cy + dy][cx + dx] = (dist != 1)
                isFunction[cy + dy][cx + dx] = true
            }
        }
    }

    private fun reserveFormatAreas(
        modules: Array<BooleanArray>,
        isFunction: Array<BooleanArray>,
        size: Int
    ) {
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
        // Dark module
        modules[size - 8][8] = true
        isFunction[size - 8][8] = true
    }

    private fun drawVersionInfo(
        modules: Array<BooleanArray>,
        isFunction: Array<BooleanArray>,
        version: Int,
        size: Int
    ) {
        var rem = version
        for (i in 0 until 12) {
            rem = (rem shl 1) xor ((rem ushr 11) * 0x1F25)
        }
        val bits = (version shl 12) or rem
        for (i in 0 until 18) {
            val dark = ((bits ushr i) and 1) != 0
            val a = size - 11 + (i % 3)
            val b = i / 3
            modules[b][a] = dark
            isFunction[b][a] = true
            modules[a][b] = dark
            isFunction[a][b] = true
        }
    }

    private fun placeDataBits(
        modules: Array<BooleanArray>,
        isFunction: Array<BooleanArray>,
        bits: List<Int>
    ) {
        val size = modules.size
        var bitIdx = 0
        var right = size - 1
        var upward = true
        while (right >= 1) {
            if (right == 6) right = 5
            for (vert in 0 until size) {
                val y = if (upward) size - 1 - vert else vert
                for (j in 0..1) {
                    val x = right - j
                    if (!isFunction[y][x]) {
                        if (bitIdx < bits.size) {
                            modules[y][x] = (bits[bitIdx] != 0)
                            bitIdx++
                        }
                    }
                }
            }
            upward = !upward
            right -= 2
        }
    }

    private fun writeFormatBits(modules: Array<BooleanArray>, size: Int, mask: Int) {
        // Level L = 01
        val data = (0b01 shl 3) or mask
        var rem = data
        for (i in 0 until 10) {
            rem = (rem shl 1) xor ((rem ushr 9) * 0x537)
        }
        val bits = ((data shl 10) or rem) xor 0x5412

        for (i in 0..5) modules[8][i] = getBit(bits, i)
        modules[8][7] = getBit(bits, 6)
        modules[8][8] = getBit(bits, 7)
        modules[7][8] = getBit(bits, 8)
        for (i in 9..14) modules[14 - i][8] = getBit(bits, i)

        for (i in 0..7) modules[size - 1 - i][8] = getBit(bits, i)
        for (i in 8..14) modules[8][size - 15 + i] = getBit(bits, i)
    }

    private fun getBit(value: Int, index: Int): Boolean = ((value ushr index) and 1) != 0

    // GF(256) with primitive polynomial 0x11D
    private fun computeReedSolomon(data: IntArray, degree: Int): IntArray {
        val gen = IntArray(degree)
        gen[degree - 1] = 1
        var root = 1
        for (i in 0 until degree) {
            for (j in 0 until degree) {
                gen[j] = gfMultiply(gen[j], root)
                if (j + 1 < degree) {
                    gen[j] = gen[j] xor gen[j + 1]
                }
            }
            root = gfMultiply(root, 0x02)
        }

        val result = IntArray(degree)
        for (b in data) {
            val factor = b xor result[0]
            System.arraycopy(result, 1, result, 0, degree - 1)
            result[degree - 1] = 0
            for (j in 0 until degree) {
                result[j] = result[j] xor gfMultiply(gen[j], factor)
            }
        }
        return result
    }

    private fun gfMultiply(x: Int, y: Int): Int {
        var z = 0
        for (i in 7 downTo 0) {
            z = (z shl 1) xor ((z ushr 7) * 0x11D)
            z = z xor (((y ushr i) and 1) * x)
        }
        return z
    }
}
