package dev.arcpane.files.terminal

import dev.arcpane.files.vfs.root.RootPathResolver
import java.io.File

data class ShellLaunchSpec(
    val executable: String,
    val args: Array<String>,
    val launchCwd: String,
    val envVars: Array<String>,
    val postLaunchCd: String?
)

/**
 * Builds Android-safe PTY launch specifications for standard `sh` and universal Root `su`
 * (compatible with Magisk, KernelSU, APatch, and SuperSU without requiring `-mm`).
 */
object ShellLaunchBuilder {
    private val PASS_THROUGH_ENV_KEYS = listOf(
        "ANDROID_ROOT",
        "ANDROID_DATA",
        "ANDROID_STORAGE",
        "EXTERNAL_STORAGE",
        "ANDROID_ART_ROOT",
        "ANDROID_I18N_ROOT",
        "ANDROID_TZDATA_ROOT",
        "BOOTCLASSPATH",
        "DEX2OATBOOTCLASSPATH",
        "LD_LIBRARY_PATH"
    )

    private val EXTRA_PATH_ENTRIES = listOf(
        "/product/bin",
        "/apex/com.android.runtime/bin",
        "/apex/com.android.art/bin",
        "/system_ext/bin",
        "/system/bin",
        "/system/xbin",
        "/odm/bin",
        "/vendor/bin",
        "/vendor/xbin",
        "/sbin",
        "/su/bin",
        "/debug_ramdisk"
    )

    private val SU_CANDIDATES = listOf(
        "/system/bin/su",
        "/system/xbin/su",
        "/sbin/su",
        "/su/bin/su",
        "/vendor/bin/su",
        "/product/bin/su",
        "/debug_ramdisk/su",
        "/data/adb/ksu/bin/su",
        "/data/adb/ap/bin/su"
    )

    private val SH_CANDIDATES = listOf(
        "/system/bin/sh",
        "/bin/sh"
    )

    fun build(
        requestedDir: String,
        appFilesDir: String?,
        startAsRoot: Boolean,
        systemEnv: Map<String, String> = System.getenv(),
        readableDirCheck: (String) -> Boolean = { path ->
            runCatching { File(path).let { it.exists() && it.isDirectory && it.canRead() } }.getOrDefault(false)
        },
        writableDirCheck: (String) -> Boolean = { path ->
            runCatching { File(path).let { it.exists() && it.isDirectory && it.canWrite() } }.getOrDefault(false)
        },
        fileExistsCheck: (String) -> Boolean = { path ->
            runCatching { File(path).exists() }.getOrDefault(false)
        }
    ): ShellLaunchSpec {
        val dirCandidates = buildList {
            if (requestedDir.isNotBlank()) add(requestedDir)
            add("/storage/emulated/0")
            if (!appFilesDir.isNullOrBlank()) add(appFilesDir)
            add("/")
        }
        val safeLaunchDir = dirCandidates.firstOrNull { readableDirCheck(it) } ?: "/"

        val homeCandidates = buildList {
            if (!appFilesDir.isNullOrBlank()) add(appFilesDir)
            add("/storage/emulated/0")
            add("/data/local/tmp")
        }
        val writableHome = homeCandidates.firstOrNull { writableDirCheck(it) } ?: safeLaunchDir

        val envMap = LinkedHashMap<String, String>()
        for (key in PASS_THROUGH_ENV_KEYS) {
            val value = systemEnv[key]
            if (!value.isNullOrEmpty()) envMap[key] = value
        }

        val mergedPathParts = LinkedHashSet<String>()
        systemEnv["PATH"]?.split(':')?.filter { it.isNotBlank() }?.forEach { mergedPathParts.add(it) }
        EXTRA_PATH_ENTRIES.forEach { mergedPathParts.add(it) }

        envMap["PATH"] = mergedPathParts.joinToString(":")
        envMap["TERM"] = "xterm-256color"
        envMap["COLORTERM"] = "truecolor"
        envMap["LANG"] = "en_US.UTF-8"
        envMap["HOME"] = writableHome
        envMap["TMPDIR"] = writableHome
        envMap["SHELL"] = "/system/bin/sh"
        // mksh-safe prompt (avoid bash \[...\] escapes which print literally on Android mksh)
        envMap["PS1"] = if (startAsRoot) "\$PWD # " else "\$PWD \$ "

        val envArray = envMap.entries.map { "${it.key}=${it.value}" }.toTypedArray()

        return if (startAsRoot) {
            val suBinary = SU_CANDIDATES.firstOrNull { fileExistsCheck(it) } ?: "su"
            val effectiveTarget = if (requestedDir.isNotBlank()) {
                if (RootPathResolver.isAndroidRestrictedPath(requestedDir)) {
                    RootPathResolver.toDataMediaPath(requestedDir) ?: requestedDir
                } else {
                    requestedDir
                }
            } else {
                ""
            }
            val postCd = if (effectiveTarget.startsWith("/") && effectiveTarget != safeLaunchDir) {
                effectiveTarget
            } else {
                null
            }
            ShellLaunchSpec(
                executable = suBinary,
                args = arrayOf("su"),
                launchCwd = safeLaunchDir,
                envVars = envArray,
                postLaunchCd = postCd
            )
        } else {
            val shBinary = SH_CANDIDATES.firstOrNull { fileExistsCheck(it) } ?: "sh"
            ShellLaunchSpec(
                executable = shBinary,
                args = arrayOf("sh", "-i"),
                launchCwd = safeLaunchDir,
                envVars = envArray,
                postLaunchCd = null
            )
        }
    }

    fun shellSingleQuote(value: String): String =
        "'" + value.replace("'", "'\"'\"'") + "'"
}
