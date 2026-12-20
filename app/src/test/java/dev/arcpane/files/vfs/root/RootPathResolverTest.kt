package dev.arcpane.files.vfs.root

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RootPathResolverTest {
    @Test
    fun detectsRestrictedAndroidPaths() {
        assertTrue(RootPathResolver.isAndroidRestrictedPath("/storage/emulated/0/Android/data"))
        assertTrue(RootPathResolver.isAndroidRestrictedPath("/storage/emulated/0/Android/data/com.example.app/files"))
        assertTrue(RootPathResolver.isAndroidRestrictedPath("/storage/emulated/10/Android/obb/com.game"))
        assertTrue(RootPathResolver.isAndroidRestrictedPath("/sdcard/Android/data"))
        assertTrue(RootPathResolver.isAndroidRestrictedPath("/sdcard/Android/obb/"))
        assertFalse(RootPathResolver.isAndroidRestrictedPath("/storage/emulated/0/Download"))
        assertFalse(RootPathResolver.isAndroidRestrictedPath("/system/build.prop"))
    }

    @Test
    fun mapsToDataMediaPaths() {
        assertEquals(
            "/data/media/0/Android/data",
            RootPathResolver.toDataMediaPath("/storage/emulated/0/Android/data")
        )
        assertEquals(
            "/data/media/0/Android/data/com.foo/cache",
            RootPathResolver.toDataMediaPath("/sdcard/Android/data/com.foo/cache")
        )
        assertEquals(
            "/data/media/10/Android/obb",
            RootPathResolver.toDataMediaPath("/storage/emulated/10/Android/obb")
        )
        assertNull(RootPathResolver.toDataMediaPath("/system/etc/hosts"))
    }
}
