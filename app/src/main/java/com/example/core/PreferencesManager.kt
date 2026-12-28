package com.example.core

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.smartStockDataStore: DataStore<Preferences> by preferencesDataStore(name = "smartstock_prefs")

enum class AppLanguage(val code: String, val label: String, val isRtl: Boolean) {
    ENGLISH("en", "English", false),
    PASHTO("ps", "پښتو", true),
    DARI("fa", "دری", true);

    companion object {
        fun fromCode(code: String?): AppLanguage =
            entries.firstOrNull { it.code == code } ?: ENGLISH
    }
}

enum class ThemeMode(val key: String) {
    SYSTEM("system"),
    LIGHT("light"),
    DARK("dark");

    companion object {
        fun fromKey(key: String?): ThemeMode =
            entries.firstOrNull { it.key == key } ?: LIGHT
    }
}

data class AppPreferences(
    val language: AppLanguage = AppLanguage.ENGLISH,
    val themeMode: ThemeMode = ThemeMode.LIGHT,
    val defaultCurrency: CurrencyCode = CurrencyCode.AFN,
    val exchangeRateAfnPerUsdMinor: Long = 7000L, // 70.00 AFN per 1 USD
    val storeName: String = "SmartStock Retail",
    val serverBaseUrl: String = "",
    val allowRegistration: Boolean = true,
    val lastBackupAt: Long = 0L,
    val lastSyncAt: Long = 0L
)

class PreferencesManager(private val context: Context) {
    val preferences: Flow<AppPreferences> = context.smartStockDataStore.data.map { prefs ->
        AppPreferences(
            language = AppLanguage.fromCode(prefs[KEY_LANGUAGE]),
            themeMode = ThemeMode.fromKey(prefs[KEY_THEME]),
            defaultCurrency = CurrencyCode.fromCode(prefs[KEY_CURRENCY]),
            exchangeRateAfnPerUsdMinor = prefs[KEY_EXCHANGE_RATE] ?: 7000L,
            storeName = prefs[KEY_STORE_NAME]?.takeIf { it.isNotBlank() } ?: "SmartStock Retail",
            serverBaseUrl = prefs[KEY_SERVER_URL].orEmpty(),
            allowRegistration = prefs[KEY_ALLOW_REG] ?: true,
            lastBackupAt = prefs[KEY_LAST_BACKUP] ?: 0L,
            lastSyncAt = prefs[KEY_LAST_SYNC] ?: 0L
        )
    }

    suspend fun setLanguage(language: AppLanguage) {
        context.smartStockDataStore.edit { it[KEY_LANGUAGE] = language.code }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.smartStockDataStore.edit { it[KEY_THEME] = mode.key }
    }

    suspend fun setDefaultCurrency(currency: CurrencyCode) {
        context.smartStockDataStore.edit { it[KEY_CURRENCY] = currency.code }
    }

    suspend fun setExchangeRate(afnPerUsdMinor: Long) {
        if (afnPerUsdMinor > 0L) {
            context.smartStockDataStore.edit { it[KEY_EXCHANGE_RATE] = afnPerUsdMinor }
        }
    }

    suspend fun setStoreName(name: String) {
        context.smartStockDataStore.edit { it[KEY_STORE_NAME] = name.trim() }
    }

    suspend fun setServerBaseUrl(url: String) {
        val trimmed = url.trim().trimEnd('/')
        context.smartStockDataStore.edit { it[KEY_SERVER_URL] = trimmed }
    }

    suspend fun setLastBackupAt(epoch: Long) {
        context.smartStockDataStore.edit { it[KEY_LAST_BACKUP] = epoch }
    }

    suspend fun setLastSyncAt(epoch: Long) {
        context.smartStockDataStore.edit { it[KEY_LAST_SYNC] = epoch }
    }

    companion object {
        private val KEY_LANGUAGE = stringPreferencesKey("language")
        private val KEY_THEME = stringPreferencesKey("theme_mode")
        private val KEY_CURRENCY = stringPreferencesKey("default_currency")
        private val KEY_EXCHANGE_RATE = longPreferencesKey("exchange_rate_afn_usd")
        private val KEY_STORE_NAME = stringPreferencesKey("store_name")
        private val KEY_SERVER_URL = stringPreferencesKey("server_base_url")
        private val KEY_ALLOW_REG = booleanPreferencesKey("allow_registration")
        private val KEY_LAST_BACKUP = longPreferencesKey("last_backup_at")
        private val KEY_LAST_SYNC = longPreferencesKey("last_sync_at")
    }
}
