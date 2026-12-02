package com.hereliesaz.stencilartist.app

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

/** One entry as read back from the archive's own bytes. */
internal class ZipEntryView(val name: String, val data: ByteArray, val crc: Int)

/** A minimal reader, so the tests check the archive's bytes rather than the writer against itself. */
internal fun readStoredZip(zip: ByteArray): List<ZipEntryView> {
    fun u16(at: Int) = (zip[at].toInt() and 0xFF) or ((zip[at + 1].toInt() and 0xFF) shl 8)
    fun i32(at: Int) = u16(at) or (u16(at + 2) shl 16)
    val eocd = zip.size - 22
    assertEquals(0x06054b50, i32(eocd), "end of central directory signature")
    val count = u16(eocd + 10)
    assertEquals(count, u16(eocd + 8))
    var at = i32(eocd + 16)
    assertEquals(eocd, at + i32(eocd + 12), "central directory ends where the end record starts")
    val entries = ArrayList<ZipEntryView>()
    repeat(count) {
        assertEquals(0x02014b50, i32(at), "central record signature")
        assertEquals(0, u16(at + 10), "entries are stored, not compressed")
        val crc = i32(at + 16)
        val size = i32(at + 24)
        assertEquals(size, i32(at + 20))
        val nameLength = u16(at + 28)
        val local = i32(at + 42)
        val name = zip.copyOfRange(at + 46, at + 46 + nameLength).decodeToString()
        assertEquals(0x04034b50, i32(local), "local header signature")
        val dataStart = local + 30 + u16(local + 26) + u16(local + 28)
        entries += ZipEntryView(name, zip.copyOfRange(dataStart, dataStart + size), crc)
        at += 46 + nameLength
    }
    return entries
}

class ZipTest {
    private fun file(name: String, text: String) = ExportFile(name, "text/plain", text.encodeToByteArray())

    @Test
    fun crc32MatchesTheStandardCheckValue() {
        assertEquals(0xCBF43926.toInt(), Zip.crc32("123456789".encodeToByteArray()))
        assertEquals(0, Zip.crc32(ByteArray(0)))
    }

    @Test
    fun archiveHoldsEveryFileUnderItsNameWithItsBytesAndChecksum() {
        val files = listOf(file("a.txt", "alpha"), file("dir/b.txt", "beta unicode ü"), file("empty.bin", ""))
        val read = readStoredZip(Zip.store(files))
        assertEquals(files.map { it.name }, read.map { it.name })
        files.zip(read).forEach { (written, entry) ->
            assertContentEquals(written.bytes, entry.data)
            assertEquals(Zip.crc32(written.bytes), entry.crc)
        }
    }

    @Test
    fun emptyArchiveIsJustAnEndRecord() {
        val zip = Zip.store(emptyList())
        assertEquals(22, zip.size)
        assertEquals(0, readStoredZip(zip).size)
    }

    @Test
    fun duplicateNamesAreRefused() {
        assertFailsWith<IllegalArgumentException> { Zip.store(listOf(file("a", "1"), file("a", "2"))) }
    }
}
