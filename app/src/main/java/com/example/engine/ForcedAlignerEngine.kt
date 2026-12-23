package com.example.engine

import com.example.data.local.AyahEntity
import kotlin.math.max
import kotlin.math.min

enum class CharGradeStatus {
    CORRECT,       // أخضر: حرف وحركة صحيحان
    SUBSTITUTED,   // أحمر: إبدال حرف بآخر
    HARAKA_ERROR,  // وردي: خطأ في الحركة / الشدة / التنوين
    MISSING,       // كهرماني: حرف ناقص / محذوف
    EXTRA          // بنفسجي: حرف زائد
}

data class CharAlignment(
    val expectedDisplay: String,
    val expectedBase: Char?,
    val spokenDisplay: String?,
    val spokenBase: Char?,
    val status: CharGradeStatus,
    val startMs: Long,
    val endMs: Long,
    val noteArabic: String? = null,
    val isHighRiskMakhraj: Boolean = false
)

enum class WordGradeStatus {
    PENDING,
    CORRECT,
    HAS_ERROR,
    SKIPPED,
    EXTRA
}

data class WordAlignment(
    val wordIndex: Int,
    val expectedWord: String,
    val spokenWord: String?,
    val status: WordGradeStatus,
    val chars: List<CharAlignment>,
    val startMs: Long,
    val endMs: Long,
    val isUthmaniEquivalent: Boolean = false
)

data class ErrorSummaryItem(
    val wordIndex: Int,
    val wordText: String,
    val status: CharGradeStatus,
    val pairLabel: String?,
    val explanationArabic: String,
    val timeMs: Long
)

data class SurahJumpSuggestion(
    val surahNumber: Int,
    val ayahNumber: Int,
    val matchedText: String,
    val confidence: Float
)

data class TajweedAuxiliaryMetrics(
    val maddRatio: Float = 0f,
    val maddTargetBeats: Int = 2,
    val maddFeedbackArabic: String = "لم يُقَس مد بعد",
    val ghunnahAvgDb: Float = -60f,
    val ghunnahBandRatio: Float = 0f,
    val qalqalahBurstDetected: Boolean = false,
    val qalqalahPeakDb: Float = -60f,
    val diagnosticDisclaimer: String = "مؤشر تشخيصي مساعد بالتحليل الطيفي وليس إجازة شرعية"
)

sealed class AlignmentResult {
    /** Strictly returned whenever VAD reports silence/breath or transcript is blank. */
    data class BlockedSilence(val reasonArabic: String) : AlignmentResult()

    /** Complete alignment result separating Primary Lahn Jali score from Auxiliary DSP Tajweed. */
    data class Evaluated(
        val words: List<WordAlignment>,
        val rollingCursorWordIndex: Int,
        val primaryAccuracyPercent: Int,
        val letterErrorsCount: Int,
        val harakatErrorsCount: Int,
        val missingCount: Int,
        val extraCount: Int,
        val skippedWordsCount: Int,
        val errorDetails: List<ErrorSummaryItem>,
        val backtrackDetected: Boolean,
        val jumpSuggestion: SurahJumpSuggestion? = null,
        val auxiliaryTajweed: TajweedAuxiliaryMetrics = TajweedAuxiliaryMetrics(),
        val totalDurationMs: Long = 0L
    ) : AlignmentResult()
}

/**
 * Character- and Harakat-level CTC/Needleman-Wunsch Forced Aligner with smart Uthmani matching,
 * Makharij confusion diagnosis, strict silence gating, rolling cursor tracking, backtrack
 * detection, and cross-Surah/Ayah jump lookup.
 */
object ForcedAlignerEngine {

    /**
     * Evaluates recited text against expected Uthmani ayah text.
     * STRICT RULE: if [isSpeechActive] is false or [recitedText] is blank, returns [AlignmentResult.BlockedSilence]
     * and never awards correctness or advances cursor.
     */
    fun alignAyah(
        expectedUthmaniText: String,
        recitedText: String,
        isSpeechActive: Boolean,
        speechDurationMs: Long = 0L,
        previousCursorIndex: Int = 0,
        allLocalAyahs: List<AyahEntity> = emptyList(),
        currentSurahNumber: Int = 1,
        currentAyahNumber: Int = 1,
        auxiliaryTajweed: TajweedAuxiliaryMetrics = TajweedAuxiliaryMetrics()
    ): AlignmentResult {
        if (!isSpeechActive) {
            return AlignmentResult.BlockedSilence("تم رصد صمت أو تنفس — لن يتم التقييم أو الانتقال تلقائياً.")
        }
        val cleanRecited = recitedText.trim()
        if (cleanRecited.isEmpty()) {
            return AlignmentResult.BlockedSilence("لا يوجد تطابق صوتي فعلي للنطق بعد.")
        }

        val expectedWords = ArabicPhoneticNormalizer.splitWords(expectedUthmaniText)
        val spokenWords = ArabicPhoneticNormalizer.splitWords(cleanRecited)

        if (expectedWords.isEmpty()) {
            return AlignmentResult.BlockedSilence("النص القرآني المرجعي غير محمّل بعد لهذه الآية.")
        }
        if (spokenWords.isEmpty()) {
            return AlignmentResult.BlockedSilence("لا توجد كلمات منطوقة صالحة للمقارنة.")
        }

        // Check Muqatta'at special whole-ayah match (e.g., الم <-> الف لام ميم)
        val firstExpectedKey = ArabicPhoneticNormalizer.stripDiacriticsAndNormalizeWord(expectedWords.first())
        val isSingleMuqattaat = expectedWords.size == 1 && firstExpectedKey in ArabicPhoneticNormalizer.MUQATTAAT_EXPANSIONS

        val alignedWords: List<WordAlignment>
        val durationPerWord = if (speechDurationMs > 0L) max(180L, speechDurationMs / max(1, spokenWords.size)) else 420L

        if (isSingleMuqattaat && ArabicPhoneticNormalizer.areMuqattaatEquivalent(expectedWords.first(), cleanRecited)) {
            val units = ArabicPhoneticNormalizer.tokenizeWord(expectedWords.first())
            val chars = units.mapIndexed { idx, u ->
                CharAlignment(
                    expectedDisplay = u.displayText,
                    expectedBase = u.baseChar,
                    spokenDisplay = u.displayText,
                    spokenBase = u.baseChar,
                    status = CharGradeStatus.CORRECT,
                    startMs = idx * (durationPerWord / max(1, units.size)),
                    endMs = (idx + 1) * (durationPerWord / max(1, units.size))
                )
            }
            alignedWords = listOf(
                WordAlignment(
                    wordIndex = 0,
                    expectedWord = expectedWords.first(),
                    spokenWord = cleanRecited,
                    status = WordGradeStatus.CORRECT,
                    chars = chars,
                    startMs = 0L,
                    endMs = speechDurationMs.coerceAtLeast(durationPerWord),
                    isUthmaniEquivalent = true
                )
            )
        } else {
            alignedWords = alignWordSequences(expectedWords, spokenWords, durationPerWord)
        }

        // Aggregate primary Lahn Jali metrics (strictly letters + harakat, independent of DSP Tajweed)
        val errors = mutableListOf<ErrorSummaryItem>()
        var totalExpectedChars = 0
        var correctChars = 0
        var letterErrors = 0
        var harakatErrors = 0
        var missingChars = 0
        var extraChars = 0
        var skippedWords = 0
        var lastMatchedWordIndex = -1

        for (w in alignedWords) {
            if (w.status == WordGradeStatus.SKIPPED) {
                skippedWords++
                val wordChars = ArabicPhoneticNormalizer.tokenizeWord(w.expectedWord)
                totalExpectedChars += wordChars.size
                missingChars += wordChars.size
                errors.add(
                    ErrorSummaryItem(
                        wordIndex = w.wordIndex,
                        wordText = w.expectedWord,
                        status = CharGradeStatus.MISSING,
                        pairLabel = "تخطّي كلمة",
                        explanationArabic = "تخطّيت الكلمة «${w.expectedWord}».",
                        timeMs = w.startMs
                    )
                )
                continue
            }
            if (w.status == WordGradeStatus.EXTRA) {
                val extraLen = w.chars.size
                extraChars += extraLen
                errors.add(
                    ErrorSummaryItem(
                        wordIndex = w.wordIndex,
                        wordText = w.spokenWord ?: "",
                        status = CharGradeStatus.EXTRA,
                        pairLabel = "كلمة زائدة",
                        explanationArabic = "زيادة الكلمة «${w.spokenWord ?: ""}» ليست في الآية.",
                        timeMs = w.startMs
                    )
                )
                continue
            }

            if (w.wordIndex >= 0 && w.spokenWord != null) {
                lastMatchedWordIndex = max(lastMatchedWordIndex, w.wordIndex)
            }

            for (ch in w.chars) {
                when (ch.status) {
                    CharGradeStatus.CORRECT -> {
                        totalExpectedChars++
                        correctChars++
                    }
                    CharGradeStatus.SUBSTITUTED -> {
                        totalExpectedChars++
                        letterErrors++
                        errors.add(
                            ErrorSummaryItem(
                                wordIndex = w.wordIndex,
                                wordText = w.expectedWord,
                                status = CharGradeStatus.SUBSTITUTED,
                                pairLabel = "${ch.expectedBase ?: ""} ← ${ch.spokenBase ?: ""}",
                                explanationArabic = ch.noteArabic
                                    ?: "إبدال الحرف (${ch.expectedBase}) بالحرف (${ch.spokenBase}).",
                                timeMs = ch.startMs
                            )
                        )
                    }
                    CharGradeStatus.HARAKA_ERROR -> {
                        totalExpectedChars++
                        harakatErrors++
                        errors.add(
                            ErrorSummaryItem(
                                wordIndex = w.wordIndex,
                                wordText = w.expectedWord,
                                status = CharGradeStatus.HARAKA_ERROR,
                                pairLabel = "حركة: ${ch.expectedDisplay}",
                                explanationArabic = ch.noteArabic ?: "اختلاف في حركة الحرف (${ch.expectedDisplay}).",
                                timeMs = ch.startMs
                            )
                        )
                    }
                    CharGradeStatus.MISSING -> {
                        totalExpectedChars++
                        missingChars++
                        errors.add(
                            ErrorSummaryItem(
                                wordIndex = w.wordIndex,
                                wordText = w.expectedWord,
                                status = CharGradeStatus.MISSING,
                                pairLabel = "نقص: ${ch.expectedBase ?: ch.expectedDisplay}",
                                explanationArabic = ch.noteArabic
                                    ?: "حرف ناقص (${ch.expectedDisplay}) في كلمة «${w.expectedWord}».",
                                timeMs = ch.startMs
                            )
                        )
                    }
                    CharGradeStatus.EXTRA -> {
                        extraChars++
                        errors.add(
                            ErrorSummaryItem(
                                wordIndex = w.wordIndex,
                                wordText = w.expectedWord,
                                status = CharGradeStatus.EXTRA,
                                pairLabel = "زيادة: ${ch.spokenBase ?: ch.spokenDisplay ?: ""}",
                                explanationArabic = ch.noteArabic
                                    ?: "حرف زائد (${ch.spokenDisplay}) في كلمة «${w.expectedWord}».",
                                timeMs = ch.startMs
                            )
                        )
                    }
                }
            }
        }

        val denominator = max(1, totalExpectedChars + extraChars)
        val primaryAccuracy = ((correctChars.toFloat() / denominator.toFloat()) * 100f)
            .toInt()
            .coerceIn(0, 100)

        val newCursor = if (lastMatchedWordIndex >= 0) {
            min(expectedWords.lastIndex, lastMatchedWordIndex)
        } else {
            previousCursorIndex
        }

        // Backtrack detection: reader repeated/returned to an earlier word index to correct it
        val backtrackDetected = previousCursorIndex > 0 &&
            spokenWords.size <= 3 &&
            newCursor < previousCursorIndex

        // Cross-Surah/Ayah jump detection when similarity on current ayah is low
        val jumpSuggestion = if (primaryAccuracy < 45 && allLocalAyahs.isNotEmpty()) {
            detectJumpAcrossQuran(
                recitedNormalized = ArabicPhoneticNormalizer.normalizeSkeleton(cleanRecited),
                allLocalAyahs = allLocalAyahs,
                currentSurahNumber = currentSurahNumber,
                currentAyahNumber = currentAyahNumber
            )
        } else {
            null
        }

        val totalMs = if (speechDurationMs > 0L) speechDurationMs else spokenWords.size * durationPerWord

        return AlignmentResult.Evaluated(
            words = alignedWords,
            rollingCursorWordIndex = newCursor,
            primaryAccuracyPercent = primaryAccuracy,
            letterErrorsCount = letterErrors,
            harakatErrorsCount = harakatErrors,
            missingCount = missingChars,
            extraCount = extraChars,
            skippedWordsCount = skippedWords,
            errorDetails = errors,
            backtrackDetected = backtrackDetected,
            jumpSuggestion = jumpSuggestion,
            auxiliaryTajweed = auxiliaryTajweed,
            totalDurationMs = totalMs
        )
    }

    private fun alignWordSequences(
        expectedWords: List<String>,
        spokenWords: List<String>,
        durationPerWordMs: Long
    ): List<WordAlignment> {
        val n = expectedWords.size
        val m = spokenWords.size

        // Prefix/partial alignment friendly DP: compute full alignment matrix
        val dp = Array(n + 1) { IntArray(m + 1) }
        for (i in 1..n) dp[i][0] = i * 4
        for (j in 1..m) dp[0][j] = j * 4

        val expKeys = expectedWords.map { ArabicPhoneticNormalizer.canonicalUthmaniKey(it) }
        val spkKeys = spokenWords.map { ArabicPhoneticNormalizer.canonicalUthmaniKey(it) }

        for (i in 1..n) {
            for (j in 1..m) {
                val wordCost = if (expKeys[i - 1] == spkKeys[j - 1]) {
                    0
                } else {
                    val dist = normalizedCharDistance(expKeys[i - 1], spkKeys[j - 1])
                    min(5, dist)
                }
                dp[i][j] = minOf(
                    dp[i - 1][j - 1] + wordCost,
                    dp[i - 1][j] + 4,
                    dp[i][j - 1] + 4
                )
            }
        }

        // Backtrack
        var i = n
        var j = m
        val reversed = mutableListOf<WordAlignment>()

        while (i > 0 || j > 0) {
            val startMs = max(0, j - 1) * durationPerWordMs
            val endMs = startMs + durationPerWordMs
            if (i > 0 && j > 0) {
                val wordCost = if (expKeys[i - 1] == spkKeys[j - 1]) {
                    0
                } else {
                    min(5, normalizedCharDistance(expKeys[i - 1], spkKeys[j - 1]))
                }
                if (dp[i][j] == dp[i - 1][j - 1] + wordCost) {
                    reversed.add(
                        alignSingleWord(
                            wordIndex = i - 1,
                            expectedWord = expectedWords[i - 1],
                            spokenWord = spokenWords[j - 1],
                            startMs = startMs,
                            endMs = endMs
                        )
                    )
                    i--
                    j--
                    continue
                }
            }
            if (i > 0 && dp[i][j] == dp[i - 1][j] + 4) {
                val expChars = ArabicPhoneticNormalizer.tokenizeWord(expectedWords[i - 1])
                val isTrailingPending = j == m && m < n
                val status = if (isTrailingPending) WordGradeStatus.PENDING else WordGradeStatus.SKIPPED
                reversed.add(
                    WordAlignment(
                        wordIndex = i - 1,
                        expectedWord = expectedWords[i - 1],
                        spokenWord = null,
                        status = status,
                        chars = expChars.map {
                            CharAlignment(
                                expectedDisplay = it.displayText,
                                expectedBase = it.baseChar,
                                spokenDisplay = null,
                                spokenBase = null,
                                status = if (isTrailingPending) CharGradeStatus.CORRECT else CharGradeStatus.MISSING,
                                startMs = startMs,
                                endMs = endMs,
                                noteArabic = if (isTrailingPending) null else "حرف ضمن كلمة متخطاة"
                            )
                        },
                        startMs = startMs,
                        endMs = endMs
                    )
                )
                i--
            } else if (j > 0) {
                val spkChars = ArabicPhoneticNormalizer.tokenizeWord(spokenWords[j - 1])
                reversed.add(
                    WordAlignment(
                        wordIndex = -1,
                        expectedWord = "",
                        spokenWord = spokenWords[j - 1],
                        status = WordGradeStatus.EXTRA,
                        chars = spkChars.map {
                            CharAlignment(
                                expectedDisplay = it.displayText,
                                expectedBase = null,
                                spokenDisplay = it.displayText,
                                spokenBase = it.baseChar,
                                status = CharGradeStatus.EXTRA,
                                startMs = startMs,
                                endMs = endMs,
                                noteArabic = "حرف ضمن كلمة زائدة «${spokenWords[j - 1]}»"
                            )
                        },
                        startMs = startMs,
                        endMs = endMs
                    )
                )
                j--
            }
        }

        // Convert trailing skipped words before first spoken word? No, only trailing unread words after last matched spoken word!
        val ordered = reversed.reversed().toMutableList()
        var lastSpokenPos = -1
        for (idx in ordered.indices) {
            if (ordered[idx].spokenWord != null) lastSpokenPos = idx
        }
        if (lastSpokenPos >= 0 && lastSpokenPos < ordered.lastIndex && spokenWords.size < expectedWords.size) {
            for (idx in (lastSpokenPos + 1)..ordered.lastIndex) {
                if (ordered[idx].spokenWord == null) {
                    ordered[idx] = ordered[idx].copy(status = WordGradeStatus.PENDING)
                }
            }
        }
        return ordered
    }

    /**
     * Performs character + haraka forced alignment for a single word pair.
     * Smartly recognizes Uthmani orthographic equivalents (e.g., ٱلرَّحْمَٰنِ == الرحمن,
     * ٱلصَّلَوٰةِ == الصلاة, ٱلْعَٰلَمِينَ == العالمين) without false errors.
     */
    fun alignSingleWord(
        wordIndex: Int,
        expectedWord: String,
        spokenWord: String,
        startMs: Long = 0L,
        endMs: Long = 420L
    ): WordAlignment {
        val expKey = ArabicPhoneticNormalizer.canonicalUthmaniKey(expectedWord)
        val spkKey = ArabicPhoneticNormalizer.canonicalUthmaniKey(spokenWord)
        val expHasHarakat = ArabicPhoneticNormalizer.hasExplicitHarakat(expectedWord)
        val spkHasHarakat = ArabicPhoneticNormalizer.hasExplicitHarakat(spokenWord)
        val checkHarakat = expHasHarakat && spkHasHarakat

        val expUnits = ArabicPhoneticNormalizer.tokenizeWord(expectedWord)
        val spkUnits = ArabicPhoneticNormalizer.tokenizeWord(spokenWord)

        // Exact smart Uthmani skeleton match
        if (expKey == spkKey) {
            val isExactRaw = ArabicPhoneticNormalizer.stripDiacriticsAndNormalizeWord(expectedWord) ==
                ArabicPhoneticNormalizer.stripDiacriticsAndNormalizeWord(spokenWord)

            if (!checkHarakat) {
                val dur = max(1L, (endMs - startMs) / max(1, expUnits.size))
                return WordAlignment(
                    wordIndex = wordIndex,
                    expectedWord = expectedWord,
                    spokenWord = spokenWord,
                    status = WordGradeStatus.CORRECT,
                    chars = expUnits.mapIndexed { idx, u ->
                        CharAlignment(
                            expectedDisplay = u.displayText,
                            expectedBase = u.baseChar,
                            spokenDisplay = u.displayText,
                            spokenBase = u.baseChar,
                            status = CharGradeStatus.CORRECT,
                            startMs = startMs + idx * dur,
                            endMs = startMs + (idx + 1) * dur
                        )
                    },
                    startMs = startMs,
                    endMs = endMs,
                    isUthmaniEquivalent = !isExactRaw
                )
            }
            // Skeleton matches AND spoken carries explicit harakat -> verify harakat strictly!
            if (expUnits.size == spkUnits.size) {
                val dur = max(1L, (endMs - startMs) / max(1, expUnits.size))
                var anyError = false
                val charAlignments = expUnits.mapIndexed { idx, e ->
                    val s = spkUnits[idx]
                    val harakaIssue = detectHarakaMismatch(e, s)
                    if (harakaIssue != null) {
                        anyError = true
                        CharAlignment(
                            expectedDisplay = e.displayText,
                            expectedBase = e.baseChar,
                            spokenDisplay = s.displayText,
                            spokenBase = s.baseChar,
                            status = CharGradeStatus.HARAKA_ERROR,
                            startMs = startMs + idx * dur,
                            endMs = startMs + (idx + 1) * dur,
                            noteArabic = harakaIssue
                        )
                    } else {
                        CharAlignment(
                            expectedDisplay = e.displayText,
                            expectedBase = e.baseChar,
                            spokenDisplay = s.displayText,
                            spokenBase = s.baseChar,
                            status = CharGradeStatus.CORRECT,
                            startMs = startMs + idx * dur,
                            endMs = startMs + (idx + 1) * dur
                        )
                    }
                }
                return WordAlignment(
                    wordIndex = wordIndex,
                    expectedWord = expectedWord,
                    spokenWord = spokenWord,
                    status = if (anyError) WordGradeStatus.HAS_ERROR else WordGradeStatus.CORRECT,
                    chars = charAlignments,
                    startMs = startMs,
                    endMs = endMs,
                    isUthmaniEquivalent = !isExactRaw
                )
            }
        }

        // Character-level Needleman-Wunsch alignment handling Uthmani dagger alif seamlessly
        val n = expUnits.size
        val m = spkUnits.size
        val dp = Array(n + 1) { IntArray(m + 1) }
        for (i in 1..n) dp[i][0] = i * 2
        for (j in 1..m) dp[0][j] = j * 2

        for (i in 1..n) {
            for (j in 1..m) {
                val e = expUnits[i - 1]
                val s = spkUnits[j - 1]
                val subCost = if (ArabicPhoneticNormalizer.areUthmaniCharsEquivalent(e, s)) {
                    0
                } else {
                    MakharijConfusionMatrix.substitutionPenalty(e.baseChar, s.baseChar)
                }
                dp[i][j] = minOf(
                    dp[i - 1][j - 1] + subCost,
                    dp[i - 1][j] + 2,
                    dp[i][j - 1] + 2
                )
            }
        }

        val alignedReversed = mutableListOf<CharAlignment>()
        var i = n
        var j = m
        val stepCount = max(1, max(n, m))
        val charDur = max(1L, (endMs - startMs) / stepCount)
        var stepIdx = stepCount

        while (i > 0 || j > 0) {
            stepIdx = max(0, stepIdx - 1)
            val cStart = startMs + stepIdx * charDur
            val cEnd = cStart + charDur

            if (i > 0 && j > 0) {
                val e = expUnits[i - 1]
                val s = spkUnits[j - 1]
                val equivalent = ArabicPhoneticNormalizer.areUthmaniCharsEquivalent(e, s)
                val subCost = if (equivalent) 0 else MakharijConfusionMatrix.substitutionPenalty(e.baseChar, s.baseChar)

                if (dp[i][j] == dp[i - 1][j - 1] + subCost) {
                    if (equivalent) {
                        val harakaErr = if (checkHarakat) detectHarakaMismatch(e, s) else null
                        if (harakaErr != null) {
                            alignedReversed.add(
                                CharAlignment(
                                    expectedDisplay = e.displayText,
                                    expectedBase = e.baseChar,
                                    spokenDisplay = s.displayText,
                                    spokenBase = s.baseChar,
                                    status = CharGradeStatus.HARAKA_ERROR,
                                    startMs = cStart,
                                    endMs = cEnd,
                                    noteArabic = harakaErr
                                )
                            )
                        } else {
                            alignedReversed.add(
                                CharAlignment(
                                    expectedDisplay = e.displayText,
                                    expectedBase = e.baseChar,
                                    spokenDisplay = s.displayText,
                                    spokenBase = s.baseChar,
                                    status = CharGradeStatus.CORRECT,
                                    startMs = cStart,
                                    endMs = cEnd
                                )
                            )
                        }
                    } else {
                        val diag = MakharijConfusionMatrix.diagnose(e.baseChar, s.baseChar)
                        alignedReversed.add(
                            CharAlignment(
                                expectedDisplay = e.displayText,
                                expectedBase = e.baseChar,
                                spokenDisplay = s.displayText,
                                spokenBase = s.baseChar,
                                status = CharGradeStatus.SUBSTITUTED,
                                startMs = cStart,
                                endMs = cEnd,
                                noteArabic = diag.explanationArabic,
                                isHighRiskMakhraj = diag.isHighRiskMakhraj
                            )
                        )
                    }
                    i--
                    j--
                    continue
                }
            }

            if (i > 0 && dp[i][j] == dp[i - 1][j] + 2) {
                val e = expUnits[i - 1]
                alignedReversed.add(
                    CharAlignment(
                        expectedDisplay = e.displayText,
                        expectedBase = e.baseChar,
                        spokenDisplay = null,
                        spokenBase = null,
                        status = CharGradeStatus.MISSING,
                        startMs = cStart,
                        endMs = cEnd,
                        noteArabic = "حرف ناقص (${e.displayText}) في «$expectedWord»."
                    )
                )
                i--
            } else if (j > 0) {
                val s = spkUnits[j - 1]
                // Check if this extra alif is actually the spoken form of a dagger alif on the preceding expected letter!
                val isDaggerAlifMatch = s.baseChar == 'ا' && i > 0 &&
                    ArabicPhoneticNormalizer.containsDaggerAlif(expUnits[i - 1].displayText)
                if (isDaggerAlifMatch) {
                    j--
                    continue
                }
                alignedReversed.add(
                    CharAlignment(
                        expectedDisplay = s.displayText,
                        expectedBase = null,
                        spokenDisplay = s.displayText,
                        spokenBase = s.baseChar,
                        status = CharGradeStatus.EXTRA,
                        startMs = cStart,
                        endMs = cEnd,
                        noteArabic = "حرف زائد (${s.displayText}) ليس في «$expectedWord»."
                    )
                )
                j--
            }
        }

        val finalChars = alignedReversed.reversed()
        val hasError = finalChars.any { it.status != CharGradeStatus.CORRECT }
        return WordAlignment(
            wordIndex = wordIndex,
            expectedWord = expectedWord,
            spokenWord = spokenWord,
            status = if (hasError) WordGradeStatus.HAS_ERROR else WordGradeStatus.CORRECT,
            chars = finalChars,
            startMs = startMs,
            endMs = endMs
        )
    }

    private fun detectHarakaMismatch(expected: PhoneticChar, spoken: PhoneticChar): String? {
        if (expected.hasShadda && !spoken.hasShadda) {
            return "إهمال الشدّة (التضعيف) على حرف (${expected.baseChar})."
        }
        if (!expected.hasShadda && spoken.hasShadda) {
            return "شدّة (تضعيف) زائدة على حرف (${expected.baseChar})."
        }
        if (expected.haraka == spoken.haraka) return null
        if (expected.haraka == HarakaType.NONE || spoken.haraka == HarakaType.NONE) {
            if (expected.isLongVowel || spoken.isLongVowel) return null
            if (expected.haraka == HarakaType.SUKUN && spoken.haraka == HarakaType.NONE) return null
            if (expected.haraka == HarakaType.NONE && spoken.haraka == HarakaType.SUKUN) return null
        }
        return "خطأ حركة/إعراب على (${expected.baseChar}): المطلوب ${expected.haraka.arabicName} (${expected.haraka.irabRoleArabic})، والمنطوق ${spoken.haraka.arabicName} (${spoken.haraka.irabRoleArabic})."
    }

    private fun normalizedCharDistance(a: String, b: String): Int {
        val n = a.length
        val m = b.length
        if (n == 0) return m
        if (m == 0) return n
        val dp = IntArray(m + 1) { it }
        for (i in 1..n) {
            var prev = dp[0]
            dp[0] = i
            for (j in 1..m) {
                val temp = dp[j]
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                dp[j] = minOf(dp[j] + 1, dp[j - 1] + 1, prev + cost)
                prev = temp
            }
        }
        return dp[m]
    }

    /**
     * Scans locally cached Surahs/Ayahs to detect if the reciter jumped to a different Ayah or Surah.
     */
    fun detectJumpAcrossQuran(
        recitedNormalized: String,
        allLocalAyahs: List<AyahEntity>,
        currentSurahNumber: Int,
        currentAyahNumber: Int
    ): SurahJumpSuggestion? {
        val queryTokens = recitedNormalized.split(" ").filter { it.length >= 2 }.toSet()
        if (queryTokens.size < 2) return null

        var bestScore = 0f
        var bestAyah: AyahEntity? = null

        for (ayah in allLocalAyahs) {
            if (ayah.surahNumber == currentSurahNumber && ayah.ayahNumber == currentAyahNumber) continue
            val targetTokens = ayah.textNormalized.split(" ").filter { it.length >= 2 }.toSet()
            if (targetTokens.isEmpty()) continue
            val intersection = queryTokens.count { q -> targetTokens.any { t -> t == q } }
            val score = intersection.toFloat() / min(queryTokens.size, targetTokens.size).toFloat()
            if (score > bestScore && score >= 0.65f) {
                bestScore = score
                bestAyah = ayah
            }
        }

        return bestAyah?.let {
            SurahJumpSuggestion(
                surahNumber = it.surahNumber,
                ayahNumber = it.ayahNumber,
                matchedText = it.textUthmani,
                confidence = bestScore
            )
        }
    }

    /**
     * Tarteel-style low-latency rolling cursor matcher supporting live partial-word prefixes
     * (e.g., typing or speaking the first 1-2 letters of a word immediately snaps the cursor).
     */
    fun computeResponsiveCursor(
        expectedUthmaniText: String,
        partialSpokenText: String
    ): Int {
        val expWords = ArabicPhoneticNormalizer.splitWords(expectedUthmaniText)
        val spkWords = ArabicPhoneticNormalizer.splitWords(partialSpokenText)
        if (expWords.isEmpty() || spkWords.isEmpty()) return 0

        val expKeys = expWords.map { ArabicPhoneticNormalizer.canonicalUthmaniKey(it) }
        val spkKeys = spkWords.map { ArabicPhoneticNormalizer.canonicalUthmaniKey(it) }

        var expIdx = 0
        for (sIdx in spkKeys.indices) {
            val spk = spkKeys[sIdx]
            if (expIdx >= expKeys.size) break
            val isLastWord = sIdx == spkKeys.lastIndex
            // Look ahead up to 2 words for skipped words or fast Hadr reading
            val windowEnd = min(expKeys.size, expIdx + 3)
            var matchedAt = -1
            for (cand in expIdx until windowEnd) {
                val target = expKeys[cand]
                val exactMatch = target == spk
                val prefixMatch = isLastWord && spk.isNotEmpty() && target.startsWith(spk)
                val closeDist = !isLastWord && spk.length >= 2 && normalizedCharDistance(target, spk) <= 1
                if (exactMatch || prefixMatch || closeDist) {
                    matchedAt = cand
                    break
                }
            }
            if (matchedAt >= 0) {
                expIdx = if (isLastWord) matchedAt else matchedAt + 1
            }
        }
        return expIdx.coerceIn(0, expWords.lastIndex)
    }
}
