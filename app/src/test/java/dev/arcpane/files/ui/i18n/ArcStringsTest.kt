package dev.arcpane.files.ui.i18n

import dev.arcpane.files.data.AppLanguage
import dev.arcpane.files.data.ExternalMimeCategory
import dev.arcpane.files.data.SortField
import dev.arcpane.files.data.ThemeMode
import dev.arcpane.files.transfer.TransferStatus
import dev.arcpane.files.vfs.archive.ZipCompressionPreset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ArcStringsTest {
    @Test
    fun resolvesLanguageOverridesAndSystemLocales() {
        assertTrue(ArcStrings.resolve(AppLanguage.ZH, "en-US").isChinese)
        assertFalse(ArcStrings.resolve(AppLanguage.EN, "zh-CN").isChinese)
        assertTrue(ArcStrings.resolve(AppLanguage.SYSTEM, "zh-Hans-CN").isChinese)
        assertTrue(ArcStrings.resolve(AppLanguage.SYSTEM, "zh-TW").isChinese)
        assertFalse(ArcStrings.resolve(AppLanguage.SYSTEM, "en-US").isChinese)
        assertFalse(ArcStrings.resolve(AppLanguage.SYSTEM, "ja-JP").isChinese)
    }

    @Test
    fun enumLabelsAreNonBlankAndLocalizedBetweenEnAndZh() {
        val en = ArcStrings.english
        val zh = ArcStrings.chinese

        for (mode in ThemeMode.entries) {
            assertTrue(en.themeLabel(mode).isNotBlank())
            assertTrue(zh.themeLabel(mode).isNotBlank())
            assertNotEquals(en.themeLabel(mode), zh.themeLabel(mode))
        }
        for (field in SortField.entries) {
            assertTrue(en.sortLabel(field).isNotBlank())
            assertTrue(zh.sortLabel(field).isNotBlank())
            assertNotEquals(en.sortLabel(field), zh.sortLabel(field))
        }
        for (cat in ExternalMimeCategory.entries) {
            assertTrue(en.externalCategoryLabel(cat).isNotBlank())
            assertTrue(zh.externalCategoryLabel(cat).isNotBlank())
            assertNotEquals(en.externalCategoryLabel(cat), zh.externalCategoryLabel(cat))
        }
        for (preset in ZipCompressionPreset.entries) {
            assertTrue(en.zipPresetLabel(preset).isNotBlank())
            assertTrue(zh.zipPresetLabel(preset).isNotBlank())
            assertNotEquals(en.zipPresetLabel(preset), zh.zipPresetLabel(preset))
        }
        for (status in TransferStatus.entries) {
            assertTrue(en.transferStatusLabel(status).isNotBlank())
            assertTrue(zh.transferStatusLabel(status).isNotBlank())
            assertNotEquals(en.transferStatusLabel(status), zh.transferStatusLabel(status))
        }
        for (lang in AppLanguage.entries) {
            assertTrue(en.languageLabel(lang).isNotBlank())
            assertTrue(zh.languageLabel(lang).isNotBlank())
        }

        assertEquals("已选 3 项", zh.selectedCountLabel(3))
        assertEquals("3 selected", en.selectedCountLabel(3))
        assertEquals("↑ 12 行 · 回到底部↓", zh.scrollbackLinesPill(12))

        // v0.2.2 strings
        assertEquals("Copy", en.actionCopyToOther)
        assertEquals("复制", zh.actionCopyToOther)
        assertEquals("Move", en.actionMoveToOther)
        assertEquals("移动", zh.actionMoveToOther)
        assertEquals("Storage: 10 GB / 100 GB (10% used)", en.storageBarLabel("10 GB", "100 GB", 10))
        assertEquals("存储空间: 10 GB / 100 GB (已用 10%)", zh.storageBarLabel("10 GB", "100 GB", 10))
        assertEquals("5 items", en.itemCount(5))
        assertEquals("5 项", zh.itemCount(5))
        assertEquals("» 2.0x Speed Boost", en.videoSpeedBoostActive("2.0x"))
        assertEquals("» 2.0x 倍速播放中", zh.videoSpeedBoostActive("2.0x"))
        assertTrue(en.builtInImageViewer.isNotBlank() && zh.builtInImageViewer.isNotBlank())
        assertTrue(en.builtInVideoPlayer.isNotBlank() && zh.builtInVideoPlayer.isNotBlank())
        assertTrue(en.builtInAudioPlayer.isNotBlank() && zh.builtInAudioPlayer.isNotBlank())

        // v0.2.3 strings
        assertEquals("25+", en.searchResultCount(25, true))
        assertEquals("12", zh.searchResultCount(12, false))
        assertTrue(en.searchingSubdirs.isNotBlank() && zh.searchingSubdirs.isNotBlank())
        assertTrue(en.openWithSetDefault("pdf").contains(".pdf"))
        assertTrue(zh.openWithSetDefault("pdf").contains(".pdf"))
        assertTrue(en.rootGranted.contains("full"))
        assertTrue(zh.rootGranted.contains("全部"))
        assertTrue(en.defaultHandlersTitle.isNotBlank() && zh.defaultHandlersTitle.isNotBlank())
    }
}
