package com.example.recitation

/**
 * Section 8 — Separate Tajweed Evaluation Architecture.
 * Strictly decoupled from ASR word-matching (`QuranRecitationAligner`) so missing Tajweed
 * model capabilities NEVER fabricate fake Tajweed scores or interfere with word accuracy.
 */
sealed interface TajweedCapabilityState {
    data class Unavailable(
        val titleArabic: String = "تحليل أحكام التجويد الآلي غير مفعّل حاليًا",
        val explanationArabic: String = "يركز نظام التسميع الحالي على التحقق من صحة الكلمات والترتيب والحفظ فقط. تم عزل وحدة أحكام التجويد (المدود والغنة والقلقلة ومخارج الحروف) لاستقبال نموذج تجويدي متخصص مستقبلًا دون عرض نتائج مصطنعة."
    ) : TajweedCapabilityState

    data class Ready(val modelVersion: String) : TajweedCapabilityState
}

data class TajweedEvaluationResult(
    val isAvailable: Boolean,
    val noticeArabic: String,
    val ruleFindings: List<String> = emptyList()
)

interface TajweedAnalyzerPort {
    val capabilityState: TajweedCapabilityState
    suspend fun analyzeSegment(
        samples16k: FloatArray,
        expectedUthmaniText: String
    ): TajweedEvaluationResult
}

class PlaceholderTajweedAnalyzer : TajweedAnalyzerPort {
    override val capabilityState: TajweedCapabilityState = TajweedCapabilityState.Unavailable()

    override suspend fun analyzeSegment(
        samples16k: FloatArray,
        expectedUthmaniText: String
    ): TajweedEvaluationResult {
        return TajweedEvaluationResult(
            isAvailable = false,
            noticeArabic = "التقييم التجويدي الآلي غير متوفر في هذا الإصدار؛ لا يتم إصدار درجات تجويد تقديرية."
        )
    }
}
