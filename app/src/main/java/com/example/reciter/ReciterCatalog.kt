package com.example.reciter

/**
 * Catalog of the 7 requested human Quran reciters.
 * ZERO TTS / robotic synthesis — every reciter plays real human MP3 recordings
 * cached permanently in app-private storage for 100% offline playback.
 */
data class ReciterProfile(
    val id: String,
    val nameArabic: String,
    val styleArabic: String,
    val everyAyahFolder: String?, // Verified EveryAyah base folder, null if local-pack import only
    val bitrateLabel: String,
    val noteArabic: String
) {
    val supportsDirectAyahDownload: Boolean
        get() = everyAyahFolder != null

    fun ayahMp3Url(surahNumber: Int, ayahNumber: Int): String? {
        val folder = everyAyahFolder ?: return null
        val fileName = "%03d%03d.mp3".format(surahNumber, ayahNumber)
        return "https://everyayah.com/data/$folder/$fileName"
    }
}

object ReciterCatalog {
    val ALL_RECITERS: List<ReciterProfile> = listOf(
        ReciterProfile(
            id = "husary_muallim",
            nameArabic = "محمود خليل الحصري (المعلم)",
            styleArabic = "المعلّم • تحقيق تعليمي",
            everyAyahFolder = "Husary_Muallim_128kbps",
            bitrateLabel = "128 kbps",
            noteArabic = "الأفضل للتسميع وضبط المخارج والحركات."
        ),
        ReciterProfile(
            id = "alafasy",
            nameArabic = "مشاري راشد العفاسي",
            styleArabic = "مرتّل • حفص عن عاصم",
            everyAyahFolder = "Alafasy_128kbps",
            bitrateLabel = "128 kbps",
            noteArabic = "تلاوة واضحة وهادئة مع حفظ أوفلاين بالآية."
        ),
        ReciterProfile(
            id = "dosari",
            nameArabic = "ياسر الدوسري",
            styleArabic = "مرتّل • حفص عن عاصم",
            everyAyahFolder = "Yasser_Ad-Dussary_128kbps",
            bitrateLabel = "128 kbps",
            noteArabic = "حزم صوتية آية بآية تعمل بدون إنترنت."
        ),
        ReciterProfile(
            id = "minshawi",
            nameArabic = "محمد صديق المنشاوي",
            styleArabic = "مرتّل • خاشع",
            everyAyahFolder = "Minshawy_Murattal_128kbps",
            bitrateLabel = "128 kbps",
            noteArabic = "إيقاع متّزن مثالي للمراجعة والمدود."
        ),
        ReciterProfile(
            id = "muaiqly",
            nameArabic = "ماهر المعيقلي",
            styleArabic = "مرتّل • حدر/تدوير",
            everyAyahFolder = "MaherAlMuaiqly128kbps",
            bitrateLabel = "128 kbps",
            noteArabic = "تلاوة متدفّقة مناسبة للتدريب على الحدر."
        ),
        ReciterProfile(
            id = "abdul_basit",
            nameArabic = "عبد الباسط عبد الصمد",
            styleArabic = "مجوّد • تحقيق",
            everyAyahFolder = "Abdul_Basit_Mujawwad_128kbps",
            bitrateLabel = "128 kbps",
            noteArabic = "تجويد متقن لإظهار المدود والقلقلة والغنة."
        ),
        ReciterProfile(
            id = "mossad",
            nameArabic = "عبد الرحمن مسعد",
            styleArabic = "مرتّل • حزمة محلية",
            everyAyahFolder = null,
            bitrateLabel = "MP3 محلي",
            noteArabic = "استورد ملفات التلاوة المحلية (MP3) للتشغيل أوفلاين بالكامل."
        )
    )

    fun findById(id: String): ReciterProfile =
        ALL_RECITERS.firstOrNull { it.id == id } ?: ALL_RECITERS.first()
}
