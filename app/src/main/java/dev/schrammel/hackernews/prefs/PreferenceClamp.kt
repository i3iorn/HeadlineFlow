package dev.schrammel.hackernews.prefs

object PreferenceClamp {
    private val SORTS = setOf("NEWEST", "POINTS")

    fun minPoints(v: Int): Int = v.coerceIn(0, 1000)

    fun pageSize(v: Int): Int = v.coerceIn(10, 50)

    fun sortMode(v: String?): String =
        v?.uppercase()?.takeIf { it in SORTS } ?: "NEWEST"

    fun query(v: String?): String = v?.trim()?.take(100) ?: ""

    fun cacheDurationMinutes(v: Int): Int = v.coerceIn(1, 525600)

    fun cacheMaxSize(v: Int): Int = v.coerceIn(10, 100000)

    fun themeMode(v: String?): String =
        v?.uppercase()?.takeIf { it in setOf("LIGHT", "DARK") } ?: DEFAULT_THEME_MODE

    fun toggleThemeMode(v: String?): String = if (themeMode(v) == "DARK") "LIGHT" else "DARK"

    fun fontSize(v: Int): Int = v.coerceIn(10, 32)

    const val DEFAULT_THEME_MODE = "LIGHT"
    const val DEFAULT_FONT_SIZE = 16
}