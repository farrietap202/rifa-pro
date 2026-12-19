package com.rifapro.app.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "rifapro_settings")

class RaffleRepository(private val context: Context) {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = false
    }

    private val dbFile = File(context.filesDir, "rifapro_data.json")
    private val imagesDir = File(context.filesDir, "raffle_images").apply { mkdirs() }
    private val lock = Any()

    private val _dbState = MutableStateFlow(loadDatabaseFromDisk())
    val dbState: StateFlow<AppDatabase> = _dbState.asStateFlow()

    val settingsFlow: Flow<AppSettings> = context.settingsDataStore.data.map { prefs ->
        AppSettings(
            themeMode = runCatching {
                ThemeMode.valueOf(prefs[KEY_THEME] ?: ThemeMode.SYSTEM.name)
            }.getOrDefault(ThemeMode.SYSTEM),
            defaultCurrency = runCatching {
                CurrencyType.valueOf(prefs[KEY_DEFAULT_CURRENCY] ?: CurrencyType.CRC.name)
            }.getOrDefault(CurrencyType.CRC),
            defaultOrganizerName = prefs[KEY_ORG_NAME].orEmpty(),
            defaultOrganizerPhone = prefs[KEY_ORG_PHONE].orEmpty(),
            defaultPaymentInfo = prefs[KEY_PAYMENT_INFO].orEmpty(),
            notificationsEnabled = prefs[KEY_NOTIFICATIONS] ?: true,
            shareCardDarkTheme = prefs[KEY_SHARE_DARK] ?: false
        )
    }

    suspend fun getSettings(): AppSettings = settingsFlow.first()

    suspend fun updateSettings(transform: (AppSettings) -> AppSettings) {
        val updated = transform(getSettings())
        context.settingsDataStore.edit { prefs ->
            prefs[KEY_THEME] = updated.themeMode.name
            prefs[KEY_DEFAULT_CURRENCY] = updated.defaultCurrency.name
            prefs[KEY_ORG_NAME] = updated.defaultOrganizerName
            prefs[KEY_ORG_PHONE] = updated.defaultOrganizerPhone
            prefs[KEY_PAYMENT_INFO] = updated.defaultPaymentInfo
            prefs[KEY_NOTIFICATIONS] = updated.notificationsEnabled
            prefs[KEY_SHARE_DARK] = updated.shareCardDarkTheme
        }
    }

    fun getCurrentDatabase(): AppDatabase = _dbState.value

    fun reloadFromDisk() {
        synchronized(lock) {
            _dbState.value = loadDatabaseFromDisk()
        }
    }

    fun mutateDatabase(transform: (AppDatabase) -> AppDatabase): AppDatabase {
        synchronized(lock) {
            val next = transform(_dbState.value)
            _dbState.value = next
            saveDatabaseToDisk(next)
            return next
        }
    }

    private fun loadDatabaseFromDisk(): AppDatabase {
        if (!dbFile.exists()) return AppDatabase()
        return runCatching {
            val raw = dbFile.readText(Charsets.UTF_8)
            json.decodeFromString<AppDatabase>(raw)
        }.getOrElse {
            AppDatabase()
        }
    }

    private fun saveDatabaseToDisk(db: AppDatabase) {
        runCatching {
            val tmp = File(context.filesDir, "rifapro_data.json.tmp")
            tmp.writeText(json.encodeToString(db), Charsets.UTF_8)
            if (!tmp.renameTo(dbFile)) {
                tmp.copyTo(dbFile, overwrite = true)
                tmp.delete()
            }
        }
    }

    fun exportFullBackupJson(): String = json.encodeToString(_dbState.value)

    fun importFullBackupJson(rawJson: String): Result<Int> {
        return runCatching {
            val parsed = json.decodeFromString<AppDatabase>(rawJson)
            if (parsed.raffles.isEmpty()) error("El respaldo no contiene rifas.")
            mutateDatabase { parsed }
            parsed.raffles.size
        }
    }

    suspend fun saveRaffleImageFromUri(raffleId: String, uri: Uri): String? = withContext(Dispatchers.IO) {
        runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, bounds)
            }
            var sample = 1
            val maxDim = 1280
            while (bounds.outWidth / sample > maxDim || bounds.outHeight / sample > maxDim) {
                sample *= 2
            }
            val opts = BitmapFactory.Options().apply { inSampleSize = sample }
            val decoded = context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, opts)
            } ?: return@withContext null

            val scaled = scaleBitmapDown(decoded, 1200)
            if (scaled != decoded) decoded.recycle()

            val target = File(imagesDir, "$raffleId.jpg")
            FileOutputStream(target).use { out ->
                scaled.compress(Bitmap.CompressFormat.JPEG, 86, out)
            }
            scaled.recycle()
            target.absolutePath
        }.getOrNull()
    }

    fun deleteRaffleImage(imagePath: String?) {
        if (imagePath.isNullOrBlank()) return
        runCatching {
            val f = File(imagePath)
            if (f.exists()) f.delete()
        }
    }

    fun encodeImageForCloud(imagePath: String?): String? {
        if (imagePath.isNullOrBlank()) return ""
        val file = File(imagePath)
        if (!file.exists()) return ""
        return runCatching {
            val decoded = BitmapFactory.decodeFile(file.absolutePath) ?: return null
            val scaled = scaleBitmapDown(decoded, 960)
            if (scaled != decoded) decoded.recycle()

            var quality = 80
            var bytes: ByteArray
            do {
                val baos = ByteArrayOutputStream()
                scaled.compress(Bitmap.CompressFormat.JPEG, quality, baos)
                bytes = baos.toByteArray()
                quality -= 10
            } while (bytes.size > 380_000 && quality >= 35)
            scaled.recycle()
            Base64.encodeToString(bytes, Base64.NO_WRAP)
        }.getOrNull()
    }

    private fun scaleBitmapDown(src: Bitmap, maxDimension: Int): Bitmap {
        val w = src.width
        val h = src.height
        if (w <= maxDimension && h <= maxDimension) return src
        val ratio = maxDimension.toFloat() / maxOf(w, h).toFloat()
        val nw = (w * ratio).toInt().coerceAtLeast(1)
        val nh = (h * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(src, nw, nh, true)
    }

    companion object {
        private val KEY_THEME = stringPreferencesKey("theme_mode")
        private val KEY_DEFAULT_CURRENCY = stringPreferencesKey("default_currency")
        private val KEY_ORG_NAME = stringPreferencesKey("org_name")
        private val KEY_ORG_PHONE = stringPreferencesKey("org_phone")
        private val KEY_PAYMENT_INFO = stringPreferencesKey("payment_info")
        private val KEY_NOTIFICATIONS = booleanPreferencesKey("notifications_enabled")
        private val KEY_SHARE_DARK = booleanPreferencesKey("share_card_dark")
    }
}
