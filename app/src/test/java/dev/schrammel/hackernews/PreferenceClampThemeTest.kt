package dev.schrammel.hackernews

import dev.schrammel.hackernews.prefs.PreferenceClamp
import org.junit.Assert.assertEquals
import org.junit.Test

class PreferenceClampThemeTest {

    @Test
    fun themeModeTogglesFromCurrentValue() {
        assertEquals("DARK", PreferenceClamp.toggleThemeMode("LIGHT"))
        assertEquals("LIGHT", PreferenceClamp.toggleThemeMode("DARK"))
    }
}
