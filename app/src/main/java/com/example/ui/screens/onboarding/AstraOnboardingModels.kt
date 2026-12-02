package com.example.ui.screens.onboarding

import androidx.compose.ui.graphics.Color

enum class AstraUserRole(val id: String, val labelAr: String, val subtitleAr: String, val emoji: String) {
    STUDENT("STUDENT", "طالب / طالبة", "أبني خطتي الدراسية وأستعد للامتحانات", "🎓"),
    PARENT("PARENT", "ولي أمر", "أتابع تقدم ابني أو ابنتي في الدراسة", "👨‍👩‍👧"),
    TEACHER("TEACHER", "معلم / معلمة", "أراجع المناهج وأصمم اختبارات للطلاب", "👨‍🏫"),
    OTHER("OTHER", "متعلم حر / آخر", "أتعلم مهارات ومواد جديدة بانتظام", "✨")
}

data class AstraCountryOption(
    val id: String,
    val nameAr: String,
    val flagEmoji: String,
    val curriculumLabel: String
)

enum class AstraEducationStage(
    val id: String,
    val titleAr: String,
    val subtitleAr: String,
    val emoji: String,
    val defaultGrades: List<String>
) {
    PRIMARY(
        id = "PRIMARY",
        titleAr = "التعليم الابتدائي",
        subtitleAr = "تأسيس ممتع ومبسط للمواد الأساسية",
        emoji = "🌱",
        defaultGrades = listOf(
            "الصف الأول الابتدائي",
            "الصف الثاني الابتدائي",
            "الصف الثالث الابتدائي",
            "الصف الرابع الابتدائي",
            "الصف الخامس الابتدائي",
            "الصف السادس الابتدائي"
        )
    ),
    MIDDLE(
        id = "MIDDLE",
        titleAr = "التعليم الإعدادي",
        subtitleAr = "فهم عميق وتجهيز قوي للشهادة الإعدادية",
        emoji = "📘",
        defaultGrades = listOf(
            "الصف الأول الإعدادي",
            "الصف الثاني الإعدادي",
            "الصف الثالث الإعدادي"
        )
    ),
    HIGH_SCHOOL(
        id = "HIGH_SCHOOL",
        titleAr = "الثانوية العامة",
        subtitleAr = "مسار التفوق والمجموع النهائي (علمي / أدبي)",
        emoji = "🎯",
        defaultGrades = listOf(
            "الصف الأول الثانوي",
            "الصف الثاني الثانوي",
            "الصف الثالث الثانوي"
        )
    ),
    BACCALAUREATE(
        id = "BACCALAUREATE",
        titleAr = "البكالوريا المصرية",
        subtitleAr = "مسارات التخصص الحديثة (طب، هندسة، أعمال، آداب)",
        emoji = "🏛️",
        defaultGrades = listOf(
            "الأول البكالوريا (السنة التمهيدية)",
            "الثاني البكالوريا (المسار التخصصي)",
            "الثالث البكالوريا (سنة الشهادة)"
        )
    ),
    UNIVERSITY(
        id = "UNIVERSITY",
        titleAr = "الجامعة / المعاهد العليا",
        subtitleAr = "تنظيم المحاضرات، التلخيص الذكي، وامتحانات الكلية",
        emoji = "🎓",
        defaultGrades = listOf(
            "الفرقة الأولى الجامعية",
            "الفرقة الثانية الجامعية",
            "الفرقة الثالثة الجامعية",
            "الفرقة الرابعة / التخرج",
            "دراسات عليا / ماجستير"
        )
    )
}

data class AstraStudyTrackOption(
    val id: String,
    val titleAr: String,
    val subtitleAr: String,
    val emoji: String
)

data class AstraStudyGoalOption(
    val id: String,
    val titleAr: String,
    val subtitleAr: String,
    val emoji: String
)

data class AstraTimeSlotOption(
    val id: String,
    val titleAr: String,
    val rangeAr: String,
    val sunProgress: Float, // 0f dawn .. 1f night
    val emoji: String
)

enum class AstraTutorPersona(
    val id: String,
    val nameAr: String,
    val taglineAr: String,
    val sampleSpeechAr: String,
    val accentColor: Color,
    val suitGlowColor: Color,
    val ttsPitch: Float,
    val ttsRate: Float
) {
    SALLY(
        id = "SALLY",
        nameAr = "سالي",
        taglineAr = "هادئة وصبورة، تشرح خطوة بخطوة",
        sampleSpeechAr = "أهلاً بك يا بطل! أنا سالي، سأكون معك خطوة بخطوة بهدوء حتى تفهم كل فكرة بسهولة.",
        accentColor = Color(0xFF38BDF8),
        suitGlowColor = Color(0xFF0EA5E9),
        ttsPitch = 1.15f,
        ttsRate = 0.92f
    ),
    NEIL(
        id = "NEIL",
        nameAr = "نيل",
        taglineAr = "واضح ومختصر، بلا حشو",
        sampleSpeechAr = "مرحباً! أنا نيل. سنصل معاً للخلاصة بأسرع طريقة واضحة ومباشرة لتتفوق في امتحانك.",
        accentColor = Color(0xFF6366F1),
        suitGlowColor = Color(0xFF4F46E5),
        ttsPitch = 0.96f,
        ttsRate = 1.03f
    ),
    BUZZ(
        id = "BUZZ",
        nameAr = "باز",
        taglineAr = "مرح ونشيط، يحفّزك دائماً",
        sampleSpeechAr = "يلا بينا يا بطل! أنا باز، هنخلي المذاكرة ممتعة وسريعة وهنقفل الامتحان سوا بإذن الله!",
        accentColor = Color(0xFFF59E0B),
        suitGlowColor = Color(0xFFD97706),
        ttsPitch = 1.08f,
        ttsRate = 1.12f
    );

    companion object {
        fun fromId(raw: String): AstraTutorPersona {
            return entries.firstOrNull { it.id.equals(raw, ignoreCase = true) } ?: NEIL
        }
    }
}

enum class AstraThemeMode(val id: String, val titleAr: String, val subtitleAr: String, val emoji: String) {
    DARK("DARK", "داكن", "مريح للعين أثناء المذاكرة الليلية", "🌙"),
    LIGHT("LIGHT", "فاتح", "مشرق وواضح للمذاكرة النهارية", "☀️"),
    SYSTEM("SYSTEM", "مطابقة جهازي", "يتغير تلقائياً مع إعدادات هاتفك", "📱")
}

object AstraOnboardingCatalog {
    val countries = listOf(
        AstraCountryOption("EG", "مصر", "🇪🇬", "المنهج المصري الرسمي (عام / بكالوريا / أزهر)"),
        AstraCountryOption("SA", "السعودية", "🇸🇦", "المنهج السعودي (مسارات / قدرات / تحصيلي)"),
        AstraCountryOption("AE", "الإمارات", "🇦🇪", "المنهج الإماراتي (وزاري / متقدم)"),
        AstraCountryOption("JO", "الأردن", "🇯🇴", "المنهج الأردني (توجيهي)"),
        AstraCountryOption("KW", "الكويت", "🇰🇼", "المنهج الكويتي الرسمي"),
        AstraCountryOption("QA", "قطر", "🇶🇦", "المنهج القطري الرسمي"),
        AstraCountryOption("MA", "المغرب", "🇲🇦", "المنهج المغربي (البكالوريا)"),
        AstraCountryOption("DZ", "الجزائر", "🇩🇿", "المنهج الجزائري (البكالوريا)")
    )

    fun tracksForStage(stage: AstraEducationStage): List<AstraStudyTrackOption> = when (stage) {
        AstraEducationStage.HIGH_SCHOOL -> listOf(
            AstraStudyTrackOption("علمي علوم", "علمي علوم", "أحياء، كيمياء، فيزياء، جيولوجيا", "🧬"),
            AstraStudyTrackOption("علمي رياضة", "علمي رياضة", "رياضيات بحتة وتطبيقية، فيزياء، كيمياء", "📐"),
            AstraStudyTrackOption("أدبي", "أدبي", "تاريخ، جغرافيا، فلسفة، علم نفس", "📜"),
            AstraStudyTrackOption("عام", "عام (الصف الأول)", "جميع المواد الأساسية للثانوية", "📚")
        )
        AstraEducationStage.BACCALAUREATE -> listOf(
            AstraStudyTrackOption("الطب وعلوم الحياة", "مسار الطب وعلوم الحياة", "أحياء متقدمة، كيمياء، فيزياء طبية", "🩺"),
            AstraStudyTrackOption("الهندسة وعلوم الحاسب", "مسار الهندسة وعلوم الحاسب", "رياضيات متقدمة، فيزياء، برمجة وحاسب", "💻"),
            AstraStudyTrackOption("الأعمال", "مسار الأعمال", "اقتصاد، محاسبة، إدارة، إحصاء", "📊"),
            AstraStudyTrackOption("الآداب والفنون", "مسار الآداب والفنون", "لغات، تاريخ، جغرافيا، إعلام وفنون", "🎨")
        )
        AstraEducationStage.UNIVERSITY -> listOf(
            AstraStudyTrackOption("كليات الطب والعلوم", "كليات الطب والصيدلة والعلوم", "مواد طبية ومعملية", "🔬"),
            AstraStudyTrackOption("كليات الهندسة والحاسبات", "الهندسة والحاسبات والذكاء الاصطناعي", "برمجة، رياضيات، تصميم", "⚙️"),
            AstraStudyTrackOption("كليات التجارة والحقوق والآداب", "التجارة والحقوق والآداب والتربية", "مواد نظرية ومشاريع", "🏛️")
        )
        else -> listOf(
            AstraStudyTrackOption("عام", "المسار العام الرسمي", "جميع المواد الأساسية للصف الدراسي", "📚")
        )
    }

    val studyGoals = listOf(
        AstraStudyGoalOption("UPCOMING_EXAM", "عندي امتحان قريب", "أحتاج خطة مراجعة مركزة ومضمونة", "⏰"),
        AstraStudyGoalOption("BETTER_GRADES", "أريد درجات أفضل", "أهدف لرفع مستواي والوصول للتفوق 95%+", "🏆"),
        AstraStudyGoalOption("OFFICIAL_TEST", "سأخوض اختباراً رسمياً", "ثانوية عامة، بكالوريا، قدرات، أو شهادة", "🎓"),
        AstraStudyGoalOption("DAILY_HABIT", "أبني عادة مذاكرة يومية", "بدون تسويف ومع متابعة مستمرة", "🔥")
    )

    fun subjectsFor(stage: AstraEducationStage, track: String): List<String> = when (stage) {
        AstraEducationStage.PRIMARY -> listOf(
            "اللغة العربية", "الرياضيات", "العلوم", "اللغة الإنجليزية", "الدراسات الاجتماعية", "تكنولوجيا المعلومات", "التربية الدينية"
        )
        AstraEducationStage.MIDDLE -> listOf(
            "اللغة العربية", "الرياضيات (جبر وهندسة)", "العلوم", "اللغة الإنجليزية", "الدراسات الاجتماعية", "الحاسب الآلي", "التربية الدينية"
        )
        AstraEducationStage.HIGH_SCHOOL -> when {
            track.contains("رياضة") -> listOf("الرياضيات البحتة", "الرياضيات التطبيقية", "الفيزياء", "الكيمياء", "اللغة العربية", "اللغة الإنجليزية")
            track.contains("أدبي") -> listOf("التاريخ", "الجغرافيا", "علم النفس والاجتماع", "الفلسفة والمنطق", "اللغة العربية", "اللغة الإنجليزية", "اللغة الفرنسية")
            else -> listOf("الفيزياء", "الكيمياء", "الأحياء", "الجيولوجيا", "اللغة العربية", "اللغة الإنجليزية", "الرياضيات")
        }
        AstraEducationStage.BACCALAUREATE -> when {
            track.contains("الهندسة") -> listOf("الرياضيات المتقدمة", "الفيزياء", "البرمجة وعلوم الحاسب", "الكيمياء", "اللغة الإنجليزية", "اللغة العربية")
            track.contains("الأعمال") -> listOf("الاقتصاد", "المحاسبة", "إدارة الأعمال", "الإحصاء والرياضيات", "اللغة الإنجليزية", "اللغة العربية")
            track.contains("الآداب") -> listOf("التاريخ", "الجغرافيا", "علم النفس", "اللغة العربية", "اللغة الإنجليزية", "اللغة الأجنبية الثانية")
            else -> listOf("الأحياء المتقدمة", "الكيمياء", "الفيزياء", "اللغة الإنجليزية", "اللغة العربية", "الرياضيات")
        }
        AstraEducationStage.UNIVERSITY -> listOf(
            "البرمجة وهياكل البيانات", "التشريح ووظائف الأعضاء", "الرياضيات الهندسية", "الكيمياء العضوية", "الاقتصاد والإدارة", "القانون", "اللغة الإنجليزية الأكاديمية"
        )
    }

    val examConcerns = listOf(
        "نسيان القوانين والمعلومات داخل اللجنة",
        "صعوبة الأسئلة غير المباشرة وأفكار الأستاذ",
        "ضيق الوقت وعدم إنهاء المنهج",
        "التوتر وقلة الثقة قبل الامتحان",
        "كثرة المسائل والتطبيقات العملية"
    )

    val dailyMinuteOptions = listOf(30, 45, 60, 90)

    val studyTimeSlots = listOf(
        AstraTimeSlotOption("BEFORE_SCHOOL", "قبل المدرسة", "6 - 8 ص", 0.12f, "🌅"),
        AstraTimeSlotOption("AFTER_SCHOOL", "بعد المدرسة", "2 - 5 م", 0.42f, "☀️"),
        AstraTimeSlotOption("EVENING", "في المساء", "6 - 9 م", 0.72f, "🌇"),
        AstraTimeSlotOption("LATE_NIGHT", "في وقت متأخر من الليل", "بعد 10 م", 0.94f, "🌙")
    )

    fun stressLabel(level: Int): String = when {
        level < 25 -> "هادئ نوعاً ما 😌"
        level < 55 -> "متوتر قليلاً 🙂"
        level < 80 -> "قلق بشأن الامتحان 😟"
        else -> "أنا في حالة ذعر! 😰"
    }

    fun buildCohortId(countryId: String, stage: AstraEducationStage, gradeYear: String, track: String): String {
        val c = countryId.lowercase().replace(Regex("[^a-z0-9]"), "").ifBlank { "eg" }
        val s = stage.id.lowercase()
        val gIndex = (stage.defaultGrades.indexOf(gradeYear).takeIf { it >= 0 } ?: 0) + 1
        val tSlug = when {
            track.contains("طب") -> "med"
            track.contains("هندسة") -> "eng"
            track.contains("أعمال") -> "biz"
            track.contains("آداب") -> "arts"
            track.contains("رياضة") -> "math"
            track.contains("علوم") -> "sci"
            track.contains("أدبي") -> "lit"
            else -> "gen"
        }
        return "${c}_${s}_g${gIndex}_${tSlug}".take(60)
    }

    fun buildCohortDisplayTitle(stage: AstraEducationStage, gradeYear: String, track: String): String {
        return if (track.isNotBlank() && track != "عام") {
            "دفعة $gradeYear ($track)"
        } else {
            "دفعة $gradeYear"
        }
    }

    fun buildPersonalizedPlanSummary(
        name: String,
        gradeYear: String,
        track: String,
        focusSubject: String,
        dailyMinutes: Int,
        preferredSlot: String,
        tutor: AstraTutorPersona
    ): String {
        val cleanName = name.ifBlank { "يا بطل" }
        val trackSuffix = if (track.isNotBlank() && track != "عام") " ($track)" else ""
        return "خطة $cleanName لـ $gradeYear$trackSuffix: تركيز على $focusSubject بمعدل $dailyMinutes دقيقة يومياً ($preferredSlot) بإشراف المعلم ${tutor.nameAr}."
    }
}
