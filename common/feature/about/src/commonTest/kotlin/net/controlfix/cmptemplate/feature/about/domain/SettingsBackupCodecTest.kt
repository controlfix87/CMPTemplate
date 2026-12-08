package net.controlfix.cmptemplate.feature.about.domain

import net.controlfix.cmptemplate.core.model.AdLevel
import net.controlfix.cmptemplate.core.model.ThemeMode
import net.controlfix.cmptemplate.core.model.UserSettings
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull

class SettingsBackupCodecTest {
    private val app = "net.controlfix.demo"

    @Test fun `what is saved comes back`() {
        val settings = UserSettings(themeMode = ThemeMode.DARK, adLevel = AdLevel.FEW, autoCheckUpdates = false)
        val text = SettingsBackupCodec.encode(app, settings, "he")
        assertEquals(BackupContent(ThemeMode.DARK, AdLevel.FEW, false, "he"), SettingsBackupCodec.decode(app, text))
    }

    @Test fun `the statistics choice is never part of a file`() {
        assertFalse("share" in SettingsBackupCodec.encode(app, UserSettings(shareStats = true), "en").lowercase())
    }

    @Test fun `another app - another version - junk and an oversized file are refused`() {
        val good = SettingsBackupCodec.encode(app, UserSettings(), "en")
        assertNull(SettingsBackupCodec.decode("net.controlfix.other", good))
        assertNull(SettingsBackupCodec.decode(app, good.replace("\"version\":1", "\"version\":2")))
        assertNull(SettingsBackupCodec.decode(app, "[1]"))
        assertNull(SettingsBackupCodec.decode(app, "not json"))
        assertNull(SettingsBackupCodec.decode(app, good + " ".repeat(SettingsBackupCodec.MAX_CHARS)))
    }

    @Test fun `an unknown value is skipped - the rest is kept`() {
        val text = """{"app":"$app","version":1,"theme":"PINK","adLevel":"OFF","autoCheckUpdates":"yes"}"""
        assertEquals(BackupContent(null, AdLevel.OFF, null, null), SettingsBackupCodec.decode(app, text))
    }
}
