package dev.arcpane.files.vfs.root

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UnixStatParserTest {
    @Test
    fun parsesPermissionStringsAndFormatsBack() {
        val rwxr = UnixStatParser.parsePermissionString("drwxr-xr-x")
        assertEquals(0b111_101_101, rwxr)
        assertEquals("drwxr-xr-x", UnixStatParser.formatUnixMode(0x1ED, isDirectory = true, isSymlink = false))

        val suid = UnixStatParser.parsePermissionString("-rwsr-xr-x")
        assertEquals(0b100_111_101_101, suid)
        assertEquals("-rwsr-xr-x", UnixStatParser.formatUnixMode(suid!!, isDirectory = false, isSymlink = false))

        val sticky = UnixStatParser.parsePermissionString("drwxrwxrwt")
        assertEquals(0b001_111_111_111, sticky)
        assertEquals("drwxrwxrwt", UnixStatParser.formatUnixMode(sticky!!, isDirectory = true, isSymlink = false))
    }

    @Test
    fun parsesStatAndLsLines() {
        val statLine = "644|0|0|1024|1700000000|regular file|/system/build.prop|'/system/build.prop'"
        val meta = UnixStatParser.parseStatLine(statLine)
        assertNotNull(meta)
        assertEquals("build.prop", meta!!.name)
        assertEquals(0x1A4, meta.octalMode)
        assertEquals("-rw-r--r--", meta.permissionsDisplay)
        assertEquals(0, meta.uid)
        assertEquals(0, meta.gid)
        assertEquals(1024L, meta.size)
        assertEquals(1700000000_000L, meta.lastModifiedMillis)
        assertNull(meta.symlinkTarget)

        val linkLine = "777|0|0|11|1700000000|symbolic link|/bin|'/bin' -> '/system/bin'"
        val linkMeta = UnixStatParser.parseStatLine(linkLine)
        assertNotNull(linkMeta)
        assertEquals("/system/bin", linkMeta!!.symlinkTarget)
        assertEquals('l', linkMeta.permissionsDisplay.first())

        val lsLine = "drwxr-xr-x 2 0 0 4096 2026-01-01 12:00 vendor"
        val lsMeta = UnixStatParser.parseLsLine(lsLine)
        assertNotNull(lsMeta)
        assertEquals("vendor", lsMeta!!.name)
        assertTrue(lsMeta.isDirectory)
        assertEquals(0x1ED, lsMeta.octalMode)
    }

    @Test
    fun detectsReadOnlyErrorsAndQuotesPaths() {
        assertTrue(UnixStatParser.isReadOnlyFilesystemError("cp: cannot create: Read-only file system"))
        assertTrue(UnixStatParser.isReadOnlyFilesystemError("EROFS"))
        assertEquals("'/data/it'\"'\"'s file'", UnixStatParser.shellQuote("/data/it's file"))
    }
}
