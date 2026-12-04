package com.app.games

import androidx.compose.ui.graphics.Color

const val TOTAL_GAME_STAGES = 20

enum class GameCharacterId(
    val id: String,
    val titleAr: String,
    val price: Int,
    val perkSummaryAr: String,
    val accentHex: Long,
    val coinBonusMultiplier: Float = 1.0f,
    val comboBonusMultiplier: Float = 1.0f,
    val gateSpeedFactor: Float = 1.0f,
    val jumpDurationMultiplier: Float = 1.0f,
    val startsWithFreeShield: Boolean = false,
    val hasGoldenTrail: Boolean = false
) {
    FAHIM_SMART(
        id = "fahim_smart",
        titleAr = "فهيم الذكي",
        price = 0,
        perkSummaryAr = "توازن ممتاز وسرعة استجابة في التنقل بين الحارات الثلاث",
        accentHex = 0xFF1A6FE3
    ),
    WALKING_BOOK(
        id = "walking_book",
        titleAr = "الكتاب المتحرك",
        price = 1200,
        perkSummaryAr = "+15% عملات إضافية عند الإجابة الصحيحة وجمع العملات",
        accentHex = 0xFF2563EB,
        coinBonusMultiplier = 1.15f
    ),
    FLYING_BOOK_TOWER(
        id = "flying_book_tower",
        titleAr = "برج الكتب الطائر",
        price = 2500,
        perkSummaryAr = "قفزة أطول فوق العوائق و +20% زيادة في نقاط الـ Combo",
        accentHex = 0xFFEA580C,
        comboBonusMultiplier = 1.20f,
        jumpDurationMultiplier = 1.30f
    ),
    GENIUS_LAMP(
        id = "genius_lamp",
        titleAr = "المصباح العبقري",
        price = 4200,
        perkSummaryAr = "تهدئة سرعة البوابة بنسبة 15% لقراءة السؤال بتركيز تام",
        accentHex = 0xFFD97706,
        gateSpeedFactor = 0.85f
    ),
    SCIENCE_ASTRONAUT(
        id = "science_astronaut",
        titleAr = "رائد الفضاء العلمي",
        price = 6500,
        perkSummaryAr = "يبدأ كل مرحلة مع درع حماية مجاني و +20% عملات",
        accentHex = 0xFF0284C7,
        coinBonusMultiplier = 1.20f,
        startsWithFreeShield = true
    ),
    ROYAL_GOLDEN_HERO(
        id = "royal_golden_hero",
        titleAr = "البطل الملكي الذهبي",
        price = 10000,
        perkSummaryAr = "+35% عملات ذهبية دائمة ودرع مجاني وأثر خطوات ذهبي متوهج",
        accentHex = 0xFFB45309,
        coinBonusMultiplier = 1.35f,
        startsWithFreeShield = true,
        hasGoldenTrail = true
    );

    companion object {
        fun fromId(raw: String?): GameCharacterId =
            entries.firstOrNull { it.id == raw } ?: FAHIM_SMART
    }
}

enum class PowerUpType(
    val id: String,
    val titleAr: String,
    val basePrice: Int,
    val maxLevel: Int,
    val descriptionAr: String,
    val accentColor: Color
) {
    HOVERBOARD(
        id = "hoverboard",
        titleAr = "زلاجة المتفوقين النفاثة 🛹",
        basePrice = 300,
        maxLevel = 5,
        descriptionAr = "تزلج سلس وجذب للعملات وحماية كاملة من الاصطدام (تُفعّل بزر الزلاجة أو الضغط المزدوج)",
        accentColor = Color(0xFF06B6D4)
    ),
    COIN_MAGNET(
        id = "coin_magnet",
        titleAr = "مغناطيس العملات",
        basePrice = 250,
        maxLevel = 5,
        descriptionAr = "يجذب العملات الذهبية من الحارات الثلاث تلقائياً (12 إلى 25 ثانية)",
        accentColor = Color(0xFFF59E0B)
    ),
    KNOWLEDGE_SHIELD(
        id = "knowledge_shield",
        titleAr = "درع المعرفة",
        basePrice = 300,
        maxLevel = 5,
        descriptionAr = "يحيط اللاعب بهالة ذهبية تحميه من خسارة قلب عند الاصطدام",
        accentColor = Color(0xFF1A6FE3)
    ),
    GATE_DETECTOR(
        id = "gate_detector",
        titleAr = "كاشف البوابة الصحيحة",
        basePrice = 350,
        maxLevel = 5,
        descriptionAr = "يُومض إطار البوابة الصحيحة بنور ذهبي قبل الوصول إليها لمساعدتك في الأسئلة الصعبة",
        accentColor = Color(0xFF10B981)
    );

    fun upgradePrice(currentLevel: Int): Int = basePrice + (currentLevel - 1).coerceAtLeast(0) * 120

    fun magnetDurationSeconds(level: Int): Float =
        (12f + (level.coerceIn(1, maxLevel) - 1) * 3.25f).coerceAtMost(25f)

    fun hoverboardDurationSeconds(level: Int): Float =
        (15f + (level.coerceIn(1, maxLevel) - 1) * 3.5f).coerceAtMost(29f)
}

enum class HighSchoolGrade(val titleAr: String, val typicalAge: Int) {
    PREP_1("الأول الإعدادي", 12),
    PREP_2("الثاني الإعدادي", 13),
    PREP_3("الثالث الإعدادي", 14),
    GRADE_1("الأول الثانوي", 15),
    GRADE_2("الثاني الثانوي", 16),
    GRADE_3("الثالث الثانوي", 17);

    companion object {
        fun fromStudentAgeOrText(age: Int, gradeText: String): HighSchoolGrade {
            val clean = gradeText.trim()
            return when {
                clean.contains("الأول الإعدادي") || clean.contains("اولى اعداد") -> PREP_1
                clean.contains("الثاني الإعدادي") || clean.contains("ثانية اعداد") -> PREP_2
                clean.contains("الثالث الإعدادي") || clean.contains("ثالثة اعداد") -> PREP_3
                clean.contains("الأول الثانوي") || clean.contains("اولى ثانو") -> GRADE_1
                clean.contains("الثاني الثانوي") || clean.contains("ثانية ثانو") -> GRADE_2
                clean.contains("الثالث الثانوي") || clean.contains("ثالثة ثانو") -> GRADE_3
                age <= 12 -> PREP_1
                age == 13 -> PREP_2
                age == 14 -> PREP_3
                age == 15 -> GRADE_1
                age == 16 -> GRADE_2
                else -> GRADE_3
            }
        }
    }
}

enum class HighSchoolSubject(
    val titleAr: String,
    val chapters: List<String>,
    val accentColor: Color
) {
    ARABIC("اللغة العربية", listOf("المنهج كامل", "الفصل الأول", "الفصل الثاني", "الفصل الثالث", "النحو والإعراب", "البلاغة", "الأدب والنصوص", "القراءة المتحررة"), Color(0xFFD97706)),
    ENGLISH("اللغة الإنجليزية", listOf("المنهج كامل", "الفصل الأول", "الفصل الثاني", "الفصل الثالث", "القواعد (Grammar)", "المفردات (Vocab)", "المهارات والترجمة", "القصة والكتابة"), Color(0xFF2563EB)),
    MATH("الرياضيات", listOf("المنهج كامل", "الفصل الأول", "الفصل الثاني", "الفصل الثالث", "الجبر والهندسة", "التفاضل والتكامل", "حساب المثلثات", "الإحصاء والاحتمالات"), Color(0xFF6366F1)),
    SCIENCE("العلوم العامة", listOf("المنهج كامل", "الفصل الأول", "الفصل الثاني", "الفصل الثالث", "المادة والطاقة", "التفاعلات الكيميائية", "الكائنات الحية والوراثة", "الكون والنظام الشمسي"), Color(0xFF06B6D4)),
    PHYSICS("الفيزياء", listOf("المنهج كامل", "الفصل الأول", "الفصل الثاني", "الفصل الثالث", "الكهربية التيارية", "التأثير المغناطيسي والحث", "الفيزياء الحديثة"), Color(0xFF1A6FE3)),
    CHEMISTRY("الكيمياء", listOf("المنهج كامل", "الفصل الأول", "الفصل الثاني", "الفصل الثالث", "العناصر الانتقالية والتحليل", "الاتزان والكهربية", "الكيمياء العضوية"), Color(0xFF0EA5E9)),
    BIOLOGY("الأحياء", listOf("المنهج كامل", "الفصل الأول", "الفصل الثاني", "الفصل الثالث", "الدعامة والحركة والهرمونات", "التكاثر والمناعة", "البيولوجيا الجزيئية DNA"), Color(0xFF10B981)),
    HISTORY("التاريخ", listOf("المنهج كامل", "الفصل الأول", "الفصل الثاني", "الفصل الثالث", "الحملة الفرنسية ومحمد علي", "مصر الحديثة والمعاصرة", "حرب أكتوبر والقضية الفلسطينية"), Color(0xFFB45309)),
    GEOGRAPHY("الجغرافيا", listOf("المنهج كامل", "الفصل الأول", "الفصل الثاني", "الفصل الثالث", "الجغرافيا السياسية للدولة", "الحدود السياسية والمشكلات", "التكتلات والعلاقات الدولية"), Color(0xFF059669)),
    FRENCH("اللغة الفرنسية", listOf("المنهج كامل", "الفصل الأول", "الفصل الثاني", "الفصل الثالث", "القواعد والمواقف", "الوثائق والإيميل"), Color(0xFF7C3AED)),
    PHILOSOPHY("الفلسفة والمنطق", listOf("المنهج كامل", "الفصل الأول", "الفصل الثاني", "الفصل الثالث", "فلسفة البيئة والبيوتيقا", "أخلاقيات المهنة والقيم", "المنطق والذكاء الاصطناعي"), Color(0xFF9333EA)),
    PSYCHOLOGY("علم النفس والاجتماع", listOf("المنهج كامل", "الفصل الأول", "الفصل الثاني", "الفصل الثالث", "الذكاءات ونظريات التعلم", "النمو والشخصية", "التفاعل والبحث الاجتماعي"), Color(0xFFEC4899))
}

data class GameQuestion(
    val id: String,
    val prompt: String,
    val options: List<String>, // Strictly 3 options for the 3 lanes
    val correctIndex: Int,
    val explanation: String = "",
    val isBossQuestion: Boolean = false,
    val sourceLabel: String = "بنك المنهج"
)

enum class GatePortalStyle {
    TECH_ARCH,
    NEON_HOLO_FRAME,
    COSMIC_PORTAL_ARCH,
    GOLDEN_ISLAMIC_ARCH,
    PHARAONIC_PILLAR_GATE,
    ROYAL_MARBLE_ARCH
}

data class StageSpec(
    val number: Int,
    val nameAr: String,
    val environmentSummaryAr: String,
    val speedMultiplier: Float,
    val coinMultiplier: Float,
    val maxComboCap: Int,
    val standardGatesCount: Int = 7,
    val gateStyle: GatePortalStyle = GatePortalStyle.NEON_HOLO_FRAME,
    val bossChallengeTitleAr: String,
    val chestNameAr: String,
    val bossRewardCoins: Int,
    val bonusPowerUp: PowerUpType? = null,
    val isEndlessStage: Boolean = false
)

data class GameShopState(
    val coins: Int = 350,
    val unlockedStage: Int = 1,
    val completedStages: Set<Int> = emptySet(),
    val ownedCharacters: Set<GameCharacterId> = setOf(GameCharacterId.FAHIM_SMART),
    val equippedCharacter: GameCharacterId = GameCharacterId.FAHIM_SMART,
    val hoverboardLevel: Int = 1,
    val hoverboardCount: Int = 3,
    val magnetLevel: Int = 1,
    val shieldLevel: Int = 1,
    val detectorLevel: Int = 1,
    val highScore: Int = 0,
    val bestCombo: Int = 1,
    val totalCorrectAnswers: Int = 0,
    val totalBossesDefeated: Int = 0
) {
    fun powerUpLevel(type: PowerUpType): Int = when (type) {
        PowerUpType.HOVERBOARD -> hoverboardLevel
        PowerUpType.COIN_MAGNET -> magnetLevel
        PowerUpType.KNOWLEDGE_SHIELD -> shieldLevel
        PowerUpType.GATE_DETECTOR -> detectorLevel
    }
}

data class RunSummaryResult(
    val stageNumber: Int,
    val victory: Boolean,
    val coinsEarnedFromTrack: Int,
    val bossChestBonus: Int,
    val totalCoinsAdded: Int,
    val score: Int,
    val correctAnswers: Int,
    val wrongAnswers: Int,
    val maxCombo: Int,
    val newlyUnlockedStage: Int?,
    val chestNameAr: String,
    val bonusPowerUpGranted: PowerUpType? = null
)
