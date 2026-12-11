package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.AmiriFontFamily

private data class SukunRuleGuideItem(
    val id: String,
    val titleAr: String,
    val descriptionAr: String,
    val beforeExample: String,
    val afterExample: String,
    val testSentence: String
)

private val RULE_ITEMS = listOf(
    SukunRuleGuideItem(
        id = "irab_stripping",
        titleAr = "١. تسكين أواخر الكلمات في الوصل والوقف",
        descriptionAr = "يقوم المحرك بحذف حركات الإعراب (الفتحة والضمة والكسرة) من الحرف الأخير لكل كلمة عربية وإبدالها بسكون صريح، سواء عند الوقوف على الكلمة أو متابعة القراءة.",
        beforeExample = "ذهبَ الولدُ إلى البيتِ",
        afterExample = "ذهبْ الولدْ إلى البيتْ",
        testSentence = "ذهبَ الولدُ إلى البيتِ ثم فتحَ البابَ بهدوءٍ."
    ),
    SukunRuleGuideItem(
        id = "taa_marbuta",
        titleAr = "٢. تسكين التاء المربوطة (ة ← هْ)",
        descriptionAr = "في القراءة المستمرة، تُنطق التاء المربوطة عادةً تاءً متحركةً مع الكلمة التالية. يعالجها المحرك بتحويلها إلى هاء ساكنة (أو حسب اختيارك في الإعدادات) لضمان سكونها التام.",
        beforeExample = "المدرسةُ الجميلةُ كبيرةٌ",
        afterExample = "المدرسهْ الجميلهْ كبيرهْ",
        testSentence = "هذهِ المدرسةُ الحديثةُ تقدمُ تجربةً تعليميةً متميزةً."
    ),
    SukunRuleGuideItem(
        id = "tanwin",
        titleAr = "٣. معالجة التنوين (ً ٌ ٍ)",
        descriptionAr = "يحذف المحرك تنوين الضم والكسر ويضع السكون على الحرف الأخير، بينما يتيح في تنوين الفتح إبقاء مدّ الألف الساكن (مد العوض) أو تسكين الحرف الصحيح مباشرة.",
        beforeExample = "كتابٌ جديدٌ وعلمٌ نافعٌ",
        afterExample = "كتابْ جديدْ وعلمْ نافعْ",
        testSentence = "قرأتُ كتاباً مفيداً في وقتٍ قصيرٍ وبأسلوبٍ سلسٍ."
    ),
    SukunRuleGuideItem(
        id = "shadda_madd",
        titleAr = "٤. الشدّة وحروف المدّ الطبيعية",
        descriptionAr = "عند انتهاء الكلمة بحرف مشدّد يحافظ المحرك على الشدّة مع إسكانها، أما حروف المدّ (ا، ى، و، ي المدية) فتبقى ساكنة بطبيعتها دون تشويه النطق.",
        beforeExample = "الحقُّ واضحٌ في كلِّ زمانٍ",
        afterExample = "الحقّْ واضحْ في كلّْ زمانْ",
        testSentence = "الحقُّ واضحٌ في كلِّ مكانٍ، والنورُ يهدي إلى الطريقِ المستقيمِ."
    ),
    SukunRuleGuideItem(
        id = "stitch_strategy",
        titleAr = "٥. الوصل الصوتي القطعي مقابل فواصل SSML",
        descriptionAr = "في وضع «التسكين القطعي»، يُنطق كل لفظ بوقف تام لدى محرك جوجل ثم تُدمج المقاطع صوتياً مع قصّ الفراغات وزمن وصل مضبوط، مما يمنع المحرك الأساسي من تحريك أواخر الكلمات تماماً.",
        beforeExample = "نطق مستمر بتحريك الأواخر",
        afterExample = "وصل سلس بسكون مضمون ١٠٠٪",
        testSentence = "يعملُ المحركُ على دمجِ الكلماتِ الساكنةِ بسلاسةٍ تامةٍ."
    ),
    SukunRuleGuideItem(
        id = "pause_only_vs_all",
        titleAr = "٦. التسكين عند الوقف فقط مع إبقاء التشكيل في الوصل",
        descriptionAr = "يمكنك التبديل في أي وقت بين «سكون في الوصل والوقف» أو «سكون عند الوقف فقط»؛ حيث يحافظ الخيار الثاني على الحركات والتشكيل أثناء مواصلة القراءة ويسكّن الكلمة فقط عند الفواصل ونهاية الجمل.",
        beforeExample = "قرأَ الطالبُ الدرسَ، ثم كتبَ الواجبَ.",
        afterExample = "قرأَ الطالبُ الدرسْ، ثم كتبَ الواجبْ.",
        testSentence = "قرأَ الطالبُ الدرسَ بوضوحٍ، ثم كتبَ الواجبَ في الدفترِ."
    )
)

@Composable
fun RulesScreen(
    onTrySentenceInStudio: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        item {
            Surface(
                modifier = Modifier.widthIn(max = 760.dp).fillMaxWidth(),
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MenuBook,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(28.dp)
                    )
                    Column {
                        Text(
                            text = "منهجية تسكين أواخر الكلمات",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Text(
                            text = "هكذا يحوّل المحرك النص العربي قبل إرساله إلى محرك الصوت لضمان سكون آخر كل كلمة في الوصل والوقف.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                        )
                    }
                }
            }
        }

        items(RULE_ITEMS, key = { it.id }) { rule ->
            ElevatedCard(
                modifier = Modifier.widthIn(max = 760.dp).fillMaxWidth(),
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.elevatedCardColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = rule.titleAr,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = rule.descriptionAr,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text(
                                    text = "الأصل",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = rule.beforeExample,
                                    style = TextStyle(
                                        fontFamily = AmiriFontFamily,
                                        fontSize = 18.sp,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                )
                            }
                        }

                        Surface(
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.45f))
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text(
                                    text = "بعد التسكين",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.secondary,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = rule.afterExample,
                                    style = TextStyle(
                                        fontFamily = AmiriFontFamily,
                                        fontSize = 18.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        FilledTonalButton(
                            onClick = { onTrySentenceInStudio(rule.testSentence) },
                            modifier = Modifier.testTag("try_rule_${rule.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "تجربة المثال في الاستوديو",
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                    }
                }
            }
        }

        item {
            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}
