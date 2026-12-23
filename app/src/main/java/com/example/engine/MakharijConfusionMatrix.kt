package com.example.engine

/**
 * Articulatory proximity (مخارج الحروف) confusion matrix focused on critical Quranic Lahn Jali pairs.
 * Provides concise, specific letter-level explanations — never generic praise or filler text.
 */
data class ConfusionDiagnosis(
    val pairKey: String,
    val expectedChar: Char,
    val spokenChar: Char,
    val isHighRiskMakhraj: Boolean,
    val explanationArabic: String
)

object MakharijConfusionMatrix {

    private data class MakhrajRule(
        val a: Char,
        val b: Char,
        val highRisk: Boolean,
        val explanation: String
    )

    private val RULES: List<MakhrajRule> = listOf(
        MakhrajRule(
            'ض', 'د', true,
            "إبدال الضاد (ض) بالدال (د) — الضاد مستعلية مطبقة من حافة اللسان، والدال مرققة من طرفه."
        ),
        MakhrajRule(
            'ص', 'س', true,
            "إبدال الصاد (ص) بالسين (س) — الصاد مفخمة مطبقة، والسين مرققة مستفلة."
        ),
        MakhrajRule(
            'ظ', 'ذ', true,
            "إبدال الظاء (ظ) بالذال (ذ) — الظاء مفخمة مطبقة، والذال مرققة من نفس المخرج اللثوي."
        ),
        MakhrajRule(
            'ظ', 'ز', true,
            "إبدال الظاء (ظ) بالزاي (ز) — الظاء لثوية مفخمة، والزاي أسَلية صفيرية مرققة."
        ),
        MakhrajRule(
            'ذ', 'ز', true,
            "إبدال الذال (ذ) بالزاي (ز) — الذال لثوية (طرف اللسان مع أطراف الثنايا)، والزاي صفيرية."
        ),
        MakhrajRule(
            'ط', 'ت', true,
            "إبدال الطاء (ط) بالتاء (ت) — الطاء مفخمة مطبقة مجهورة، والتاء مرققة مهموسة."
        ),
        MakhrajRule(
            'ط', 'د', true,
            "إبدال الطاء (ط) بالدال (د) — الطاء مفخمة مطبقة، والدال مرققة من طرف اللسان."
        ),
        MakhrajRule(
            'ق', 'ك', true,
            "إبدال القاف (ق) بالكاف (ك) — القاف من أقصى اللسان مفخمة، والكاف أسفلها مرققة."
        ),
        MakhrajRule(
            'ح', 'ه', true,
            "إبدال الحاء (ح) بالهاء (هـ) — الحاء من وسط الحلق، والهاء من أقصى الحلق."
        ),
        MakhrajRule(
            'ع', 'ا', true,
            "إبدال العين (ع) بالهمزة/الألف (أ/ا) — العين من وسط الحلق، والهمزة من أقصى الحلق."
        ),
        MakhrajRule(
            'ع', 'ء', true,
            "إبدال العين (ع) بالهمزة (ء) — العين من وسط الحلق، والهمزة من أقصى الحلق."
        ),
        MakhrajRule(
            'غ', 'خ', true,
            "إبدال الغين (غ) بالخاء (خ) — الغين مجهورة من أدنى الحلق، والخاء مهموسة."
        ),
        MakhrajRule(
            'ض', 'ظ', true,
            "خلط بين الضاد (ض) والظاء (ظ) — الضاد من حافة اللسان، والظاء من طرفه مع الثنايا العليا."
        ),
        MakhrajRule(
            'ث', 'س', false,
            "إبدال الثاء (ث) بالسين (س) — الثاء لثوية بلا صفير، والسين صفيرية."
        ),
        MakhrajRule(
            'ذ', 'د', false,
            "إبدال الذال (ذ) بالدال (د) — الذال رخوة لثوية، والدال شديدة من أصول الثنايا."
        ),
        MakhrajRule(
            'س', 'ش', false,
            "إبدال السين (س) بالشين (ش) — السين صفيرية من طرف اللسان، والشين متفشية من وسطه."
        ),
        MakhrajRule(
            'ق', 'غ', false,
            "إبدال القاف (ق) بالغين (غ) — القاف شديدة من أقصى اللسان، والغين رخوة حلقية."
        ),
        MakhrajRule(
            'ص', 'ض', false,
            "إبدال الصاد (ص) بالضاد (ض) — الصاد مهموسة صفيرية، والضاد مجهورة مستطيلة."
        )
    )

    // Makhraj short labels for crisp display across Inspector & diagnostics
    fun makhrajLabel(ch: Char): String = makhrajOf(normalizeForLookup(ch))

    private fun makhrajOf(ch: Char): String = when (ch) {
        'ا', 'ء', 'أ', 'إ', 'آ', 'ه' -> "أقصى الحلق"
        'ع', 'ح' -> "وسط الحلق"
        'غ', 'خ' -> "أدنى الحلق"
        'ق', 'ك' -> "أقصى اللسان"
        'ج', 'ش', 'ي' -> "وسط اللسان"
        'ض' -> "حافة اللسان"
        'ل', 'ن', 'ر' -> "طرف اللسان"
        'ط', 'د', 'ت' -> "أصول الثنايا العليا"
        'ص', 'ز', 'س' -> "الصفير (أسلية)"
        'ظ', 'ذ', 'ث' -> "اللثوية"
        'ف', 'ب', 'م', 'و' -> "الشفتان"
        else -> "مخرج مختلف"
    }

    fun diagnose(expectedRaw: Char, spokenRaw: Char): ConfusionDiagnosis {
        val e = normalizeForLookup(expectedRaw)
        val s = normalizeForLookup(spokenRaw)
        val matched = RULES.firstOrNull { (it.a == e && it.b == s) || (it.a == s && it.b == e) }
        return if (matched != null) {
            ConfusionDiagnosis(
                pairKey = "${expectedRaw}/${spokenRaw}",
                expectedChar = expectedRaw,
                spokenChar = spokenRaw,
                isHighRiskMakhraj = matched.highRisk,
                explanationArabic = if (matched.a == e) {
                    matched.explanation
                } else {
                    "إبدال الحرف ($expectedRaw) بالحرف ($spokenRaw) — الأول من ${makhrajOf(e)} والثاني من ${makhrajOf(s)}."
                }
            )
        } else {
            ConfusionDiagnosis(
                pairKey = "${expectedRaw}/${spokenRaw}",
                expectedChar = expectedRaw,
                spokenChar = spokenRaw,
                isHighRiskMakhraj = false,
                explanationArabic = "إبدال الحرف ($expectedRaw) بالحرف ($spokenRaw) — (${makhrajOf(e)} ≠ ${makhrajOf(s)})."
            )
        }
    }

    fun substitutionPenalty(expected: Char, spoken: Char): Int {
        val e = normalizeForLookup(expected)
        val s = normalizeForLookup(spoken)
        if (e == s) return 0
        // Slightly lower edit penalty for close-makhraj pairs so aligner pairs them as SUBSTITUTED
        // rather than DELETE + INSERT, surfacing crisp red substitution feedback!
        val isNear = RULES.any { (it.a == e && it.b == s) || (it.a == s && it.b == e) }
        return if (isNear) 2 else 3
    }

    private fun normalizeForLookup(ch: Char): Char {
        return when (ch) {
            'أ', 'إ', 'آ', 'ٱ' -> 'ا'
            'ة' -> 'ه'
            'ى' -> 'ي'
            'ؤ', 'ئ' -> 'ء'
            else -> ch
        }
    }
}
