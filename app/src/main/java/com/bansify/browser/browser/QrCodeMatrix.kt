package com.bansify.browser.browser

/**
 * Pure-Kotlin ISO/IEC 18004 QR Code matrix generator (Byte mode, ECC Level M, Versions 1–12).
 * Zero external library dependencies and zero runtime permissions required.
 */
data class QrCodeMatrix(
    val version: Int,
    val size: Int,
    val modules: BooleanArray
) {
    fun isDark(row: Int, col: Int): Boolean = modules[row * size + col]

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is QrCodeMatrix) return false
        return version == other.version && size == other.size && modules.contentEquals(other.modules)
    }

    override fun hashCode(): Int {
        var result = version
        result = 31 * result + size
        result = 31 * result + modules.contentHashCode()
        return result
    }

    companion object {
        const val MAX_UTF8_BYTES = 287

        private data class VersionSpec(
            val version: Int,
            val ecPerBlock: Int,
            val g1Blocks: Int,
            val g1Data: Int,
            val g2Blocks: Int,
            val g2Data: Int,
            val alignmentCoords: IntArray
        ) {
            val totalDataCodewords: Int get() = g1Blocks * g1Data + g2Blocks * g2Data
            val byteCapacity: Int
                get() {
                    val countBits = if (version <= 9) 8 else 16
                    return (totalDataCodewords * 8 - 4 - countBits) / 8
                }
        }

        // ISO/IEC 18004 ECC Level M block tables & alignment coordinates (Versions 1–12)
        private val VERSION_SPECS = listOf(
            VersionSpec(1, 10, 1, 16, 0, 0, intArrayOf()),
            VersionSpec(2, 16, 1, 28, 0, 0, intArrayOf(6, 18)),
            VersionSpec(3, 26, 1, 44, 0, 0, intArrayOf(6, 22)),
            VersionSpec(4, 18, 2, 32, 0, 0, intArrayOf(6, 26)),
            VersionSpec(5, 24, 2, 43, 0, 0, intArrayOf(6, 30)),
            VersionSpec(6, 16, 4, 27, 0, 0, intArrayOf(6, 34)),
            VersionSpec(7, 18, 4, 31, 0, 0, intArrayOf(6, 22, 38)),
            VersionSpec(8, 22, 2, 38, 2, 39, intArrayOf(6, 24, 42)),
            VersionSpec(9, 22, 3, 36, 2, 37, intArrayOf(6, 26, 46)),
            VersionSpec(10, 26, 4, 43, 1, 44, intArrayOf(6, 28, 50)),
            VersionSpec(11, 30, 1, 50, 4, 51, intArrayOf(6, 30, 54)),
            VersionSpec(12, 22, 6, 36, 2, 37, intArrayOf(6, 32, 58))
        )

        private val GF_EXP = IntArray(512)
        private val GF_LOG = IntArray(256)

        init {
            var x = 1
            for (i in 0 until 255) {
                GF_EXP[i] = x
                GF_LOG[x] = i
                x = x shl 1
                if ((x and 0x100) != 0) x = x xor 0x11D
            }
            for (i in 255 until 512) {
                GF_EXP[i] = GF_EXP[i - 255]
            }
        }

        fun encode(text: String): QrCodeMatrix? {
            val bytes = text.toByteArray(Charsets.UTF_8)
            if (bytes.isEmpty() || bytes.size > MAX_UTF8_BYTES) return null
            val spec = VERSION_SPECS.firstOrNull { bytes.size <= it.byteCapacity } ?: return null
            val size = 17 + 4 * spec.version

            val dataCodewords = buildDataCodewords(bytes, spec)
            val allCodewords = interleaveWithEc(dataCodewords, spec)

            val baseMatrix = BooleanArray(size * size)
            val isFunction = BooleanArray(size * size)
            placeFunctionPatterns(baseMatrix, isFunction, spec, size)
            placeDataBits(baseMatrix, isFunction, allCodewords, size)

            var bestMask = 0
            var bestPenalty = Int.MAX_VALUE
            var bestModules = baseMatrix

            for (mask in 0 until 8) {
                val candidate = baseMatrix.copyOf()
                applyMask(candidate, isFunction, size, mask)
                drawFormatBits(candidate, isFunction, size, mask)
                if (spec.version >= 7) {
                    drawVersionBits(candidate, isFunction, size, spec.version)
                }
                val penalty = computePenaltyScore(candidate, size)
                if (penalty < bestPenalty) {
                    bestPenalty = penalty
                    bestMask = mask
                    bestModules = candidate
                }
            }

            if (bestMask < 0) return null
            return QrCodeMatrix(version = spec.version, size = size, modules = bestModules)
        }

        private fun buildDataCodewords(bytes: ByteArray, spec: VersionSpec): IntArray {
            val totalBits = spec.totalDataCodewords * 8
            val bits = ArrayList<Int>(totalBits)
            fun appendBits(value: Int, count: Int) {
                for (i in count - 1 downTo 0) {
                    bits.add((value ushr i) and 1)
                }
            }

            appendBits(0b0100, 4) // Byte mode indicator
            appendBits(bytes.size, if (spec.version <= 9) 8 else 16)
            for (b in bytes) {
                appendBits(b.toInt() and 0xFF, 8)
            }
            val terminatorLen = minOf(4, totalBits - bits.size)
            appendBits(0, terminatorLen)
            while (bits.size % 8 != 0) bits.add(0)

            val out = IntArray(spec.totalDataCodewords)
            var idx = 0
            var bitPos = 0
            while (bitPos < bits.size && idx < out.size) {
                var byteVal = 0
                for (k in 0 until 8) {
                    byteVal = (byteVal shl 1) or bits[bitPos + k]
                }
                out[idx++] = byteVal
                bitPos += 8
            }
            val padBytes = intArrayOf(0xEC, 0x11)
            var padIdx = 0
            while (idx < out.size) {
                out[idx++] = padBytes[padIdx % 2]
                padIdx++
            }
            return out
        }

        private fun interleaveWithEc(data: IntArray, spec: VersionSpec): IntArray {
            val generator = rsGeneratorPoly(spec.ecPerBlock)
            val dataBlocks = ArrayList<IntArray>(spec.g1Blocks + spec.g2Blocks)
            val ecBlocks = ArrayList<IntArray>(spec.g1Blocks + spec.g2Blocks)
            var offset = 0
            repeat(spec.g1Blocks) {
                val block = data.copyOfRange(offset, offset + spec.g1Data)
                offset += spec.g1Data
                dataBlocks.add(block)
                ecBlocks.add(rsComputeRemainder(block, generator))
            }
            repeat(spec.g2Blocks) {
                val block = data.copyOfRange(offset, offset + spec.g2Data)
                offset += spec.g2Data
                dataBlocks.add(block)
                ecBlocks.add(rsComputeRemainder(block, generator))
            }

            val total = spec.totalDataCodewords + (spec.g1Blocks + spec.g2Blocks) * spec.ecPerBlock
            val result = IntArray(total)
            var pos = 0
            val maxDataLen = maxOf(spec.g1Data, spec.g2Data)
            for (i in 0 until maxDataLen) {
                for (block in dataBlocks) {
                    if (i < block.size) result[pos++] = block[i]
                }
            }
            for (i in 0 until spec.ecPerBlock) {
                for (ec in ecBlocks) {
                    result[pos++] = ec[i]
                }
            }
            return result
        }

        private fun gfMul(a: Int, b: Int): Int {
            if (a == 0 || b == 0) return 0
            return GF_EXP[GF_LOG[a] + GF_LOG[b]]
        }

        private fun rsGeneratorPoly(degree: Int): IntArray {
            var poly = intArrayOf(1)
            for (i in 0 until degree) {
                val next = IntArray(poly.size + 1)
                val root = GF_EXP[i]
                for (j in poly.indices) {
                    next[j] = next[j] xor poly[j]
                    next[j + 1] = next[j + 1] xor gfMul(poly[j], root)
                }
                poly = next
            }
            return poly
        }

        private fun rsComputeRemainder(data: IntArray, generator: IntArray): IntArray {
            val ecLen = generator.size - 1
            val rem = IntArray(ecLen)
            for (b in data) {
                val factor = b xor rem[0]
                for (i in 0 until ecLen - 1) {
                    rem[i] = rem[i + 1] xor gfMul(generator[i + 1], factor)
                }
                rem[ecLen - 1] = gfMul(generator[ecLen], factor)
            }
            return rem
        }

        private fun setFunction(m: BooleanArray, fn: BooleanArray, size: Int, r: Int, c: Int, dark: Boolean) {
            if (r !in 0 until size || c !in 0 until size) return
            val i = r * size + c
            m[i] = dark
            fn[i] = true
        }

        private fun placeFunctionPatterns(m: BooleanArray, fn: BooleanArray, spec: VersionSpec, size: Int) {
            // Timing patterns
            for (i in 0 until size) {
                setFunction(m, fn, size, 6, i, i % 2 == 0)
                setFunction(m, fn, size, i, 6, i % 2 == 0)
            }
            // Finder patterns + separators
            drawFinder(m, fn, size, 3, 3)
            drawFinder(m, fn, size, 3, size - 4)
            drawFinder(m, fn, size, size - 4, 3)

            // Alignment patterns
            val coords = spec.alignmentCoords
            for (r in coords) {
                for (c in coords) {
                    if ((r == 6 && c == 6) ||
                        (r == 6 && c == size - 7) ||
                        (r == size - 7 && c == 6)
                    ) continue
                    for (dr in -2..2) {
                        for (dc in -2..2) {
                            val dark = maxOf(kotlin.math.abs(dr), kotlin.math.abs(dc)) != 1
                            setFunction(m, fn, size, r + dr, c + dc, dark)
                        }
                    }
                }
            }

            // Reserve format info areas (dark module at (4*v+9, 8))
            for (i in 0..8) {
                if (i != 6) {
                    setFunction(m, fn, size, 8, i, false)
                    setFunction(m, fn, size, i, 8, false)
                }
            }
            for (i in 0..7) {
                setFunction(m, fn, size, 8, size - 1 - i, false)
                setFunction(m, fn, size, size - 1 - i, 8, false)
            }
            setFunction(m, fn, size, size - 8, 8, true)

            // Reserve version info areas for V7+
            if (spec.version >= 7) {
                for (i in 0 until 6) {
                    for (j in 0 until 3) {
                        setFunction(m, fn, size, size - 11 + j, i, false)
                        setFunction(m, fn, size, i, size - 11 + j, false)
                    }
                }
            }
        }

        private fun drawFinder(m: BooleanArray, fn: BooleanArray, size: Int, centerR: Int, centerC: Int) {
            for (dr in -4..4) {
                for (dc in -4..4) {
                    val dist = maxOf(kotlin.math.abs(dr), kotlin.math.abs(dc))
                    val dark = dist != 2 && dist != 4
                    setFunction(m, fn, size, centerR + dr, centerC + dc, dark)
                }
            }
        }

        private fun placeDataBits(m: BooleanArray, fn: BooleanArray, codewords: IntArray, size: Int) {
            val totalBits = codewords.size * 8
            var bitIdx = 0
            var col = size - 1
            while (col >= 1) {
                if (col == 6) col-- // Skip vertical timing column
                for (vert in 0 until size) {
                    for (j in 0..1) {
                        val c = col - j
                        val upward = ((col + 1) and 2) == 0
                        val r = if (upward) size - 1 - vert else vert
                        val idx = r * size + c
                        if (!fn[idx] && bitIdx < totalBits) {
                            val bit = ((codewords[bitIdx ushr 3] ushr (7 - (bitIdx and 7))) and 1) != 0
                            m[idx] = bit
                            bitIdx++
                        }
                    }
                }
                col -= 2
            }
        }

        private fun applyMask(m: BooleanArray, fn: BooleanArray, size: Int, mask: Int) {
            for (r in 0 until size) {
                for (c in 0 until size) {
                    val idx = r * size + c
                    if (fn[idx]) continue
                    val invert = when (mask) {
                        0 -> (r + c) % 2 == 0
                        1 -> r % 2 == 0
                        2 -> c % 3 == 0
                        3 -> (r + c) % 3 == 0
                        4 -> ((r / 2) + (c / 3)) % 2 == 0
                        5 -> ((r * c) % 2) + ((r * c) % 3) == 0
                        6 -> (((r * c) % 2) + ((r * c) % 3)) % 2 == 0
                        else -> (((r + c) % 2) + ((r * c) % 3)) % 2 == 0
                    }
                    if (invert) m[idx] = !m[idx]
                }
            }
        }

        private fun drawFormatBits(m: BooleanArray, fn: BooleanArray, size: Int, mask: Int) {
            // ECC Level M format indicator bits = 00
            val data = (0b00 shl 3) or mask
            var rem = data shl 10
            for (i in 0 until 5) {
                if (((rem ushr (14 - i)) and 1) != 0) {
                    rem = rem xor (0x537 shl (4 - i))
                }
            }
            val bits = ((data shl 10) or rem) xor 0x5412

            for (i in 0..5) setFunction(m, fn, size, 8, i, ((bits ushr i) and 1) != 0)
            setFunction(m, fn, size, 8, 7, ((bits ushr 6) and 1) != 0)
            setFunction(m, fn, size, 8, 8, ((bits ushr 7) and 1) != 0)
            setFunction(m, fn, size, 7, 8, ((bits ushr 8) and 1) != 0)
            for (i in 9..14) setFunction(m, fn, size, 14 - i, 8, ((bits ushr i) and 1) != 0)

            for (i in 0..7) setFunction(m, fn, size, size - 1 - i, 8, ((bits ushr i) and 1) != 0)
            for (i in 8..14) setFunction(m, fn, size, 8, size - 15 + i, ((bits ushr i) and 1) != 0)
            setFunction(m, fn, size, size - 8, 8, true)
        }

        private fun drawVersionBits(m: BooleanArray, fn: BooleanArray, size: Int, version: Int) {
            var rem = version shl 12
            for (i in 0 until 6) {
                if (((rem ushr (17 - i)) and 1) != 0) {
                    rem = rem xor (0x1F25 shl (5 - i))
                }
            }
            val bits = (version shl 12) or rem
            for (i in 0 until 18) {
                val dark = ((bits ushr i) and 1) != 0
                val a = size - 11 + (i % 3)
                val b = i / 3
                setFunction(m, fn, size, a, b, dark)
                setFunction(m, fn, size, b, a, dark)
            }
        }

        private fun computePenaltyScore(m: BooleanArray, size: Int): Int {
            var score = 0
            // Rule 1: runs of 5+ same-color modules
            for (r in 0 until size) {
                var run = 1
                var prev = m[r * size]
                for (c in 1 until size) {
                    val cur = m[r * size + c]
                    if (cur == prev) {
                        run++
                    } else {
                        if (run >= 5) score += 3 + (run - 5)
                        prev = cur
                        run = 1
                    }
                }
                if (run >= 5) score += 3 + (run - 5)
            }
            for (c in 0 until size) {
                var run = 1
                var prev = m[c]
                for (r in 1 until size) {
                    val cur = m[r * size + c]
                    if (cur == prev) {
                        run++
                    } else {
                        if (run >= 5) score += 3 + (run - 5)
                        prev = cur
                        run = 1
                    }
                }
                if (run >= 5) score += 3 + (run - 5)
            }
            // Rule 2: 2x2 solid blocks
            for (r in 0 until size - 1) {
                for (c in 0 until size - 1) {
                    val v = m[r * size + c]
                    if (v == m[r * size + c + 1] &&
                        v == m[(r + 1) * size + c] &&
                        v == m[(r + 1) * size + c + 1]
                    ) {
                        score += 3
                    }
                }
            }
            // Rule 4: dark module balance
            var darkCount = 0
            for (v in m) if (v) darkCount++
            val total = size * size
            val pct = (darkCount * 100) / total
            val diff = kotlin.math.abs(pct - 50) / 5
            score += diff * 10
            return score
        }
    }
}
