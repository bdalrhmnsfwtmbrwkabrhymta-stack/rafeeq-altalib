const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_student_1";
const BOB_UID = "bob_student_2";
const COHORT_ID = "eg_high_school_3_science";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function validProfilePayload(uid, now = new Date(Date.now() - 2000)) {
  return {
    userId: uid,
    displayName: "أحمد محمد",
    email: "ahmed@gmail.com",
    userRole: "STUDENT",
    studentAge: 17,
    country: "مصر",
    educationalStage: "HIGH_SCHOOL",
    gradeYear: "الصف الثالث الثانوي",
    studyTrack: "علمي علوم",
    studyGoal: "عندي امتحان قريب",
    focusSubject: "الفيزياء",
    examStressLevel: 65,
    examConcern: "الوقت ضيق جداً",
    dailyMinutes: 60,
    preferredStudySlot: "في المساء (6-9 م)",
    tutorPersona: "NEIL",
    themePreference: "DARK",
    cohortId: COHORT_ID,
    planSummary: "خطة مكثفة لمدة 60 دقيقة يومياً",
    studySubjects: ["الفيزياء", "الكيمياء", "الأحياء"],
    onboardingCompleted: true,
    createdAt: now,
    updatedAt: now,
  };
}

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules,
      host: emulatorHost,
      port: emulatorPort,
    },
  });
});

after(async () => {
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
  }
});

test("Unauthenticated users cannot read or write any collection", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).set(validProfilePayload(ALICE_UID)));
  await assertFails(unauthDb.collection("cohorts").where("visibility", "==", "PUBLIC_COHORT").get());
  await assertFails(
    unauthDb.collection("cohorts").doc(COHORT_ID).collection("messages").where("cohortId", "==", COHORT_ID).get()
  );
});

test("User profile: owner create, partial update, cross-user denial, ghost field & future timestamp rejection", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).set(validProfilePayload(ALICE_UID)));

  // Partial update allowed fields
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      dailyMinutes: 90,
      tutorPersona: "SALLY",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Cross-user read & write denied (PII isolation)
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).update({
      displayName: "Hacked",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Immutable createdAt cannot change
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Ghost / shadow field rejected
  await assertFails(
    bobDb.collection("users").doc(BOB_UID).set({
      ...validProfilePayload(BOB_UID),
      isAdmin: true,
    })
  );

  // Future timestamp tampered rejected
  await assertFails(
    bobDb.collection("users").doc(BOB_UID).set(validProfilePayload(BOB_UID, new Date(Date.now() + 60000)))
  );
});

test("Exam attempts subcollection: owner create/list/delete succeeds; cross-user denied", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("exam_attempts").doc("exam_1").set({
      userId: ALICE_UID,
      subject: "الفيزياء",
      gradeYear: "الصف الثالث الثانوي",
      targetScorePercent: 95,
      achievedScorePercent: 88,
      totalQuestions: 10,
      correctAnswers: 9,
      teacherStyleNote: "يركز على المسائل المركبة",
      aiFeedbackSummary: "أداء ممتاز مع مراجعة قانون كيرشوف",
      weakTopics: ["كيرشوف", "الحث الكهرومغناطيسي"],
      createdAt: now,
      updatedAt: now,
    })
  );

  // Unfiltered owner subcollection list succeeds
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("exam_attempts").get());
  // Cross-user list denied
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("exam_attempts").get());
  // Invalid score > 100 rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("exam_attempts").doc("exam_bad").set({
      userId: ALICE_UID,
      subject: "الفيزياء",
      gradeYear: "الصف الثالث الثانوي",
      targetScorePercent: 120,
      achievedScorePercent: 88,
      totalQuestions: 10,
      correctAnswers: 9,
      createdAt: now,
      updatedAt: now,
    })
  );
});

test("Dofaati cohort chat: join gate, messaging, emoji reactions, author-only delete, and query filter parity", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 2000);

  // 1. Alice creates the cohort room
  await assertSucceeds(
    aliceDb.collection("cohorts").doc(COHORT_ID).set({
      cohortId: COHORT_ID,
      title: "دفعة الصف الثالث الثانوي - علمي علوم",
      educationalStage: "HIGH_SCHOOL",
      gradeYear: "الصف الثالث الثانوي",
      creatorUid: ALICE_UID,
      pinnedNotice: "أهلاً بكم في شات الدفعة",
      visibility: "PUBLIC_COHORT",
      createdAt: now,
      updatedAt: now,
    })
  );

  // 2. Posting before joining fails (Parent Gate!)
  await assertFails(
    aliceDb.collection("cohorts").doc(COHORT_ID).collection("messages").doc("msg_early").set({
      cohortId: COHORT_ID,
      senderUid: ALICE_UID,
      senderName: "أحمد",
      senderInitial: "أ",
      text: "سلام عليكم",
      attachmentType: "NONE",
      reactions: {},
      createdAt: now,
      updatedAt: now,
    })
  );

  // 3. Alice & Bob join the cohort room
  await assertSucceeds(
    aliceDb.collection("cohorts").doc(COHORT_ID).collection("members").doc(ALICE_UID).set({
      userId: ALICE_UID,
      cohortId: COHORT_ID,
      displayName: "أحمد",
      gradeYear: "الصف الثالث الثانوي",
      joinedAt: now,
    })
  );
  await assertSucceeds(
    bobDb.collection("cohorts").doc(COHORT_ID).collection("members").doc(BOB_UID).set({
      userId: BOB_UID,
      cohortId: COHORT_ID,
      displayName: "سارة",
      gradeYear: "الصف الثالث الثانوي",
      joinedAt: now,
    })
  );

  // 4. Alice sends a message (with optional reply & attachment omitted cleanly)
  await assertSucceeds(
    aliceDb.collection("cohorts").doc(COHORT_ID).collection("messages").doc("msg_1").set({
      cohortId: COHORT_ID,
      senderUid: ALICE_UID,
      senderName: "أحمد",
      senderInitial: "أ",
      text: "يا شباب حد حل مسألة كيرشوف رقم 5؟",
      attachmentType: "NONE",
      reactions: {},
      createdAt: now,
      updatedAt: now,
    })
  );

  // 5. Bob queries cohort messages with aligned filter (succeeds); unfiltered query fails
  await assertSucceeds(
    bobDb.collection("cohorts").doc(COHORT_ID).collection("messages").where("cohortId", "==", COHORT_ID).get()
  );
  await assertFails(
    bobDb.collection("cohorts").doc(COHORT_ID).collection("messages").get()
  );

  // 6. Bob adds an emoji reaction (allowed via Action 2), but CANNOT edit Alice's text or delete Alice's message!
  await assertSucceeds(
    bobDb.collection("cohorts").doc(COHORT_ID).collection("messages").doc("msg_1").update({
      reactions: { "👍": 1, "🔥": 1 },
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(
    bobDb.collection("cohorts").doc(COHORT_ID).collection("messages").doc("msg_1").update({
      text: "تم التعديل من بوب",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(
    bobDb.collection("cohorts").doc(COHORT_ID).collection("messages").doc("msg_1").delete()
  );

  // 7. Alice deletes her own message (succeeds)
  await assertSucceeds(
    aliceDb.collection("cohorts").doc(COHORT_ID).collection("messages").doc("msg_1").delete()
  );
});
