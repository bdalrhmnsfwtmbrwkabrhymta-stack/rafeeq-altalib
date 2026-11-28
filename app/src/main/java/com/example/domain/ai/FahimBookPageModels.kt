package com.example.domain.ai

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/**
 * أساليب الشرح القابلة للاختيار من شريط فهيم العلوي (مطابقة لقائمة الإعدادات في قسم «اشرحلي»).
 */
enum class FahimExplanationStyle(
    val labelAr: String,
    val descriptionAr: String,
    val promptDirective: String
) {
    SIMPLE_BOOK(
        labelAr = "مبسط كصفحة كتاب",
        descriptionAr = "شرح واضح ومرتب بصناديق: ببساطة، القانون، مثال محلول، خطأ شائع، وخلاصة",
        promptDirective = "اشرح بأسلوب صفحة كتاب دراسي منظمة وودودة باللهجة المصرية المبسطة الواضحة، مع مثال محلول خطوة بخطوة وتنبيه على الخطأ الشائع."
    ),
    DEEP_ACADEMIC(
        labelAr = "عميق وأكاديمي",
        descriptionAr = "تحليل علمي دقيق بالفصحى مع اشتقاقات وأمثلة متقدمة للثانوية",
        promptDirective = "اشرح باللغة العربية الفصحى العلمية الدقيقة بأسلوب أكاديمي عميق يغطي السبب العلمي والتطبيقات المتقدمة في الامتحان."
    ),
    EXAM_CONCISE(
        labelAr = "مختصر للامتحان",
        descriptionAr = "نقاط ذهبية سريعة، قانون مباشر، وأهم فخاخ الأسئلة",
        promptDirective = "قدّم شرحاً مركزاً وسريعاً للامتحان: الفكرة في سطرين، القانون مباشرة، مثال سريع، وأهم فخ يقع فيه الطلاب."
    ),
    EGYPTIAN_FRIEND(
        labelAr = "مدرس خصوصي مصري",
        descriptionAr = "كلام سهل وقريب كأن مدرس شاطر قاعد جنبك وبيفهمك خطوة بخطوة",
        promptDirective = "اشرح باللهجة المصرية الودودة المشجعة كأنك مدرس خصوصي شاطر جالس بجوار الطالب، وبسّط كل فكرة بمثال من الواقع."
    );

    companion object {
        fun fromName(raw: String?): FahimExplanationStyle =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: SIMPLE_BOOK
    }
}

/**
 * بيانات عرض «صفحة كتاب» المنظمة لكل رد من ردود فهيم:
 * 1. العنوان الرئيسي (title)
 * 2. ببساطة (simply)
 * 3. صندوق القانون / القاعدة (formula + formulaNote)
 * 4. مثال محلول (solvedExample)
 * 5. خطأ شائع (commonMistake)
 * 6. الخلاصة (summary)
 * 7. سؤال للتأكد إنك فهمت (checkQuestion)
 */
data class FahimBookPageData(
    val title: String,
    val simply: String,
    val formula: String = "",
    val formulaNote: String = "",
    val solvedExample: String = "",
    val commonMistake: String = "",
    val summary: String = "",
    val checkQuestion: String = ""
) {
    fun toPlainReadableText(): String = buildString {
        if (title.isNotBlank()) append("$title\n\n")
        if (simply.isNotBlank()) append("ببساطة:\n$simply\n\n")
        if (formula.isNotBlank()) {
            append("القانون / القاعدة:\n$formula\n")
            if (formulaNote.isNotBlank()) append("$formulaNote\n")
            append("\n")
        }
        if (solvedExample.isNotBlank()) append("مثال محلول:\n$solvedExample\n\n")
        if (commonMistake.isNotBlank()) append("خطأ شائع:\n$commonMistake\n\n")
        if (summary.isNotBlank()) append("الخلاصة:\n$summary\n\n")
        if (checkQuestion.isNotBlank()) append("تأكد من فهمك:\n$checkQuestion")
    }.trim()
}

data class SavedMalzamaNote(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val content: String,
    val bookPage: FahimBookPageData? = null,
    val savedAtMillis: Long = System.currentTimeMillis()
)

data class SavedFahimConversation(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val preview: String,
    val messages: List<Pair<Boolean, String>>,
    val updatedAtMillis: Long = System.currentTimeMillis()
)

object FahimBookPageParser {

    fun parseFromJsonBlock(rawJson: String): FahimBookPageData? = runCatching {
        val cleaned = FahimGeminiClient.stripMarkdownJsonFences(rawJson)
        val obj = JSONObject(cleaned)
        val title = obj.optString("title").trim()
        val simply = obj.optString("simply").trim()
        val formula = obj.optString("formula").trim()
        val formulaNote = obj.optString("formulaNote").trim()
        val solvedExample = obj.optString("solvedExample").trim()
        val commonMistake = obj.optString("commonMistake").trim()
        val summary = obj.optString("summary").trim()
        val checkQuestion = obj.optString("checkQuestion").trim()

        if (title.isBlank() && simply.isBlank() && summary.isBlank()) return null

        FahimBookPageData(
            title = title.ifBlank { "شرح فهيم المبسط" },
            simply = simply,
            formula = formula,
            formulaNote = formulaNote,
            solvedExample = solvedExample,
            commonMistake = commonMistake,
            summary = summary,
            checkQuestion = checkQuestion
        )
    }.getOrNull()

    /**
     * يحوّل أي رد نصي أو ماركداون عادي تلقائياً إلى بنية «صفحة كتاب» منظمة وجاهزة للعرض
     * حتى لو لم يُرجع النموذج كتلة JSON صريحة.
     */
    fun buildFromPlainMarkdown(rawText: String, fallbackPrompt: String): FahimBookPageData {
        val cleaned = rawText
            .replace(Regex("""\[BOOK_PAGE_JSON].*?\[/BOOK_PAGE_JSON]""", RegexOption.DOT_MATCHES_ALL), "")
            .replace(Regex("""```.*?```""", RegexOption.DOT_MATCHES_ALL), "")
            .trim()

        val lines = cleaned.lines().map { it.trim() }.filter { it.isNotBlank() }
        val firstHeading = lines.firstOrNull { it.startsWith("#") || it.startsWith("**") }
            ?.replace(Regex("""^[#*\s•\-]+"""), "")
            ?.replace("**", "")
            ?.trim()
            ?.take(64)

        val title = firstHeading?.takeIf { it.length >= 3 }
            ?: fallbackPrompt
                .replace(Regex("""^(اشرحلي|اشرح لي|اشرح|ما هو|ما هي|إيه|ايه|كيف)\s+"""), "")
                .trim()
                .take(48)
                .ifBlank { "شرح مبسط" }

        // Extract obvious formula line (contains '=' or '×' or '÷' and reasonably short)
        val formulaLine = lines.firstOrNull { line ->
            val stripped = line.replace("**", "").replace("`", "").replace("$", "").trim()
            stripped.length in 5..54 && (stripped.contains("=") || stripped.contains("←")) && !stripped.startsWith("http")
        }?.replace("**", "")?.replace("`", "")?.replace("$", "")?.trim().orEmpty()

        val simplyBuf = StringBuilder()
        val exampleBuf = StringBuilder()
        val mistakeBuf = StringBuilder()
        val summaryBuf = StringBuilder()
        var checkQ = ""

        var currentSection = "simply"
        for (rawLine in lines) {
            val plain = rawLine
                .replace(Regex("""^[#>\-•\s]+"""), "")
                .replace("**", "")
                .trim()
            if (plain.isBlank() || plain == title) continue

            val lower = plain.lowercase()
            when {
                lower.contains("مثال محلول") || lower.startsWith("مثال") || lower.startsWith("تطبيق عملي") -> {
                    currentSection = "example"
                    val after = plain.substringAfter(":", "").trim()
                    if (after.isNotBlank()) exampleBuf.appendLine(after)
                }
                lower.contains("خطأ شائع") || lower.contains("انتبه") || lower.contains("تحذير") || lower.contains("غلطة") -> {
                    currentSection = "mistake"
                    val after = plain.substringAfter(":", "").trim()
                    if (after.isNotBlank()) mistakeBuf.appendLine(after)
                }
                lower.contains("الخلاصة") || lower.contains("ملخص") || lower.contains("باختصار") -> {
                    currentSection = "summary"
                    val after = plain.substringAfter(":", "").trim()
                    if (after.isNotBlank()) summaryBuf.appendLine(after)
                }
                lower.contains("اختبر نفسك") || lower.contains("سؤال سريع") || lower.contains("تأكد أنك فهمت") || (plain.endsWith("؟") && lines.indexOf(rawLine) >= lines.lastIndex - 1) -> {
                    val after = if (plain.contains(":")) plain.substringAfter(":").trim() else plain
                    if (after.isNotBlank()) checkQ = after
                }
                else -> {
                    if (formulaLine.isNotBlank() && plain == formulaLine) continue
                    when (currentSection) {
                        "example" -> exampleBuf.appendLine(plain)
                        "mistake" -> mistakeBuf.appendLine(plain)
                        "summary" -> summaryBuf.appendLine(plain)
                        else -> simplyBuf.appendLine(plain)
                    }
                }
            }
        }

        val simplyText = simplyBuf.toString().trim().ifBlank { cleaned }
        val summaryText = summaryBuf.toString().trim().ifBlank {
            lines.lastOrNull { !it.endsWith("؟") }
                ?.replace("**", "")
                ?.replace(Regex("""^[#\-•\s]+"""), "")
                ?.take(160)
                .orEmpty()
        }

        return FahimBookPageData(
            title = title,
            simply = simplyText,
            formula = formulaLine,
            formulaNote = "",
            solvedExample = exampleBuf.toString().trim(),
            commonMistake = mistakeBuf.toString().trim(),
            summary = if (summaryText == simplyText) "" else summaryText,
            checkQuestion = checkQ
        )
    }
}

/**
 * مخزن محلي خفيف لتفضيلات «فهيم»:
 * - اسم المساعد المخصص («سمّيه اللي أنت عايزه»)
 * - أسلوب الشرح المختار
 * - ملزمتي المحفوظة (SavedMalzamaNote)
 * - سجل المحادثات السابقة (SavedFahimConversation)
 */
object FahimLocalNotebookStore {
    private const val PREFS_NAME = "fahim_notebook_prefs"
    private const val KEY_CUSTOM_NAME = "custom_tutor_name"
    private const val KEY_STYLE = "explanation_style"
    private const val KEY_MALZAMA = "saved_malzama_json"
    private const val KEY_HISTORY = "saved_conversations_json"

    fun getCustomTutorName(context: Context): String {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getString(KEY_CUSTOM_NAME, "فهيم")?.trim().orEmpty().ifBlank { "فهيم" }
    }

    fun saveCustomTutorName(context: Context, name: String) {
        val clean = name.trim().ifBlank { "فهيم" }.take(24)
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putString(KEY_CUSTOM_NAME, clean).apply()
    }

    fun getExplanationStyle(context: Context): FahimExplanationStyle {
        val raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_STYLE, FahimExplanationStyle.SIMPLE_BOOK.name)
        return FahimExplanationStyle.fromName(raw)
    }

    fun saveExplanationStyle(context: Context, style: FahimExplanationStyle) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putString(KEY_STYLE, style.name).apply()
    }

    fun loadMalzamaNotes(context: Context): List<SavedMalzamaNote> = runCatching {
        val raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_MALZAMA, "[]").orEmpty()
        val arr = JSONArray(raw)
        buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val bpObj = obj.optJSONObject("bookPage")
                val bp = bpObj?.let { FahimBookPageParser.parseFromJsonBlock(it.toString()) }
                add(
                    SavedMalzamaNote(
                        id = obj.optString("id", UUID.randomUUID().toString()),
                        title = obj.optString("title", "ملاحظة دراسية"),
                        content = obj.optString("content", ""),
                        bookPage = bp,
                        savedAtMillis = obj.optLong("savedAtMillis", System.currentTimeMillis())
                    )
                )
            }
        }
    }.getOrDefault(emptyList())

    fun addMalzamaNote(context: Context, note: SavedMalzamaNote): List<SavedMalzamaNote> {
        val updated = (listOf(note) + loadMalzamaNotes(context)).take(40)
        persistMalzama(context, updated)
        return updated
    }

    fun deleteMalzamaNote(context: Context, id: String): List<SavedMalzamaNote> {
        val updated = loadMalzamaNotes(context).filterNot { it.id == id }
        persistMalzama(context, updated)
        return updated
    }

    private fun persistMalzama(context: Context, notes: List<SavedMalzamaNote>) {
        val arr = JSONArray()
        notes.forEach { n ->
            arr.put(JSONObject().apply {
                put("id", n.id)
                put("title", n.title)
                put("content", n.content)
                put("savedAtMillis", n.savedAtMillis)
                n.bookPage?.let { bp ->
                    put("bookPage", JSONObject().apply {
                        put("title", bp.title)
                        put("simply", bp.simply)
                        put("formula", bp.formula)
                        put("formulaNote", bp.formulaNote)
                        put("solvedExample", bp.solvedExample)
                        put("commonMistake", bp.commonMistake)
                        put("summary", bp.summary)
                        put("checkQuestion", bp.checkQuestion)
                    })
                }
            })
        }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putString(KEY_MALZAMA, arr.toString()).apply()
    }

    fun loadConversations(context: Context): List<SavedFahimConversation> = runCatching {
        val raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_HISTORY, "[]").orEmpty()
        val arr = JSONArray(raw)
        buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val msgsArr = obj.optJSONArray("messages") ?: JSONArray()
                val msgs = buildList {
                    for (j in 0 until msgsArr.length()) {
                        val m = msgsArr.optJSONObject(j) ?: continue
                        add(m.optBoolean("isUser", false) to m.optString("text", ""))
                    }
                }
                add(
                    SavedFahimConversation(
                        id = obj.optString("id", UUID.randomUUID().toString()),
                        title = obj.optString("title", "محادثة سابقة"),
                        preview = obj.optString("preview", ""),
                        messages = msgs,
                        updatedAtMillis = obj.optLong("updatedAtMillis", System.currentTimeMillis())
                    )
                )
            }
        }
    }.getOrDefault(emptyList())

    fun saveConversationSnapshot(context: Context, messages: List<FahimChatMessage>): List<SavedFahimConversation> {
        if (messages.isEmpty()) return loadConversations(context)
        val firstUser = messages.firstOrNull { it.isUser }?.text?.take(46).orEmpty().ifBlank { "محادثة مع فهيم" }
        val lastReply = messages.lastOrNull { !it.isUser }?.text?.take(72).orEmpty()
        val snapshot = SavedFahimConversation(
            title = firstUser,
            preview = lastReply,
            messages = messages.map { it.isUser to it.text }
        )
        val existing = loadConversations(context).filterNot { it.title == firstUser }
        val updated = (listOf(snapshot) + existing).take(20)
        val arr = JSONArray()
        updated.forEach { conv ->
            arr.put(JSONObject().apply {
                put("id", conv.id)
                put("title", conv.title)
                put("preview", conv.preview)
                put("updatedAtMillis", conv.updatedAtMillis)
                put("messages", JSONArray().apply {
                    conv.messages.forEach { (isUser, txt) ->
                        put(JSONObject().apply {
                            put("isUser", isUser)
                            put("text", txt)
                        })
                    }
                })
            })
        }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putString(KEY_HISTORY, arr.toString()).apply()
        return updated
    }
}
