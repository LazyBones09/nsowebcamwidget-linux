package com.lazybones.amewidget

import java.io.ByteArrayOutputStream

/** Size and per-frame delays of a GIF. */
class GifInfo(val width: Int, val height: Int, val delaysMs: List<Int>)

class GifException(message: String) : Exception(message)

/**
 * A small GIF reader that returns each frame fully composited (disposal methods
 * applied). Android can only animate GIFs inside a view, but a home screen widget
 * needs individual frames, so this reads them out.
 */
object GifDecoder {

    private class Reader(val data: ByteArray) {
        var pos = 0
        val atEnd: Boolean get() = pos >= data.size

        fun u8(): Int {
            if (pos >= data.size) throw GifException("unexpected end of file")
            return data[pos++].toInt() and 0xFF
        }

        fun u16(): Int {
            val low = u8()
            return low or (u8() shl 8)
        }

        fun skip(count: Int) {
            pos += count
            if (pos > data.size) throw GifException("unexpected end of file")
        }
    }

    /** Reads only the sizes and delays. Cheap: no pixel data is decoded. */
    fun readInfo(data: ByteArray): GifInfo = parse(data, null)

    /**
     * Decodes frames in order. [onFrame] receives the frame index and the composited
     * ARGB canvas, which is reused, so copy it if you need to keep it. Return false
     * from [onFrame] to stop early.
     */
    fun decode(data: ByteArray, onFrame: (index: Int, argb: IntArray) -> Boolean): GifInfo =
        parse(data, onFrame)

    private fun readTable(r: Reader, size: Int): IntArray {
        val table = IntArray(size)
        for (i in 0 until size) {
            val red = r.u8()
            val green = r.u8()
            val blue = r.u8()
            table[i] = (0xFF shl 24) or (red shl 16) or (green shl 8) or blue
        }
        return table
    }

    private fun skipSubBlocks(r: Reader) {
        while (true) {
            val size = r.u8()
            if (size == 0) return
            r.skip(size)
        }
    }

    private fun readSubBlocks(r: Reader): ByteArray {
        val out = ByteArrayOutputStream()
        while (true) {
            val size = r.u8()
            if (size == 0) break
            if (r.pos + size > r.data.size) throw GifException("unexpected end of file")
            out.write(r.data, r.pos, size)
            r.pos += size
        }
        return out.toByteArray()
    }

    private fun parse(data: ByteArray, onFrame: ((Int, IntArray) -> Boolean)?): GifInfo {
        val r = Reader(data)
        val signature = StringBuilder()
        for (i in 0 until 6) signature.append(r.u8().toChar())
        if (!signature.startsWith("GIF")) throw GifException("not a GIF file")

        val width = r.u16()
        val height = r.u16()
        val packed = r.u8()
        r.u8() // background color index
        r.u8() // pixel aspect ratio
        val globalTable: IntArray? =
            if ((packed and 0x80) != 0) readTable(r, 2 shl (packed and 7)) else null

        val canvas = IntArray(width * height)
        val delays = ArrayList<Int>()
        var disposal = 0
        var transparentIndex = -1
        var delay = 100
        var index = 0
        var stopped = false

        loop@ while (!r.atEnd && !stopped) {
            when (r.u8()) {
                0x21 -> { // extension
                    val label = r.u8()
                    if (label == 0xF9) { // graphic control
                        val size = r.u8()
                        val flags = r.u8()
                        delay = r.u16() * 10
                        val transparent = r.u8()
                        if (size > 4) r.skip(size - 4)
                        disposal = (flags shr 2) and 7
                        transparentIndex = if ((flags and 1) != 0) transparent else -1
                        skipSubBlocks(r)
                    } else {
                        skipSubBlocks(r)
                    }
                }
                0x2C -> { // image
                    val left = r.u16()
                    val top = r.u16()
                    val frameWidth = r.u16()
                    val frameHeight = r.u16()
                    val imageFlags = r.u8()
                    val table =
                        if ((imageFlags and 0x80) != 0) readTable(r, 2 shl (imageFlags and 7)) else globalTable
                    val interlaced = (imageFlags and 0x40) != 0
                    val minCodeSize = r.u8()

                    if (onFrame != null) {
                        val indices = lzw(readSubBlocks(r), minCodeSize, frameWidth * frameHeight)
                        val saved = if (disposal == 3) canvas.copyOf() else null
                        for (y in 0 until frameHeight) {
                            val row = top + (if (interlaced) interlacedRow(y, frameHeight) else y)
                            if (row >= height) continue
                            for (x in 0 until frameWidth) {
                                val column = left + x
                                if (column >= width) continue
                                val colorIndex = indices[y * frameWidth + x].toInt() and 0xFF
                                if (colorIndex == transparentIndex) continue
                                if (table != null && colorIndex < table.size) {
                                    canvas[row * width + column] = table[colorIndex]
                                }
                            }
                        }
                        if (!onFrame(index, canvas)) stopped = true
                        when (disposal) {
                            2 -> for (y in top until minOf(top + frameHeight, height)) {
                                for (x in left until minOf(left + frameWidth, width)) {
                                    canvas[y * width + x] = 0
                                }
                            }
                            3 -> saved?.copyInto(canvas)
                        }
                    } else {
                        skipSubBlocks(r)
                    }
                    delays.add(if (delay <= 10) 100 else delay)
                    index++
                    disposal = 0
                    transparentIndex = -1
                    delay = 100
                }
                0x3B -> break@loop // trailer
                0x00 -> { /* padding */ }
                else -> throw GifException("unknown block in GIF")
            }
        }
        return GifInfo(width, height, delays)
    }

    private fun interlacedRow(i: Int, height: Int): Int {
        val pass1 = (height + 7) / 8
        val pass2 = (height + 3) / 8
        val pass3 = (height + 1) / 4
        return when {
            i < pass1 -> i * 8
            i < pass1 + pass2 -> (i - pass1) * 8 + 4
            i < pass1 + pass2 + pass3 -> (i - pass1 - pass2) * 4 + 2
            else -> (i - pass1 - pass2 - pass3) * 2 + 1
        }
    }

    /** GIF-flavored LZW. Returns one palette index per pixel. */
    private fun lzw(data: ByteArray, minCodeSize: Int, pixelCount: Int): ByteArray {
        val out = ByteArray(pixelCount)
        val clearCode = 1 shl minCodeSize
        val endCode = clearCode + 1
        val prefix = ShortArray(4096)
        val suffix = ByteArray(4096)
        val stack = ByteArray(4097)
        for (i in 0 until clearCode) suffix[i] = i.toByte()

        var codeSize = minCodeSize + 1
        var nextCode = clearCode + 2
        var bits = 0
        var bitCount = 0
        var dataPos = 0
        var outPos = 0
        var old = -1
        var first = 0

        while (outPos < pixelCount) {
            while (bitCount < codeSize) {
                if (dataPos >= data.size) return out
                bits = bits or ((data[dataPos++].toInt() and 0xFF) shl bitCount)
                bitCount += 8
            }
            val code = bits and ((1 shl codeSize) - 1)
            bits = bits ushr codeSize
            bitCount -= codeSize

            if (code == clearCode) {
                codeSize = minCodeSize + 1
                nextCode = clearCode + 2
                old = -1
                continue
            }
            if (code == endCode) break
            if (old == -1) {
                if (code >= clearCode) return out
                out[outPos++] = suffix[code]
                old = code
                first = code
                continue
            }
            if (code > nextCode) return out // corrupt data

            var current = code
            var sp = 0
            if (code == nextCode) {
                stack[sp++] = first.toByte()
                current = old
            }
            while (current >= clearCode) {
                stack[sp++] = suffix[current]
                current = prefix[current].toInt() and 0xFFFF
            }
            first = suffix[current].toInt() and 0xFF
            stack[sp++] = first.toByte()

            if (nextCode < 4096) {
                prefix[nextCode] = old.toShort()
                suffix[nextCode] = first.toByte()
                nextCode++
                if (nextCode == (1 shl codeSize) && codeSize < 12) codeSize++
            }
            old = code
            while (sp > 0 && outPos < pixelCount) out[outPos++] = stack[--sp]
        }
        return out
    }
}
