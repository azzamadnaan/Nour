package com.example

import com.example.audio.PcmRingBuffer
import com.example.audio.RecitationPace
import com.example.audio.TajweedDspAnalyzer
import com.example.audio.VadState
import com.example.audio.VoiceActivityDetector
import com.example.data.local.QuranSeedData
import com.example.engine.AlignmentResult
import com.example.engine.CharGradeStatus
import com.example.engine.ForcedAlignerEngine
import com.example.engine.MakharijConfusionMatrix
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.sin

class ForcedAlignerUnitTest {

    @Test
    fun `detects dad to dal substitution in al-daalleen`() {
        val result = ForcedAlignerEngine.alignAyah(
            expectedUthmaniText = "وَلَا ٱلضَّآلِّينَ",
            recitedText = "ولا الدالين",
            isSpeechActive = true
        )
        assertTrue(result is AlignmentResult.Evaluated)
        val eval = result as AlignmentResult.Evaluated
        assertTrue("Expected letter substitution error for ض→د", eval.letterErrorsCount >= 1)
        assertTrue(eval.primaryAccuracyPercent < 100)
        val subError = eval.errorDetails.firstOrNull {
            it.status == CharGradeStatus.SUBSTITUTED && it.explanationArabic.contains("الضاد")
        }
        assertNotNull("Expected Makhraj explanation mentioning الضاد", subError)
    }

    @Test
    fun `detects sad to seen substitution in al-sirat`() {
        val result = ForcedAlignerEngine.alignAyah(
            expectedUthmaniText = "ٱهْدِنَا ٱلصِّرَٰطَ ٱلْمُسْتَقِيمَ",
            recitedText = "اهدنا السراط المستقيم",
            isSpeechActive = true
        )
        assertTrue(result is AlignmentResult.Evaluated)
        val eval = result as AlignmentResult.Evaluated
        assertTrue("Expected letter substitution error for ص→س", eval.letterErrorsCount >= 1)
        assertTrue(eval.primaryAccuracyPercent < 100)
        val sadSeen = eval.errorDetails.firstOrNull {
            it.status == CharGradeStatus.SUBSTITUTED && it.explanationArabic.contains("الصاد")
        }
        assertNotNull("Expected Makhraj explanation mentioning الصاد", sadSeen)
    }

    @Test
    fun `detects missing ayn in al-alameen vs al-almeen`() {
        val result = ForcedAlignerEngine.alignAyah(
            expectedUthmaniText = "ٱلْحَمْدُ لِلَّهِ رَبِّ ٱلْعَٰلَمِينَ",
            recitedText = "الحمد لله رب الالمين",
            isSpeechActive = true
        )
        assertTrue(result is AlignmentResult.Evaluated)
        val eval = result as AlignmentResult.Evaluated
        assertTrue("Expected missing or substituted error for ع", eval.missingCount + eval.letterErrorsCount >= 1)
        assertTrue(eval.primaryAccuracyPercent < 100)
    }

    @Test
    fun `detects all requested high-risk makharij substitution pairs`() {
        val pairs = listOf(
            'ض' to 'د',
            'ص' to 'س',
            'ظ' to 'ذ',
            'ذ' to 'ز',
            'ط' to 'ت',
            'ق' to 'ك',
            'ح' to 'ه',
            'ع' to 'أ',
            'غ' to 'خ'
        )
        for ((expected, spoken) in pairs) {
            val diag = MakharijConfusionMatrix.diagnose(expected, spoken)
            assertTrue("Expected $expected/$spoken to be high-risk Makhraj", diag.isHighRiskMakhraj)
            assertTrue(diag.explanationArabic.isNotBlank())
        }
    }

    @Test
    fun `smart uthmani matching accepts ar-rahman as-salat al-alameen and muqattaat`() {
        val r1 = ForcedAlignerEngine.alignAyah(
            expectedUthmaniText = "ٱلرَّحْمَٰنِ ٱلرَّحِيمِ",
            recitedText = "الرحمن الرحيم",
            isSpeechActive = true
        ) as AlignmentResult.Evaluated
        assertEquals(100, r1.primaryAccuracyPercent)
        assertEquals(0, r1.letterErrorsCount)

        val r2 = ForcedAlignerEngine.alignAyah(
            expectedUthmaniText = "وَيُقِيمُونَ ٱلصَّلَوٰةَ",
            recitedText = "ويقيمون الصلاة",
            isSpeechActive = true
        ) as AlignmentResult.Evaluated
        assertEquals(100, r2.primaryAccuracyPercent)
        assertEquals(0, r2.letterErrorsCount)

        val r3 = ForcedAlignerEngine.alignAyah(
            expectedUthmaniText = "ٱلْعَٰلَمِينَ",
            recitedText = "العالمين",
            isSpeechActive = true
        ) as AlignmentResult.Evaluated
        assertEquals(100, r3.primaryAccuracyPercent)
        assertEquals(0, r3.letterErrorsCount)

        val r4 = ForcedAlignerEngine.alignAyah(
            expectedUthmaniText = "الٓمٓ",
            recitedText = "الف لام ميم",
            isSpeechActive = true
        ) as AlignmentResult.Evaluated
        assertEquals(100, r4.primaryAccuracyPercent)
    }

    @Test
    fun `detects harakat mismatch when both texts carry diacritics`() {
        val result = ForcedAlignerEngine.alignAyah(
            expectedUthmaniText = "بِسْمِ ٱللَّهِ",
            recitedText = "بَسْمِ اللَّهِ",
            isSpeechActive = true
        ) as AlignmentResult.Evaluated
        assertTrue("Expected haraka error on بَ vs بِ", result.harakatErrorsCount >= 1)
        assertEquals(0, result.letterErrorsCount)
    }

    @Test
    fun `blocks evaluation strictly on silence or blank input`() {
        val silenceRes = ForcedAlignerEngine.alignAyah(
            expectedUthmaniText = "بِسْمِ ٱللَّهِ ٱلرَّحْمَٰنِ ٱلرَّحِيمِ",
            recitedText = "بسم الله الرحمن الرحيم",
            isSpeechActive = false
        )
        assertTrue(silenceRes is AlignmentResult.BlockedSilence)

        val blankRes = ForcedAlignerEngine.alignAyah(
            expectedUthmaniText = "بِسْمِ ٱللَّهِ",
            recitedText = "   ",
            isSpeechActive = true
        )
        assertTrue(blankRes is AlignmentResult.BlockedSilence)
    }

    @Test
    fun `detects backtrack and cross-surah jump`() {
        val backtrack = ForcedAlignerEngine.alignAyah(
            expectedUthmaniText = "بِسْمِ ٱللَّهِ ٱلرَّحْمَٰنِ ٱلرَّحِيمِ",
            recitedText = "بسم",
            isSpeechActive = true,
            previousCursorIndex = 3
        ) as AlignmentResult.Evaluated
        assertTrue(backtrack.backtrackDetected)

        val jump = ForcedAlignerEngine.alignAyah(
            expectedUthmaniText = "بِسْمِ ٱللَّهِ ٱلرَّحْمَٰنِ ٱلرَّحِيمِ",
            recitedText = "قل هو الله احد",
            isSpeechActive = true,
            allLocalAyahs = QuranSeedData.bundledAyahs(),
            currentSurahNumber = 1,
            currentAyahNumber = 1
        ) as AlignmentResult.Evaluated
        assertNotNull(jump.jumpSuggestion)
        assertEquals(112, jump.jumpSuggestion?.surahNumber)
    }

    @Test
    fun `ring buffer keeps latest samples across wraparound`() {
        val rb = PcmRingBuffer(capacitySamples = 8)
        rb.write(floatArrayOf(1f, 2f, 3f, 4f, 5f, 6f))
        rb.write(floatArrayOf(7f, 8f, 9f, 10f))
        val latest = rb.readLatest(4)
        assertEquals(listOf(7f, 8f, 9f, 10f), latest.toList())
    }

    @Test
    fun `vad rejects silence and detects voiced sine wave`() {
        val vad = VoiceActivityDetector(sampleRate = 16_000)
        val silence = FloatArray(512) { 0.0005f }
        val resSilence = vad.analyzeFrame(silence)
        assertFalse(resSilence.isSpeechActive)
        assertEquals(VadState.SILENCE, resSilence.state)

        // Two consecutive voiced 300Hz frames should trigger SPEECH_ACTIVE
        val voice = FloatArray(512) { i -> (0.28 * sin(2.0 * PI * 300.0 * i / 16_000.0)).toFloat() }
        vad.analyzeFrame(voice)
        val resVoice = vad.analyzeFrame(voice)
        assertTrue(resVoice.isSpeechActive)
        assertEquals(VadState.SPEECH_ACTIVE, resVoice.state)
    }

    @Test
    fun `dsp analyzer separates ghunnah 150-450hz band from high frequencies`() {
        val analyzer = TajweedDspAnalyzer(sampleRate = 16_000, fftSize = 1024)
        val ghunnahTone = FloatArray(1024) { i -> (0.3 * sin(2.0 * PI * 260.0 * i / 16_000.0)).toFloat() }
        val highTone = FloatArray(1024) { i -> (0.3 * sin(2.0 * PI * 2200.0 * i / 16_000.0)).toFloat() }

        val snapLow = analyzer.analyzeFrame(ghunnahTone, true, RecitationPace.TADWIR)
        analyzer.reset()
        val snapHigh = analyzer.analyzeFrame(highTone, true, RecitationPace.TADWIR)

        assertTrue(
            "Expected 260Hz Ghunnah tone to dominate 150-450Hz band ratio",
            snapLow.ghunnahBandRatio > 0.7f && snapHigh.ghunnahBandRatio < 0.1f
        )
    }

    @Test
    fun `seed catalog contains exactly 114 surahs`() {
        val surahs = QuranSeedData.allSurahs()
        assertEquals(114, surahs.size)
        assertEquals("الفاتحة", surahs.first().nameArabic)
        assertEquals("الناس", surahs.last().nameArabic)
    }

    @Test
    fun `original irab roles and word breakdown work accurately`() {
        val breakdown = com.example.engine.ArabicPhoneticNormalizer.getWordIrabBreakdown("بِسْمِ")
        assertTrue(breakdown.isNotEmpty())
        assertEquals(com.example.engine.HarakaType.KASRA, breakdown.first().haraka)
        assertTrue(breakdown.first().haraka.irabRoleArabic.contains("جر"))

        val err = ForcedAlignerEngine.alignAyah(
            expectedUthmaniText = "بِسْمِ ٱللَّهِ",
            recitedText = "بَسْمَ اللَّهِ",
            isSpeechActive = true
        ) as AlignmentResult.Evaluated
        assertTrue(err.harakatErrorsCount >= 1)
        assertTrue(err.errorDetails.any { it.explanationArabic.contains("نصب") || it.explanationArabic.contains("جر") })
    }

    @Test
    fun `preview simulator scenarios generate valid telemetry`() {
        val active = com.example.audio.PreviewRecitationSimulator.generateSimulatedTelemetry(
            step = 3,
            active = true,
            isBreathPhase = false,
            pace = RecitationPace.TADWIR
        )
        assertTrue(active.isSpeechActive)
        assertEquals(VadState.SPEECH_ACTIVE, active.vadState)

        val breath = com.example.audio.PreviewRecitationSimulator.generateSimulatedTelemetry(
            step = 4,
            active = true,
            isBreathPhase = true,
            pace = RecitationPace.TADWIR
        )
        assertFalse(breath.isSpeechActive)
        assertEquals(VadState.BREATH_OR_NOISE, breath.stateOrDefault())
    }

    @Test
    fun `responsive cursor snaps immediately on partial arabic prefix`() {
        val cursor1 = ForcedAlignerEngine.computeResponsiveCursor(
            expectedUthmaniText = "بِسْمِ ٱللَّهِ ٱلرَّحْمَٰنِ ٱلرَّحِيمِ",
            partialSpokenText = "بسم الله الرح"
        )
        assertEquals(2, cursor1)

        val cursor2 = ForcedAlignerEngine.computeResponsiveCursor(
            expectedUthmaniText = "ٱلْحَمْدُ لِلَّهِ رَبِّ ٱلْعَٰلَمِينَ",
            partialSpokenText = "الحمد لله رب الع"
        )
        assertEquals(3, cursor2)
    }

    @Test
    fun `whisper 80-mel extractor outputs valid finite spectrogram matching tarteel spec`() {
        val pcm = FloatArray(16_000) { i -> (0.25 * sin(2.0 * PI * 320.0 * i / 16_000.0)).toFloat() }
        val mel = com.example.engine.WhisperMelExtractor.extractLogMel(pcm)
        assertEquals(80, mel.size)
        assertTrue("Expected ~98 frames for 1s audio", mel[0].size in 90..105)
        assertTrue("All mel bins must be finite", mel[0].all { it.isFinite() })
    }
}

private fun com.example.audio.AudioTelemetryState.stateOrDefault(): VadState = vadState
