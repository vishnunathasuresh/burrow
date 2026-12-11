package app.burrow.android

import android.content.Context
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import java.io.IOException
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map

private val Context.settings by preferencesDataStore("reading-space")

enum class ThemeMode(val label: String) {
    SYSTEM("Use device setting"),
    LIGHT("Paper"),
    DARK("Ink"),
}

class ReadingPreferences(private val context: Context) {
    private val themeKey = stringPreferencesKey("theme")
    val theme =
        context.settings.data
            .catch { error -> if (error is IOException) emit(emptyPreferences()) else throw error }
            .map {
                runCatching { ThemeMode.valueOf(it[themeKey] ?: "SYSTEM") }
                    .getOrDefault(ThemeMode.SYSTEM)
            }

    suspend fun setTheme(mode: ThemeMode) {
        context.settings.edit { it[themeKey] = mode.name }
    }
}
