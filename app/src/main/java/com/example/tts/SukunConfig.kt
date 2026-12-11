package com.example.tts

enum class SukunSynthesisMode(
    val id: String,
    val titleAr: String,
    val subtitleAr: String
) {
    WORD_BY_WORD_STITCH(
        id = "word_stitch",
        titleAr = "تسكين قطعي (وصل صوتي محكم)",
        subtitleAr = "يُعالج كل كلمة بوقفٍ ساكن مضمون ١٠٠٪ ثم يدمج الصوت بسلاسة مع تحكم كامل بزمن السكتة"
    ),
    SSML_MICRO_BREAK(
        id = "ssml_micro_break",
        titleAr = "تسكين ذكي بفواصل دقيقة (SSML)",
        subtitleAr = "يدرج فواصل زمنية دقيقة جداً لمنع محرك النطق من تحريك أواخر الكلمات أثناء الوصل"
    ),
    DIRECT_TEXT_SUKUN(
        id = "direct_text",
        titleAr = "تسكين نصي مباشر",
        subtitleAr = "يرسل النص المشكول بالسكون مباشرة للمحرك الأساسي بأقل زمن استجابة"
    );

    companion object {
        fun fromId(id: String?): SukunSynthesisMode =
            entries.firstOrNull { it.id == id } ?: WORD_BY_WORD_STITCH
    }
}

enum class TaaMarbutaRule(
    val id: String,
    val titleAr: String,
    val exampleAr: String
) {
    HA_SAKIN(
        id = "ha_sakin",
        titleAr = "هاء ساكنة (هْ) — وقف فصيح",
        exampleAr = "المدرسةُ ← المدرسهْ"
    ),
    KEEP_TAA_MARBUTA_SAKIN(
        id = "keep_ta_marbuta",
        titleAr = "تاء مربوطة ساكنة (ةْ)",
        exampleAr = "المدرسةُ ← المدرسةْ"
    ),
    TAA_SAKIN(
        id = "taa_sakin",
        titleAr = "تاء مفتوحة ساكنة (تْ)",
        exampleAr = "المدرسةُ ← المدرستْ"
    );

    companion object {
        fun fromId(id: String?): TaaMarbutaRule =
            entries.firstOrNull { it.id == id } ?: HA_SAKIN
    }
}

enum class TanwinRule(
    val id: String,
    val titleAr: String,
    val exampleAr: String
) {
    WAQF_STANDARD(
        id = "waqf_standard",
        titleAr = "حذف التنوين مع إبقاء ألف العوض",
        exampleAr = "كتاباً ← كتابا | قلمٌ ← قلمْ"
    ),
    STRICT_CONSONANT_SUKUN(
        id = "strict_consonant",
        titleAr = "تسكين قسري حتى على ألف التنوين",
        exampleAr = "كتاباً ← كتابْ | قلمٌ ← قلمْ"
    );

    companion object {
        fun fromId(id: String?): TanwinRule =
            entries.firstOrNull { it.id == id } ?: WAQF_STANDARD
    }
}

enum class SukunScopeMode(
    val id: String,
    val shortTitleAr: String,
    val titleAr: String,
    val subtitleAr: String
) {
    ALL_WORDS_ALWAYS(
        id = "all_words",
        shortTitleAr = "سكون في الوصل والوقف",
        titleAr = "تسكين أواخر جميع الكلمات (في الوصل والوقف)",
        subtitleAr = "ينطق الحرف الأخير من كل كلمة عربية ساكناً سواء عند الوقوف أو مواصلة القراءة"
    ),
    PAUSE_ONLY_PRESERVE_WASL(
        id = "pause_only",
        shortTitleAr = "سكون عند الوقف فقط",
        titleAr = "تسكين عند الوقف فقط (مع التشكيل في الوصل)",
        subtitleAr = "يسكّن الحرف الأخير عند الوقف ونهاية الجمل فقط، ويحافظ على التشكيل وحركات الإعراب أثناء مواصلة القراءة"
    );

    companion object {
        fun fromId(id: String?): SukunScopeMode =
            entries.firstOrNull { it.id == id } ?: ALL_WORDS_ALWAYS
    }
}

enum class PunctuationVerbosity(
    val id: String,
    val shortTitleAr: String,
    val titleAr: String,
    val subtitleAr: String
) {
    SOME(
        id = "some",
        shortTitleAr = "بعض (كتوك باك)",
        titleAr = "بعض — تجاهل العلامات غير الهامة (الافتراضي)",
        subtitleAr = "يتجاهل النجوم (*) والرموز التزيينية وعلامات الترقيم المعتادة، مع اختصار الإيموجي المكررة فقط"
    ),
    MOST(
        id = "most",
        shortTitleAr = "معظم",
        titleAr = "معظم — نطق الرموز واختصار التكرار",
        subtitleAr = "ينطق الرموز والنجوم وعلامات الترقيم المكررة بعددها، ويبقي الترقيم العادي كسكتات"
    ),
    ALL(
        id = "all",
        shortTitleAr = "الجميع",
        titleAr = "الجميع — نطق جميع علامات الترقيم",
        subtitleAr = "ينطق كل علامات الترقيم والرموز باسمها العربي مع اختصار المكرر منها بعدده"
    );

    companion object {
        fun fromId(id: String?): PunctuationVerbosity =
            entries.firstOrNull { it.id == id } ?: SOME
    }
}

data class SukunConfig(
    val sukunScopeMode: SukunScopeMode = SukunScopeMode.ALL_WORDS_ALWAYS,
    val synthesisMode: SukunSynthesisMode = SukunSynthesisMode.WORD_BY_WORD_STITCH,
    val punctuationVerbosity: PunctuationVerbosity = PunctuationVerbosity.SOME,
    val taaMarbutaRule: TaaMarbutaRule = TaaMarbutaRule.HA_SAKIN,
    val tanwinRule: TanwinRule = TanwinRule.WAQF_STANDARD,
    val forceSukunOnWawYa: Boolean = false,
    val speechRate: Float = 1.0f,
    val pitch: Float = 1.0f,
    val wordPauseMs: Int = 45,
    val punctuationPauseMs: Int = 280,
    val preferredBackendEngine: String = "com.google.android.tts",
    val preferredVoiceName: String = ""
)
