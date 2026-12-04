package com.example.domain.firebase

import android.content.Context
import com.example.data.database.AppDatabase
import com.example.data.database.NoteEntity
import com.example.data.database.TaskEntity
import com.example.data.preferences.UserSettings
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

class FirestorePersistenceRepository(
    private val dbProvider: () -> FirebaseFirestore?,
    private val authProvider: () -> FirebaseAuth? = {
        try {
            Firebase.auth
        } catch (_: Throwable) {
            null
        }
    }
) {
    constructor(context: Context) : this(
        dbProvider = {
            try {
                resolveFirestoreDatabase(context.applicationContext)
            } catch (_: Throwable) {
                null
            }
        },
        authProvider = {
            try {
                val appCtx = context.applicationContext
                if (com.google.firebase.FirebaseApp.getApps(appCtx).isNotEmpty()) Firebase.auth else null
            } catch (_: Throwable) {
                null
            }
        }
    )

    constructor(db: FirebaseFirestore) : this(dbProvider = { db })

    private val firestore: FirebaseFirestore?
        get() = dbProvider()

    private val auth: FirebaseAuth?
        get() = authProvider()

    fun isConfigured(): Boolean = firestore != null

    private fun requireAuthenticatedUid(): String {
        return auth?.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("يرجى تسجيل الدخول بحساب Google أولاً قبل الوصول إلى سحابة Firestore.")
    }

    /**
     * Save or update the student's Astra-style onboarding profile under /users/{uid}.
     */
    suspend fun saveStudentOnboardingProfile(profile: StudentCloudProfile): Result<Unit> =
        withContext(Dispatchers.IO) {
            val fs = firestore ?: return@withContext Result.failure(
                IllegalStateException("خدمة Firestore غير مهيأة حالياً.")
            )
            var docPath = "users/unauthenticated"
            try {
                val uid = requireAuthenticatedUid()
                val docRef = fs.collection("users").document(uid)
                docPath = docRef.path

                val existingSnap = docRef.get().await()
                val safeSubjects = profile.studySubjects.map { it.trim() }.filter { it.isNotBlank() }.take(15)
                val safeCohortId = profile.cohortId.replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
                    .take(120)
                    .ifBlank { "eg_high_school_3" }

                if (existingSnap.exists()) {
                    val updates = mutableMapOf<String, Any?>(
                        "displayName" to profile.displayName.trim().take(80).ifBlank { "طالب متفوق" },
                        "email" to profile.email?.trim()?.take(160),
                        "userRole" to normalizeUserRole(profile.userRole),
                        "studentAge" to profile.studentAge.coerceIn(6, 60),
                        "country" to profile.country.trim().take(60).ifBlank { "مصر" },
                        "educationalStage" to normalizeStage(profile.educationalStage),
                        "gradeYear" to profile.gradeYear.trim().take(80).ifBlank { "الصف الثالث الثانوي" },
                        "studyTrack" to profile.studyTrack.trim().take(80),
                        "studyGoal" to profile.studyGoal.trim().take(120),
                        "focusSubject" to profile.focusSubject?.trim()?.take(80),
                        "examStressLevel" to profile.examStressLevel?.coerceIn(0, 100),
                        "examConcern" to profile.examConcern?.trim()?.take(160),
                        "dailyMinutes" to profile.dailyMinutes.coerceIn(15, 300),
                        "preferredStudySlot" to profile.preferredStudySlot.trim().take(60).ifBlank { "في المساء (6-9 م)" },
                        "tutorPersona" to normalizeTutorPersona(profile.tutorPersona),
                        "themePreference" to normalizeThemePref(profile.themePreference),
                        "cohortId" to safeCohortId,
                        "planSummary" to profile.planSummary?.trim()?.take(1200),
                        "studySubjects" to safeSubjects,
                        "selectedCurriculumScope" to profile.selectedCurriculumScope.trim().take(80).ifBlank { "المنهج كامل" },
                        "onboardingCompleted" to profile.onboardingCompleted,
                        "updatedAt" to FieldValue.serverTimestamp()
                    ).filterValues { it != null }
                    @Suppress("UNCHECKED_CAST")
                    docRef.update(updates as Map<String, Any>).await()
                } else {
                    val payload = mutableMapOf<String, Any?>(
                        "userId" to uid,
                        "displayName" to profile.displayName.trim().take(80).ifBlank { "طالب متفوق" },
                        "email" to profile.email?.trim()?.take(160),
                        "userRole" to normalizeUserRole(profile.userRole),
                        "studentAge" to profile.studentAge.coerceIn(6, 60),
                        "country" to profile.country.trim().take(60).ifBlank { "مصر" },
                        "educationalStage" to normalizeStage(profile.educationalStage),
                        "gradeYear" to profile.gradeYear.trim().take(80).ifBlank { "الصف الثالث الثانوي" },
                        "studyTrack" to profile.studyTrack.trim().take(80),
                        "studyGoal" to profile.studyGoal.trim().take(120),
                        "focusSubject" to profile.focusSubject?.trim()?.take(80),
                        "examStressLevel" to profile.examStressLevel?.coerceIn(0, 100),
                        "examConcern" to profile.examConcern?.trim()?.take(160),
                        "dailyMinutes" to profile.dailyMinutes.coerceIn(15, 300),
                        "preferredStudySlot" to profile.preferredStudySlot.trim().take(60).ifBlank { "في المساء (6-9 م)" },
                        "tutorPersona" to normalizeTutorPersona(profile.tutorPersona),
                        "themePreference" to normalizeThemePref(profile.themePreference),
                        "cohortId" to safeCohortId,
                        "planSummary" to profile.planSummary?.trim()?.take(1200),
                        "studySubjects" to safeSubjects,
                        "selectedCurriculumScope" to profile.selectedCurriculumScope.trim().take(80).ifBlank { "المنهج كامل" },
                        "onboardingCompleted" to profile.onboardingCompleted,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    ).filterValues { it != null }
                    @Suppress("UNCHECKED_CAST")
                    docRef.set(payload as Map<String, Any>).await()
                }
                Result.success(Unit)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                handleFirestoreError(e, OperationType.WRITE, docPath)
                Result.failure(e)
            }
        }

    /**
     * Fetch the authenticated user's profile from /users/{uid}.
     */
    suspend fun fetchStudentOnboardingProfile(): Result<StudentCloudProfile?> =
        withContext(Dispatchers.IO) {
            val fs = firestore ?: return@withContext Result.failure(
                IllegalStateException("Firestore غير مهيأ.")
            )
            var docPath = "users/unauthenticated"
            try {
                val uid = requireAuthenticatedUid()
                val docRef = fs.collection("users").document(uid)
                docPath = docRef.path
                val snap = docRef.get().await()
                val profile = if (snap.exists()) {
                    snap.toObject(
                        StudentCloudProfile::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                } else null
                Result.success(profile)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                handleFirestoreError(e, OperationType.GET, docPath)
                Result.failure(e)
            }
        }

    /**
     * Save a completed AI Exam Simulator attempt under /users/{uid}/exam_attempts/{attemptId}.
     */
    suspend fun saveExamAttempt(attempt: CloudExamAttempt): Result<String> =
        withContext(Dispatchers.IO) {
            val fs = firestore ?: return@withContext Result.failure(
                IllegalStateException("Firestore غير مهيأ.")
            )
            var docPath = "users/unauthenticated/exam_attempts"
            try {
                val uid = requireAuthenticatedUid()
                val docRef = fs.collection("users").document(uid)
                    .collection("exam_attempts").document()
                docPath = docRef.path
                val totalQ = attempt.totalQuestions.coerceIn(1, 30)
                val correctQ = attempt.correctAnswers.coerceIn(0, totalQ)
                val payload = mutableMapOf<String, Any?>(
                    "userId" to uid,
                    "subject" to attempt.subject.trim().take(80).ifBlank { "مادة دراسية" },
                    "gradeYear" to attempt.gradeYear.trim().take(80).ifBlank { "الصف الثالث الثانوي" },
                    "targetScorePercent" to attempt.targetScorePercent.coerceIn(50, 100),
                    "achievedScorePercent" to attempt.achievedScorePercent.coerceIn(0, 100),
                    "totalQuestions" to totalQ,
                    "correctAnswers" to correctQ,
                    "teacherStyleNote" to attempt.teacherStyleNote?.trim()?.take(500),
                    "aiFeedbackSummary" to attempt.aiFeedbackSummary?.trim()?.take(2000),
                    "weakTopics" to attempt.weakTopics.map { it.trim() }.filter { it.isNotBlank() }.take(10),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                @Suppress("UNCHECKED_CAST")
                docRef.set(payload as Map<String, Any>).await()
                Result.success(docRef.id)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                handleFirestoreError(e, OperationType.CREATE, docPath)
                Result.failure(e)
            }
        }

    /**
     * Observe the authenticated user's exam attempts in real time.
     */
    fun observeExamAttempts(userId: String): Flow<List<CloudExamAttempt>> = flow {
        val fs = firestore ?: throw IllegalStateException("Firestore غير مهيأ.")
        require(userId.isNotBlank()) { "userId must not be blank" }
        val path = "users/$userId/exam_attempts"
        emitAll(
            fs.collection("users").document(userId).collection("exam_attempts")
                .limit(25)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        CloudExamAttempt::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val ex = firestoreError ?: (error as? Exception)
                    if (ex != null && auth?.currentUser?.uid == userId) {
                        handleFirestoreError(ex, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    /**
     * Save or update a single task under /users/{uid}/tasks/{taskId}.
     */
    suspend fun saveTask(userId: String, task: TaskEntity): Result<Unit> =
        withContext(Dispatchers.IO) {
            val fs = firestore ?: return@withContext Result.failure(IllegalStateException("Firestore غير مهيأ."))
            val docId = "task_${task.id}"
            val path = "users/$userId/tasks/$docId"
            try {
                val uid = requireAuthenticatedUid()
                check(uid == userId) { "Refusing cross-user task write." }
                val docRef = fs.collection("users").document(uid).collection("tasks").document(docId)
                val exists = docRef.get().await().exists()
                if (exists) {
                    docRef.update(
                        mapOf(
                            "title" to task.title.trim().take(200).ifBlank { "مهمة" },
                            "description" to task.description.trim().take(1000),
                            "priority" to task.priority.trim().take(32),
                            "completed" to task.isCompleted,
                            "dueDateMillis" to task.dueDateMillis,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                } else {
                    docRef.set(
                        mapOf(
                            "userId" to uid,
                            "title" to task.title.trim().take(200).ifBlank { "مهمة" },
                            "description" to task.description.trim().take(1000),
                            "priority" to task.priority.trim().take(32),
                            "completed" to task.isCompleted,
                            "dueDateMillis" to task.dueDateMillis,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
                Result.success(Unit)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                handleFirestoreError(e, OperationType.WRITE, path)
                Result.failure(e)
            }
        }

    suspend fun deleteTask(userId: String, taskId: Long): Result<Unit> =
        withContext(Dispatchers.IO) {
            val fs = firestore ?: return@withContext Result.failure(IllegalStateException("Firestore غير مهيأ."))
            val docId = "task_$taskId"
            val path = "users/$userId/tasks/$docId"
            try {
                val uid = requireAuthenticatedUid()
                check(uid == userId) { "Refusing cross-user delete." }
                fs.collection("users").document(uid).collection("tasks").document(docId).delete().await()
                Result.success(Unit)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                handleFirestoreError(e, OperationType.DELETE, path)
                Result.failure(e)
            }
        }

    suspend fun saveNote(userId: String, note: NoteEntity): Result<Unit> =
        withContext(Dispatchers.IO) {
            val fs = firestore ?: return@withContext Result.failure(IllegalStateException("Firestore غير مهيأ."))
            val docId = "note_${note.id}"
            val path = "users/$userId/notes/$docId"
            try {
                val uid = requireAuthenticatedUid()
                check(uid == userId) { "Refusing cross-user note write." }
                val docRef = fs.collection("users").document(uid).collection("notes").document(docId)
                val exists = docRef.get().await().exists()
                if (exists) {
                    docRef.update(
                        mapOf(
                            "title" to note.title.trim().take(200).ifBlank { "ملاحظة" },
                            "content" to note.content.take(10_000),
                            "pinned" to note.isPinned,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                } else {
                    docRef.set(
                        mapOf(
                            "userId" to uid,
                            "title" to note.title.trim().take(200).ifBlank { "ملاحظة" },
                            "content" to note.content.take(10_000),
                            "pinned" to note.isPinned,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
                Result.success(Unit)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                handleFirestoreError(e, OperationType.WRITE, path)
                Result.failure(e)
            }
        }

    suspend fun deleteNote(userId: String, noteId: Long): Result<Unit> =
        withContext(Dispatchers.IO) {
            val fs = firestore ?: return@withContext Result.failure(IllegalStateException("Firestore غير مهيأ."))
            val docId = "note_$noteId"
            val path = "users/$userId/notes/$docId"
            try {
                val uid = requireAuthenticatedUid()
                check(uid == userId) { "Refusing cross-user delete." }
                fs.collection("users").document(uid).collection("notes").document(docId).delete().await()
                Result.success(Unit)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                handleFirestoreError(e, OperationType.DELETE, path)
                Result.failure(e)
            }
        }

    suspend fun syncAllLocalDataToFirestore(
        userId: String,
        db: AppDatabase,
        userSettings: UserSettings
    ): Result<FirestoreSyncResult> = withContext(Dispatchers.IO) {
        val fs = firestore ?: return@withContext Result.failure(
            IllegalStateException("خدمة Cloud Firestore غير مهيأة.")
        )
        try {
            val uid = requireAuthenticatedUid()
            check(uid == userId) { "Refusing cross-user sync." }

            saveStudentOnboardingProfile(
                StudentCloudProfile(
                    userId = uid,
                    displayName = userSettings.userName,
                    email = auth?.currentUser?.email ?: userSettings.userGmail.ifBlank { null },
                    userRole = userSettings.userRole,
                    studentAge = userSettings.studentAge,
                    country = userSettings.countryLocation,
                    educationalStage = userSettings.educationalStage,
                    gradeYear = userSettings.studentGradeYear,
                    studyTrack = userSettings.highSchoolBranch,
                    studyGoal = userSettings.studyGoal,
                    focusSubject = userSettings.focusSubject.ifBlank { null },
                    examStressLevel = userSettings.examStressLevel,
                    examConcern = userSettings.examConcern.ifBlank { null },
                    dailyMinutes = userSettings.dailyStudyMinutes,
                    preferredStudySlot = userSettings.preferredStudySlot,
                    tutorPersona = userSettings.tutorPersona,
                    themePreference = userSettings.themePreference,
                    cohortId = userSettings.cohortId,
                    planSummary = userSettings.planSummary.ifBlank { null },
                    studySubjects = userSettings.studySubjectsCsv.split(",").map { it.trim() }.filter { it.isNotBlank() },
                    onboardingCompleted = userSettings.isOnboardingCompleted
                )
            ).getOrThrow()

            val tasks = db.taskDao().getAllActiveTasksList().take(50)
            var syncedTasks = 0
            for (task in tasks) {
                if (saveTask(uid, task).isSuccess) syncedTasks++
            }

            val notes = db.noteDao().getAllNotesList().take(50)
            var syncedNotes = 0
            for (note in notes) {
                if (saveNote(uid, note).isSuccess) syncedNotes++
            }

            Result.success(
                FirestoreSyncResult(
                    success = true,
                    tasksSynced = syncedTasks,
                    notesSynced = syncedNotes,
                    timestamp = System.currentTimeMillis(),
                    message = "تمت مزامنة ملفك و $syncedTasks مهمة و $syncedNotes ملخص في سحابة Firestore بنجاح ☁️"
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "users/$userId")
            Result.failure(e)
        }
    }

    suspend fun restoreAllDataFromFirestore(
        userId: String,
        db: AppDatabase
    ): Result<FirestoreSyncResult> = withContext(Dispatchers.IO) {
        val fs = firestore ?: return@withContext Result.failure(IllegalStateException("Firestore غير مهيأ."))
        try {
            val uid = requireAuthenticatedUid()
            check(uid == userId) { "Refusing cross-user restore." }

            val taskDocs = fs.collection("users").document(uid).collection("tasks").limit(50).get().await()
            var restoredTasks = 0
            for (doc in taskDocs.documents) {
                val title = doc.getString("title") ?: continue
                val idNum = doc.id.removePrefix("task_").toLongOrNull() ?: (System.currentTimeMillis() + restoredTasks)
                db.taskDao().insertTask(
                    TaskEntity(
                        id = idNum,
                        title = title,
                        description = doc.getString("description") ?: "",
                        subjectId = null,
                        dueDateMillis = doc.getLong("dueDateMillis") ?: 0L,
                        priority = doc.getString("priority") ?: "MEDIUM",
                        isCompleted = doc.getBoolean("completed") ?: false,
                        isArchived = false,
                        tag = "سحابي",
                        isRecurring = false,
                        recurrenceFrequency = "NONE",
                        createdAtMillis = doc.getTimestamp("createdAt")?.toDate()?.time ?: System.currentTimeMillis()
                    )
                )
                restoredTasks++
            }

            val noteDocs = fs.collection("users").document(uid).collection("notes").limit(50).get().await()
            var restoredNotes = 0
            for (doc in noteDocs.documents) {
                val title = doc.getString("title") ?: continue
                val idNum = doc.id.removePrefix("note_").toLongOrNull() ?: (System.currentTimeMillis() + restoredNotes)
                db.noteDao().insertNote(
                    NoteEntity(
                        id = idNum,
                        title = title,
                        content = doc.getString("content") ?: "",
                        subjectId = null,
                        isPinned = doc.getBoolean("pinned") ?: false,
                        isChecklist = false,
                        checklistJson = "",
                        imageUri = null,
                        updatedAtMillis = doc.getTimestamp("updatedAt")?.toDate()?.time ?: System.currentTimeMillis()
                    )
                )
                restoredNotes++
            }

            Result.success(
                FirestoreSyncResult(
                    success = true,
                    tasksSynced = restoredTasks,
                    notesSynced = restoredNotes,
                    timestamp = System.currentTimeMillis(),
                    message = "تم استرجاع $restoredTasks مهمة و $restoredNotes ملخص من Cloud Firestore بنجاح 📥"
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, "users/$userId")
            Result.failure(e)
        }
    }

    fun listenToCloudTasks(
        userId: String,
        onTasksUpdated: (List<Map<String, Any>>) -> Unit
    ): ListenerRegistration? {
        val fs = firestore ?: return null
        val uid = auth?.currentUser?.uid ?: return null
        if (userId.isBlank() || uid != userId) return null
        val path = "users/$uid/tasks"
        return try {
            fs.collection("users").document(uid).collection("tasks")
                .limit(50)
                .addSnapshotListener { snapshot, error ->
                    if (error != null) {
                        handleFirestoreError(error, OperationType.LIST, path)
                        return@addSnapshotListener
                    }
                    val list = snapshot?.documents?.mapNotNull { it.data } ?: emptyList()
                    onTasksUpdated(list)
                }
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, path)
            null
        }
    }

    companion object {
        fun normalizeStage(raw: String): String {
            val u = raw.uppercase()
            return when {
                u.contains("PRIM") || raw.contains("ابتدائي") -> "PRIMARY"
                u.contains("MID") || u.contains("PREP") || raw.contains("إعدادي") || raw.contains("اعدادي") -> "MIDDLE"
                u.contains("BAC") || raw.contains("بكالوريا") -> "BACCALAUREATE"
                u.contains("UNI") || raw.contains("جامع") -> "UNIVERSITY"
                else -> "HIGH_SCHOOL"
            }
        }

        fun normalizeUserRole(raw: String): String = when (raw.uppercase()) {
            "PARENT", "TEACHER", "OTHER" -> raw.uppercase()
            else -> "STUDENT"
        }

        fun normalizeTutorPersona(raw: String): String = when (raw.uppercase()) {
            "SALLY", "BUZZ" -> raw.uppercase()
            else -> "NEIL"
        }

        fun normalizeThemePref(raw: String): String = when (raw.uppercase()) {
            "DARK", "LIGHT" -> raw.uppercase()
            else -> "SYSTEM"
        }
    }
}
