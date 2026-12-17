package com.example.tts

import java.text.BreakIterator
import java.util.Locale

enum class EndingTransformationType(val labelAr: String) {
    CONSONANT_SUKUN("تسكين الحرف الأخير"),
    TAA_MARBUTA_TO_HA("تاء مربوطة ← هاء ساكنة"),
    TAA_MARBUTA_SAKIN("تاء مربوطة ساكنة"),
    TANWIN_STRIPPED_SUKUN("حذف التنوين وتسكين"),
    TANWIN_ALIF_WAQF("مدّ العوض الساكن"),
    LONG_VOWEL_NATURAL("حرف مدّ ساكن بالأصل"),
    SHADDA_SUKUN("شدّة مع سكون"),
    WASL_HARAKAT_PRESERVED("إبقاء التشكيل في الوصل"),
    SINGLE_LETTER_PRESERVED("حرف مفرد (بدون تسكين)"),
    REPEATED_SYMBOL_COLLAPSED("اختصار رموز أو علامات مكررة"),
    NON_ARABIC("غير عربي / علامة")
}

data class ProcessedToken(
    val original: String,
    val transformed: String,
    val isArabicWord: Boolean,
    val isPunctuation: Boolean,
    val isWhitespace: Boolean,
    val transformationType: EndingTransformationType,
    val pauseAfterMs: Int = 0,
    val isPausePosition: Boolean = false,
    val isPauseBoundary: Boolean = isPunctuation,
    val ttsText: String = transformed
)

data class SpeechClauseChunk(
    val text: String,
    val tokenIndices: List<Int>,
    val pauseAfterMs: Int,
    val ttsText: String = text
)

data class SukunProcessResult(
    val originalText: String,
    val processedText: String,
    val ssmlText: String,
    val tokens: List<ProcessedToken>,
    val clauseChunks: List<SpeechClauseChunk>,
    val arabicWordCount: Int,
    val sukunModifiedCount: Int,
    val preservedWaslCount: Int,
    val isInputSsml: Boolean = false,
    val ttsText: String = processedText,
    val ttsSsmlText: String = ssmlText
)

object ArabicSukunProcessor {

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
    private const val SUPERSCRIPT_ALEF = '\u0670'
    private const val TATWEEL = '\u0640'
    private const val VARIATION_SELECTOR_16 = '\uFE0F'
    private const val VARIATION_SELECTOR_15 = '\uFE0E'

    private val ALL_DIACRITICS = setOf(
        FATHATAN, DAMMATAN, KASRATAN,
        FATHA, DAMMA, KASRA,
        SHADDA, SUKUN,
        MADDAH_ABOVE, HAMZA_ABOVE, HAMZA_BELOW,
        SUPERSCRIPT_ALEF
    )

    private val VOWEL_HARAKAT = setOf(
        FATHATAN, DAMMATAN, KASRATAN,
        FATHA, DAMMA, KASRA
    )

    private val TANWIN_MARKS = setOf(FATHATAN, DAMMATAN, KASRATAN)

    private val INHERENTLY_SAKIN_ALIFS = setOf('ا', 'ى', 'آ', 'ٱ')

    // Common Arabic function words ending in a long vowel where adding sukun on و/ي would distort the vowel
    private val PURE_MADD_ENDINGS = setOf(
        "في", "فِي", "الذي", "الذى", "التي", "التى",
        "اللذان", "ذوي", "ذوى", "كي", "كَيْ",
        "يدعو", "يرجو", "يسمو", "يمحو", "يتلو", "يعلو", "ينمو", "يغزو",
        "أبو", "أخو", "حمو", "فو", "ذو", "بنو", "أولو"
    )

    // Common 3-letter words/particles with penultimate و/ي diphthongs (ay/aw) where final Sukun is crisp and safe
    private val THREE_LETTER_DIPHTHONGS = setOf(
        "كيف", "أين", "اين", "بين", "حيث", "فوق", "غير", "ليس", "ليت", "سوف",
        "بيت", "يوم", "خير", "صوت", "قول", "نوم", "ليل", "عين", "طير", "خوف",
        "موت", "زيت", "سيف", "ضيف", "شيخ", "شيء", "جيش", "لون", "ثوب", "زوج",
        "موج", "حوض", "قوس", "سيل", "ذيل", "ويل", "لوح"
    )

    private val STANDALONE_DIACRITIC_NAMES = mapOf(
        FATHA to "فتحة",
        DAMMA to "ضمة",
        KASRA to "كسرة",
        SUKUN to "سكون",
        SHADDA to "شدة",
        FATHATAN to "تنوين فتح",
        DAMMATAN to "تنوين ضم",
        KASRATAN to "تنوين كسر",
        MADDAH_ABOVE to "مدة"
    )

    private data class RepeatedPunctInfo(
        val minCount: Int,
        val singular: String,
        val dual: String,
        val plural: String,
        val isPauseBoundary: Boolean
    )

    private val REPEATABLE_SYMBOL_OR_PUNCT_INFO = mapOf(
        '!' to RepeatedPunctInfo(2, "علامة تعجب", "علامتا تعجب", "علامات تعجب", true),
        '?' to RepeatedPunctInfo(2, "علامة استفهام", "علامتا استفهام", "علامات استفهام", true),
        '؟' to RepeatedPunctInfo(2, "علامة استفهام", "علامتا استفهام", "علامات استفهام", true),
        '.' to RepeatedPunctInfo(4, "نقطة", "نقطتان", "نقاط", true),
        ',' to RepeatedPunctInfo(2, "فاصلة", "فاصلتان", "فواصل", true),
        '،' to RepeatedPunctInfo(2, "فاصلة", "فاصلتان", "فواصل", true),
        ';' to RepeatedPunctInfo(2, "فاصلة منقوطة", "فاصلتان منقوطتان", "فواصل منقوطة", true),
        '؛' to RepeatedPunctInfo(2, "فاصلة منقوطة", "فاصلتان منقوطتان", "فواصل منقوطة", true),
        ':' to RepeatedPunctInfo(2, "نقطتين رأسيتين", "نقطتان رأسيتان", "نقطتين رأسيتين", true),
        '-' to RepeatedPunctInfo(3, "شرطة", "شرطتان", "شرطات", true),
        '–' to RepeatedPunctInfo(3, "شرطة", "شرطتان", "شرطات", true),
        '—' to RepeatedPunctInfo(3, "شرطة", "شرطتان", "شرطات", true),
        '_' to RepeatedPunctInfo(2, "شرطة سفلية", "شرطتان سفليتان", "شرطات سفلية", true),
        '/' to RepeatedPunctInfo(3, "شرطة مائلة", "شرطتان مائلتان", "شرطات مائلة", false),
        '\\' to RepeatedPunctInfo(3, "شرطة مائلة", "شرطتان مائلتان", "شرطات مائلة", false),
        '(' to RepeatedPunctInfo(2, "قوس مفتوح", "قوسان مفتوحان", "أقواس مفتوحة", false),
        ')' to RepeatedPunctInfo(2, "قوس مغلق", "قوسان مغلقان", "أقواس مغلقة", true),
        '[' to RepeatedPunctInfo(2, "قوس معقوف مفتوح", "قوسان معقوفان مفتوحان", "أقواس معقوفة مفتوحة", false),
        ']' to RepeatedPunctInfo(2, "قوس معقوف مغلق", "قوسان معقوفان مغلقان", "أقواس معقوفة مغلقة", true),
        '{' to RepeatedPunctInfo(2, "قوس حاصر مفتوح", "قوسان حاصران مفتوحان", "أقواس حاصرة مفتوحة", false),
        '}' to RepeatedPunctInfo(2, "قوس حاصر مغلق", "قوسان حاصران مغلقان", "أقواس حاصرة مغلقة", true),
        '"' to RepeatedPunctInfo(2, "علامة تنصيص", "علامتا تنصيص", "علامات تنصيص", false),
        '«' to RepeatedPunctInfo(2, "علامة تنصيص مفتوحة", "علامتا تنصيص مفتوحة", "علامات تنصيص مفتوحة", false),
        '»' to RepeatedPunctInfo(2, "علامة تنصيص مغلقة", "علامتا تنصيص مغلقة", "علامات تنصيص مغلقة", true),
        '*' to RepeatedPunctInfo(2, "نجمة", "نجمتان", "نجمات", false),
        '#' to RepeatedPunctInfo(2, "مربع", "مربعان", "مربعات", false),
        '=' to RepeatedPunctInfo(2, "علامة يساوي", "علامتا يساوي", "علامات يساوي", false),
        '+' to RepeatedPunctInfo(2, "علامة زائد", "علامتا زائد", "علامات زائد", false),
        '~' to RepeatedPunctInfo(2, "علامة مدة", "علامتا مدة", "علامات مدة", false),
        '^' to RepeatedPunctInfo(2, "علامة أس", "علامتا أس", "علامات أس", false),
        '@' to RepeatedPunctInfo(2, "علامة آت", "علامتا آت", "علامات آت", false),
        '$' to RepeatedPunctInfo(2, "دولار", "دولاران", "دولارات", false),
        '€' to RepeatedPunctInfo(2, "يورو", "يورو", "يورو", false),
        '£' to RepeatedPunctInfo(2, "جنيه", "جنيهان", "جنيهات", false),
        '%' to RepeatedPunctInfo(2, "بالمئة", "علامتا بالمئة", "علامات بالمئة", false),
        '\u066A' to RepeatedPunctInfo(2, "بالمئة", "علامتا بالمئة", "علامات بالمئة", false),
        '•' to RepeatedPunctInfo(2, "نقطة تعداد", "نقطتا تعداد", "نقاط تعداد", false),
        '★' to RepeatedPunctInfo(2, "نجمة", "نجمتان", "نجمات", false),
        '☆' to RepeatedPunctInfo(2, "نجمة", "نجمتان", "نجمات", false),
        '|' to RepeatedPunctInfo(2, "خط عمودي", "خطان عموديان", "خطوط عمودية", false),
        '&' to RepeatedPunctInfo(2, "علامة و", "علامتا و", "علامات و", false)
    )

    private val FORMATTING_OR_DECORATIVE_SYMBOLS = setOf(
        '*', '#', '~', '^', '_', '=', '|',
        '•', '▪', '◦', '◆', '◇', '★', '☆', '─', '━', '═'
    )
    private val MEANINGFUL_INLINE_SYMBOLS = setOf('@', '$', '€', '£', '¥', '﷼', '%', '\u066A', '+', '&')
    private val ASCII_REPEATABLE_SYMBOLS = FORMATTING_OR_DECORATIVE_SYMBOLS + MEANINGFUL_INLINE_SYMBOLS
    private val SECONDARY_SPOKEN_IN_MOST = setOf('(', ')', '[', ']', '{', '}', '"', '«', '»')

    private val MAJOR_PUNCTUATION = setOf('.', '!', '؟', '?', ';', '؛', '\n')
    private val MINOR_PUNCTUATION = setOf(',', '،', ':', '-', '—', '–', ')', '(', '"', '«', '»', '[', ']', '{', '}')

    fun isArabicLetter(ch: Char): Boolean {
        return (ch in '\u0621'..'\u063A') ||
            (ch in '\u0641'..'\u064A') ||
            ch == '\u0671'
    }

    fun isArabicDiacritic(ch: Char): Boolean = ch in ALL_DIACRITICS

    fun isArabicWordChar(ch: Char): Boolean =
        isArabicLetter(ch) || isArabicDiacritic(ch) || ch == TATWEEL

    private val OPENING_NON_PAUSE_PUNCT = setOf('(', '«', '"', '[', '{')
    private val NUMERIC_INTERNAL_SEPARATORS = setOf('.', ',', ':', '/', '-', '\u066B', '\u066C')
    private val CURRENCY_OR_SIGN_PREFIXES = setOf('$', '€', '£', '¥', '﷼', '+', '-')
    private val NUMERIC_TRAILING_SYMBOLS = setOf('%', '\u066A', '$', '€', '£', '¥', '°')
    private val TIME_ARABIC_SUFFIXES = setOf("م", "ص")

    fun process(input: String, config: SukunConfig = SukunConfig()): SukunProcessResult {
        if (input.isEmpty()) {
            return SukunProcessResult(
                originalText = "",
                processedText = "",
                ssmlText = "<speak></speak>",
                tokens = emptyList(),
                clauseChunks = emptyList(),
                arabicWordCount = 0,
                sukunModifiedCount = 0,
                preservedWaslCount = 0,
                isInputSsml = false
            )
        }

        if (input.trimStart().startsWith("<speak", ignoreCase = true)) {
            return processSsmlInput(input, config)
        }

        return processPlainText(input, config)
    }

    private fun processPlainText(input: String, config: SukunConfig): SukunProcessResult {
        val rawTokens = tokenizeRaw(input, config)
        val tokens = applySukunScope(rawTokens, config)

        val processedBuilder = StringBuilder(input.length + 32)
        val ttsBuilder = StringBuilder(input.length + 32)
        val ssmlBuilder = StringBuilder("<speak>")
        val ttsSsmlBuilder = StringBuilder("<speak>")

        var arabicCount = 0
        var sukunModified = 0
        var preservedWasl = 0

        for (i in tokens.indices) {
            val token = tokens[i]
            val prev = tokens.getOrNull(i - 1)
            val next = tokens.getOrNull(i + 1)

            val needSpaceBefore = token.transformationType == EndingTransformationType.REPEATED_SYMBOL_COLLAPSED &&
                token.transformed.isNotEmpty() &&
                prev != null &&
                !prev.isWhitespace &&
                prev.transformed.isNotEmpty() &&
                !(prev.isPunctuation && prev.original.all { it in OPENING_NON_PAUSE_PUNCT })

            val needSpaceAfter = token.transformationType == EndingTransformationType.REPEATED_SYMBOL_COLLAPSED &&
                token.transformed.isNotEmpty() &&
                next != null &&
                !next.isWhitespace &&
                next.transformed.isNotEmpty() &&
                !next.isPunctuation &&
                next.transformationType != EndingTransformationType.REPEATED_SYMBOL_COLLAPSED

            if (needSpaceBefore) {
                processedBuilder.append(' ')
                ttsBuilder.append(' ')
                ssmlBuilder.append(' ')
                ttsSsmlBuilder.append(' ')
            }

            processedBuilder.append(token.transformed)
            ttsBuilder.append(token.ttsText)

            if (token.isArabicWord) {
                arabicCount++
                if (token.transformationType == EndingTransformationType.WASL_HARAKAT_PRESERVED) {
                    preservedWasl++
                } else if (token.transformationType != EndingTransformationType.NON_ARABIC &&
                    token.transformationType != EndingTransformationType.SINGLE_LETTER_PRESERVED
                ) {
                    sukunModified++
                }
                ssmlBuilder.append(escapeXml(token.transformed))
                ttsSsmlBuilder.append(escapeXml(token.ttsText))
                // Only insert 1ms micro-break between consecutive Arabic words when in ALL_WORDS_ALWAYS mode
                if (config.sukunScopeMode == SukunScopeMode.ALL_WORDS_ALWAYS) {
                    val hasNextArabicWord = hasUpcomingWordWithoutPunctuation(tokens, i)
                    if (hasNextArabicWord) {
                        ssmlBuilder.append("<break time=\"1ms\"/>")
                        ttsSsmlBuilder.append("<break time=\"1ms\"/>")
                    }
                }
            } else if (token.isPunctuation) {
                ssmlBuilder.append(escapeXml(token.transformed))
                ttsSsmlBuilder.append(escapeXml(token.ttsText))
                if (token.pauseAfterMs > 0) {
                    ssmlBuilder.append("<break time=\"${token.pauseAfterMs}ms\"/>")
                    ttsSsmlBuilder.append("<break time=\"${token.pauseAfterMs}ms\"/>")
                }
            } else {
                ssmlBuilder.append(escapeXml(token.transformed))
                ttsSsmlBuilder.append(escapeXml(token.ttsText))
                if (token.transformationType == EndingTransformationType.REPEATED_SYMBOL_COLLAPSED &&
                    token.isPauseBoundary &&
                    token.pauseAfterMs > 0
                ) {
                    ssmlBuilder.append("<break time=\"${token.pauseAfterMs}ms\"/>")
                    ttsSsmlBuilder.append("<break time=\"${token.pauseAfterMs}ms\"/>")
                }
            }

            if (needSpaceAfter) {
                processedBuilder.append(' ')
                ttsBuilder.append(' ')
                ssmlBuilder.append(' ')
                ttsSsmlBuilder.append(' ')
            }
        }

        ssmlBuilder.append("</speak>")
        ttsSsmlBuilder.append("</speak>")
        val clauses = buildClauseChunks(tokens)

        return SukunProcessResult(
            originalText = input,
            processedText = processedBuilder.toString(),
            ssmlText = ssmlBuilder.toString(),
            tokens = tokens,
            clauseChunks = clauses,
            arabicWordCount = arabicCount,
            sukunModifiedCount = sukunModified,
            preservedWaslCount = preservedWasl,
            isInputSsml = false,
            ttsText = ttsBuilder.toString(),
            ttsSsmlText = ttsSsmlBuilder.toString()
        )
    }

    private fun processSsmlInput(input: String, config: SukunConfig): SukunProcessResult {
        val ssmlOut = StringBuilder(input.length + 32)
        val ttsSsmlOut = StringBuilder(input.length + 32)
        val plainOut = StringBuilder(input.length)
        val ttsPlainOut = StringBuilder(input.length)
        val allTokens = mutableListOf<ProcessedToken>()

        var arabicCount = 0
        var sukunModified = 0
        var preservedWasl = 0
        var verbatimSayAsDepth = 0

        var idx = 0
        val n = input.length
        while (idx < n) {
            if (input[idx] == '<') {
                val closeIdx = input.indexOf('>', idx + 1)
                if (closeIdx == -1) {
                    val rest = input.substring(idx)
                    ssmlOut.append(rest)
                    ttsSsmlOut.append(rest)
                    break
                }
                val tag = input.substring(idx, closeIdx + 1)
                ssmlOut.append(tag)
                ttsSsmlOut.append(tag)
                val lowerTag = tag.lowercase(Locale.ROOT)
                if (lowerTag.startsWith("<say-as") && !lowerTag.endsWith("/>")) {
                    val isVerbatim = lowerTag.contains("characters") ||
                        lowerTag.contains("verbatim") ||
                        lowerTag.contains("digits") ||
                        lowerTag.contains("telephone") ||
                        lowerTag.contains("spell-out")
                    if (isVerbatim || verbatimSayAsDepth > 0) {
                        verbatimSayAsDepth++
                    }
                } else if (lowerTag.startsWith("</say-as") && verbatimSayAsDepth > 0) {
                    verbatimSayAsDepth--
                }
                idx = closeIdx + 1
            } else {
                val nextTag = input.indexOf('<', idx)
                val segEnd = if (nextTag == -1) n else nextTag
                val rawSegment = input.substring(idx, segEnd)
                val unescaped = unescapeXml(rawSegment)
                if (verbatimSayAsDepth > 0 || unescaped.isBlank()) {
                    ssmlOut.append(rawSegment)
                    ttsSsmlOut.append(rawSegment)
                    plainOut.append(unescaped)
                    ttsPlainOut.append(unescaped)
                } else {
                    val segResult = processPlainText(unescaped, config)
                    ssmlOut.append(escapeXml(segResult.processedText))
                    ttsSsmlOut.append(escapeXml(segResult.ttsText))
                    plainOut.append(segResult.processedText)
                    ttsPlainOut.append(segResult.ttsText)
                    allTokens.addAll(segResult.tokens)
                    arabicCount += segResult.arabicWordCount
                    sukunModified += segResult.sukunModifiedCount
                    preservedWasl += segResult.preservedWaslCount
                }
                idx = segEnd
            }
        }

        val clauses = buildClauseChunks(allTokens)
        return SukunProcessResult(
            originalText = input,
            processedText = plainOut.toString().trim(),
            ssmlText = ssmlOut.toString(),
            tokens = allTokens,
            clauseChunks = clauses,
            arabicWordCount = arabicCount,
            sukunModifiedCount = sukunModified,
            preservedWaslCount = preservedWasl,
            isInputSsml = true,
            ttsText = ttsPlainOut.toString().trim(),
            ttsSsmlText = ttsSsmlOut.toString()
        )
    }

    private fun applySukunScope(
        rawTokens: List<ProcessedToken>,
        config: SukunConfig
    ): List<ProcessedToken> {
        return rawTokens.mapIndexed { idx, token ->
            if (!token.isArabicWord) {
                token
            } else {
                val atPause = isWordAtPause(rawTokens, idx)
                val shouldApplySukun = when (config.sukunScopeMode) {
                    SukunScopeMode.ALL_WORDS_ALWAYS -> true
                    SukunScopeMode.PAUSE_ONLY_PRESERVE_WASL -> atPause
                }
                if (shouldApplySukun) {
                    val (transformed, type) = transformArabicWord(token.original, config)
                    val ttsSafe = buildTtsWord(
                        transformed = transformed,
                        type = type,
                        config = config
                    )
                    token.copy(
                        transformed = transformed,
                        transformationType = type,
                        isPausePosition = atPause,
                        ttsText = ttsSafe
                    )
                } else {
                    val preserved = token.original.filter { it != TATWEEL }
                    token.copy(
                        transformed = preserved,
                        transformationType = EndingTransformationType.WASL_HARAKAT_PRESERVED,
                        isPausePosition = false,
                        ttsText = preserved
                    )
                }
            }
        }
    }

    private fun buildTtsWord(
        transformed: String,
        type: EndingTransformationType,
        config: SukunConfig
    ): String {
        if (type == EndingTransformationType.SINGLE_LETTER_PRESERVED ||
            type == EndingTransformationType.WASL_HARAKAT_PRESERVED ||
            type == EndingTransformationType.NON_ARABIC ||
            type == EndingTransformationType.REPEATED_SYMBOL_COLLAPSED ||
            type == EndingTransformationType.LONG_VOWEL_NATURAL ||
            type == EndingTransformationType.TANWIN_ALIF_WAQF ||
            type == EndingTransformationType.TAA_MARBUTA_TO_HA ||
            type == EndingTransformationType.TAA_MARBUTA_SAKIN
        ) {
            return transformed
        }

        if (!transformed.endsWith(SUKUN)) {
            return transformed
        }

        val letterIndices = mutableListOf<Int>()
        for (idx in transformed.indices) {
            if (isArabicLetter(transformed[idx])) {
                letterIndices.add(idx)
            }
        }
        if (letterIndices.size < 2) {
            return transformed
        }

        val lastLetterIdx = letterIndices.last()
        val lastBaseLetter = transformed[lastLetterIdx]
        if (config.forceSukunOnWawYa && (lastBaseLetter == 'و' || lastBaseLetter == 'ي')) {
            return transformed
        }

        // Keep explicit trailing Sukun '\u0652' on ALL regular words so Sukun stays strong.
        // Only omit synthetic trailing Sukun when the penultimate letter is a long Madd 'و' or 'ي'
        // (e.g. تاريخ, الرجوع, أسبوع, موضوع, كبير), because sending تاريخْ / الرجوعْ causes Google TTS
        // to collapse the long vowel into a short kasra/damma on the preceding consonant.
        val penultLetterIdx = letterIndices[letterIndices.size - 2]
        val penultLetter = transformed[penultLetterIdx]
        if (penultLetter != 'و' && penultLetter != 'ي') {
            return transformed
        }

        // If penultimate و/ي has its own diacritic (e.g. تَطَوُّرْ, جَيِّدْ, بَيْتْ), it is a consonant/diphthong, not Madd.
        val penultMarks = transformed.substring(penultLetterIdx + 1, lastLetterIdx)
        if (penultMarks.any { it == SHADDA || it == SUKUN || it in VOWEL_HARAKAT }) {
            return transformed
        }

        // If the preceding letter explicitly carries Fatha (e.g. بَيتْ, قَولْ, كَيفْ), it is a diphthong.
        if (letterIndices.size >= 3) {
            val prePenultIdx = letterIndices[letterIndices.size - 3]
            val prePenultMarks = transformed.substring(prePenultIdx + 1, penultLetterIdx)
            if (prePenultMarks.contains(FATHA)) {
                return transformed
            }
        }

        val unvocalizedLetters = buildString(letterIndices.size) {
            for (idx in letterIndices) append(transformed[idx])
        }
        val withoutPrefix = if (unvocalizedLetters.length >= 6 &&
            unvocalizedLetters[0] in setOf('و', 'ف', 'ب', 'ك', 'ل') &&
            unvocalizedLetters.startsWith("ال", startIndex = 1)
        ) {
            unvocalizedLetters.substring(1)
        } else {
            unvocalizedLetters
        }
        val stem = if (withoutPrefix.startsWith("ال") && withoutPrefix.length >= 5) {
            withoutPrefix.substring(2)
        } else {
            withoutPrefix
        }
        if (stem in THREE_LETTER_DIPHTHONGS) {
            return transformed
        }

        return transformed.dropLast(1)
    }

    private fun isWordAtPause(tokens: List<ProcessedToken>, index: Int): Boolean {
        for (j in (index + 1) until tokens.size) {
            val next = tokens[j]
            if (next.isWhitespace && !next.isPunctuation) continue
            if (next.isPauseBoundary) {
                // Opening parentheses/quotes don't act as a pause if followed immediately by text
                if (next.isPunctuation && next.original.all { it in OPENING_NON_PAUSE_PUNCT }) {
                    continue
                }
                return true
            }
            return false
        }
        return true
    }

    private fun buildClauseChunks(tokens: List<ProcessedToken>): List<SpeechClauseChunk> {
        val clauses = mutableListOf<SpeechClauseChunk>()
        val textBuf = StringBuilder()
        val ttsBuf = StringBuilder()
        val indices = mutableListOf<Int>()

        fun flushClause(pauseAfterMs: Int) {
            val text = textBuf.toString().trim()
            val tts = ttsBuf.toString().trim()
            if (text.isNotEmpty()) {
                clauses.add(
                    SpeechClauseChunk(
                        text = text,
                        tokenIndices = indices.toList(),
                        pauseAfterMs = pauseAfterMs,
                        ttsText = tts.ifEmpty { text }
                    )
                )
            }
            textBuf.clear()
            ttsBuf.clear()
            indices.clear()
        }

        for ((idx, token) in tokens.withIndex()) {
            if (token.isPunctuation) {
                if (!token.isPauseBoundary || token.original.all { it in OPENING_NON_PAUSE_PUNCT }) {
                    continue
                }
                flushClause(token.pauseAfterMs)
            } else if (token.isWhitespace) {
                if (textBuf.isNotEmpty() && !textBuf.endsWith(' ')) {
                    textBuf.append(' ')
                }
                if (ttsBuf.isNotEmpty() && !ttsBuf.endsWith(' ')) {
                    ttsBuf.append(' ')
                }
            } else if (token.transformationType == EndingTransformationType.REPEATED_SYMBOL_COLLAPSED) {
                if (textBuf.isNotEmpty() && !textBuf.endsWith(' ')) {
                    textBuf.append(' ')
                }
                if (ttsBuf.isNotEmpty() && !ttsBuf.endsWith(' ')) {
                    ttsBuf.append(' ')
                }
                textBuf.append(token.transformed)
                ttsBuf.append(token.ttsText)
                indices.add(idx)
                if (token.isPauseBoundary) {
                    flushClause(token.pauseAfterMs)
                }
            } else {
                textBuf.append(token.transformed)
                ttsBuf.append(token.ttsText)
                indices.add(idx)
            }
        }
        flushClause(0)
        return clauses
    }

    private fun hasUpcomingWordWithoutPunctuation(tokens: List<ProcessedToken>, index: Int): Boolean {
        for (j in (index + 1) until tokens.size) {
            val t = tokens[j]
            if (t.isWhitespace) continue
            return t.isArabicWord
        }
        return false
    }

    private fun isNumericStart(input: String, index: Int): Boolean {
        val ch = input[index]
        if (ch.isDigit()) return true
        if (ch in CURRENCY_OR_SIGN_PREFIXES && index + 1 < input.length && input[index + 1].isDigit()) {
            return true
        }
        return false
    }

    private fun consumeCompoundNumberOrTime(input: String, startIndex: Int): Int {
        val n = input.length
        var i = startIndex
        if (i < n && input[i] in CURRENCY_OR_SIGN_PREFIXES) {
            i++
        }
        var hasColon = false
        while (i < n) {
            val c = input[i]
            when {
                c.isDigit() -> i++
                c in NUMERIC_INTERNAL_SEPARATORS && i + 1 < n && input[i + 1].isDigit() -> {
                    if (c == ':') hasColon = true
                    i++
                }
                else -> break
            }
        }
        // Consume attached trailing currency/percent symbols (e.g., 50%, 1.5$)
        while (i < n && input[i] in NUMERIC_TRAILING_SYMBOLS) {
            // Stop if this trailing symbol itself repeats 2+ times (e.g. 5$$$ -> keep 5, collapse $$$)
            if (i + 1 < n && input[i + 1] == input[i]) break
            i++
        }
        // Consume attached AM/PM (e.g., 2:30PM)
        if (hasColon && i + 2 <= n) {
            val two = input.substring(i, minOf(i + 2, n))
            if (two.equals("am", ignoreCase = true) || two.equals("pm", ignoreCase = true)) {
                i += 2
            }
        }
        // If this is a time expression with ':', attach following single-letter Arabic "م" or "ص" (e.g. "02:30 م")
        // so Google TTS reads it naturally as مساءً / صباحاً instead of mangling single-letter م/ص.
        if (hasColon) {
            var j = i
            while (j < n && input[j] == ' ') j++
            if (j < n && input[j].toString() in TIME_ARABIC_SUFFIXES) {
                val afterSuffix = j + 1
                val isStandaloneLetter = afterSuffix >= n ||
                    (!isArabicWordChar(input[afterSuffix]) && !input[afterSuffix].isLetterOrDigit())
                if (isStandaloneLetter) {
                    i = afterSuffix
                }
            }
        }
        return i
    }

    private fun buildGraphemeEnds(input: String): IntArray {
        val ends = IntArray(input.length) { it + 1 }
        val iterator = BreakIterator.getCharacterInstance(Locale.ROOT)
        iterator.setText(input)
        var start = iterator.first()
        var end = iterator.next()
        while (end != BreakIterator.DONE) {
            if (start in ends.indices) {
                ends[start] = end
            }
            start = end
            end = iterator.next()
        }
        return ends
    }

    private fun isRepeatableSymbolGrapheme(grapheme: String): Boolean {
        if (grapheme.isEmpty()) return false
        if (grapheme.length == 1) {
            val ch = grapheme[0]
            if (ch.isWhitespace() || ch.isDigit() || isArabicWordChar(ch) || ch.isLetter()) {
                return false
            }
            if (ch in ASCII_REPEATABLE_SYMBOLS) return true
        }

        var cpIndex = 0
        while (cpIndex < grapheme.length) {
            val cp = grapheme.codePointAt(cpIndex)
            val charCount = Character.charCount(cp)
            val type = Character.getType(cp)

            if (cp == VARIATION_SELECTOR_16.code || cp == 0x20E3) return true
            if (cp in 0x1F000..0x1FAFF) return true
            if (cp in 0x2600..0x27BF) return true
            if (cp in 0x2300..0x23FF) return true
            if (cp in 0x2B00..0x2BFF) return true
            if (cp in 0x2190..0x21FF) return true
            if (cp in 0x25A0..0x25FF) return true
            if (cp in 0x2100..0x214F && type != Character.UPPERCASE_LETTER.toInt() && type != Character.LOWERCASE_LETTER.toInt()) {
                return true
            }
            if (cp == 0x00A9 || cp == 0x00AE || cp == 0x203C || cp == 0x2049 ||
                cp == 0x3030 || cp == 0x303D || cp == 0x3297 || cp == 0x3299
            ) {
                return true
            }
            if (type == Character.OTHER_SYMBOL.toInt() && cp !in 0x0600..0x06FF && cp !in 0xFB50..0xFDFF && cp !in 0xFE70..0xFEFF) {
                return true
            }

            cpIndex += charCount
        }
        return false
    }

    private fun normalizeSymbolForComparison(grapheme: String): String {
        if (!grapheme.contains(VARIATION_SELECTOR_16) && !grapheme.contains(VARIATION_SELECTOR_15)) {
            return grapheme
        }
        return buildString(grapheme.length) {
            for (ch in grapheme) {
                if (ch != VARIATION_SELECTOR_16 && ch != VARIATION_SELECTOR_15) {
                    append(ch)
                }
            }
        }
    }

    private fun formatCountedArabic(count: Int, info: RepeatedPunctInfo): String {
        return when {
            count == 2 -> info.dual
            count in 3..10 -> "$count ${info.plural}"
            else -> "$count ${info.singular}"
        }
    }

    private fun isFlankedByDigits(input: String, start: Int, end: Int): Boolean {
        var left = start - 1
        while (left >= 0 && (input[left] == ' ' || input[left] == '\t')) left--
        var right = end
        while (right < input.length && (input[right] == ' ' || input[right] == '\t')) right++
        return left >= 0 && right < input.length && input[left].isDigit() && input[right].isDigit()
    }

    private fun tokenizeRaw(input: String, config: SukunConfig): List<ProcessedToken> {
        val result = mutableListOf<ProcessedToken>()
        val graphemeEnds = buildGraphemeEnds(input)
        var i = 0
        val n = input.length

        while (i < n) {
            val ch = input[i]
            val gEnd = graphemeEnds[i].coerceIn(i + 1, n)
            val grapheme = input.substring(i, gEnd)

            when {
                isNumericStart(input, i) -> {
                    val end = consumeCompoundNumberOrTime(input, i)
                    val compound = input.substring(i, end)
                    i = end
                    result.add(
                        ProcessedToken(
                            original = compound,
                            transformed = compound,
                            isArabicWord = false,
                            isPunctuation = false,
                            isWhitespace = false,
                            transformationType = EndingTransformationType.NON_ARABIC,
                            pauseAfterMs = config.wordPauseMs
                        )
                    )
                }

                isArabicWordChar(ch) -> {
                    val start = i
                    while (i < n && isArabicWordChar(input[i])) {
                        i++
                    }
                    val rawWord = input.substring(start, i)
                    val letterCount = rawWord.count { isArabicLetter(it) }
                    when {
                        letterCount == 0 -> {
                            val standaloneName = if (input.trim() == rawWord && rawWord.length == 1) {
                                STANDALONE_DIACRITIC_NAMES[rawWord[0]]
                            } else {
                                null
                            }
                            result.add(
                                ProcessedToken(
                                    original = rawWord,
                                    transformed = standaloneName ?: rawWord,
                                    isArabicWord = false,
                                    isPunctuation = false,
                                    isWhitespace = false,
                                    transformationType = EndingTransformationType.NON_ARABIC,
                                    pauseAfterMs = if (standaloneName != null) config.wordPauseMs else 0
                                )
                            )
                        }
                        letterCount == 1 -> {
                            // Single Arabic letter (e.g. keyboard/TalkBack character navigation "ج"):
                            // Keep untouched without adding Sukun so the engine reads the full letter name ("جيم").
                            result.add(
                                ProcessedToken(
                                    original = rawWord,
                                    transformed = rawWord.filter { it != TATWEEL },
                                    isArabicWord = false,
                                    isPunctuation = false,
                                    isWhitespace = false,
                                    transformationType = EndingTransformationType.SINGLE_LETTER_PRESERVED,
                                    pauseAfterMs = config.wordPauseMs
                                )
                            )
                        }
                        else -> {
                            result.add(
                                ProcessedToken(
                                    original = rawWord,
                                    transformed = rawWord,
                                    isArabicWord = true,
                                    isPunctuation = false,
                                    isWhitespace = false,
                                    transformationType = EndingTransformationType.CONSONANT_SUKUN,
                                    pauseAfterMs = config.wordPauseMs
                                )
                            )
                        }
                    }
                }

                ch.isWhitespace() -> {
                    val start = i
                    var foundNewline = ch == '\n'
                    while (i < n && input[i].isWhitespace()) {
                        if (input[i] == '\n') foundNewline = true
                        i++
                    }
                    val ws = input.substring(start, i)
                    result.add(
                        ProcessedToken(
                            original = ws,
                            transformed = ws,
                            isArabicWord = false,
                            isPunctuation = foundNewline,
                            isWhitespace = true,
                            transformationType = EndingTransformationType.NON_ARABIC,
                            pauseAfterMs = if (foundNewline) config.punctuationPauseMs else 0
                        )
                    )
                }

                isRepeatableSymbolGrapheme(grapheme) -> {
                    val normKey = normalizeSymbolForComparison(grapheme)
                    val isFormatting = grapheme.length == 1 && grapheme[0] in FORMATTING_OR_DECORATIVE_SYMBOLS
                    var bestDisplay = grapheme
                    var count = 1
                    var scanEnd = gEnd
                    while (scanEnd < n) {
                        var probe = scanEnd
                        if (!isFormatting) {
                            while (probe < n && (input[probe] == ' ' || input[probe] == '\t')) {
                                probe++
                            }
                        }
                        if (probe >= n) break
                        val nextEnd = graphemeEnds[probe].coerceIn(probe + 1, n)
                        val nextG = input.substring(probe, nextEnd)
                        if (normalizeSymbolForComparison(nextG) == normKey) {
                            count++
                            if (nextG.length > bestDisplay.length) bestDisplay = nextG
                            scanEnd = nextEnd
                        } else {
                            break
                        }
                    }

                    val rawSpan = input.substring(i, scanEnd)
                    val symbolInfo = if (grapheme.length == 1) REPEATABLE_SYMBOL_OR_PUNCT_INFO[grapheme[0]] else null
                    val isMeaningfulInline = grapheme.length == 1 && grapheme[0] in MEANINGFUL_INLINE_SYMBOLS
                    val isIsolatedKey = input.trim() == rawSpan && count == 1
                    val isMathOp = count == 1 && (ch == '*' || ch == '=') && isFlankedByDigits(input, i, scanEnd)

                    when {
                        // Formatting/decorative symbols (*, **, ***, #, ~, _, •, ★, |) in SOME mode:
                        // Ignore cleanly just like TalkBack "بعض" (except isolated single keystroke or math like 2 * 3)
                        isFormatting &&
                            config.punctuationVerbosity == PunctuationVerbosity.SOME &&
                            !isIsolatedKey &&
                            !isMathOp -> {
                            i = scanEnd
                            result.add(
                                ProcessedToken(
                                    original = rawSpan,
                                    transformed = "",
                                    isArabicWord = false,
                                    isPunctuation = true,
                                    isWhitespace = false,
                                    transformationType = EndingTransformationType.NON_ARABIC,
                                    pauseAfterMs = if (count >= 3) config.punctuationPauseMs else 0,
                                    isPauseBoundary = count >= 3
                                )
                            )
                        }

                        // True emoji/pictograph (not ASCII symbol): always speak & collapse repeats >= 2 across ALL modes
                        !isFormatting && !isMeaningfulInline && count >= 2 -> {
                            i = scanEnd
                            result.add(
                                ProcessedToken(
                                    original = rawSpan,
                                    transformed = "$count $bestDisplay",
                                    isArabicWord = false,
                                    isPunctuation = false,
                                    isWhitespace = false,
                                    transformationType = EndingTransformationType.REPEATED_SYMBOL_COLLAPSED,
                                    pauseAfterMs = config.wordPauseMs,
                                    isPauseBoundary = false
                                )
                            )
                        }

                        // ASCII/formatting/inline symbols with Arabic dictionary names
                        symbolInfo != null && (
                            (count >= 2 && (isMeaningfulInline || config.punctuationVerbosity != PunctuationVerbosity.SOME)) ||
                                (count == 1 && !isIsolatedKey && !isMathOp && config.punctuationVerbosity != PunctuationVerbosity.SOME)
                            ) -> {
                            val spoken = if (count >= 2) {
                                formatCountedArabic(count, symbolInfo)
                            } else {
                                symbolInfo.singular
                            }
                            i = scanEnd
                            result.add(
                                ProcessedToken(
                                    original = rawSpan,
                                    transformed = spoken,
                                    isArabicWord = false,
                                    isPunctuation = false,
                                    isWhitespace = false,
                                    transformationType = EndingTransformationType.REPEATED_SYMBOL_COLLAPSED,
                                    pauseAfterMs = if (symbolInfo.isPauseBoundary) {
                                        config.punctuationPauseMs
                                    } else {
                                        config.wordPauseMs
                                    },
                                    isPauseBoundary = symbolInfo.isPauseBoundary
                                )
                            )
                        }

                        else -> {
                            i = gEnd
                            result.add(
                                ProcessedToken(
                                    original = grapheme,
                                    transformed = grapheme,
                                    isArabicWord = false,
                                    isPunctuation = false,
                                    isWhitespace = false,
                                    transformationType = EndingTransformationType.NON_ARABIC,
                                    pauseAfterMs = config.wordPauseMs
                                )
                            )
                        }
                    }
                }

                (grapheme.length == 1 && grapheme[0] in REPEATABLE_SYMBOL_OR_PUNCT_INFO) ||
                    ch in MAJOR_PUNCTUATION || ch in MINOR_PUNCTUATION -> {
                    val repeatInfo = if (grapheme.length == 1) REPEATABLE_SYMBOL_OR_PUNCT_INFO[grapheme[0]] else null
                    val isIsolatedKey = input.trim() == grapheme
                    if (isIsolatedKey) {
                        i = gEnd
                        result.add(
                            ProcessedToken(
                                original = grapheme,
                                transformed = grapheme,
                                isArabicWord = false,
                                isPunctuation = false,
                                isWhitespace = false,
                                transformationType = EndingTransformationType.NON_ARABIC,
                                pauseAfterMs = config.wordPauseMs
                            )
                        )
                        continue
                    }

                    if (repeatInfo != null) {
                        var count = 1
                        var scanEnd = gEnd
                        while (scanEnd < n) {
                            var probe = scanEnd
                            while (probe < n && (input[probe] == ' ' || input[probe] == '\t')) {
                                probe++
                            }
                            if (probe < n && input[probe] == ch) {
                                count++
                                scanEnd = probe + 1
                            } else {
                                break
                            }
                        }

                        val shouldSpeakPunct = when (config.punctuationVerbosity) {
                            PunctuationVerbosity.SOME -> false
                            PunctuationVerbosity.MOST ->
                                count >= repeatInfo.minCount || ch in SECONDARY_SPOKEN_IN_MOST
                            PunctuationVerbosity.ALL ->
                                // Keep URL slashes '//' intact unless 3+ slashes
                                !(ch in setOf('/', '\\') && count in 1..2)
                        }

                        if (shouldSpeakPunct) {
                            val originalSpan = input.substring(i, scanEnd)
                            val spoken = if (count >= 2) {
                                formatCountedArabic(count, repeatInfo)
                            } else {
                                repeatInfo.singular
                            }
                            i = scanEnd
                            result.add(
                                ProcessedToken(
                                    original = originalSpan,
                                    transformed = spoken,
                                    isArabicWord = false,
                                    isPunctuation = false,
                                    isWhitespace = false,
                                    transformationType = EndingTransformationType.REPEATED_SYMBOL_COLLAPSED,
                                    pauseAfterMs = if (repeatInfo.isPauseBoundary) config.punctuationPauseMs else config.wordPauseMs,
                                    isPauseBoundary = repeatInfo.isPauseBoundary
                                )
                            )
                            continue
                        }

                        // In SOME mode, collapse repeated identical sentence punctuation (e.g. "!!!!!!!", ".....", "---")
                        // into a single silent pause token so it doesn't stall or repeat.
                        if (count >= repeatInfo.minCount && (ch in MAJOR_PUNCTUATION || ch in MINOR_PUNCTUATION)) {
                            val rawSpan = input.substring(i, scanEnd)
                            i = scanEnd
                            val isOpeningOnly = ch in OPENING_NON_PAUSE_PUNCT
                            val isMajor = ch in MAJOR_PUNCTUATION || count >= 3
                            result.add(
                                ProcessedToken(
                                    original = rawSpan,
                                    transformed = rawSpan,
                                    isArabicWord = false,
                                    isPunctuation = true,
                                    isWhitespace = false,
                                    transformationType = EndingTransformationType.NON_ARABIC,
                                    pauseAfterMs = when {
                                        isOpeningOnly -> 0
                                        isMajor -> config.punctuationPauseMs
                                        else -> (config.punctuationPauseMs * 0.6f).toInt().coerceAtLeast(100)
                                    },
                                    isPauseBoundary = !isOpeningOnly
                                )
                            )
                            continue
                        }

                        if (ch !in MAJOR_PUNCTUATION && ch !in MINOR_PUNCTUATION) {
                            val rawSpan = input.substring(i, scanEnd)
                            i = scanEnd
                            result.add(
                                ProcessedToken(
                                    original = rawSpan,
                                    transformed = rawSpan,
                                    isArabicWord = false,
                                    isPunctuation = false,
                                    isWhitespace = false,
                                    transformationType = EndingTransformationType.NON_ARABIC,
                                    pauseAfterMs = 0
                                )
                            )
                            continue
                        }
                    }

                    val start = i
                    var isMajor = ch in MAJOR_PUNCTUATION
                    while (i < n && (input[i] in MAJOR_PUNCTUATION || input[i] in MINOR_PUNCTUATION)) {
                        if (i > start && input[i] != ch) {
                            val nextInfo = REPEATABLE_SYMBOL_OR_PUNCT_INFO[input[i]]
                            if (nextInfo != null && i + 1 < n && input[i + 1] == input[i]) {
                                break
                            }
                            if (config.punctuationVerbosity == PunctuationVerbosity.ALL ||
                                (config.punctuationVerbosity == PunctuationVerbosity.MOST && input[i] in SECONDARY_SPOKEN_IN_MOST)
                            ) {
                                break
                            }
                        }
                        if (input[i] in MAJOR_PUNCTUATION) isMajor = true
                        i++
                    }
                    if (i == start) {
                        i = gEnd
                    }
                    val punct = input.substring(start, i)
                    val isOpeningOnly = punct.all { it in OPENING_NON_PAUSE_PUNCT }
                    val pause = when {
                        isOpeningOnly -> 0
                        isMajor -> config.punctuationPauseMs
                        else -> (config.punctuationPauseMs * 0.6f).toInt().coerceAtLeast(100)
                    }
                    result.add(
                        ProcessedToken(
                            original = punct,
                            transformed = punct,
                            isArabicWord = false,
                            isPunctuation = true,
                            isWhitespace = false,
                            transformationType = EndingTransformationType.NON_ARABIC,
                            pauseAfterMs = pause,
                            isPauseBoundary = !isOpeningOnly
                        )
                    )
                }

                else -> {
                    val start = i
                    while (i < n) {
                        val curGEnd = graphemeEnds[i].coerceIn(i + 1, n)
                        val curG = input.substring(i, curGEnd)
                        if (isNumericStart(input, i) ||
                            isArabicWordChar(input[i]) ||
                            input[i].isWhitespace() ||
                            isRepeatableSymbolGrapheme(curG) ||
                            input[i] in MAJOR_PUNCTUATION ||
                            input[i] in MINOR_PUNCTUATION ||
                            input[i] in REPEATABLE_SYMBOL_OR_PUNCT_INFO
                        ) {
                            break
                        }
                        i = curGEnd
                    }
                    if (i == start) i = gEnd
                    val other = input.substring(start, i)
                    result.add(
                        ProcessedToken(
                            original = other,
                            transformed = other,
                            isArabicWord = false,
                            isPunctuation = false,
                            isWhitespace = false,
                            transformationType = EndingTransformationType.NON_ARABIC,
                            pauseAfterMs = config.wordPauseMs
                        )
                    )
                }
            }
        }

        return result
    }

    /**
     * Transforms a single Arabic word so its final letter is strictly Sakin (تسكين أواخر الكلمات).
     */
    fun transformArabicWord(rawWord: String, config: SukunConfig): Pair<String, EndingTransformationType> {
        val cleaned = rawWord.filter { it != TATWEEL }
        if (cleaned.isEmpty()) return rawWord to EndingTransformationType.NON_ARABIC

        val letterCount = cleaned.count { isArabicLetter(it) }
        if (letterCount == 1) {
            return cleaned to EndingTransformationType.SINGLE_LETTER_PRESERVED
        }

        // Find index of the last base Arabic letter
        var lastLetterIdx = -1
        for (idx in cleaned.indices.reversed()) {
            if (isArabicLetter(cleaned[idx])) {
                lastLetterIdx = idx
                break
            }
        }
        if (lastLetterIdx == -1) return rawWord to EndingTransformationType.NON_ARABIC

        val lastLetter = cleaned[lastLetterIdx]
        val trailingMarks = cleaned.substring(lastLetterIdx + 1)
        val hasTrailingTanwin = trailingMarks.any { it in TANWIN_MARKS }
        val hasTrailingVowel = trailingMarks.any { it in VOWEL_HARAKAT }
        val hasTrailingShadda = trailingMarks.contains(SHADDA)

        // Check character immediately before lastLetterIdx (to inspect preceding vowel / base letter)
        val prefixWithoutTrailing = cleaned.substring(0, lastLetterIdx)
        val unvocalizedBase = cleaned.filter { isArabicLetter(it) }

        // 1. Handle Tanwin Fath on trailing Alif / Alif Maqsura (e.g., كتاباً, شكراً, هُدًى)
        // Note: In Unicode, كتاباً can be written ا + ً  OR  ً + ا
        val prevChar = prefixWithoutTrailing.lastOrNull()
        if (lastLetter == 'ا' && (trailingMarks.contains(FATHATAN) || prevChar == FATHATAN)) {
            if (config.tanwinRule == TanwinRule.STRICT_CONSONANT_SUKUN) {
                // Strip the trailing tanwin alif and fathatan, then sukun the actual consonant before it
                val withoutAlif = prefixWithoutTrailing.trimEnd { it == FATHATAN || it in VOWEL_HARAKAT || it == SUKUN }
                if (withoutAlif.any { isArabicLetter(it) }) {
                    val (rebuilt, _) = transformArabicWord(withoutAlif, config)
                    return rebuilt to EndingTransformationType.TANWIN_STRIPPED_SUKUN
                }
            } else {
                // Standard Waqf: keep mad alif without tanwin (e.g., كتاباً -> كتابا)
                val cleanPrefix = prefixWithoutTrailing.trimEnd { it == FATHATAN }
                val cleanTrailing = trailingMarks.filter { it != FATHATAN }
                return (cleanPrefix + lastLetter + cleanTrailing) to EndingTransformationType.TANWIN_ALIF_WAQF
            }
        }

        // 2. Handle Taa Marbuta (ة) at the end of a word
        if (lastLetter == 'ة') {
            return when (config.taaMarbutaRule) {
                TaaMarbutaRule.HA_SAKIN -> {
                    (prefixWithoutTrailing + "ه" + SUKUN) to EndingTransformationType.TAA_MARBUTA_TO_HA
                }
                TaaMarbutaRule.KEEP_TAA_MARBUTA_SAKIN -> {
                    (prefixWithoutTrailing + "ة" + SUKUN) to EndingTransformationType.TAA_MARBUTA_SAKIN
                }
                TaaMarbutaRule.TAA_SAKIN -> {
                    (prefixWithoutTrailing + "ت" + SUKUN) to EndingTransformationType.TAA_MARBUTA_SAKIN
                }
            }
        }

        // 3. Handle inherently sakin Alif / Alif Maqsura (ا, ى, آ, ٱ)
        if (lastLetter in INHERENTLY_SAKIN_ALIFS) {
            val nonVowelTrailing = trailingMarks.filter { it !in VOWEL_HARAKAT && it != SUKUN }
            val result = prefixWithoutTrailing + lastLetter + nonVowelTrailing
            val type = if (hasTrailingTanwin) {
                EndingTransformationType.TANWIN_ALIF_WAQF
            } else {
                EndingTransformationType.LONG_VOWEL_NATURAL
            }
            return result to type
        }

        // 4. Handle final Waw (و) and Yaa (ي)
        if ((lastLetter == 'و' || lastLetter == 'ي') && !config.forceSukunOnWawYa) {
            // Strip any trailing short vowels/tanwin/sukun while preserving natural Waw/Yaa (and shadda if present)
            val keptMarks = trailingMarks.filter { it !in VOWEL_HARAKAT && it != SUKUN }
            return (prefixWithoutTrailing + lastLetter + keptMarks) to EndingTransformationType.LONG_VOWEL_NATURAL
        }

        // 5. General Arabic consonant (or vocalized/geminated و/ي, or forced sukun on و/ي):
        // Strip all trailing vowels (َ ُ ِ ً ٌ ٍ) and any duplicate sukun, preserve shadda (ّ), and append Sukun (ْ)
        val preservedShadda = if (hasTrailingShadda) SHADDA.toString() else ""
        val rebuilt = prefixWithoutTrailing + lastLetter + preservedShadda + SUKUN

        val type = when {
            hasTrailingTanwin -> EndingTransformationType.TANWIN_STRIPPED_SUKUN
            hasTrailingShadda -> EndingTransformationType.SHADDA_SUKUN
            else -> EndingTransformationType.CONSONANT_SUKUN
        }
        return rebuilt to type
    }

    private fun escapeXml(text: String): String {
        return text
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
            .replace("'", "&apos;")
    }

    private fun unescapeXml(text: String): String {
        return text
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&apos;", "'")
            .replace("&amp;", "&")
    }
}
