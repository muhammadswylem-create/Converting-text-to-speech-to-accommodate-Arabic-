package com.example.data

data class SampleTextPreset(
    val id: String,
    val titleAr: String,
    val badgeAr: String,
    val text: String
)

object SampleTexts {
    const val DEFAULT_TEXT =
        "يقرأُ الطالبُ الدرسَ بصوتٍ واضحٍ، ثم يكتبُ الواجبَ في الدفترِ الجديدِ قبلَ نهايةِ الحصةِ."

    val PRESETS = listOf(
        SampleTextPreset(
            id = "full_irab",
            titleAr = "نص مشكول بحركات الإعراب",
            badgeAr = "تشكيل كامل",
            text = "ذهبَ الولدُ إلى المدرسةِ صباحاً، وقابلَ المعلمَ في الساحةِ الواسعةِ، ثم بدأَ القراءةَ بثقةٍ."
        ),
        SampleTextPreset(
            id = "unvocalized",
            titleAr = "نص عربي بدون تشكيل",
            badgeAr = "قراءة متواصلة",
            text = "يعتمد محرك نطق سكون على تسكين الحرف الأخير من كل كلمة عربية سواء عند الوقوف أو أثناء الاستمرارية في القراءة."
        ),
        SampleTextPreset(
            id = "taa_marbuta_tanwin",
            titleAr = "تاء مربوطة وتنوين وشدة",
            badgeAr = "اختبار القواعد",
            text = "هذه مكتبةٌ جميلةٌ ومنظمةٌ جداً، تحتوي على كتبٍ قيمةٍ، والبحثُ فيها حقٌّ مهمٌّ لكلِ باحثٍ."
        ),
        SampleTextPreset(
            id = "news_style",
            titleAr = "أسلوب إخباري متواصل",
            badgeAr = "سرد إخباري",
            text = "أعلنت المؤسسةُ العلميةُ عن إطلاقِ برنامجٍ جديدٍ لتعليمِ اللغةِ العربيةِ، ويهدفُ المشروعُ إلى تطويرِ مهاراتِ النطقِ السليمِ."
        ),
        SampleTextPreset(
            id = "numbers_and_time",
            titleAr = "الأرقام والعملات والوقت",
            badgeAr = "أرقام ووقت",
            text = "وصلَ المبلغُ إلى 1.5 دولار بعد خصمِ 0.5 دولار، وسيبدأُ الاجتماعُ في الساعةِ 02:30 م."
        ),
        SampleTextPreset(
            id = "emojis_and_symbols",
            titleAr = "الرموز التعبيرية والنجوم والترقيم",
            badgeAr = "إيموجي ورموز",
            text = "أحسنتَ! **ملاحظة مهمة** 😊😊😊😊😊😊😊 ماذا حدث؟؟؟"
        )
    )
}
