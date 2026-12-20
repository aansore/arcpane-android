package dev.arcpane.files.terminal

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ShellLaunchBuilderTest {
    @Test
    fun buildsStandardShLaunchWithSafeEnvAndMkshPrompt() {
        val spec = ShellLaunchBuilder.build(
            requestedDir = "/missing/dir",
            appFilesDir = "/data/user/0/dev.arcpane.files/files",
            startAsRoot = false,
            systemEnv = mapOf("PATH" to "/system/bin", "ANDROID_ROOT" to "/system"),
            readableDirCheck = { it == "/storage/emulated/0" || it == "/" },
            writableDirCheck = { it == "/data/user/0/dev.arcpane.files/files" },
            fileExistsCheck = { it == "/system/bin/sh" }
        )

        assertEquals("/system/bin/sh", spec.executable)
        assertArrayEquals(arrayOf("sh", "-i"), spec.args)
        assertEquals("/storage/emulated/0", spec.launchCwd)
        assertNull(spec.postLaunchCd)
        assertTrue(spec.envVars.any { it == "TERM=xterm-256color" })
        assertTrue(spec.envVars.any { it == "HOME=/data/user/0/dev.arcpane.files/files" })
        assertTrue(spec.envVars.any { it.startsWith("PS1=") && !it.contains("\\[") })
        assertTrue(spec.envVars.any { it.startsWith("PATH=") && it.contains("/product/bin") && it.contains("/system/bin") })
    }

    @Test
    fun buildsRootSuWithoutMmAndUsesDataMediaPostCd() {
        val spec = ShellLaunchBuilder.build(
            requestedDir = "/storage/emulated/0/Android/data/com.example",
            appFilesDir = "/data/user/0/dev.arcpane.files/files",
            startAsRoot = true,
            systemEnv = mapOf("PATH" to "/system/bin"),
            readableDirCheck = { it == "/storage/emulated/0" },
            writableDirCheck = { it == "/data/user/0/dev.arcpane.files/files" },
            fileExistsCheck = { it == "/system/bin/su" }
        )

        assertEquals("/system/bin/su", spec.executable)
        assertArrayEquals(arrayOf("su"), spec.args)
        assertFalse(spec.args.contains("-mm"))
        assertEquals("/data/media/0/Android/data/com.example", spec.postLaunchCd)
        assertTrue(spec.envVars.any { it == "PS1=\$PWD # " })
    }

    @Test
    fun quotesPathsAndEncodesKeysForNormalAndApplicationModes() {
        assertEquals("'/data/it'\"'\"'s here'", ShellLaunchBuilder.shellSingleQuote("/data/it's here"))

        assertEquals("\u001B[A", TerminalKeyEncoder.encodeKey(TerminalKey.UP, applicationCursorKeys = false).decodeToString())
        assertEquals("\u001BOA", TerminalKeyEncoder.encodeKey(TerminalKey.UP, applicationCursorKeys = true).decodeToString())
        assertEquals("\u007F", TerminalKeyEncoder.encodeKey(TerminalKey.BACKSPACE, applicationCursorKeys = false).decodeToString())
        assertArrayEquals(byteArrayOf(0x03), TerminalKeyEncoder.encodeCtrlChar('c'))
        assertArrayEquals(byteArrayOf(0x04), TerminalKeyEncoder.encodeCtrlChar('D'))
    }
}
