package com.example.tts

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ArabicSukunProcessorTest {

    @Test
    fun stripsFinalIrabAndAppliesSukunInContinuousSentence() {
        val input = "ذهبَ الولدُ إلى البيتِ"
        val result = ArabicSukunProcessor.process(input, SukunConfig())

        assertEquals("ذهبْ الولدْ إلى البيتْ", result.processedText)
        assertEquals(4, result.arabicWordCount)
    }

    @Test
    fun appliesSukunToUnvocalizedArabicWords() {
        val input = "يكتب الطالب الدرس بسرعة"
        val result = ArabicSukunProcessor.process(
            input,
            SukunConfig(taaMarbutaRule = TaaMarbutaRule.HA_SAKIN)
        )

        assertEquals("يكتبْ الطالبْ الدرسْ بسرعهْ", result.processedText)
    }

    @Test
    fun handlesTaaMarbutaModesCorrectly() {
        val word = "المدرسةُ"

        val haSakin = ArabicSukunProcessor.process(
            word,
            SukunConfig(taaMarbutaRule = TaaMarbutaRule.HA_SAKIN)
        )
        assertEquals("المدرسهْ", haSakin.processedText)

        val keepTaa = ArabicSukunProcessor.process(
            word,
            SukunConfig(taaMarbutaRule = TaaMarbutaRule.KEEP_TAA_MARBUTA_SAKIN)
        )
        assertEquals("المدرسةْ", keepTaa.processedText)

        val taaSakin = ArabicSukunProcessor.process(
            word,
            SukunConfig(taaMarbutaRule = TaaMarbutaRule.TAA_SAKIN)
        )
        assertEquals("المدرستْ", taaSakin.processedText)
    }

    @Test
    fun handlesTanwinModesCorrectly() {
        val input = "كتاباً وقلمٌ وبيتٍ"

        val standard = ArabicSukunProcessor.process(
            input,
            SukunConfig(tanwinRule = TanwinRule.WAQF_STANDARD)
        )
        assertEquals("كتابا وقلمْ وبيتْ", standard.processedText)

        val strict = ArabicSukunProcessor.process(
            input,
            SukunConfig(tanwinRule = TanwinRule.STRICT_CONSONANT_SUKUN)
        )
        assertEquals("كتابْ وقلمْ وبيتْ", strict.processedText)
    }

    @Test
    fun preservesShaddaWithSukunAndNaturalLongVowels() {
        val input = "الحقُّ في يَدِي ويدعو"
        val result = ArabicSukunProcessor.process(input, SukunConfig())

        assertEquals("الحقّْ في يَدِي ويدعو", result.processedText)
    }

    @Test
    fun insertsSsmlMicroBreaksBetweenContinuousArabicWords() {
        val input = "قرأَ الطالبُ، ثم كتبَ."
        val result = ArabicSukunProcessor.process(
            input,
            SukunConfig(punctuationPauseMs = 300)
        )

        assertTrue(result.ssmlText.startsWith("<speak>"))
        assertTrue(result.ssmlText.contains("قرأْ<break time=\"1ms\"/> الطالبْ"))
        assertTrue(result.ssmlText.contains("،<break time=\"180ms\"/>"))
        assertTrue(result.ssmlText.contains(".<break time=\"300ms\"/>"))
        assertTrue(result.ssmlText.endsWith("</speak>"))
    }

    @Test
    fun wavEncodeAndParseRoundTrip() {
        val sampleRate = 16000
        val silence = WavAudioProcessor.createSilencePcm(100, sampleRate, 1)
        val wavBytes = WavAudioProcessor.encodeWav(silence, sampleRate, 1, 16)
        val parsed = WavAudioProcessor.parseWav(wavBytes)

        assertNotNull(parsed)
        assertEquals(sampleRate, parsed!!.sampleRate)
        assertEquals(1, parsed.channels)
        assertEquals(16, parsed.bitsPerSample)
        assertEquals(silence.size, parsed.pcmData.size)
    }

    @Test
    fun pauseOnlyModePreservesWaslDiacriticsAndAppliesSukunAtStops() {
        val input = "ذهبَ الولدُ إلى المدرسةِ، ثم عادَ إلى البيتِ."
        val result = ArabicSukunProcessor.process(
            input,
            SukunConfig(
                sukunScopeMode = SukunScopeMode.PAUSE_ONLY_PRESERVE_WASL,
                taaMarbutaRule = TaaMarbutaRule.HA_SAKIN
            )
        )

        assertEquals("ذهبَ الولدُ إلى المدرسهْ، ثم عادَ إلى البيتْ.", result.processedText)
        assertEquals(8, result.arabicWordCount)
        assertEquals(2, result.sukunModifiedCount)
        assertEquals(6, result.preservedWaslCount)
        assertEquals(2, result.clauseChunks.size)
        assertEquals("ذهبَ الولدُ إلى المدرسهْ", result.clauseChunks[0].text)
        assertEquals("ثم عادَ إلى البيتْ", result.clauseChunks[1].text)
        assertTrue(!result.ssmlText.contains("<break time=\"1ms\"/>"))
        assertTrue(result.ssmlText.contains("،<break time=\""))
    }

    @Test
    fun keepsDecimalsAndCurrenciesAsSingleTokensWithoutPunctuationPauses() {
        val input = "السعرُ 1.5 دولار وخصمُ 0.5$ و \$12.50."
        val result = ArabicSukunProcessor.process(input, SukunConfig())

        val nonPunctTokens = result.tokens.filter { !it.isWhitespace && !it.isPunctuation }.map { it.transformed }
        assertTrue(nonPunctTokens.contains("1.5"))
        assertTrue(nonPunctTokens.contains("0.5$"))
        assertTrue(nonPunctTokens.contains("$12.50"))

        val internalPunctTokens = result.tokens.filter { it.isPunctuation }.map { it.original }
        assertEquals(listOf("."), internalPunctTokens)
        assertEquals("السعرْ 1.5 دولارْ وخصمْ 0.5$ و \$12.50.", result.processedText)
        assertEquals(1, result.clauseChunks.size)
        assertEquals("السعرْ 1.5 دولارْ وخصمْ 0.5$ و \$12.50", result.clauseChunks[0].text)
    }

    @Test
    fun keepsTimeExpressionsIntactWithoutSplittingAtColon() {
        val input = "الاجتماعُ في 02:30 م و 14:45."
        val result = ArabicSukunProcessor.process(input, SukunConfig())

        val nonPunctTokens = result.tokens.filter { !it.isWhitespace && !it.isPunctuation }.map { it.transformed }
        assertTrue(nonPunctTokens.contains("02:30 م"))
        assertTrue(nonPunctTokens.contains("14:45"))

        val punctTokens = result.tokens.filter { it.isPunctuation }.map { it.original }
        assertEquals(listOf("."), punctTokens)
        assertEquals("الاجتماعْ في 02:30 م و 14:45.", result.processedText)
        assertEquals(1, result.clauseChunks.size)
    }

    @Test
    fun pauseOnlyModeDoesNotTreatDecimalOrTimeAsPauseBeforeWord() {
        val input = "السعرُ 1.5 دولاراً، والوقتُ 02:30 م."
        val result = ArabicSukunProcessor.process(
            input,
            SukunConfig(sukunScopeMode = SukunScopeMode.PAUSE_ONLY_PRESERVE_WASL)
        )

        // السعرُ is followed by 1.5 (not punctuation), so it stays vocalized in Wasl.
        // 02:30 م is followed by '.', and والوقتُ is followed by 02:30 م so والوقتُ stays in Wasl.
        assertEquals("السعرُ 1.5 دولارا، والوقتُ 02:30 م.", result.processedText)
        assertEquals(2, result.clauseChunks.size)
        assertEquals("السعرُ 1.5 دولارا", result.clauseChunks[0].text)
        assertEquals("والوقتُ 02:30 م", result.clauseChunks[1].text)
    }

    @Test
    fun preservesSingleArabicLettersWithoutSukunForKeyboardNavigation() {
        val single = ArabicSukunProcessor.process("ج", SukunConfig())
        assertEquals("ج", single.processedText)
        assertEquals(EndingTransformationType.SINGLE_LETTER_PRESERVED, single.tokens.first().transformationType)

        val phoneticExample = ArabicSukunProcessor.process("ج، جمل", SukunConfig())
        assertEquals("ج، جملْ", phoneticExample.processedText)

        val haraka = ArabicSukunProcessor.process("\u064E", SukunConfig())
        assertEquals("فتحة", haraka.processedText)
    }

    @Test
    fun preservesSsmlTagsAndVerbatimSayAsSegments() {
        val ssml = "<speak><say-as interpret-as=\"characters\">ج</say-as>، ذهبَ الولدُ</speak>"
        val result = ArabicSukunProcessor.process(ssml, SukunConfig())

        assertTrue(result.isInputSsml)
        assertEquals(
            "<speak><say-as interpret-as=\"characters\">ج</say-as>، ذهبْ الولدْ</speak>",
            result.ssmlText
        )
    }

    @Test
    fun collapsesRepeatedEmojisWithAndWithoutSpacesIntoCount() {
        val sevenSmiles = ArabicSukunProcessor.process("😊😊😊😊😊😊😊", SukunConfig())
        assertEquals("7 😊", sevenSmiles.processedText)

        val spacedSmiles = ArabicSukunProcessor.process("😊 😊 😊", SukunConfig())
        assertEquals("3 😊", spacedSmiles.processedText)

        val mixedEmojis = ArabicSukunProcessor.process("أحسنتَ 😊😭😭😭", SukunConfig())
        assertEquals("أحسنتْ 😊 3 😭", mixedEmojis.processedText)

        val heartsAndSkinTone = ArabicSukunProcessor.process("❤️❤️❤️ 👍🏽👍🏽", SukunConfig())
        assertEquals("3 ❤️ 2 👍🏽", heartsAndSkinTone.processedText)
    }

    @Test
    fun someVerbosityIgnoresStarsAndUnimportantPunctuationLikeTalkBack() {
        val boldStars = ArabicSukunProcessor.process(
            "**ملاحظة مهمة** *جداً*",
            SukunConfig(punctuationVerbosity = PunctuationVerbosity.SOME)
        )
        assertEquals("ملاحظهْ مهمهْ جدا", boldStars.processedText)

        val onlyStars = ArabicSukunProcessor.process(
            "***",
            SukunConfig(punctuationVerbosity = PunctuationVerbosity.SOME)
        )
        assertEquals("", onlyStars.processedText)
        assertTrue(onlyStars.tokens.none { !it.isWhitespace && !it.isPunctuation })

        val isolatedStarKey = ArabicSukunProcessor.process(
            "*",
            SukunConfig(punctuationVerbosity = PunctuationVerbosity.SOME)
        )
        assertEquals("*", isolatedStarKey.processedText)

        val mathMultiply = ArabicSukunProcessor.process(
            "الناتجُ 2 * 3",
            SukunConfig(punctuationVerbosity = PunctuationVerbosity.SOME)
        )
        assertEquals("الناتجْ 2 * 3", mathMultiply.processedText)

        val exclamationsPauseOnly = ArabicSukunProcessor.process(
            "مرحبا!!!!!!!",
            SukunConfig(punctuationVerbosity = PunctuationVerbosity.SOME)
        )
        assertTrue(exclamationsPauseOnly.tokens.last().isPunctuation)
        assertTrue(!exclamationsPauseOnly.processedText.contains("علامات تعجب"))
    }

    @Test
    fun mostAndAllVerbosityLevelsSpeakSymbolsAndCountedPunctuation() {
        val mostConfig = SukunConfig(punctuationVerbosity = PunctuationVerbosity.MOST)

        val questions = ArabicSukunProcessor.process("ماذا حدث؟؟؟", mostConfig)
        assertEquals("ماذا حدثْ 3 علامات استفهام", questions.processedText)

        val stars = ArabicSukunProcessor.process("*****", mostConfig)
        assertEquals("5 نجمات", stars.processedText)

        val boldStars = ArabicSukunProcessor.process("**مهم**", mostConfig)
        assertEquals("نجمتان مهمْ نجمتان", boldStars.processedText)

        val longDots = ArabicSukunProcessor.process(".....", mostConfig)
        assertEquals("5 نقاط", longDots.processedText)

        val ellipsis = ArabicSukunProcessor.process("سأعودُ...", mostConfig)
        assertEquals("سأعودْ...", ellipsis.processedText)

        val url = ArabicSukunProcessor.process("https://example.com", mostConfig)
        assertEquals("https://example.com", url.processedText)

        val allConfig = SukunConfig(punctuationVerbosity = PunctuationVerbosity.ALL)
        val sentenceAll = ArabicSukunProcessor.process("ذهبَ الولدُ، 1.5.", allConfig)
        assertEquals("ذهبْ الولدْ فاصلة 1.5 نقطة", sentenceAll.processedText)
    }

    @Test
    fun preservesStrongSukunOnRegularWordsWhileGuardingPenultimateWawYaMaddWords() {
        val isolated = ArabicSukunProcessor.process(
            "تاريخ الرجوع",
            SukunConfig(sukunScopeMode = SukunScopeMode.ALL_WORDS_ALWAYS)
        )
        assertEquals("تاريخْ الرجوعْ", isolated.processedText)
        assertEquals("تاريخ الرجوع", isolated.ttsText)

        val regularStrongSukun = ArabicSukunProcessor.process(
            "ذهبَ الولدُ إلى المدرسةِ وقرأَ كتاباً من البيتِ كيف تَطَوُّر.",
            SukunConfig(
                sukunScopeMode = SukunScopeMode.ALL_WORDS_ALWAYS,
                synthesisMode = SukunSynthesisMode.WORD_BY_WORD_STITCH,
                taaMarbutaRule = TaaMarbutaRule.HA_SAKIN
            )
        )
        assertEquals(
            "ذهبْ الولدْ إلى المدرسهْ وقرأْ كتابا منْ البيتْ كيفْ تَطَوُّرْ.",
            regularStrongSukun.ttsText
        )

        val directMadd = ArabicSukunProcessor.process(
            "تاريخ الرجوع أسبوع موضوع كبير.",
            SukunConfig(
                sukunScopeMode = SukunScopeMode.ALL_WORDS_ALWAYS,
                synthesisMode = SukunSynthesisMode.DIRECT_TEXT_SUKUN
            )
        )
        assertEquals("تاريخْ الرجوعْ أسبوعْ موضوعْ كبيرْ.", directMadd.processedText)
        assertEquals("تاريخ الرجوع أسبوع موضوع كبير.", directMadd.ttsText)

        val ssmlMadd = ArabicSukunProcessor.process(
            "قرأتُ تاريخَ العربِ.",
            SukunConfig(
                sukunScopeMode = SukunScopeMode.ALL_WORDS_ALWAYS,
                synthesisMode = SukunSynthesisMode.SSML_MICRO_BREAK
            )
        )
        assertEquals("<speak>قرأتْ<break time=\"1ms\"/> تاريخ<break time=\"1ms\"/> العربْ.<break time=\"280ms\"/></speak>", ssmlMadd.ttsSsmlText)

        val pauseOnly = ArabicSukunProcessor.process(
            "أحبُّ التاريخ، وأذهبُ إلى المدرسةِ.",
            SukunConfig(
                sukunScopeMode = SukunScopeMode.PAUSE_ONLY_PRESERVE_WASL,
                synthesisMode = SukunSynthesisMode.WORD_BY_WORD_STITCH,
                taaMarbutaRule = TaaMarbutaRule.HA_SAKIN
            )
        )
        assertEquals("أحبُّ التاريخْ، وأذهبُ إلى المدرسهْ.", pauseOnly.processedText)
        assertEquals("أحبُّ التاريخ، وأذهبُ إلى المدرسهْ.", pauseOnly.ttsText)
        assertEquals("أحبُّ التاريخ", pauseOnly.clauseChunks[0].ttsText)
        assertEquals("وأذهبُ إلى المدرسهْ", pauseOnly.clauseChunks[1].ttsText)
    }

    @Test
    fun keepsFinalWawAndYaaCleanWhenForceSukunDisabledAndAppliesWhenEnabled() {
        val input = "عربيٌ والنبيُّ وأو ولو"

        val disabled = ArabicSukunProcessor.process(
            input,
            SukunConfig(forceSukunOnWawYa = false)
        )
        assertEquals("عربي والنبيّ وأو ولو", disabled.processedText)
        assertEquals("عربي والنبيّ وأو ولو", disabled.ttsText)

        val enabled = ArabicSukunProcessor.process(
            input,
            SukunConfig(forceSukunOnWawYa = true)
        )
        assertEquals("عربيْ والنبيّْ وأوْ ولوْ", enabled.processedText)
        assertEquals("عربيْ والنبيّْ وأوْ ولوْ", enabled.ttsText)
    }
}
