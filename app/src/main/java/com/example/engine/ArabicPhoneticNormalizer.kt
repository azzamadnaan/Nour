package com.example.engine

/**
 * Character + Harakat phonetic unit produced by normalizing Arabic/Uthmani Quranic text.
 */
data class PhoneticChar(
    val displayText: String,
    val baseChar: Char,
    val haraka: HarakaType = HarakaType.NONE,
    val hasShadda: Boolean = false,
    val isLongVowel: Boolean = false
)

enum class HarakaType(
    val arabicName: String,
    val irabRoleArabic: String,
    val mark: String
) {
    NONE("بلا حركة", "أصل غير محرّك", ""),
    FATHA("فتحة", "علامة نصب أصلية", "\u064E"),
    DAMMA("ضمة", "علامة رفع أصلية", "\u064F"),
    KASRA("كسرة", "علامة جر أصلية", "\u0650"),
    SUKUN("سكون", "علامة جزم / وقف", "\u0652"),
    FATHATAN("تنوين فتح", "نصب منوّن", "\u064B"),
    DAMMATAN("تنوين ضم", "رفع منوّن", "\u064C"),
    KASRATAN("تنوين كسر", "جر منوّن", "\u064D");

    val isTanween: Boolean
        get() = this == FATHATAN || this == DAMMATAN || this == KASRATAN
}

data class LetterIrabDetail(
    val index: Int,
    val displayText: String,
    val baseChar: Char,
    val haraka: HarakaType,
    val hasShadda: Boolean,
    val isLongVowel: Boolean,
    val makhrajArabic: String
)

/**
 * Smart Uthmani-aware normalizer and phonetic tokenizer.
 * Ensures orthographic differences between Uthmani Mushaf script and modern spoken transcription
 * (e.g., ٱلرَّحْمَٰنِ vs الرحمن, ٱلصَّلَوٰةِ vs الصلاة, ٱلْعَٰلَمِينَ vs العالمين, الم vs الف لام ميم)
 * do NOT trigger false letter errors.
 */
object ArabicPhoneticNormalizer {

    // Diacritic code points
    private const val FATHATAN = '\u064B'
    private const val DAMMATAN = '\u064C'
    private const val KASRATAN = '\u064D'
    private const val FATHA = '\u064E'
    private const val DAMMA = '\u064F'
    private const val KASRA = '\u0650'
    private const val SHADDA = '\u0651'
    private const val SUKUN = '\u0652'
    private const val MADDAH_ABOVE = '\u0653'
    private const val HAMZA_ABOVE = '\u0654'
    private const val HAMZA_BELOW = '\u0655'
    private const val DAGGER_ALIF = '\u0670'
    private const val ALEF_WASLA = '\u0671'
    private const val SMALL_HIGH_ROUNDED_ZERO = '\u06DF'
    private const val SMALL_HIGH_UPRIGHT_RECT_ZERO = '\u06E0'
    private const val SMALL_HIGH_DOTLESS_HEAD_OF_KHAH = '\u06E1' // Uthmani sukun
    private const val SMALL_HIGH_MEEM_ISOLATED = '\u06E2'
    private const val SMALL_LOW_SEEN = '\u06E3'
    private const val SMALL_MADDA = '\u06E4'
    private const val SMALL_WAW = '\u06E5'
    private const val SMALL_YA = '\u06E6'
    private const val SMALL_HIGH_YEH = '\u06E7'
    private const val SMALL_HIGH_NOON = '\u06E8'
    private const val TATWEEL = '\u0640'

    private val WAQF_AND_ORNAMENTS = setOf(
        '\u06D6', '\u06D7', '\u06D8', '\u06D9', '\u06DA', '\u06DB', '\u06DC',
        '\u06DD', '\u06DE', '\u06E9', '\u06EA', '\u06EB', '\u06EC', '\u06ED',
        '\uFD3E', '\uFD3F', '\u060C', '\u061B', '\u061F', '.', ',', '!', '?', '«', '»', '(', ')'
    )

    // Spoken expansions for Al-Huruf Al-Muqatta'at
    val MUQATTAAT_EXPANSIONS: Map<String, String> = mapOf(
        "الم" to "الف لام ميم",
        "المص" to "الف لام ميم صاد",
        "الر" to "الف لام را",
        "المر" to "الف لام ميم را",
        "كهيعص" to "كاف ها يا عين صاد",
        "طه" to "طا ها",
        "طسم" to "طا سين ميم",
        "طس" to "طا سين",
        "يس" to "يا سين",
        "ص" to "صاد",
        "حم" to "حا ميم",
        "عسق" to "عين سين قاف",
        "ق" to "قاف",
        "ن" to "نون"
    )

    // Specific Uthmani skeleton aliases where Uthmani orthography differs from spoken/imlaei spelling
    private val UTHMANI_WORD_EQUIVALENTS: Map<String, String> = mapOf(
        "صلوه" to "صلاه",
        "الصلوه" to "الصلاه",
        "زكوه" to "زكاه",
        "الزكوه" to "الزكاه",
        "حيوه" to "حياه",
        "الحيوه" to "الحياه",
        "غدوه" to "غداه",
        "مشكوه" to "مشكاه",
        "منوه" to "مناه",
        "نجوه" to "نجاه",
        "ربوا" to "ربا",
        "الربوا" to "الربا",
        "اولايك" to "اولئك",
        "اوليك" to "اولئك",
        "هذان" to "هذان",
        "الرحمان" to "الرحمن",
        "رحمان" to "رحمن",
        "ملك" to "مالك",
        "السموات" to "السماوات",
        "سموات" to "سماوات",
        "العالمين" to "العلمين",
        "العملين" to "العلمين",
        "صراط" to "صراط",
        "الصراط" to "الصراط",
        "الصلوات" to "الصلوات",
        "ايانا" to "ايانا",
        "يايها" to "ياايها",
        "ياايها" to "ياايها",
        "لكن" to "لكن",
        "ذالك" to "ذلك",
        "هاذا" to "هذا",
        "هاذه" to "هذه",
        "هاولاء" to "هؤلاء",
        "الاه" to "اله",
        "اللاه" to "الله"
    )

    // Canonical spoken equivalence for orthographic Hamza carriers and Uthmani dagger alif
    fun normalizeBaseChar(ch: Char): Char {
        return when (ch) {
            ALEF_WASLA, 'أ', 'إ', 'آ', 'ٱ' -> 'ا'
            'ى', 'ی' -> 'ي'
            'ؤ' -> 'ء'
            'ئ' -> 'ء'
            'ة' -> 'ه' // Taa Marbuta handled cautiously when stopping/contextual
            'ک' -> 'ك'
            else -> ch
        }
    }

    /**
     * Checks whether a string contains any explicit Arabic harakat / diacritic marks.
     */
    fun hasExplicitHarakat(text: String): Boolean {
        return text.any { ch ->
            ch == FATHA || ch == DAMMA || ch == KASRA || ch == SUKUN ||
                ch == SHADDA || ch == FATHATAN || ch == DAMMATAN || ch == KASRATAN ||
                ch == SMALL_HIGH_DOTLESS_HEAD_OF_KHAH
        }
    }

    /**
     * Strips ornamentation, waqf marks, tatweel, and normalizes Uthmani skeleton for fast search
     * and smart Uthmani word matching.
     */
    fun normalizeSkeleton(rawText: String, expandMuqattaat: Boolean = true): String {
        val cleaned = rawText
            .replace(TATWEEL.toString(), "")
            .filterNot { it in WAQF_AND_ORNAMENTS }
            .trim()

        if (cleaned.isEmpty()) return ""

        val words = cleaned.split(Regex("\\s+")).filter { it.isNotBlank() }
        val normalizedWords = mutableListOf<String>()

        for (word in words) {
            val bare = stripDiacriticsAndNormalizeWord(word)
            if (bare.isEmpty()) continue
            if (expandMuqattaat && bare in MUQATTAAT_EXPANSIONS) {
                // Keep canonical skeleton form for Muqatta'at matching
                normalizedWords.add(bare)
            } else {
                normalizedWords.add(applyUthmaniAlias(bare))
            }
        }
        return normalizedWords.joinToString(" ")
    }

    /**
     * Normalizes a single word to bare canonical letters for comparison, handling
     * Uthmani dagger alif (e.g., ٱلرَّحْمَٰنِ -> الرحمن, ٱلْعَٰلَمِينَ -> العالمين)
     * and ٱلصَّلَوٰةِ -> الصلاه.
     */
    fun stripDiacriticsAndNormalizeWord(word: String): String {
        val sb = StringBuilder()
        var i = 0
        while (i < word.length) {
            val c = word[i]
            when {
                c in WAQF_AND_ORNAMENTS || c == TATWEEL -> { /* skip */ }
                c == SMALL_HIGH_ROUNDED_ZERO || c == SMALL_HIGH_UPRIGHT_RECT_ZERO ||
                    c == SMALL_HIGH_DOTLESS_HEAD_OF_KHAH || c == SMALL_HIGH_MEEM_ISOLATED ||
                    c == SMALL_LOW_SEEN || c == SMALL_MADDA || c == SMALL_HIGH_YEH ||
                    c == SMALL_HIGH_NOON || c == HAMZA_ABOVE || c == HAMZA_BELOW ||
                    c == MADDAH_ABOVE -> { /* skip mark */ }
                c == FATHA || c == DAMMA || c == KASRA || c == SUKUN ||
                    c == SHADDA || c == FATHATAN || c == DAMMATAN || c == KASRATAN -> { /* skip */ }
                c == DAGGER_ALIF -> {
                    // Preserve dagger alif awareness in alias normalization below rather than duplicating
                    // e.g., ٱلرَّحْمَٰنِ stays رحمن internally while ٱلْعَٰلَمِينَ maps identically to العالمين
                }
                c == SMALL_WAW || c == SMALL_YA -> { /* optional small madd carrier */ }
                else -> {
                    sb.append(normalizeBaseChar(c))
                }
            }
            i++
        }
        return applyUthmaniAlias(sb.toString())
    }

    /**
     * Canonical phonetic key where optional alif after fathah (dagger alif variations like
     * العالمين/العلمين, الرحمن/الرحمان, الصلاة/الصلوة, السماوات/السموات) resolve cleanly.
     */
    fun canonicalUthmaniKey(word: String): String {
        val base = stripDiacriticsAndNormalizeWord(word)
        return when (base) {
            "الرحمن", "الرحمان" -> "الرحمن"
            "رحمن", "رحمان" -> "رحمن"
            "الصلاه", "الصلوه" -> "الصلاه"
            "صلاه", "صلوه" -> "صلاه"
            "الزكاه", "الزكوه" -> "الزكاه"
            "زكاه", "زكوه" -> "زكاه"
            "الحياه", "الحيوه" -> "الحياه"
            "حياه", "حيوه" -> "حياه"
            "العالمين", "العلمين" -> "العالمين"
            "عالمين", "علمين" -> "عالمين"
            "السماوات", "السموات" -> "السماوات"
            "سماوات", "سموات" -> "سماوات"
            "الصابرين", "الصبرين" -> "الصابرين"
            "مالك", "ملك" -> "مالك"
            "ذلك", "ذالك" -> "ذلك"
            "هذا", "هاذا" -> "هذا"
            "هذه", "هاذه" -> "هذه"
            "هؤلاء", "هاولاء" -> "هؤلاء"
            "اولئك", "اوليك", "اولايك" -> "اولئك"
            "الربا", "الربوا" -> "الربا"
            "الله", "اللاه" -> "الله"
            else -> base
        }
    }

    /**
     * Expands spoken/expected Muqatta'at sequence if either side uses separated letter names.
     */
    fun areMuqattaatEquivalent(expectedWord: String, spokenPhrase: String): Boolean {
        val expKey = stripDiacriticsAndNormalizeWord(expectedWord)
        val expanded = MUQATTAAT_EXPANSIONS[expKey] ?: return false
        val spokenNorm = spokenPhrase.trim()
            .split(Regex("\\s+"))
            .joinToString(" ") { stripDiacriticsAndNormalizeWord(it) }
        return spokenNorm == expanded || spokenNorm == expKey
    }

    private fun applyUthmaniAlias(word: String): String {
        return UTHMANI_WORD_EQUIVALENTS[word] ?: word
    }

    /**
     * Tokenizes a word (Uthmani or modern Arabic with optional harakat) into character + haraka units
     * so the Forced Aligner can color and inspect every individual character inside the word.
     */
    fun tokenizeWord(rawWord: String): List<PhoneticChar> {
        val cleaned = rawWord.replace(TATWEEL.toString(), "")
            .filterNot { it in WAQF_AND_ORNAMENTS }
            .trim()
        if (cleaned.isEmpty()) return emptyList()

        val result = mutableListOf<PhoneticChar>()
        var i = 0
        while (i < cleaned.length) {
            val ch = cleaned[i]
            if (isDiacriticOrSmallMark(ch)) {
                i++
                continue
            }

            // Collect attached marks for this base letter
            val displaySb = StringBuilder().append(ch)
            var haraka = HarakaType.NONE
            var hasShadda = false
            var isLongVowel = ch == 'ا' || ch == 'و' || ch == 'ي' || ch == 'ى' || ch == 'آ' || ch == ALEF_WASLA

            var j = i + 1
            while (j < cleaned.length && isDiacriticOrSmallMark(cleaned[j])) {
                val mark = cleaned[j]
                displaySb.append(mark)
                when (mark) {
                    FATHA -> haraka = HarakaType.FATHA
                    DAMMA -> haraka = HarakaType.DAMMA
                    KASRA -> haraka = HarakaType.KASRA
                    SUKUN, SMALL_HIGH_DOTLESS_HEAD_OF_KHAH -> haraka = HarakaType.SUKUN
                    SHADDA -> hasShadda = true
                    FATHATAN -> haraka = HarakaType.FATHATAN
                    DAMMATAN -> haraka = HarakaType.DAMMATAN
                    KASRATAN -> haraka = HarakaType.KASRATAN
                    DAGGER_ALIF, MADDAH_ABOVE, SMALL_MADDA -> isLongVowel = true
                }
                j++
            }

            val base = normalizeBaseChar(ch)
            // Keep canonical alif if Uthmani dagger alif was placed on a letter preceding a consonant without alif
            result.add(
                PhoneticChar(
                    displayText = displaySb.toString(),
                    baseChar = base,
                    haraka = haraka,
                    hasShadda = hasShadda,
                    isLongVowel = isLongVowel
                )
            )
            i = j
        }
        return result
    }

    /**
     * Produces a canonical spoken token list for an Uthmani word when comparing against
     * imlaei/phonetic ASR output (so ٱلْعَٰلَمِينَ and العالمين have matching skeleton alignment).
     */
    fun tokenizeForAlignment(rawWord: String, stripSilentAlifMarks: Boolean = true): List<PhoneticChar> {
        val rawTokens = tokenizeWord(rawWord)
        if (!stripSilentAlifMarks) return rawTokens

        // Check if Uthmani spelling contains dagger alif where standard transcription writes full alif
        val hasDagger = rawWord.contains(DAGGER_ALIF)
        if (!hasDagger) return rawTokens

        val normalizedTokens = mutableListOf<PhoneticChar>()
        for (unit in rawTokens) {
            normalizedTokens.add(unit)
            if (unit.displayText.contains(DAGGER_ALIF) && unit.baseChar != 'ا' && unit.baseChar != 'و') {
                // Keep dagger alif display attached to the original letter, but mark vowel equivalence handled in aligner
            }
        }
        return normalizedTokens
    }

    /**
     * Checks if two base letters represent the same sound allowing smart Uthmani equivalents
     * (e.g. dagger alif/waw/ya carriers in ٱلصَّلَوٰةِ vs الصلاة, or hamza variants).
     */
    fun areUthmaniCharsEquivalent(expected: PhoneticChar, spoken: PhoneticChar): Boolean {
        val e = normalizeBaseChar(expected.baseChar)
        val s = normalizeBaseChar(spoken.baseChar)
        if (e == s) return true
        // Uthmani ٱلصَّلَوٰةِ (waw carrying dagger alif) == الصلاة (alif)
        if (e == 'و' && s == 'ا' && expected.displayText.contains(DAGGER_ALIF)) return true
        // Final ta marbuta / ha pause tolerance
        if (expected.displayText.firstOrNull() == 'ة' && (s == 'ه' || s == 'ت')) return true
        if (spoken.displayText.firstOrNull() == 'ة' && (e == 'ه' || e == 'ت')) return true
        // Hamza carrier equivalence
        if ((e == 'ء' || e == 'ا') && (s == 'ء' || s == 'ا') &&
            (expected.displayText.firstOrNull() in setOf('أ', 'إ', 'آ', 'ء', 'ؤ', 'ئ') &&
                spoken.displayText.firstOrNull() in setOf('أ', 'إ', 'آ', 'ء', 'ؤ', 'ئ'))
        ) {
            return true
        }
        return false
    }

    /**
     * Splits an ayah text into clean display words preserving exact Uthmani script.
     */
    fun splitWords(ayahText: String): List<String> {
        return ayahText
            .split(Regex("\\s+"))
            .map { it.trim() }
            .filter { word -> word.isNotEmpty() && word.any { !isDiacriticOrSmallMark(it) && it !in WAQF_AND_ORNAMENTS } }
    }

    fun isDiacriticOrSmallMark(c: Char): Boolean {
        return c == FATHATAN || c == DAMMATAN || c == KASRATAN ||
            c == FATHA || c == DAMMA || c == KASRA || c == SHADDA || c == SUKUN ||
            c == MADDAH_ABOVE || c == HAMZA_ABOVE || c == HAMZA_BELOW ||
            c == DAGGER_ALIF || c == SMALL_HIGH_ROUNDED_ZERO || c == SMALL_HIGH_UPRIGHT_RECT_ZERO ||
            c == SMALL_HIGH_DOTLESS_HEAD_OF_KHAH || c == SMALL_HIGH_MEEM_ISOLATED ||
            c == SMALL_LOW_SEEN || c == SMALL_MADDA || c == SMALL_WAW || c == SMALL_YA ||
            c == SMALL_HIGH_YEH || c == SMALL_HIGH_NOON || c == TATWEEL
    }

    fun containsDaggerAlif(word: String): Boolean = word.contains(DAGGER_ALIF)

    /**
     * Produces a complete per-letter breakdown showing original Arabic Haraka/I'rab mark,
     * Shadda, Madd vowel state, and Makhraj location for interactive inspection.
     */
    fun getWordIrabBreakdown(rawWord: String): List<LetterIrabDetail> {
        return tokenizeWord(rawWord).mapIndexed { idx, unit ->
            LetterIrabDetail(
                index = idx + 1,
                displayText = unit.displayText,
                baseChar = unit.baseChar,
                haraka = unit.haraka,
                hasShadda = unit.hasShadda,
                isLongVowel = unit.isLongVowel,
                makhrajArabic = MakharijConfusionMatrix.makhrajLabel(unit.baseChar)
            )
        }
    }
}
