package com.example.domain.firebase

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

data class FirebaseUserProfile(
    val uid: String = "",
    val email: String? = null,
    val displayName: String? = null,
    val photoUrl: String? = null,
    val isAnonymous: Boolean = false,
    val lastLoginMillis: Long = System.currentTimeMillis()
)

data class FirestoreSyncResult(
    val success: Boolean,
    val tasksSynced: Int = 0,
    val notesSynced: Int = 0,
    val subjectsSynced: Int = 0,
    val sessionsSynced: Int = 0,
    val timestamp: Long = System.currentTimeMillis(),
    val message: String = ""
)

data class FirestoreSyncState(
    val isSyncing: Boolean = false,
    val lastSyncTime: Long = 0L,
    val lastStatusMessage: String = "",
    val tasksSyncedCount: Int = 0,
    val notesSyncedCount: Int = 0,
    val error: String? = null
)

@Keep
@IgnoreExtraProperties
data class StudentCloudProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val email: String? = null,
    val userRole: String = "STUDENT",
    val studentAge: Int = 17,
    val country: String = "مصر",
    val educationalStage: String = "HIGH_SCHOOL",
    val gradeYear: String = "الصف الثالث الثانوي",
    val studyTrack: String = "علمي علوم",
    val studyGoal: String = "أريد درجات أفضل",
    val focusSubject: String? = null,
    val examStressLevel: Int? = null,
    val examConcern: String? = null,
    val dailyMinutes: Int = 60,
    val preferredStudySlot: String = "في المساء (6-9 م)",
    val tutorPersona: String = "NEIL",
    val themePreference: String = "SYSTEM",
    val cohortId: String = "eg_high_school_3",
    val planSummary: String? = null,
    val studySubjects: List<String> = emptyList(),
    val selectedCurriculumScope: String = "المنهج كامل",
    val onboardingCompleted: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CloudExamAttempt(
    @DocumentId val id: String = "",
    val userId: String = "",
    val subject: String = "",
    val gradeYear: String = "",
    val targetScorePercent: Int = 90,
    val achievedScorePercent: Int = 0,
    val totalQuestions: Int = 5,
    val correctAnswers: Int = 0,
    val teacherStyleNote: String? = null,
    val aiFeedbackSummary: String? = null,
    val weakTopics: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CloudCohortRoom(
    @DocumentId val id: String = "",
    val cohortId: String = "",
    val title: String = "",
    val educationalStage: String = "HIGH_SCHOOL",
    val gradeYear: String = "الصف الثالث الثانوي",
    val creatorUid: String = "",
    val pinnedNotice: String? = null,
    val visibility: String = "PUBLIC_COHORT",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CloudCohortMessage(
    @DocumentId val id: String = "",
    val cohortId: String = "",
    val senderUid: String = "",
    val senderName: String = "",
    val senderInitial: String = "ط",
    val text: String = "",
    val replyToPreview: String? = null,
    val attachmentType: String = "NONE",
    val attachmentName: String? = null,
    val attachmentPreviewBase64: String? = null,
    val attachmentUrl: String? = null,
    val reactions: Map<String, Long> = emptyMap(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)
