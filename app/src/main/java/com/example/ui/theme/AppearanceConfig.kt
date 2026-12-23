package com.example.ui.theme

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

enum class NoorThemePreset(
    val id: String,
    val labelArabic: String,
    val subtitleArabic: String,
    val isDarkPalette: Boolean,
    val defaultBackdrop: MosqueBackdrop,
    val defaultVeilOpacity: Float,
    val defaultWhiteVeil: Boolean
) {
    FROSTED_WHITE_MOSQUE(
        id = "frosted_white",
        labelArabic = "جامع الفجر (أبيض شفاف)",
        subtitleArabic = "خلفية جامع مع غطاء أبيض باهت لوضوح تام",
        isDarkPalette = false,
        defaultBackdrop = MosqueBackdrop.MOSQUE_WHITE,
        defaultVeilOpacity = 0.72f,
        defaultWhiteVeil = true
    ),
    NIGHT_MINARET(
        id = "night_minaret",
        labelArabic = "ليل المآذن (داكن شفاف)",
        subtitleArabic = "خلفية مسجد ليلي وكتابة بيضاء مضيئة وذهب",
        isDarkPalette = true,
        defaultBackdrop = MosqueBackdrop.MOSQUE_NIGHT,
        defaultVeilOpacity = 0.68f,
        defaultWhiteVeil = false
    ),
    EMERALD_SANCTUARY(
        id = "emerald",
        labelArabic = "سكون الزمرد",
        subtitleArabic = "الرقّ المذهّب مع قبة زمردية هادئة",
        isDarkPalette = false,
        defaultBackdrop = MosqueBackdrop.MOSQUE_EMERALD,
        defaultVeilOpacity = 0.80f,
        defaultWhiteVeil = true
    ),
    PURE_MUSHAF(
        id = "pure_mushaf",
        labelArabic = "المصحف الصافي",
        subtitleArabic = "تصميم هادئ بدون صورة خلفية",
        isDarkPalette = false,
        defaultBackdrop = MosqueBackdrop.NONE,
        defaultVeilOpacity = 0.85f,
        defaultWhiteVeil = true
    )
}

enum class MosqueBackdrop(val id: String, val labelArabic: String) {
    MOSQUE_WHITE("mosque_white", "جامع المرمر الأبيض"),
    MOSQUE_EMERALD("mosque_emerald", "قبة الزمرد الذهبية"),
    MOSQUE_NIGHT("mosque_night", "مسجد الليل الهادئ"),
    CUSTOM_PHOTO("custom_photo", "صورتي الخاصة"),
    NONE("none", "بدون خلفية")
}

enum class AppLauncherIconOption(
    val id: String,
    val labelArabic: String,
    val aliasClassName: String
) {
    EMERALD("emerald", "الزمرد والذهب", "com.example.LauncherEmerald"),
    MIDNIGHT("midnight", "ليل المآذن", "com.example.LauncherMidnight"),
    PEARL("pearl", "المرمر الأبيض", "com.example.LauncherPearl")
}

data class AppearanceSettings(
    val themePreset: NoorThemePreset = NoorThemePreset.FROSTED_WHITE_MOSQUE,
    val backdrop: MosqueBackdrop = MosqueBackdrop.MOSQUE_WHITE,
    val veilOpacity: Float = 0.72f,
    val useWhiteVeil: Boolean = true,
    val customPhotoPath: String? = null,
    val activeIcon: AppLauncherIconOption = AppLauncherIconOption.EMERALD,
    val whiteInkOverMosque: Boolean = false,
    val strictHarakatMode: Boolean = true,
    val repeatTarget: Int = 1,
    val dailySessionsDone: Int = 0
)

/**
 * Local persistent manager for themes, mosque backdrops, frosted veil opacity, custom gallery photos,
 * daily streak counter, and real Android external launcher icon switching via activity-alias.
 */
class AppearancePreferencesManager(private val context: Context) {
    private val prefs = context.getSharedPreferences("noor_appearance_prefs", Context.MODE_PRIVATE)

    fun load(): AppearanceSettings {
        val presetId = prefs.getString("theme_preset", NoorThemePreset.FROSTED_WHITE_MOSQUE.id)
        val preset = NoorThemePreset.entries.firstOrNull { it.id == presetId } ?: NoorThemePreset.FROSTED_WHITE_MOSQUE

        val bgId = prefs.getString("backdrop", preset.defaultBackdrop.id)
        val bg = MosqueBackdrop.entries.firstOrNull { it.id == bgId } ?: preset.defaultBackdrop

        val iconId = prefs.getString("active_icon", AppLauncherIconOption.EMERALD.id)
        val icon = AppLauncherIconOption.entries.firstOrNull { it.id == iconId } ?: AppLauncherIconOption.EMERALD

        return AppearanceSettings(
            themePreset = preset,
            backdrop = bg,
            veilOpacity = prefs.getFloat("veil_opacity", preset.defaultVeilOpacity).coerceIn(0.25f, 0.94f),
            useWhiteVeil = prefs.getBoolean("use_white_veil", preset.defaultWhiteVeil),
            customPhotoPath = prefs.getString("custom_photo_path", null)?.takeIf { File(it).exists() },
            activeIcon = icon,
            whiteInkOverMosque = prefs.getBoolean("white_ink_over_mosque", false),
            strictHarakatMode = prefs.getBoolean("strict_harakat", true),
            repeatTarget = prefs.getInt("repeat_target", 1).coerceIn(1, 10),
            dailySessionsDone = prefs.getInt("daily_sessions_done", 0)
        )
    }

    fun save(settings: AppearanceSettings) {
        prefs.edit()
            .putString("theme_preset", settings.themePreset.id)
            .putString("backdrop", settings.backdrop.id)
            .putFloat("veil_opacity", settings.veilOpacity)
            .putBoolean("use_white_veil", settings.useWhiteVeil)
            .putString("custom_photo_path", settings.customPhotoPath)
            .putString("active_icon", settings.activeIcon.id)
            .putBoolean("white_ink_over_mosque", settings.whiteInkOverMosque)
            .putBoolean("strict_harakat", settings.strictHarakatMode)
            .putInt("repeat_target", settings.repeatTarget)
            .putInt("daily_sessions_done", settings.dailySessionsDone)
            .apply()
    }

    suspend fun saveCustomBackdropFromUri(uri: Uri): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val dest = File(context.filesDir, "custom_mosque_bg.jpg")
            context.contentResolver.openInputStream(uri)?.use { input ->
                dest.outputStream().use { output ->
                    input.copyTo(output)
                }
            } ?: error("تعذّر فتح الصورة المختارة.")
            dest.absolutePath
        }
    }

    /**
     * Switches the REAL external home-screen launcher icon using activity-alias toggling.
     */
    fun applyExternalLauncherIcon(option: AppLauncherIconOption): Result<Unit> {
        return runCatching {
            val pm = context.packageManager
            val pkg = context.packageName
            AppLauncherIconOption.entries.forEach { item ->
                val state = if (item == option) {
                    PackageManager.COMPONENT_ENABLED_STATE_ENABLED
                } else {
                    PackageManager.COMPONENT_ENABLED_STATE_DISABLED
                }
                pm.setComponentEnabledSetting(
                    ComponentName(pkg, item.aliasClassName),
                    state,
                    PackageManager.DONT_KILL_APP
                )
            }
            prefs.edit().putString("active_icon", option.id).apply()
        }
    }
}
