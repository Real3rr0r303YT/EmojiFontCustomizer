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

import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GlyphCoverageTest {

    /** Minimal sfnt: one table directory entry pointing at [cmap]. */
    private fun font(cmap: ByteArray): ByteArray {
        val out = ByteArrayOutputStream()
        DataOutputStream(out).apply {
            writeInt(0x00010000); writeShort(1); writeShort(16); writeShort(0); writeShort(0)
            writeBytes("cmap"); writeInt(0); writeInt(28); writeInt(cmap.size)
            write(cmap)
        }
        return out.toByteArray()
    }

    private fun cmap(platform: Int, encoding: Int, subtable: ByteArray): ByteArray {
        val out = ByteArrayOutputStream()
        DataOutputStream(out).apply {
            writeShort(0); writeShort(1)
            writeShort(platform); writeShort(encoding); writeInt(12)
            write(subtable)
        }
        return out.toByteArray()
    }

    /** Format 12 with one group start..end mapped to glyphs 1.. */
    private fun format12(start: Int, end: Int): ByteArray {
        val out = ByteArrayOutputStream()
        DataOutputStream(out).apply {
            writeShort(12); writeShort(0); writeInt(28); writeInt(0); writeInt(1)
            writeInt(start); writeInt(end); writeInt(1)
        }
        return out.toByteArray()
    }

    /** Format 4 with 'a'..'z' mapped via idDelta, plus the mandatory 0xFFFF end segment. */
    private fun format4LowerCase(): ByteArray {
        val out = ByteArrayOutputStream()
        DataOutputStream(out).apply {
            writeShort(4); writeShort(32); writeShort(0)
            writeShort(4); writeShort(4); writeShort(1); writeShort(0) // segCountX2, searchRange, entrySelector, rangeShift
            writeShort(0x7A); writeShort(0xFFFF) // endCode
            writeShort(0) // reservedPad
            writeShort(0x61); writeShort(0xFFFF) // startCode
            writeShort(-0x60); writeShort(1) // idDelta: 'a' -> glyph 1
            writeShort(0); writeShort(0) // idRangeOffset
        }
        return out.toByteArray()
    }

    @Test fun format12CoversItsRangeOnly() {
        val has = GlyphCoverage.cmapLookup(font(cmap(3, 10, format12(0x41, 0x5A))))!!
        assertTrue(has('A'.code))
        assertTrue(has('Z'.code))
        assertFalse(has('a'.code))
    }

    @Test fun format4UsesIdDelta() {
        val has = GlyphCoverage.cmapLookup(font(cmap(3, 1, format4LowerCase())))!!
        assertTrue(has('a'.code))
        assertTrue(has('z'.code))
        assertFalse(has('A'.code))
        assertFalse(has(0x1F600))
    }

    @Test fun scriptsReportsCoverage() {
        val all = GlyphCoverage.scripts(font(cmap(0, 4, format12(0x20, 0x10FFFF))))!!
        assertTrue(all.all { it.second })
        val latinUpper = GlyphCoverage.scripts(font(cmap(3, 10, format12(0x41, 0x5A))))!!
        assertEquals(false, latinUpper.first { it.first == "Latin" }.second)
    }

    @Test fun garbageIsRejected() {
        assertNull(GlyphCoverage.scripts(ByteArray(8)))
        assertNull(GlyphCoverage.scripts(font(cmap(1, 0, format12(0x41, 0x5A))))) // Mac Roman only
    }
}
