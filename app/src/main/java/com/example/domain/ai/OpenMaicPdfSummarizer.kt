package com.example.domain.ai

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * حالة سبورة فهيم الذكية — الحالة الافتراضية دائماً هي [Empty] بدون أي بيانات وهمية مسبقة.
 */
sealed class WhiteboardState {
    data object Empty : WhiteboardState()
    data class Loading(val statusMessage: String = "فهيم يجهز الشرح والرسم التفاعلي...") : WhiteboardState()
    data class Active(val session: OpenMaicBoardSession) : WhiteboardState()
    data class Error(val message: String, val retryPrompt: String = "") : WhiteboardState()
}

/**
 * أنواع العناصر الرسومية المتوافقة مع محرك Excalidraw المنظم على كراسة المربعات.
 */
enum class ExcalidrawElementType {
    LINE,
    ARROW,
    RECT,
    CIRCLE,
    RESISTOR,
    BATTERY,
    TRIANGLE,
    LABEL,
    NODE;

    companion object {
        fun fromName(raw: String): ExcalidrawElementType =
            entries.firstOrNull { it.name.equals(raw.trim(), ignoreCase = true) } ?: LINE
    }
}

/**
 * عنصر رسم متجهي بإحداثيات معيارية (0f..1f) لتكيّف مثالي مع جميع أحجام الشاشات.
 */
data class ExcalidrawElementData(
    val type: ExcalidrawElementType,
    val x1: Float = 0.1f,
    val y1: Float = 0.5f,
    val x2: Float = 0.9f,
    val y2: Float = 0.5f,
    val x3: Float = 0.5f,
    val y3: Float = 0.2f,
    val radius: Float = 0.12f,
    val colorHex: Long = 0xFF1E1B18L,
    val label: String = "",
    val strokeWidthDp: Float = 2.4f
)

/**
 * جدول منظم للمقارنات أو القوانين أو النتائج يُعرض بنظام موحد داخل السبورة.
 */
data class StructuredTableData(
    val title: String,
    val headers: List<String>,
    val rows: List<List<String>>
)

/**
 * محرك تلخيص كتب وملزمات PDF بمعمارية OpenMAIC متعددة الوكلاء (OpenMaicPdfSummarizer):
 * - يستخرج نصوص الصفحات عبر Android PdfRenderer + PDFBox + ML Kit OCR.
 * - يستخدم Firebase AI Logic (`gemini-3.8-flash`) مباشرة لتوليد رسم Excalidraw مخصص لكل سؤال
 *   وخطوات شرح مكتوبة حياً باللهجة المختارة (مصري / فصحى) وجدول منظم وخريطة ذهنية.
 */
class OpenMaicPdfSummarizer(
    private val geminiClient: FahimGeminiClient = FahimGeminiClient(),
    private val pdfBoardEngine: OpenMaicPdfBoardEngine = OpenMaicPdfBoardEngine(geminiClient),
    private val tokenRouterClient: TokenRouterAiClient = TokenRouterAiClient()
) {

    suspend fun inspectPdfPage(
        context: Context,
        uri: Uri,
        pageIndex: Int = 0
    ): OpenMaicPdfDocument? = pdfBoardEngine.inspectAndLoadPdfPage(context, uri, pageIndex)

    suspend fun summarizeAndBuildSession(
        topicOrQuestion: String,
        dialect: FahimDialect,
        pdfDoc: OpenMaicPdfDocument? = null,
        customGeminiKey: String = "",
        preferMindMap: Boolean = false,
        isFullExplanation: Boolean = true
    ): OpenMaicBoardSession = summarizeAndBuildSessionResult(
        topicOrQuestion = topicOrQuestion,
        dialect = dialect,
        pdfDoc = pdfDoc,
        customGeminiKey = customGeminiKey,
        preferMindMap = preferMindMap,
        isFullExplanation = isFullExplanation
    ).getOrElse {
        val local = pdfBoardEngine.buildLocalOpenMaicSession(
            topic = topicOrQuestion.trim().ifBlank { "شرح درس جديد" },
            dialect = dialect,
            pdfDoc = pdfDoc
        )
        local.copy(
            animatedScenes = WhiteboardSceneScriptBuilder.buildScenesFromSession(
                topicTitle = local.topicTitle,
                lesson = local.lesson,
                mindMap = local.mindMap,
                agentSummary = local.agentSummaryText,
                isFullExplanation = isFullExplanation
            )
        )
    }

    suspend fun summarizeAndBuildSessionResult(
        topicOrQuestion: String,
        dialect: FahimDialect,
        pdfDoc: OpenMaicPdfDocument? = null,
        customGeminiKey: String = "",
        preferMindMap: Boolean = false,
        isFullExplanation: Boolean = true
    ): Result<OpenMaicBoardSession> = withContext(Dispatchers.IO) {
        val cleanPrompt = topicOrQuestion.trim().ifBlank {
            when {
                pdfDoc != null -> "لخّص واشرح صفحة ${pdfDoc.currentPageIndex + 1} من ${pdfDoc.displayName}"
                preferMindMap -> "لخّص الدرس بخريطة ذهنية منظمة وقوانين أساسية"
                else -> "اشرح الدائرة الكهربائية وقانون أوم"
            }
        }

        val apiKey = FahimConfig.resolveGeminiApiKey(customGeminiKey)
        val systemInstruction = buildOpenMaicExcalidrawSystemPrompt(dialect, isFullExplanation)
        val userPrompt = buildOpenMaicUserPrompt(cleanPrompt, pdfDoc, preferMindMap)
        val pageImageBase64 = if (pdfDoc?.currentPagePreviewBitmap != null && pdfDoc.extractedPageText.length < 100) {
            pdfBoardEngine.encodeBitmapForVision(pdfDoc.currentPagePreviewBitmap)
        } else {
            null
        }

        fun ensureSceneLength(session: OpenMaicBoardSession): OpenMaicBoardSession {
            val scenes = session.animatedScenes.ifEmpty {
                WhiteboardSceneScriptBuilder.buildScenesFromSession(
                    topicTitle = session.topicTitle,
                    lesson = session.lesson,
                    mindMap = session.mindMap,
                    agentSummary = session.agentSummaryText,
                    isFullExplanation = isFullExplanation
                )
            }
            return session.copy(animatedScenes = if (isFullExplanation) scenes else scenes.take(4))
        }

        // 0. Primary DeepSeek V4 Flash via TokenRouter (https://api.tokenrouter.com/v1)
        if (tokenRouterClient.isConfigured() && pageImageBase64 == null) {
            val rawTr = tokenRouterClient.chatCompletion(
                userPrompt = userPrompt,
                systemInstruction = systemInstruction,
                temperature = 0.28,
                maxTokens = 3200,
                expectJsonObject = true
            ).getOrNull()
            if (!rawTr.isNullOrBlank()) {
                val parsed = pdfBoardEngine.parseOpenMaicSessionJson(rawTr, cleanPrompt, dialect, pdfDoc)
                if (parsed != null) return@withContext Result.success(ensureSceneLength(parsed))
            }
        }

        // 1. Optional Custom Developer Gemini API Key
        if (apiKey.isNotBlank()) {
            val raw = geminiClient.generateContent(
                prompt = userPrompt,
                apiKey = apiKey,
                systemInstruction = systemInstruction,
                preferredModel = FahimConfig.PRIMARY_MODEL,
                imageBytesBase64 = pageImageBase64,
                temperature = 0.25,
                responseMimeType = "application/json"
            ).getOrNull()
            if (raw != null) {
                val parsed = pdfBoardEngine.parseOpenMaicSessionJson(raw, cleanPrompt, dialect, pdfDoc)
                if (parsed != null) return@withContext Result.success(ensureSceneLength(parsed))
            }
        }

        // 2. Built-In Live AI Engine: Firebase AI Logic (zero API key needed)
        if (FirebaseAiLogicClient.isAvailable()) {
            val aiRes = FirebaseAiLogicClient.generateText(
                prompt = userPrompt,
                systemInstruction = systemInstruction,
                imageBytesBase64 = pageImageBase64,
                temperature = 0.3f,
                responseMimeType = "application/json"
            )
            val rawJson = aiRes.getOrNull()
            if (!rawJson.isNullOrBlank()) {
                val parsed = pdfBoardEngine.parseOpenMaicSessionJson(rawJson, cleanPrompt, dialect, pdfDoc)
                if (parsed != null) {
                    return@withContext Result.success(ensureSceneLength(parsed))
                }
            }
            val errMsg = aiRes.exceptionOrNull()?.localizedMessage
                ?: "تعذر تحليل استجابة السبورة الذكية. اضغط إعادة المحاولة."
            return@withContext Result.failure(
                IllegalStateException("تعذر الاتصال بمحرك فهيم الذكي لتوليد الشرح والرسم: $errMsg")
            )
        }

        // 3. Offline JVM/unit-test fallback only when FirebaseApp is not initialized
        val local = pdfBoardEngine.buildLocalOpenMaicSession(
            topic = cleanPrompt,
            dialect = dialect,
            pdfDoc = pdfDoc
        )
        Result.success(ensureSceneLength(local))
    }

    private fun buildOpenMaicExcalidrawSystemPrompt(
        dialect: FahimDialect,
        isFullExplanation: Boolean = true
    ): String {
        val dialectRule = when (dialect) {
            FahimDialect.EGYPTIAN -> "اللهجة المصرية الطبيعية الودودة والواضحة مثل مدرس خصوصي مصري شاطر (استخدم كلمات مثل: بص يا بطل، يعني، عشان، خلينا، كده)"
            FahimDialect.FUSHA -> "اللغة العربية الفصحى العلمية الواضحة والسلسة والدقيقة"
        }
        val sceneCountRule = if (isFullExplanation) {
            "أنشئ 6 مشاهد متكاملة في \"animatedScenes\" (INTRO_HERO، CONCEPT_DEFINITION، DIAGRAM_CYCLE_4 أو STEPS_CYCLE_4، COMPARISON_VS، KEY_FACT_CALLOUT، SUMMARY_CHECKLIST)"
        } else {
            "أنشئ 4 مشاهد سريعة ومركزة في \"animatedScenes\" (INTRO_HERO، CONCEPT_DEFINITION، KEY_FACT_CALLOUT، SUMMARY_CHECKLIST)"
        }

        return """
            أنت محرك «سبورة فهيم المتحركة باليد والقلم» (OpenMAIC + Whiteboard Storyboard + Excalidraw) في تطبيق «مُتعلِّم».
            انسق بين 3 وكلاء (وكيل الشرح بالـ $dialectRule، وكيل مشاهد السبورة الحركية باليد والقلم، وكيل الجداول والخرائط الذهنية).
            قواعد إلزامية لا يجوز مخالفتها:
            1. $sceneCountRule — كل مشهد يُرسم حياً باليد والقلم على السبورة البيضاء!
               الأيقونات المتاحة للحقول primaryIcon و icon: WATER_DROP, SUN, CLOUD, MOUNTAIN, WAVES, THERMOMETER, LIGHTBULB, ATOM, ELECTRIC_BOLT, BOOK, GLOBE, STAR, COMPASS, FORMULA, CHECK.
            2. صمم أيضاً رسماً متجهياً في "excalidrawElements" (من 6 إلى 10 عناصر) بإحداثيات معيارية 0.08..0.92.
            3. افصل الشرح العربي تماماً عن المعادلات/الرموز الإنجليزية في "steps" (arabicTitle و ltrFormula و speechLine بـ $dialectRule).
            أرجع كائن JSON صالحاً فقط بدون أي نص خارجه بالصيغة:
            {
              "topicTitle": "عنوان دقيق لسؤال الطالب",
              "sceneType": "ELECTRIC_CIRCUIT | SHADED_CIRCLES_RECT | RIGHT_TRIANGLE_PYTHAGORAS | CIRCLE_PROPERTIES | COORDINATE_GRAPH | PHYSICS_FORCE_MOTION | OPTICS_LENS",
              "finalSummaryText": "الخلاصة أو الناتج النهائي الدقيق",
              "agentSummaryText": "ملخص مركز وشامل للدرس بـ $dialectRule",
              "animatedScenes": [
                {"layout":"INTRO_HERO","headerTitle":"عنوان الدرس","subtitle":"جملة تمهيدية جذابة","primaryIcon":"LIGHTBULB","speechLine":"ترحيب ومقدمة بـ $dialectRule","accentHex":"#2563EB"},
                {"layout":"CONCEPT_DEFINITION","headerTitle":"المفهوم الأساسي","conceptBoxText":"اسم المفهوم","highlightBody":"تعريف واضح مختصر يُميّز باللون الأصفر","primaryIcon":"SUN","speechLine":"شرح المفهوم بـ $dialectRule","accentHex":"#DC2626"},
                {"layout":"STEPS_CYCLE_4","headerTitle":"مراحل أو عناصر الدرس","nodes":[{"label":"عنصر 1","icon":"LIGHTBULB","colorHex":"#2563EB"},{"label":"عنصر 2","icon":"ATOM","colorHex":"#DC2626"},{"label":"عنصر 3","icon":"FORMULA","colorHex":"#16A34A"},{"label":"عنصر 4","icon":"STAR","colorHex":"#7C3AED"}],"speechLine":"شرح العناصر الأربعة بـ $dialectRule","accentHex":"#7C3AED"},
                {"layout":"COMPARISON_VS","headerTitle":"مقارنة هامة","rightColumnTitle":"الطرف الأول","rightColumnPoints":["ميزة 1","ميزة 2","ميزة 3"],"leftColumnTitle":"الطرف الثاني","leftColumnPoints":["ميزة 1","ميزة 2","ميزة 3"],"speechLine":"شرح المقارنة بـ $dialectRule","accentHex":"#2563EB"},
                {"layout":"KEY_FACT_CALLOUT","headerTitle":"معلومة مهمة","keyFactValue":"قانون أو رقم مهم","keyFactCaption":"توضيح المعلومة المهمة للامتحان","primaryIcon":"FORMULA","speechLine":"تأكيد المعلومة المهمة بـ $dialectRule","accentHex":"#DC2626"},
                {"layout":"SUMMARY_CHECKLIST","headerTitle":"الخلاصة","summaryBullets":["نقطة 1","نقطة 2","نقطة 3"],"speechLine":"تلخيص ختامي بـ $dialectRule","accentHex":"#10B981"}
              ],
              "steps": [
                {"arabicTitle":"١. شرح الخطوة الأولى بوضوح","ltrFormula":"اختياري للمعادلة","speechLine":"الشرح المنطوق بـ $dialectRule","isFinalResult":false}
              ],
              "excalidrawElements": [
                {"type":"NODE","x1":0.50,"y1":0.18,"radius":0.16,"colorHex":"#1A6FE3","label":"الفكرة الرئيسية"},
                {"type":"ARROW","x1":0.42,"y1":0.28,"x2":0.25,"y2":0.52,"colorHex":"#1E1B18","label":""},
                {"type":"NODE","x1":0.24,"y1":0.62,"radius":0.15,"colorHex":"#D97706","label":"الفرع الأول"},
                {"type":"ARROW","x1":0.58,"y1":0.28,"x2":0.75,"y2":0.52,"colorHex":"#1E1B18","label":""},
                {"type":"NODE","x1":0.76,"y1":0.62,"radius":0.15,"colorHex":"#10B981","label":"الفرع الثاني"}
              ],
              "comparisonTable": {
                "title": "جدول ملخص لأهم عناصر الدرس",
                "headers": ["العنصر", "الشرح / القاعدة", "ملاحظة هامة"],
                "rows": [["عنصر ١", "شرح مختصر", "تطبيق"]]
              },
              "mindMap": {
                "centerTitle": "عنوان الموضوع",
                "branches": [
                  {"title":"المفاهيم","items":["نقطة ١","نقطة ٢"]},
                  {"title":"الخطوات","items":["نقطة ١","نقطة ٢"]},
                  {"title":"أمثلة","items":["مثال ١","مثال ٢"]},
                  {"title":"نقاط الامتحان","items":["نقطة ١","نقطة ٢"]}
                ]
              },
              "studyTable": {
                "title": "خطة مراجعة الدرس",
                "columns": ["الوقت", "المهمة", "المدة"],
                "rows": [{"time":"16:00 - 17:00","task":"مراجعة الدرس وحل تدريبات","duration":"ساعة","dayOfWeek":1,"start":"16:00","end":"17:00"}]
              }
            }
        """.trimIndent()
    }

    private fun buildOpenMaicUserPrompt(
        prompt: String,
        pdfDoc: OpenMaicPdfDocument?,
        preferMindMap: Boolean
    ): String = buildString {
        append("سؤال الطالب / المطلوب شرحه ورسمه حياً على السبورة: ").append(prompt)
        if (preferMindMap) {
            append("\nركز بشكل خاص على إنتاج خريطة ذهنية غنية ومخطط Excalidraw متفرع وجدول مقارنة منظم.")
        }
        if (pdfDoc != null) {
            append("\nالمصدر PDF: ").append(pdfDoc.displayName)
                .append(" — صفحة ").append(pdfDoc.currentPageIndex + 1)
                .append(" من ").append(pdfDoc.pageCount)
            if (pdfDoc.extractedPageText.isNotBlank()) {
                append("\n\nنص الصفحة المستخرج:\n").append(pdfDoc.extractedPageText.take(3000))
            }
        }
    }

    companion object {
        fun parseExcalidrawElements(arr: JSONArray?): List<ExcalidrawElementData> {
            if (arr == null) return emptyList()
            val list = mutableListOf<ExcalidrawElementData>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val type = ExcalidrawElementType.fromName(obj.optString("type"))
                val color = parseHexColor(obj.optString("colorHex"))
                list += ExcalidrawElementData(
                    type = type,
                    x1 = obj.optDouble("x1", 0.15).toFloat().coerceIn(0.02f, 0.98f),
                    y1 = obj.optDouble("y1", 0.5).toFloat().coerceIn(0.02f, 0.98f),
                    x2 = obj.optDouble("x2", 0.85).toFloat().coerceIn(0.02f, 0.98f),
                    y2 = obj.optDouble("y2", 0.5).toFloat().coerceIn(0.02f, 0.98f),
                    x3 = obj.optDouble("x3", 0.5).toFloat().coerceIn(0.02f, 0.98f),
                    y3 = obj.optDouble("y3", 0.2).toFloat().coerceIn(0.02f, 0.98f),
                    radius = obj.optDouble("radius", 0.14).toFloat().coerceIn(0.03f, 0.45f),
                    colorHex = color,
                    label = obj.optString("label").trim(),
                    strokeWidthDp = obj.optDouble("strokeWidthDp", 2.4).toFloat().coerceIn(1.2f, 5f)
                )
            }
            return list
        }

        fun parseStructuredTable(obj: JSONObject?, fallbackTitle: String): StructuredTableData? {
            if (obj == null) return null
            val title = obj.optString("title").ifBlank { fallbackTitle }
            val headersArr = obj.optJSONArray("headers") ?: obj.optJSONArray("columns") ?: return null
            val headers = buildList {
                for (i in 0 until headersArr.length()) {
                    val h = headersArr.optString(i).trim()
                    if (h.isNotBlank()) add(h)
                }
            }
            if (headers.isEmpty()) return null
            val rowsArr = obj.optJSONArray("rows") ?: return null
            val rows = mutableListOf<List<String>>()
            for (i in 0 until rowsArr.length()) {
                val rArr = rowsArr.optJSONArray(i) ?: continue
                val cells = buildList {
                    for (j in 0 until headers.size) {
                        add(rArr.optString(j).trim().ifBlank { "—" })
                    }
                }
                if (cells.any { it != "—" }) rows += cells
            }
            return if (rows.isEmpty()) null else StructuredTableData(title = title, headers = headers, rows = rows)
        }

        private fun parseHexColor(raw: String): Long {
            val clean = raw.trim().removePrefix("#").removePrefix("0x").removePrefix("0X")
            val parsed = clean.toLongOrNull(16) ?: return 0xFF1E1B18L
            return if (clean.length <= 6) (0xFF000000L or parsed) else parsed
        }
    }
}
