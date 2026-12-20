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
    fun parsesSimpleAndLegacyStatLines() {
        val simpleLine = "644|0|0|1024|1700000000|regular file|/system/build.prop"
        val simpleMeta = UnixStatParser.parseSimpleStatLine(simpleLine)
        assertNotNull(simpleMeta)
        assertEquals("build.prop", simpleMeta!!.name)
        assertEquals(0x1A4, simpleMeta.octalMode)
        assertEquals("-rw-r--r--", simpleMeta.permissionsDisplay)
        assertEquals(1024L, simpleMeta.size)
        assertEquals(1700000000_000L, simpleMeta.lastModifiedMillis)

        val linkLine = "777|0|0|11|1700000000|symbolic link|/bin|'/bin' -> '/system/bin'"
        val linkMeta = UnixStatParser.parseStatLine(linkLine)
        assertNotNull(linkMeta)
        assertEquals("/system/bin", linkMeta!!.symlinkTarget)
        assertEquals('l', linkMeta.permissionsDisplay.first())
    }

    @Test
    fun parsesToyboxLsLanFullTimeAndSpaces() {
        val fullTime = "drwxrws--- 5 10234 9997 4096 2026-12-20 08:15:30.123456789 +0000 com.example.my app"
        val meta = UnixStatParser.parseLsLine(fullTime)
        assertNotNull(meta)
        assertEquals("com.example.my app", meta!!.name)
        assertTrue(meta.isDirectory)
        assertEquals(10234, meta.uid)
        assertEquals(9997, meta.gid)
        assertTrue(meta.lastModifiedMillis > 0L)

        val symlink = "lrwxrwxrwx 1 0 0 11 2026-01-01 12:00 bin -> /system/bin"
        val symMeta = UnixStatParser.parseLsLine(symlink)
        assertNotNull(symMeta)
        assertEquals("bin", symMeta!!.name)
        assertEquals("/system/bin", symMeta.symlinkTarget)

        val classic = "-rw-r--r-- 1 root root 512 Dec 20 12:30 readme file.txt"
        val classicMeta = UnixStatParser.parseLsLine(classic)
        assertNotNull(classicMeta)
        assertEquals("readme file.txt", classicMeta!!.name)
        assertEquals(512L, classicMeta.size)
        assertNull(classicMeta.symlinkTarget)
    }

    @Test
    fun detectsReadOnlyErrorsAndQuotesPaths() {
        assertTrue(UnixStatParser.isReadOnlyFilesystemError("cp: cannot create: Read-only file system"))
        assertTrue(UnixStatParser.isReadOnlyFilesystemError("EROFS"))
        assertEquals("'/data/it'\"'\"'s file'", UnixStatParser.shellQuote("/data/it's file"))
    }
}
