package com.example.ui.screens.exam

import android.graphics.Bitmap
import android.util.Log
import com.example.ui.screens.onboarding.AstraTutorPersona
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

class ExamSimulatorEngine {

    companion object {
        private const val TAG = "ExamSimulatorEngine"
        private const val MODEL_NAME = "gemini-3.8-flash"
    }

    private val examResponseSchema: Schema by lazy {
        Schema.obj(
            mapOf(
                "examTitle" to Schema.string("عنوان الامتحان المقترح بالعربية"),
                "teacherStyleSummary" to Schema.string("ملخص قصير لأسلوب الأستاذ المطبق في الامتحان"),
                "durationMinutes" to Schema.integer("المدة المقترحة بالدقائق"),
                "questions" to Schema.array(
                    Schema.obj(
                        mapOf(
                            "questionText" to Schema.string("نص السؤال بوضوح ودقة علمية"),
                            "options" to Schema.array(Schema.string("اختيار من 4 اختيارات")),
                            "correctOptionIndex" to Schema.integer("فهرس الإجابة الصحيحة من 0 إلى 3"),
                            "topicTag" to Schema.string("اسم الدرس أو الجزئية"),
                            "teacherTrickNote" to Schema.string("الفكرة أو الخدعة التي يختبرها الأستاذ في هذا السؤال"),
                            "stepByStepExplanation" to Schema.string("شرح الحل خطوة بخطوة بأسلوب المعلم المختار")
                        )
                    )
                )
            )
        )
    }

    private val examModel by lazy {
        Firebase.ai.generativeModel(
            modelName = MODEL_NAME,
            generationConfig = generationConfig {
                temperature = 0.65f
                responseMimeType = "application/json"
                responseSchema = examResponseSchema
            }
        )
    }

    private val coachModel by lazy {
        Firebase.ai.generativeModel(
            modelName = MODEL_NAME,
            generationConfig = generationConfig {
                temperature = 0.7f
            }
        )
    }

    suspend fun generateExam(
        subject: String,
        gradeYear: String,
        educationalStage: String,
        track: String,
        country: String,
        targetScorePercent: Int,
        teacherStyleNotes: String,
        focusTopics: String,
        questionCount: Int,
        tutorPersona: AstraTutorPersona,
        attachedImages: List<Bitmap>
    ): Result<GeneratedExamPaper> = withContext(Dispatchers.IO) {
        try {
            val safeCount = questionCount.coerceIn(4, 15)
            val difficultyDescriptor = when {
                targetScorePercent >= 95 -> "مستوى أوائل ومتفوقين (95%+): أسئلة مستويات عليا، ربط عميق، وأفكار ذكية غير تقليدية."
                targetScorePercent >= 90 -> "مستوى امتياز (90%): أسئلة دقيقة تتطلب فهماً قوياً وانتباهاً للتفاصيل."
                targetScorePercent >= 85 -> "مستوى ممتاز (85%): مزيج متوازن بين الأسئلة المتوسطة والذكية."
                else -> "مستوى جيد جداً (80%): أسئلة أساسية ومتوسطة لتثبيت المنهج وبناء الثقة."
            }

            val promptText = buildString {
                appendLine("أنت خبير وضع امتحانات مدرسية وجامعية عربية. صمم امتحاناً واقعياً دقيقاً باللغة العربية الفصحى المبسطة.")
                appendLine("بيانات الطالب:")
                appendLine("- الدولة والمنهج: $country")
                appendLine("- المرحلة والصف: $educationalStage — $gradeYear ($track)")
                appendLine("- المادة: $subject")
                appendLine("- الدرجة المستهدفة للطالب: $targetScorePercent% ($difficultyDescriptor)")
                appendLine("- عدد الأسئلة المطلوب بدقة: $safeCount أسئلة اختيار من متعدد (4 اختيارات لكل سؤال).")
                if (teacherStyleNotes.isNotBlank()) {
                    appendLine("- طريقة تفكير الأستاذ وأسلوبه في وضع الامتحان: $teacherStyleNotes")
                }
                if (focusTopics.isNotBlank()) {
                    appendLine("- الدروس أو الوحدات المطلوب التركيز عليها: $focusTopics")
                }
                if (attachedImages.isNotEmpty()) {
                    appendLine("- مرفق صور من دفتر الطالب أو مذكرة الأستاذ: استلهم الأسئلة مباشرة من محتوى الصور المرفقة وأفكارها!")
                }
                appendLine("- أسلوب شرح الحل (stepByStepExplanation): اكتب الشرح بشخصية المعلم «${tutorPersona.nameAr}» (${tutorPersona.taglineAr}).")
                appendLine("تأكد أن كل سؤال له 4 اختيارات منطقية مختلفة، وإجابة واحدة صحيحة بدقة علمية 100%، وأن correctOptionIndex يقع بين 0 و 3.")
            }

            val response = withTimeout(60_000L) {
                if (attachedImages.isEmpty()) {
                    examModel.generateContent(promptText)
                } else {
                    val inputContent = content {
                        attachedImages.take(3).forEach { bmp -> image(bmp) }
                        text(promptText)
                    }
                    examModel.generateContent(inputContent)
                }
            }

            val rawJson = response.text?.trim().orEmpty()
            if (rawJson.isBlank()) {
                return@withContext Result.failure(IllegalStateException("لم يصل رد من نموذج الذكاء الاصطناعي. حاول مرة أخرى."))
            }

            val paper = parseExamJson(
                rawJson = rawJson,
                subject = subject,
                gradeYear = gradeYear,
                targetScorePercent = targetScorePercent
            )
            if (paper.questions.isEmpty()) {
                return@withContext Result.failure(IllegalStateException("تعذر استخراج أسئلة الامتحان، يرجى المحاولة مرة أخرى."))
            }
            Result.success(paper)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "generateExam failed", e)
            Result.failure(e)
        }
    }

    suspend fun explainMistakeWithTutor(
        question: GeneratedExamQuestion,
        studentChosenIndex: Int?,
        tutorPersona: AstraTutorPersona,
        gradeYear: String
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            val chosenText = studentChosenIndex?.let { question.options.getOrNull(it) } ?: "لم يُجب الطالب"
            val correctText = question.options.getOrNull(question.correctOptionIndex).orEmpty()
            val prompt = """
                أنت المعلم الذكي «${tutorPersona.nameAr}» (${tutorPersona.taglineAr}).
                الطالب في صف: $gradeYear.
                السؤال: ${question.questionText}
                إجابة الطالب: $chosenText
                الإجابة الصحيحة: $correctText
                فكرة الأستاذ: ${question.teacherTrickNote}

                اشرح للطالب بلطف ووضوح في 4 إلى 6 أسطر منظمة:
                1) لماذا وقع في هذا الخطأ أو الفخ؟
                2) كيف يحل سؤالاً مشابهاً في الامتحان الحقيقي في ثوانٍ؟
                3) نصيحة ذهبية صغيرة لتثبيت المعلومة.
            """.trimIndent()

            val response = withTimeout(45_000L) {
                coachModel.generateContent(prompt)
            }
            val text = response.text?.trim().orEmpty()
            if (text.isBlank()) {
                Result.failure(IllegalStateException("تعذر توليد الشرح الإضافي حالياً"))
            } else {
                Result.success(text)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "explainMistakeWithTutor failed", e)
            Result.failure(e)
        }
    }

    private fun parseExamJson(
        rawJson: String,
        subject: String,
        gradeYear: String,
        targetScorePercent: Int
    ): GeneratedExamPaper {
        val cleaned = rawJson
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
        val obj = JSONObject(cleaned)
        val examTitle = obj.optString("examTitle").ifBlank { "امتحان $subject — $gradeYear" }
        val teacherSummary = obj.optString("teacherStyleSummary").ifBlank { "محاكاة مخصصة لأسلوب أستاذك" }
        val durationMinutes = obj.optInt("durationMinutes", 15).coerceIn(5, 60)
        val questionsJson = obj.optJSONArray("questions")
        val parsedQuestions = mutableListOf<GeneratedExamQuestion>()

        if (questionsJson != null) {
            for (i in 0 until questionsJson.length()) {
                val qObj = questionsJson.optJSONObject(i) ?: continue
                val qText = qObj.optString("questionText").trim()
                val optArr = qObj.optJSONArray("options")
                val options = mutableListOf<String>()
                if (optArr != null) {
                    for (j in 0 until optArr.length()) {
                        val optStr = optArr.optString(j).trim()
                        if (optStr.isNotBlank()) options.add(optStr)
                    }
                }
                if (qText.isNotBlank() && options.size >= 2) {
                    val correctIdx = qObj.optInt("correctOptionIndex", 0).coerceIn(0, options.lastIndex)
                    parsedQuestions.add(
                        GeneratedExamQuestion(
                            id = i + 1,
                            questionText = qText,
                            options = options,
                            correctOptionIndex = correctIdx,
                            topicTag = qObj.optString("topicTag").ifBlank { subject },
                            teacherTrickNote = qObj.optString("teacherTrickNote").ifBlank { "سؤال فهم وتطبيق" },
                            stepByStepExplanation = qObj.optString("stepByStepExplanation").ifBlank { "راجع القاعدة الأساسية لهذا الدرس." }
                        )
                    )
                }
            }
        }

        return GeneratedExamPaper(
            examTitle = examTitle,
            subject = subject,
            gradeYear = gradeYear,
            targetScorePercent = targetScorePercent,
            teacherStyleSummary = teacherSummary,
            durationMinutes = durationMinutes,
            questions = parsedQuestions
        )
    }
}
