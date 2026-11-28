package com.example.domain.ai

import org.json.JSONArray
import org.json.JSONObject

/**
 * قوالب المشاهد الحركية لسبورة اليد والقلم (مطابقة لفيديو «شرح على السبورة»):
 * 1. INTRO_HERO: عنوان الدرس + سطر تمهيدي + أيقونة متجهية كبيرة داخل دائرة ناعمة ونجوم متلألئة
 * 2. CONCEPT_DEFINITION: صندوق مفهوم مؤطّر -> سهم نازل -> نص تعريف بتمييز أصفر (Highlighter) + أيقونة جانبية
 * 3. DIAGRAM_CYCLE_4: مخطط رباعي (4 دوائر باستيل بأيقونات وأسهم منحنية متصلة + خط أرضية متموج)
 * 4. STEPS_CYCLE_4: دورة من 4 مراحل مترابطة بأسهم دائرية متتابعة
 * 5. COMPARISON_VS: مقارنة بعمودين ملونين (أزرق VS أحمر) مع علامات ✓
 * 6. KEY_FACT_CALLOUT: «معلومة مهمة» برقم/قانون كبير داخل دائرة حمراء مرسومة باليد + أيقونة + شريط تمييز أصفر
 * 7. SUMMARY_CHECKLIST: «الخلاصة» بنجوم ذهبية و3 نقاط بعلامات صح خضراء ✓
 */
enum class WhiteboardSceneLayout {
    INTRO_HERO,
    CONCEPT_DEFINITION,
    DIAGRAM_CYCLE_4,
    STEPS_CYCLE_4,
    COMPARISON_VS,
    KEY_FACT_CALLOUT,
    SUMMARY_CHECKLIST;

    companion object {
        fun fromName(raw: String?): WhiteboardSceneLayout =
            entries.firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) } ?: CONCEPT_DEFINITION
    }
}

enum class WhiteboardVectorIcon {
    WATER_DROP,
    SUN,
    CLOUD,
    MOUNTAIN,
    WAVES,
    THERMOMETER,
    LIGHTBULB,
    ATOM,
    ELECTRIC_BOLT,
    BOOK,
    GLOBE,
    STAR,
    COMPASS,
    FORMULA,
    CHECK;

    companion object {
        fun fromName(raw: String?): WhiteboardVectorIcon =
            entries.firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) } ?: LIGHTBULB
    }
}

data class WhiteboardDiagramNode(
    val label: String,
    val icon: WhiteboardVectorIcon = WhiteboardVectorIcon.LIGHTBULB,
    val edgeLabel: String = "",
    val colorHex: Long = 0xFF1A6FE3L
)

data class WhiteboardAnimatedScene(
    val layout: WhiteboardSceneLayout,
    val headerTitle: String,
    val subtitle: String = "",
    val conceptBoxText: String = "",
    val highlightBody: String = "",
    val primaryIcon: WhiteboardVectorIcon = WhiteboardVectorIcon.LIGHTBULB,
    val nodes: List<WhiteboardDiagramNode> = emptyList(),
    val leftColumnTitle: String = "",
    val leftColumnPoints: List<String> = emptyList(),
    val rightColumnTitle: String = "",
    val rightColumnPoints: List<String> = emptyList(),
    val keyFactValue: String = "",
    val keyFactCaption: String = "",
    val summaryBullets: List<String> = emptyList(),
    val speechLine: String = "",
    val accentHex: Long = 0xFF1A6FE3L
)

object WhiteboardSceneScriptBuilder {

    /**
     * المثال الحي الافتراضي (دورة الماء في الطبيعة — 6 مشاهد كاملة مطابقة تماماً للفيديو المرجعي!)
     * يعمل تلقائياً داخل كارت السبورة ليرى الطالب اليد والقلم وهي تكتب وترسم قبل حتى اختيار درسه.
     */
    fun buildWaterCycleDemoScenes(): List<WhiteboardAnimatedScene> = listOf(
        WhiteboardAnimatedScene(
            layout = WhiteboardSceneLayout.INTRO_HERO,
            headerTitle = "دورة الماء في الطبيعة",
            subtitle = "رحلة لا تتوقف بين الأرض والسماء",
            primaryIcon = WhiteboardVectorIcon.WATER_DROP,
            speechLine = "أهلاً بك! اليوم سنشاهد معاً رحلة دورة الماء في الطبيعة، وهي رحلة مستمرة لا تتوقف بين الأرض والسماء.",
            accentHex = 0xFF2563EBL
        ),
        WhiteboardAnimatedScene(
            layout = WhiteboardSceneLayout.CONCEPT_DEFINITION,
            headerTitle = "التبخّر",
            conceptBoxText = "التبخّر",
            highlightBody = "تحوّل الماء من الحالة السائلة إلى بخار بفعل حرارة الشمس",
            primaryIcon = WhiteboardVectorIcon.SUN,
            speechLine = "أول مرحلة هي التبخّر: وهو تحوّل الماء من الحالة السائلة إلى بخار ماء يتصاعد للأعلى بفعل حرارة الشمس.",
            accentHex = 0xFFDC2626L
        ),
        WhiteboardAnimatedScene(
            layout = WhiteboardSceneLayout.DIAGRAM_CYCLE_4,
            headerTitle = "رحلة قطرة الماء",
            nodes = listOf(
                WhiteboardDiagramNode("الشمس", WhiteboardVectorIcon.SUN, "تبخر", 0xFF2563EBL),
                WhiteboardDiagramNode("السحب", WhiteboardVectorIcon.CLOUD, "هطول", 0xFFDC2626L),
                WhiteboardDiagramNode("الجبال", WhiteboardVectorIcon.MOUNTAIN, "جريان", 0xFF7C3AEDL),
                WhiteboardDiagramNode("البحر", WhiteboardVectorIcon.WAVES, "تبخر", 0xFF059669L)
            ),
            speechLine = "تسخّن الشمس مياه البحار فتتبخر وتكوّن السحب، ثم تسقط الأمطار على الجبال وتجري عائدة للبحر من جديد.",
            accentHex = 0xFF0D9488L
        ),
        WhiteboardAnimatedScene(
            layout = WhiteboardSceneLayout.STEPS_CYCLE_4,
            headerTitle = "مراحل الدورة",
            nodes = listOf(
                WhiteboardDiagramNode("التبخر", WhiteboardVectorIcon.SUN, "", 0xFF2563EBL),
                WhiteboardDiagramNode("التكاثف", WhiteboardVectorIcon.CLOUD, "", 0xFFDC2626L),
                WhiteboardDiagramNode("الهطول", WhiteboardVectorIcon.WAVES, "", 0xFF16A34AL),
                WhiteboardDiagramNode("التجمع", WhiteboardVectorIcon.WATER_DROP, "", 0xFF7C3AEDL)
            ),
            speechLine = "تدور العملية في أربع مراحل متتابعة: التبخر، ثم التكاثف في السماء، ثم الهطول، ثم التجمع في البحار والأنهار.",
            accentHex = 0xFF7C3AEDL
        ),
        WhiteboardAnimatedScene(
            layout = WhiteboardSceneLayout.COMPARISON_VS,
            headerTitle = "التبخّر أم الغليان؟",
            rightColumnTitle = "التبخّر",
            rightColumnPoints = listOf(
                "يحدث في أي درجة حرارة",
                "من سطح السائل فقط",
                "عملية بطيئة"
            ),
            leftColumnTitle = "الغليان",
            leftColumnPoints = listOf(
                "عند درجة الغليان فقط",
                "من كل أجزاء السائل",
                "عملية سريعة"
            ),
            speechLine = "انتبه للفرق المهم: التبخر يحدث ببطء من السطح في أي درجة حرارة، أما الغليان فسريع ويحدث لكل السائل عند درجة الغليان فقط.",
            accentHex = 0xFF2563EBL
        ),
        WhiteboardAnimatedScene(
            layout = WhiteboardSceneLayout.KEY_FACT_CALLOUT,
            headerTitle = "معلومة مهمة",
            keyFactValue = "100°C",
            keyFactCaption = "درجة غليان الماء النقي عند سطح البحر",
            primaryIcon = WhiteboardVectorIcon.THERMOMETER,
            speechLine = "معلومة مهمة للامتحان: درجة غليان الماء النقي عند مستوى سطح البحر تساوي مئة درجة مئوية.",
            accentHex = 0xFFDC2626L
        ),
        WhiteboardAnimatedScene(
            layout = WhiteboardSceneLayout.SUMMARY_CHECKLIST,
            headerTitle = "الخلاصة",
            summaryBullets = listOf(
                "الشمس تبخّر الماء من البحار والمحيطات",
                "التكاثف يكوّن السحب في طبقات الجو العليا",
                "المطر يعيد الماء إلى الأرض لتستمر الدورة"
            ),
            speechLine = "الخلاصة: الشمس تبخر الماء، والتكاثف يكوّن السحب، والمطر يعيد الماء للأرض لتستمر الحياة.",
            accentHex = 0xFF10B981L
        )
    )

    /**
     * يحلل مصفوفة `animatedScenes` من استجابة JSON القادمة من DeepSeek V4 Flash أو Gemini.
     */
    fun parseScenesFromJsonArray(arr: JSONArray?): List<WhiteboardAnimatedScene> {
        if (arr == null || arr.length() == 0) return emptyList()
        val result = mutableListOf<WhiteboardAnimatedScene>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val layout = WhiteboardSceneLayout.fromName(obj.optString("layout"))
            val header = obj.optString("headerTitle").trim().ifBlank { "مشهد ${i + 1}" }
            val nodesArr = obj.optJSONArray("nodes")
            val nodePalette = listOf(0xFF2563EBL, 0xFFDC2626L, 0xFF16A34AL, 0xFF7C3AEDL)
            val nodes = buildList {
                if (nodesArr != null) {
                    for (j in 0 until nodesArr.length()) {
                        val n = nodesArr.optJSONObject(j) ?: continue
                        val lbl = n.optString("label").trim()
                        if (lbl.isNotBlank()) {
                            add(
                                WhiteboardDiagramNode(
                                    label = lbl.take(22),
                                    icon = WhiteboardVectorIcon.fromName(n.optString("icon")),
                                    edgeLabel = n.optString("edgeLabel").trim().take(16),
                                    colorHex = parseHexColor(n.optString("colorHex"), nodePalette[j % nodePalette.size])
                                )
                            )
                        }
                    }
                }
            }

            result += WhiteboardAnimatedScene(
                layout = layout,
                headerTitle = header.take(42),
                subtitle = obj.optString("subtitle").trim().take(72),
                conceptBoxText = obj.optString("conceptBoxText").trim().take(30),
                highlightBody = obj.optString("highlightBody").trim().take(140),
                primaryIcon = WhiteboardVectorIcon.fromName(obj.optString("primaryIcon")),
                nodes = nodes.take(4),
                leftColumnTitle = obj.optString("leftColumnTitle").trim().take(24),
                leftColumnPoints = readStringArray(obj.optJSONArray("leftColumnPoints"), maxItems = 3),
                rightColumnTitle = obj.optString("rightColumnTitle").trim().take(24),
                rightColumnPoints = readStringArray(obj.optJSONArray("rightColumnPoints"), maxItems = 3),
                keyFactValue = obj.optString("keyFactValue").trim().take(28),
                keyFactCaption = obj.optString("keyFactCaption").trim().take(110),
                summaryBullets = readStringArray(obj.optJSONArray("summaryBullets"), maxItems = 4),
                speechLine = obj.optString("speechLine").trim().ifBlank { header },
                accentHex = parseHexColor(obj.optString("accentHex"), 0xFF2563EBL)
            )
        }
        return result
    }

    /**
     * يحوّل أي جلسة سبورة (OpenMaicBoardSession) تلقائياً إلى فيلم مشاهد سبورة مرسومة باليد (4 مشاهد للسريع أو 6 للكامل)
     * بحيث تشتغل السبورة الحركية دائماً 100% لأي درس أو PDF حتى لو لم يُرجع الـ AI مشاهد منفصلة.
     */
    fun buildScenesFromSession(
        topicTitle: String,
        lesson: FahimWhiteboardLesson,
        mindMap: FahimMindMapData,
        agentSummary: String,
        isFullExplanation: Boolean = true
    ): List<WhiteboardAnimatedScene> {
        val iconForTopic = pickIconForTopic(topicTitle)
        val scenes = mutableListOf<WhiteboardAnimatedScene>()

        // Scene 1: Intro Hero
        scenes += WhiteboardAnimatedScene(
            layout = WhiteboardSceneLayout.INTRO_HERO,
            headerTitle = topicTitle.take(42),
            subtitle = agentSummary.take(66).ifBlank { "شرح تفاعلي مبسط خطوة بخطوة على السبورة" },
            primaryIcon = iconForTopic,
            speechLine = lesson.steps.firstOrNull()?.speechLine?.ifBlank { "أهلاً بك في شرح درس $topicTitle." }
                ?: "أهلاً بك في شرح درس $topicTitle.",
            accentHex = 0xFF2563EBL
        )

        // Scene 2: Concept Definition with Yellow Highlighter
        val step1 = lesson.steps.firstOrNull()
        val conceptWord = mindMap.branches.firstOrNull()?.title?.take(22) ?: topicTitle.take(22)
        val definitionText = step1?.displayArabicTitle()?.ifBlank { agentSummary } ?: agentSummary
        scenes += WhiteboardAnimatedScene(
            layout = WhiteboardSceneLayout.CONCEPT_DEFINITION,
            headerTitle = "الفكرة الأساسية",
            conceptBoxText = conceptWord,
            highlightBody = definitionText.take(125),
            primaryIcon = iconForTopic,
            speechLine = step1?.speechLine?.ifBlank { definitionText } ?: definitionText,
            accentHex = 0xFFDC2626L
        )

        // Scene 3: 4-Node Visual Cycle / Mind Map Flow
        val palette = listOf(0xFF2563EBL, 0xFFDC2626L, 0xFF16A34AL, 0xFF7C3AEDL)
        val icons = listOf(iconForTopic, WhiteboardVectorIcon.LIGHTBULB, WhiteboardVectorIcon.FORMULA, WhiteboardVectorIcon.STAR)
        val cycleNodes = mindMap.branches.take(4).mapIndexed { idx, branch ->
            WhiteboardDiagramNode(
                label = branch.title.take(18),
                icon = icons[idx % icons.size],
                edgeLabel = branch.items.firstOrNull()?.take(14).orEmpty(),
                colorHex = palette[idx % palette.size]
            )
        }
        if (cycleNodes.size >= 3) {
            scenes += WhiteboardAnimatedScene(
                layout = WhiteboardSceneLayout.STEPS_CYCLE_4,
                headerTitle = "محاور $topicTitle".take(36),
                nodes = cycleNodes,
                speechLine = lesson.steps.getOrNull(1)?.speechLine?.ifBlank {
                    "يتكوّن هذا الدرس من محاور مترابطة هي: ${cycleNodes.joinToString("، ") { it.label }}."
                } ?: "يتكوّن هذا الدرس من أربعة محاور أساسية مترابطة.",
                accentHex = 0xFF7C3AEDL
            )
        }

        // Scene 4 (Full Mode): Comparison VS if structured table has >= 2 columns, else Diagram 4
        if (isFullExplanation && lesson.structuredTable != null && lesson.structuredTable.rows.size >= 2) {
            val tbl = lesson.structuredTable
            val rightTitle = tbl.headers.getOrNull(1)?.take(20) ?: "المفهوم الأول"
            val leftTitle = tbl.headers.getOrNull(2)?.take(20) ?: "التطبيق / المقابل"
            scenes += WhiteboardAnimatedScene(
                layout = WhiteboardSceneLayout.COMPARISON_VS,
                headerTitle = tbl.title.take(36),
                rightColumnTitle = rightTitle,
                rightColumnPoints = tbl.rows.take(3).map { it.getOrNull(1).orEmpty().take(34) }.filter { it.isNotBlank() },
                leftColumnTitle = leftTitle,
                leftColumnPoints = tbl.rows.take(3).map { it.getOrNull(2).orEmpty().take(34) }.filter { it.isNotBlank() },
                speechLine = lesson.steps.getOrNull(2)?.speechLine?.ifBlank { "دعنا نقارن بوضوح بين أهم عناصر الدرس." }
                    ?: "مقارنة سريعة توضّح الفروق الجوهرية في الامتحان.",
                accentHex = 0xFF2563EBL
            )
        }

        // Scene 5: Key Fact / Formula Callout inside Hand-Drawn Red Oval
        val formulaVal = lesson.steps.firstOrNull { it.displayLtrFormula().isNotBlank() }?.displayLtrFormula()
            ?: lesson.finalSummaryText.take(24).ifBlank { "القاعدة الذهبية" }
        val captionVal = lesson.steps.lastOrNull()?.displayArabicTitle()?.ifBlank { lesson.finalSummaryText }
            ?: lesson.finalSummaryText
        scenes += WhiteboardAnimatedScene(
            layout = WhiteboardSceneLayout.KEY_FACT_CALLOUT,
            headerTitle = "معلومة مهمة",
            keyFactValue = formulaVal.take(24),
            keyFactCaption = captionVal.take(100),
            primaryIcon = WhiteboardVectorIcon.FORMULA,
            speechLine = lesson.steps.lastOrNull()?.speechLine?.ifBlank { "معلومة مهمة لا تنسَها: $captionVal" }
                ?: "معلومة مهمة لا تنسَها في الامتحان.",
            accentHex = 0xFFDC2626L
        )

        // Scene 6: Summary Checklist with Green Checkmarks
        val bullets = lesson.steps.mapNotNull { it.displayArabicTitle().takeIf { t -> t.isNotBlank() } }
            .distinct()
            .take(3)
            .ifEmpty {
                listOf(
                    "فهم الفكرة الأساسية لـ $topicTitle",
                    "التركيز على القاعدة والخطوات المرتبطة بها",
                    "تطبيق مثال عملي لتثبيت المعلومة"
                )
            }
        scenes += WhiteboardAnimatedScene(
            layout = WhiteboardSceneLayout.SUMMARY_CHECKLIST,
            headerTitle = "الخلاصة",
            summaryBullets = bullets.map { it.take(56) },
            speechLine = "وفي الخلاصة: ${bullets.joinToString("، ")}.",
            accentHex = 0xFF10B981L
        )

        return if (isFullExplanation) scenes else scenes.take(4)
    }

    private fun pickIconForTopic(topic: String): WhiteboardVectorIcon {
        val t = topic.lowercase()
        return when {
            t.contains("ماء") || t.contains("تبخر") || t.contains("مطر") -> WhiteboardVectorIcon.WATER_DROP
            t.contains("شمس") || t.contains("حرار") || t.contains("ضوء") -> WhiteboardVectorIcon.SUN
            t.contains("كهرب") || t.contains("أوم") || t.contains("تيار") || t.contains("مقاوم") -> WhiteboardVectorIcon.ELECTRIC_BOLT
            t.contains("ذرة") || t.contains("كيمياء") || t.contains("عنصر") || t.contains("تفاعل") -> WhiteboardVectorIcon.ATOM
            t.contains("أرض") || t.contains("جغراف") || t.contains("تاريخ") || t.contains("حمل") -> WhiteboardVectorIcon.GLOBE
            t.contains("رياض") || t.contains("مثلث") || t.contains("معادل") || t.contains("قانون") -> WhiteboardVectorIcon.FORMULA
            t.contains("نحو") || t.contains("عربي") || t.contains("بلاغ") || t.contains("أدب") -> WhiteboardVectorIcon.BOOK
            else -> WhiteboardVectorIcon.LIGHTBULB
        }
    }

    private fun readStringArray(arr: JSONArray?, maxItems: Int): List<String> {
        if (arr == null) return emptyList()
        return buildList {
            for (i in 0 until minOf(arr.length(), maxItems)) {
                val s = arr.optString(i).trim()
                if (s.isNotBlank()) add(s.take(64))
            }
        }
    }

    private fun parseHexColor(raw: String?, fallback: Long): Long {
        if (raw.isNullOrBlank()) return fallback
        return runCatching {
            val clean = raw.trim().removePrefix("#")
            when (clean.length) {
                6 -> ("FF$clean").toLong(16)
                8 -> clean.toLong(16)
                else -> fallback
            }
        }.getOrDefault(fallback)
    }
}
