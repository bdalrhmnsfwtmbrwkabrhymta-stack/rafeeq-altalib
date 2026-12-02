package com.example.ui.screens.islamic.tasbeeh

import androidx.compose.ui.graphics.Color

enum class BeadShaderStyle {
    LAPIS,
    KUKA_WOOD,
    AMBER,
    JADE,
    PEARL,
    OLTU_STONE,
    SILVER,
    GOLD,
    CRYSTAL,
    PURE_LIGHT
}

enum class BeadSoundProfile {
    STONE,
    WOOD,
    RESIN,
    PEARL,
    METAL,
    CRYSTAL
}

data class TasbeehBeadMaterial(
    val index: Int,
    val nameAr: String,
    val nameEn: String,
    val shaderStyle: BeadShaderStyle,
    val soundProfile: BeadSoundProfile,
    val deepColor: Color,
    val midColor: Color,
    val highlightColor: Color,
    val rimColor: Color,
    val ambientGlow: Color,
    val tasselPrimary: Color,
    val tasselAccent: Color
)

data class TasbeehPhaseTheme(
    val phaseIndex: Int,
    val bgTop: Color,
    val bgMid: Color,
    val bgBottom: Color,
    val bokehPrimary: Color,
    val bokehSecondary: Color,
    val calligraphyColor: Color,
    val accentColor: Color,
    val arabicDhikr: String,
    val transliteration: String,
    val meaningAr: String
)

val VIDEO_TASBEEH_MATERIALS: List<TasbeehBeadMaterial> = listOf(
    TasbeehBeadMaterial(
        index = 1,
        nameAr = "اللازورد الملكي",
        nameEn = "Lapis Lazuli",
        shaderStyle = BeadShaderStyle.LAPIS,
        soundProfile = BeadSoundProfile.STONE,
        deepColor = Color(0xFF0A164B),
        midColor = Color(0xFF1A3DA8),
        highlightColor = Color(0xFF7AA7FF),
        rimColor = Color(0xFF3E6EF2),
        ambientGlow = Color(0xFF4F86F7),
        tasselPrimary = Color(0xFF1F44B0),
        tasselAccent = Color(0xFFE2B454)
    ),
    TasbeehBeadMaterial(
        index = 2,
        nameAr = "خشب الكوك",
        nameEn = "Kuka Wood",
        shaderStyle = BeadShaderStyle.KUKA_WOOD,
        soundProfile = BeadSoundProfile.WOOD,
        deepColor = Color(0xFF1B0C05),
        midColor = Color(0xFF4A2411),
        highlightColor = Color(0xFFB57A4D),
        rimColor = Color(0xFF7D4523),
        ambientGlow = Color(0xFFD99A5B),
        tasselPrimary = Color(0xFF5A2E14),
        tasselAccent = Color(0xFFD9A648)
    ),
    TasbeehBeadMaterial(
        index = 3,
        nameAr = "الكهرمان العسلي",
        nameEn = "Amber",
        shaderStyle = BeadShaderStyle.AMBER,
        soundProfile = BeadSoundProfile.RESIN,
        deepColor = Color(0xFF6B1E04),
        midColor = Color(0xFFD85B08),
        highlightColor = Color(0xFFFFD875),
        rimColor = Color(0xFFFFA524),
        ambientGlow = Color(0xFFFFA62B),
        tasselPrimary = Color(0xFF8B2E0D),
        tasselAccent = Color(0xFFF3C653)
    ),
    TasbeehBeadMaterial(
        index = 4,
        nameAr = "اليشم الأخضر",
        nameEn = "Jade",
        shaderStyle = BeadShaderStyle.JADE,
        soundProfile = BeadSoundProfile.STONE,
        deepColor = Color(0xFF063820),
        midColor = Color(0xFF15844E),
        highlightColor = Color(0xFF91F7C2),
        rimColor = Color(0xFF34D38B),
        ambientGlow = Color(0xFF2CD982),
        tasselPrimary = Color(0xFF116B40),
        tasselAccent = Color(0xFFE7C768)
    ),
    TasbeehBeadMaterial(
        index = 5,
        nameAr = "اللؤلؤ الطبيعي",
        nameEn = "Pearl",
        shaderStyle = BeadShaderStyle.PEARL,
        soundProfile = BeadSoundProfile.PEARL,
        deepColor = Color(0xFF9C988F),
        midColor = Color(0xFFE6E2D9),
        highlightColor = Color(0xFFFFFFFF),
        rimColor = Color(0xFFF6EFE6),
        ambientGlow = Color(0xFFE8F7EE),
        tasselPrimary = Color(0xFFDAD5CB),
        tasselAccent = Color(0xFFE8C86A)
    ),
    TasbeehBeadMaterial(
        index = 6,
        nameAr = "حجر الأولتو",
        nameEn = "Oltu Stone",
        shaderStyle = BeadShaderStyle.OLTU_STONE,
        soundProfile = BeadSoundProfile.STONE,
        deepColor = Color(0xFF030406),
        midColor = Color(0xFF1D232B),
        highlightColor = Color(0xFF9FB0C4),
        rimColor = Color(0xFF475569),
        ambientGlow = Color(0xFF34D399),
        tasselPrimary = Color(0xFF242B35),
        tasselAccent = Color(0xFFCBD5E1)
    ),
    TasbeehBeadMaterial(
        index = 7,
        nameAr = "الفضة الخالصة",
        nameEn = "Silver",
        shaderStyle = BeadShaderStyle.SILVER,
        soundProfile = BeadSoundProfile.METAL,
        deepColor = Color(0xFF3E4856),
        midColor = Color(0xFFC8D3E0),
        highlightColor = Color(0xFFFFFFFF),
        rimColor = Color(0xFFE2E8F0),
        ambientGlow = Color(0xFF7DD3FC),
        tasselPrimary = Color(0xFF60749B),
        tasselAccent = Color(0xFFE2E8F0)
    ),
    TasbeehBeadMaterial(
        index = 8,
        nameAr = "الذهب الخالص",
        nameEn = "Gold",
        shaderStyle = BeadShaderStyle.GOLD,
        soundProfile = BeadSoundProfile.METAL,
        deepColor = Color(0xFF6B4104),
        midColor = Color(0xFFE0A21B),
        highlightColor = Color(0xFFFFF5C2),
        rimColor = Color(0xFFF7CA4E),
        ambientGlow = Color(0xFFFBBF24),
        tasselPrimary = Color(0xFFB57C12),
        tasselAccent = Color(0xFFFFE588)
    ),
    TasbeehBeadMaterial(
        index = 9,
        nameAr = "الكريستال النقي",
        nameEn = "Crystal",
        shaderStyle = BeadShaderStyle.CRYSTAL,
        soundProfile = BeadSoundProfile.CRYSTAL,
        deepColor = Color(0xFF18364E),
        midColor = Color(0xFF73B9E2),
        highlightColor = Color(0xFFFFFFFF),
        rimColor = Color(0xFFCDEEFF),
        ambientGlow = Color(0xFF93D8FF),
        tasselPrimary = Color(0xFFB39445),
        tasselAccent = Color(0xFFFCE79B)
    )
)

val HUNDREDTH_LIGHT_MATERIAL = TasbeehBeadMaterial(
    index = 10,
    nameAr = "النور",
    nameEn = "Light",
    shaderStyle = BeadShaderStyle.PURE_LIGHT,
    soundProfile = BeadSoundProfile.CRYSTAL,
    deepColor = Color(0xFFE8B949),
    midColor = Color(0xFFFFEC9E),
    highlightColor = Color(0xFFFFFFFF),
    rimColor = Color(0xFFFFF8DC),
    ambientGlow = Color(0xFFFFE57F),
    tasselPrimary = Color(0xFFFFDF73),
    tasselAccent = Color(0xFFFFFFFF)
)

val PHASE_SUBHANALLAH = TasbeehPhaseTheme(
    phaseIndex = 0,
    bgTop = Color(0xFF161008),
    bgMid = Color(0xFF281D0D),
    bgBottom = Color(0xFF0E0A05),
    bokehPrimary = Color(0xFFC59B56),
    bokehSecondary = Color(0xFF8C6730),
    calligraphyColor = Color(0xFFF2C87B),
    accentColor = Color(0xFFE8B24C),
    arabicDhikr = "سُبْحَانَ اللَّهِ",
    transliteration = "SubhanAllah",
    meaningAr = "تنزيه الله وتقديسه عن كل نقص"
)

val PHASE_ALHAMDULILLAH = TasbeehPhaseTheme(
    phaseIndex = 1,
    bgTop = Color(0xFF06160E),
    bgMid = Color(0xFF0E2F1E),
    bgBottom = Color(0xFF040D08),
    bokehPrimary = Color(0xFF2FA86C),
    bokehSecondary = Color(0xFF17663F),
    calligraphyColor = Color(0xFF8AF5BC),
    accentColor = Color(0xFF22C55E),
    arabicDhikr = "الْحَمْدُ لِلَّهِ",
    transliteration = "Alhamdulillah",
    meaningAr = "الحمد والثناء والشكر كله لله"
)

val PHASE_ALLAHU_AKBAR = TasbeehPhaseTheme(
    phaseIndex = 2,
    bgTop = Color(0xFF06121F),
    bgMid = Color(0xFF0E2942),
    bgBottom = Color(0xFF040A12),
    bokehPrimary = Color(0xFF3E93DB),
    bokehSecondary = Color(0xFF1A5282),
    calligraphyColor = Color(0xFF8CD7FC),
    accentColor = Color(0xFF38BDF8),
    arabicDhikr = "اللَّهُ أَكْبَرُ",
    transliteration = "Allahu Akbar",
    meaningAr = "الله أكبر وأعظم من كل شيء"
)

val PHASE_HUNDREDTH_LIGHT = TasbeehPhaseTheme(
    phaseIndex = 3,
    bgTop = Color(0xFF21180A),
    bgMid = Color(0xFF423114),
    bgBottom = Color(0xFF110C04),
    bokehPrimary = Color(0xFFFFDF7E),
    bokehSecondary = Color(0xFFC8963E),
    calligraphyColor = Color(0xFFFFF5D1),
    accentColor = Color(0xFFFACC15),
    arabicDhikr = "لَا إِلَٰهَ إِلَّا اللَّهُ وَحْدَهُ لَا شَرِيكَ لَهُ\nلَهُ الْمُلْكُ وَلَهُ الْحَمْدُ وَهُوَ عَلَىٰ كُلِّ شَيْءٍ قَدِيرٌ",
    transliteration = "تمام المئة • النور",
    meaningAr = "غُفِرَتْ خَطَايَاهُ وَإِنْ كَانَتْ مِثْلَ زَبَدِ الْبَحْرِ"
)

val FREE_TASBEEH_PHRASES: List<Triple<String, String, String>> = listOf(
    Triple("سُبْحَانَ اللَّهِ", "SubhanAllah", "تنزيه الله وتقديسه"),
    Triple("الْحَمْدُ لِلَّهِ", "Alhamdulillah", "الحمد والشكر لله"),
    Triple("اللَّهُ أَكْبَرُ", "Allahu Akbar", "الله أعظم من كل شيء"),
    Triple("لَا إِلَٰهَ إِلَّا اللَّهُ", "La ilaha illallah", "كلمة التوحيد الخالص"),
    Triple("أَسْتَغْفِرُ اللَّهَ الْعَظِيمَ", "Astaghfirullah", "طلب المغفرة والرحمة"),
    Triple("لَا حَوْلَ وَلَا قُوَّةَ إِلَّا بِاللَّهِ", "Hawqalah", "كنز من كنوز الجنة")
)

fun phaseThemeForCycle(cycleTotal: Int): TasbeehPhaseTheme = when {
    cycleTotal < 33 -> PHASE_SUBHANALLAH
    cycleTotal < 66 -> PHASE_ALHAMDULILLAH
    cycleTotal < 99 -> PHASE_ALLAHU_AKBAR
    else -> PHASE_HUNDREDTH_LIGHT
}
