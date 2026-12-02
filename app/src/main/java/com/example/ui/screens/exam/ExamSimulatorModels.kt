package com.example.ui.screens.exam

data class ExamTargetScoreOption(
    val percent: Int,
    val labelAr: String,
    val difficultyHintAr: String,
    val emoji: String
)

data class GeneratedExamQuestion(
    val id: Int,
    val questionText: String,
    val options: List<String>,
    val correctOptionIndex: Int,
    val topicTag: String,
    val teacherTrickNote: String,
    val stepByStepExplanation: String
)

data class GeneratedExamPaper(
    val examTitle: String,
    val subject: String,
    val gradeYear: String,
    val targetScorePercent: Int,
    val teacherStyleSummary: String,
    val durationMinutes: Int,
    val questions: List<GeneratedExamQuestion>
)

data class ExamEvaluationResult(
    val paper: GeneratedExamPaper,
    val selectedAnswers: Map<Int, Int>,
    val correctCount: Int,
    val totalCount: Int,
    val scorePercent: Int,
    val passedTarget: Boolean,
    val weakTopics: List<String>,
    val elapsedSeconds: Int
)

enum class ExamSimulatorPhase {
    SETUP,
    GENERATING,
    TAKING,
    RESULTS
}

object ExamSimulatorDefaults {
    val targetScores = listOf(
        ExamTargetScoreOption(80, "80% جيد جداً", "أسئلة متوازنة تغطي الأفكار الأساسية", "📘"),
        ExamTargetScoreOption(85, "85% ممتاز", "مزيج من الأسئلة المباشرة والذكية", "⭐"),
        ExamTargetScoreOption(90, "90% امتياز", "أسئلة دقيقة بمهارات ربط واستنتاج", "🔥"),
        ExamTargetScoreOption(95, "متفوق 95%+", "أفكار عليا وتركّات أوائل الجمهورية", "🏆")
    )

    val teacherStylePresets = listOf(
        "يركز على الفهم العميق ويلعب في الألفاظ والاختيارات المتقاربة",
        "يكثر من المسائل الحسابية وتطبيقات القوانين بخطوتين",
        "يحب الأسئلة المقارنة وربط الدروس ببعضها (امتحان نظام حديث)",
        "يركز على نقاط الكتاب المدرسي الدقيقة والاستثناءات"
    )
}
