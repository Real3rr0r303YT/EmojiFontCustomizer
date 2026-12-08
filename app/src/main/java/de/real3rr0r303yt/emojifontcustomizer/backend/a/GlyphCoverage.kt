/*
 * Emoji Font Customizer
 * Copyright (C) 2026 Real3rr0r303YT
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 *
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package de.real3rr0r303yt.emojifontcustomizer.backend.a

/**
 * Which writing systems a font really contains, read from its own `cmap` table.
 * Android's text stack would silently fill gaps with system fallback fonts, so
 * asking the renderer can't answer this. Pure Kotlin for JVM unit tests.
 */
object GlyphCoverage {

    /** A script counts as covered when every character of its sample has a glyph. */
    data class Script(val name: String, val sample: String)

    val SCRIPTS = listOf(
        Script("Latin", "AZaz09"),
        Script("German", "ÄÖÜäöüß"),
        Script("Central European", "ĄČĐŁŇŘŠŽ"),
        Script("Greek", "ΑΩαω"),
        Script("Cyrillic", "АЯая"),
        Script("Arabic", "ابت"),
        Script("Hebrew", "אבג"),
        Script("Devanagari", "कखग"),
        Script("Thai", "กขค"),
        Script("Chinese / Japanese", "中文字"),
        Script("Korean", "한글"),
        Script("Currency", "€£¥₹"),
    )

    /** Script name to covered, or null if the file has no readable Unicode cmap. */
    fun scripts(font: ByteArray): List<Pair<String, Boolean>>? = try {
        val has = cmapLookup(font) ?: return null
        SCRIPTS.map { s -> s.name to s.sample.codePoints().toArray().all(has) }
    } catch (e: IndexOutOfBoundsException) {
        null // truncated or malformed font
    }

    /** Returns a "has a glyph for this code point" check backed by the best Unicode subtable. */
    internal fun cmapLookup(b: ByteArray): ((Int) -> Boolean)? {
        val dir = if (tag(b, 0) == "ttcf") u32(b, 12).toInt() else 0
        var cmap = -1
        for (i in 0 until u16(b, dir + 4)) {
            val r = dir + 12 + i * 16
            if (tag(b, r) == "cmap") cmap = u32(b, r + 8).toInt()
        }
        if (cmap < 0) return null
        var best = -1
        var bestScore = 0
        for (i in 0 until u16(b, cmap + 2)) {
            val r = cmap + 4 + i * 8
            val platform = u16(b, r)
            val encoding = u16(b, r + 2)
            val sub = cmap + u32(b, r + 4).toInt()
            val unicode = platform == 0 || (platform == 3 && (encoding == 1 || encoding == 10))
            val score = when (u16(b, sub)) {
                12 -> if (unicode) 2 else 0 // full Unicode range
                4 -> if (unicode) 1 else 0 // BMP only
                else -> 0
            }
            if (score > bestScore) {
                best = sub
                bestScore = score
            }
        }
        if (best < 0) return null
        return if (u16(b, best) == 12) format12(b, best) else format4(b, best)
    }

    private fun format12(b: ByteArray, s: Int): (Int) -> Boolean {
        val groups = u32(b, s + 12).toInt()
        return { cp ->
            (0 until groups).any { g ->
                val r = s + 16 + g * 12
                val start = u32(b, r)
                cp >= start && cp <= u32(b, r + 4) && u32(b, r + 8) + (cp - start) != 0L
            }
        }
    }

    private fun format4(b: ByteArray, s: Int): (Int) -> Boolean {
        val segX2 = u16(b, s + 6)
        val ends = s + 14
        val starts = ends + segX2 + 2
        val deltas = starts + segX2
        val rangeOffsets = deltas + segX2
        return lookup@{ cp ->
            if (cp > 0xFFFF) return@lookup false
            val i = (0 until segX2 / 2).firstOrNull { u16(b, ends + it * 2) >= cp } ?: return@lookup false
            val start = u16(b, starts + i * 2)
            if (cp < start) return@lookup false
            val delta = u16(b, deltas + i * 2)
            val ro = u16(b, rangeOffsets + i * 2)
            val glyph = if (ro == 0) {
                (cp + delta) and 0xFFFF
            } else {
                val g = u16(b, rangeOffsets + i * 2 + ro + (cp - start) * 2)
                if (g == 0) 0 else (g + delta) and 0xFFFF
            }
            glyph != 0
        }
    }

    private fun tag(b: ByteArray, at: Int): String = String(CharArray(4) { (b[at + it].toInt() and 0xFF).toChar() })

    private fun u16(b: ByteArray, at: Int): Int = ((b[at].toInt() and 0xFF) shl 8) or (b[at + 1].toInt() and 0xFF)

    private fun u32(b: ByteArray, at: Int): Long =
        ((b[at].toLong() and 0xFF) shl 24) or ((b[at + 1].toLong() and 0xFF) shl 16) or
            ((b[at + 2].toLong() and 0xFF) shl 8) or (b[at + 3].toLong() and 0xFF)
}
