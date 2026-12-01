package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.localization.AppLanguage
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.Locale

private val Context.pawGuardDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "pawguard_preferences"
)

class LanguagePreferences(private val context: Context) : LanguagePreferencesContract {
    private val langKey = stringPreferencesKey("preferred_language")

    override val languageFlow: Flow<AppLanguage> = context.pawGuardDataStore.data.map { prefs ->
        val saved = prefs[langKey]
        if (saved != null) {
            AppLanguage.fromCode(saved)
        } else {
            val sysLang = Locale.getDefault().language
            if (sysLang.equals("uk", ignoreCase = true)) AppLanguage.UK else AppLanguage.EN
        }
    }

    override suspend fun setLanguage(language: AppLanguage) {
        context.pawGuardDataStore.edit { prefs ->
            prefs[langKey] = language.code
        }
    }
}
