package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "okul_foto_prefs")

class SettingsStore(private val context: Context) {
    private object Keys {
        val WIDTH = intPreferencesKey("rule_width")
        val HEIGHT = intPreferencesKey("rule_height")
        val MIN_KB = intPreferencesKey("rule_min_kb")
        val MAX_KB = intPreferencesKey("rule_max_kb")
        val PAD_JPEG = booleanPreferencesKey("rule_pad_jpeg")
        val NUMERIC_NO = booleanPreferencesKey("rule_numeric_no")
        val ASCII_NAMES = booleanPreferencesKey("rule_ascii_names")
        val MISSING_CSV = booleanPreferencesKey("rule_missing_csv")
        val AUTO_LIGHT = booleanPreferencesKey("rule_auto_light")
        val AUTO_WB = booleanPreferencesKey("rule_auto_wb")
        val AUTO_SHOOT = booleanPreferencesKey("rule_auto_shoot")
        val QUICK_SAVE = booleanPreferencesKey("rule_quick_save")
        val KEEP_ORIG = booleanPreferencesKey("rule_keep_orig")
        val FRONT_CAM = booleanPreferencesKey("rule_front_cam")
        val SHOW_TIPS = booleanPreferencesKey("rule_show_tips")
        val DEFAULT_SHP = intPreferencesKey("rule_default_shp")
        val DEFAULT_PORT = intPreferencesKey("rule_default_port")
        val DEFAULT_BG = stringPreferencesKey("rule_default_bg")
        val AUTO_BACKUP = booleanPreferencesKey("rule_auto_backup")
        val SERIAL_ADVANCE = booleanPreferencesKey("rule_serial_advance")
        val BURST_MODE = booleanPreferencesKey("rule_burst_mode")

        val SEEN_GUIDE = booleanPreferencesKey("seen_guide")
        val LAST_BACKUP = longPreferencesKey("last_backup")

        val PIN_SALT = stringPreferencesKey("pin_salt")
        val PIN_HASH = stringPreferencesKey("pin_hash")
        val PIN_ITER = intPreferencesKey("pin_iter")
        val PIN_FAIL_COUNT = intPreferencesKey("pin_fail_count")
        val PIN_LOCKED_UNTIL = longPreferencesKey("pin_locked_until")
    }

    val rulesFlow: Flow<AppRules> = context.settingsDataStore.data.map { p ->
        val minKB = p[Keys.MIN_KB] ?: 20
        val maxKB = (p[Keys.MAX_KB] ?: 150).coerceAtLeast(1)
        AppRules(
            width = (p[Keys.WIDTH] ?: 133).coerceIn(20, 4000),
            height = (p[Keys.HEIGHT] ?: 171).coerceIn(20, 4000),
            minKB = minKB.coerceIn(0, maxKB),
            maxKB = maxKB,
            padJpeg = p[Keys.PAD_JPEG] ?: true,
            numericNo = p[Keys.NUMERIC_NO] ?: true,
            asciiFolderNames = p[Keys.ASCII_NAMES] ?: true,
            includeMissingCsv = p[Keys.MISSING_CSV] ?: true,
            autoLight = p[Keys.AUTO_LIGHT] ?: true,
            autoWhiteBalance = p[Keys.AUTO_WB] ?: false,
            autoShoot = p[Keys.AUTO_SHOOT] ?: false,
            quickSave = p[Keys.QUICK_SAVE] ?: false,
            keepOriginal = p[Keys.KEEP_ORIG] ?: true,
            useFrontCamera = p[Keys.FRONT_CAM] ?: false,
            showTips = p[Keys.SHOW_TIPS] ?: true,
            defaultSharpness = (p[Keys.DEFAULT_SHP] ?: 60).coerceIn(0, 100),
            defaultPortrait = (p[Keys.DEFAULT_PORT] ?: 0).coerceIn(0, 100),
            defaultBg = BgMode.fromKey(p[Keys.DEFAULT_BG]),
            autoBackup = p[Keys.AUTO_BACKUP] ?: true,
            serialAdvance = p[Keys.SERIAL_ADVANCE] ?: true,
            burstMode = p[Keys.BURST_MODE] ?: true
        )
    }

    val pinStateFlow: Flow<PinState?> = context.settingsDataStore.data.map { p ->
        val salt = p[Keys.PIN_SALT]
        val hash = p[Keys.PIN_HASH]
        if (salt.isNullOrBlank() || hash.isNullOrBlank()) null
        else PinState(
            saltBase64 = salt,
            hashBase64 = hash,
            iterations = p[Keys.PIN_ITER] ?: 120_000,
            failCount = p[Keys.PIN_FAIL_COUNT] ?: 0,
            lockedUntilMillis = p[Keys.PIN_LOCKED_UNTIL] ?: 0L
        )
    }

    val seenGuideFlow: Flow<Boolean> = context.settingsDataStore.data.map { it[Keys.SEEN_GUIDE] ?: false }
    val lastBackupFlow: Flow<Long?> = context.settingsDataStore.data.map {
        val v = it[Keys.LAST_BACKUP] ?: 0L
        if (v > 0L) v else null
    }

    suspend fun getRules(): AppRules = rulesFlow.first()
    suspend fun getPinState(): PinState? = pinStateFlow.first()

    suspend fun saveRules(rules: AppRules) {
        val safeMax = rules.maxKB.coerceAtLeast(1)
        val safeMin = rules.minKB.coerceIn(0, safeMax)
        context.settingsDataStore.edit { p ->
            p[Keys.WIDTH] = rules.width.coerceIn(20, 4000)
            p[Keys.HEIGHT] = rules.height.coerceIn(20, 4000)
            p[Keys.MIN_KB] = safeMin
            p[Keys.MAX_KB] = safeMax
            p[Keys.PAD_JPEG] = rules.padJpeg
            p[Keys.NUMERIC_NO] = rules.numericNo
            p[Keys.ASCII_NAMES] = rules.asciiFolderNames
            p[Keys.MISSING_CSV] = rules.includeMissingCsv
            p[Keys.AUTO_LIGHT] = rules.autoLight
            p[Keys.AUTO_WB] = rules.autoWhiteBalance
            p[Keys.AUTO_SHOOT] = rules.autoShoot
            p[Keys.QUICK_SAVE] = rules.quickSave
            p[Keys.KEEP_ORIG] = rules.keepOriginal
            p[Keys.FRONT_CAM] = rules.useFrontCamera
            p[Keys.SHOW_TIPS] = rules.showTips
            p[Keys.DEFAULT_SHP] = rules.defaultSharpness.coerceIn(0, 100)
            p[Keys.DEFAULT_PORT] = rules.defaultPortrait.coerceIn(0, 100)
            p[Keys.DEFAULT_BG] = rules.defaultBg.key
            p[Keys.AUTO_BACKUP] = rules.autoBackup
            p[Keys.SERIAL_ADVANCE] = rules.serialAdvance
            p[Keys.BURST_MODE] = rules.burstMode
        }
    }

    suspend fun setSeenGuide() {
        context.settingsDataStore.edit { it[Keys.SEEN_GUIDE] = true }
    }

    suspend fun setLastBackup(timestamp: Long) {
        context.settingsDataStore.edit { it[Keys.LAST_BACKUP] = timestamp }
    }

    suspend fun savePin(pin: PinState) {
        context.settingsDataStore.edit { p ->
            p[Keys.PIN_SALT] = pin.saltBase64
            p[Keys.PIN_HASH] = pin.hashBase64
            p[Keys.PIN_ITER] = pin.iterations
            p[Keys.PIN_FAIL_COUNT] = pin.failCount
            p[Keys.PIN_LOCKED_UNTIL] = pin.lockedUntilMillis
        }
    }

    suspend fun updatePinFailure(failCount: Int, lockedUntilMillis: Long) {
        context.settingsDataStore.edit { p ->
            p[Keys.PIN_FAIL_COUNT] = failCount
            p[Keys.PIN_LOCKED_UNTIL] = lockedUntilMillis
        }
    }

    suspend fun clearPin() {
        context.settingsDataStore.edit { p ->
            p.remove(Keys.PIN_SALT)
            p.remove(Keys.PIN_HASH)
            p.remove(Keys.PIN_ITER)
            p.remove(Keys.PIN_FAIL_COUNT)
            p.remove(Keys.PIN_LOCKED_UNTIL)
        }
    }
}
