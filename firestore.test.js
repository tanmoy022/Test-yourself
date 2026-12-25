const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");
const {
  initializeTestEnvironment,
  assertSucceeds,
  assertFails,
} = require("@firebase/rules-unit-testing");
const { deleteField } = require(
  require.resolve("firebase/firestore", {
    paths: [require.resolve("@firebase/rules-unit-testing")],
  })
);

const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const RULES_PATH = "./firestore.rules";
const ALICE = "user_alice_123";
const BOB = "user_bob_456";
const HASH_A = "a".repeat(64);
const HASH_B = "b".repeat(64);
const HASH_C = "c".repeat(64);

let testEnv;

function nowTs() {
  return new Date(Date.now() - 1000);
}

function validSettings(userId, overrides = {}) {
  const now = nowTs();
  return {
    userId,
    displayName: "Alice Student",
    themeMode: "black_lavender",
    syncLauncherIcon: true,
    lastBackupAt: 0,
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
}

function validQuestion(userId, hash = HASH_A, overrides = {}) {
  const now = nowTs();
  return {
    userId,
    contentHash: hash,
    questionText: "What is the SI unit of force?",
    optionA: "Newton",
    optionB: "Joule",
    optionC: "Watt",
    optionD: "Pascal",
    correctOption: "A",
    explanation: "Force is mass times acceleration (kg*m/s^2 = Newton).",
    university: "CU",
    unit: "B Unit",
    subject: "Physics",
    topic: "Mechanics",
    examCycle: "2025-26",
    questionType: "MCQ",
    origin: "AI_GENERATED",
    verificationStatus: "VERIFIED",
    reviewStatus: "APPROVED",
    sourceName: "AI from User Source",
    sourceUrl: "",
    sourceYear: "2026",
    verificationNote: "Verified against textbook excerpt.",
    handwrittenNote: "",
    bookmarked: false,
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
}

function validAttempt(userId, overrides = {}) {
  const now = nowTs();
  return {
    userId,
    title: "CU B Unit • Custom (1 Q)",
    ruleId: "cu_b_2025_26",
    university: "CU",
    unit: "B Unit",
    examCycle: "2025-26",
    sourceMode: "MIXED_LABELED",
    totalQuestions: 1,
    maxPossibleMarks: 1.0,
    obtainedMarks: 1.0,
    positiveMarks: 1.0,
    negativePenalty: 0.0,
    correctCount: 1,
    wrongCount: 0,
    unansweredCount: 0,
    accuracyPercent: 100.0,
    durationAllowedSeconds: 60,
    timeTakenSeconds: 18,
    passedOverall: true,
    marksPerCorrectUsed: 1.0,
    negativePerWrongUsed: 0.25,
    autoSubmitted: false,
    subjectBreakdown: [
      {
        subject: "Physics",
        total: 1,
        correct: 1,
        wrong: 0,
        unanswered: 0,
        obtainedMarks: 1.0,
        maxMarks: 1.0,
        accuracyPercent: 100.0,
      },
    ],
    topicBreakdown: [
      {
        topic: "Mechanics",
        total: 1,
        correct: 1,
        accuracyPercent: 100.0,
      },
    ],
    questionSnapshots: [
      {
        questionText: "What is the SI unit of force?",
        optionA: "Newton",
        optionB: "Joule",
        optionC: "Watt",
        optionD: "Pascal",
        correctOption: "A",
        selectedOption: "A",
        explanation: "Newton is the SI unit.",
        subject: "Physics",
        origin: "AI_GENERATED",
      },
    ],
    submittedAtMs: Date.now(),
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
}

before(async () => {
  const [host, portStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      host,
      port: Number(portStr),
      rules: fs.readFileSync(RULES_PATH, "utf8"),
    },
  });
});

after(async () => {
  if (testEnv) await testEnv.cleanup();
});

beforeEach(async () => {
  await testEnv.clearFirestore();
});

test("unauthenticated access is denied across all paths", async () => {
  const db = testEnv.unauthenticatedContext().firestore();
  await assertFails(db.doc(`users/${ALICE}`).get());
  await assertFails(db.doc(`users/${ALICE}`).set(validSettings(ALICE)));
  await assertFails(db.collection(`users/${ALICE}/questions`).get());
  await assertFails(db.doc(`users/${ALICE}/questions/${HASH_A}`).set(validQuestion(ALICE)));
  await assertFails(db.collection(`users/${ALICE}/testAttempts`).get());
});

test("owner can CRUD user profile settings; cross-user and list denied", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE).firestore();
  const bobDb = testEnv.authenticatedContext(BOB).firestore();

  await assertSucceeds(aliceDb.doc(`users/${ALICE}`).set(validSettings(ALICE)));
  await assertSucceeds(aliceDb.doc(`users/${ALICE}`).get());
  await assertFails(aliceDb.collection("users").get());
  await assertFails(bobDb.doc(`users/${ALICE}`).get());
  await assertFails(bobDb.doc(`users/${ALICE}`).update({ themeMode: "black_white", updatedAt: nowTs() }));

  await assertSucceeds(
    aliceDb.doc(`users/${ALICE}`).update({
      themeMode: "dark_baby_pink",
      syncLauncherIcon: false,
      updatedAt: nowTs(),
    })
  );

  // Reject invalid theme value & immutable userId mutation
  await assertFails(aliceDb.doc(`users/${ALICE}`).update({ themeMode: "neon_green", updatedAt: nowTs() }));
  await assertFails(aliceDb.doc(`users/${ALICE}`).update({ userId: BOB, updatedAt: nowTs() }));
  await assertFails(aliceDb.doc(`users/${ALICE}`).update({ createdAt: new Date(0), updatedAt: nowTs() }));

  // Reject extra 'id' field on create
  await assertFails(bobDb.doc(`users/${BOB}`).set({ ...validSettings(BOB), id: BOB }));

  await assertSucceeds(aliceDb.doc(`users/${ALICE}`).delete());
});

test("owner can CRUD approved AI & authentic past questions and toggle bookmarks", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE).firestore();
  const bobDb = testEnv.authenticatedContext(BOB).firestore();

  // Create AI-generated question
  await assertSucceeds(aliceDb.doc(`users/${ALICE}/questions/${HASH_A}`).set(validQuestion(ALICE, HASH_A)));

  // Create authentic past-year question with optional originalNumber
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE}/questions/${HASH_B}`).set(
      validQuestion(ALICE, HASH_B, {
        origin: "AUTHENTIC_PAST",
        originalNumber: 12,
        sourceName: "CU Official Booklet",
      })
    )
  );

  // List works even for empty subcollection (Bob) and non-empty (Alice)
  await assertSucceeds(aliceDb.collection(`users/${ALICE}/questions`).get());
  await assertSucceeds(bobDb.collection(`users/${BOB}/questions`).get());

  // Cross-user isolation
  await assertFails(bobDb.doc(`users/${ALICE}/questions/${HASH_A}`).get());
  await assertFails(bobDb.collection(`users/${ALICE}/questions`).get());
  await assertFails(bobDb.doc(`users/${ALICE}/questions/${HASH_A}`).update({ bookmarked: true, updatedAt: nowTs() }));
  await assertFails(bobDb.doc(`users/${ALICE}/questions/${HASH_A}`).delete());

  // Toggle bookmark (partial update)
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE}/questions/${HASH_A}`).update({
      bookmarked: true,
      updatedAt: nowTs(),
    })
  );

  // Full editable field update
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE}/questions/${HASH_A}`).update({
      questionText: "Updated SI unit of force?",
      correctOption: "A",
      updatedAt: nowTs(),
    })
  );

  // Validation guards
  await assertFails(aliceDb.doc(`users/${ALICE}/questions/${HASH_A}`).update({ correctOption: "Z", updatedAt: nowTs() }));
  await assertFails(aliceDb.doc(`users/${ALICE}/questions/${HASH_A}`).update({ contentHash: "f".repeat(64), updatedAt: nowTs() }));
  await assertFails(aliceDb.doc(`users/${ALICE}/questions/${"c".repeat(64)}`).set({ ...validQuestion(ALICE, "c".repeat(64)), id: "bad" }));
  await assertFails(aliceDb.doc(`users/${ALICE}/questions/${"d".repeat(64)}`).set(validQuestion(ALICE, "mismatch_hash_value_123")));

  // Reject future timestamp
  const future = new Date(Date.now() + 60 * 60 * 1000);
  await assertFails(aliceDb.doc(`users/${ALICE}/questions/${"e".repeat(64)}`).set(validQuestion(ALICE, "e".repeat(64), { createdAt: future, updatedAt: future })));

  // Clearing optional originalNumber via FieldValue.delete() must succeed and remove field
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE}/questions/${HASH_B}`).update({
      originalNumber: deleteField(),
      updatedAt: nowTs(),
    })
  );
  const clearedSnap = await aliceDb.doc(`users/${ALICE}/questions/${HASH_B}`).get();
  if ("originalNumber" in (clearedSnap.data() || {})) {
    throw new Error("Expected originalNumber to be removed after deleteField()");
  }

  // Atomic batch replacement when contentHash changes (set new doc + delete old doc)
  const batch = aliceDb.batch();
  batch.set(
    aliceDb.doc(`users/${ALICE}/questions/${HASH_C}`),
    validQuestion(ALICE, HASH_C, { questionText: "Atomic hash replaced question?" })
  );
  batch.delete(aliceDb.doc(`users/${ALICE}/questions/${HASH_B}`));
  await assertSucceeds(batch.commit());
  const oldAfterBatch = await aliceDb.doc(`users/${ALICE}/questions/${HASH_B}`).get();
  const newAfterBatch = await aliceDb.doc(`users/${ALICE}/questions/${HASH_C}`).get();
  if (oldAfterBatch.exists || !newAfterBatch.exists) {
    throw new Error("Atomic batch replacement did not swap docs cleanly");
  }

  // Cross-user atomic batch must fail
  const badBatch = bobDb.batch();
  badBatch.set(bobDb.doc(`users/${ALICE}/questions/${"f".repeat(64)}`), validQuestion(ALICE, "f".repeat(64)));
  badBatch.delete(bobDb.doc(`users/${ALICE}/questions/${HASH_C}`));
  await assertFails(badBatch.commit());

  // Delete question
  await assertSucceeds(aliceDb.doc(`users/${ALICE}/questions/${HASH_A}`).delete());
});

test("owner can CRUD mock test attempts & results; cross-user and invalid scores denied", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE).firestore();
  const bobDb = testEnv.authenticatedContext(BOB).firestore();
  const attemptId = "att_1760000000000_cu_b_2025_26";

  await assertSucceeds(aliceDb.doc(`users/${ALICE}/testAttempts/${attemptId}`).set(validAttempt(ALICE)));
  await assertSucceeds(aliceDb.collection(`users/${ALICE}/testAttempts`).get());
  await assertFails(bobDb.doc(`users/${ALICE}/testAttempts/${attemptId}`).get());
  await assertFails(bobDb.doc(`users/${ALICE}/testAttempts/${attemptId}`).delete());

  // Title rename allowed; score tampering rejected
  await assertSucceeds(aliceDb.doc(`users/${ALICE}/testAttempts/${attemptId}`).update({ title: "CU B Unit Retry", updatedAt: nowTs() }));
  await assertFails(aliceDb.doc(`users/${ALICE}/testAttempts/${attemptId}`).update({ obtainedMarks: 99, updatedAt: nowTs() }));
  await assertFails(aliceDb.doc(`users/${ALICE}/testAttempts/att_bad`).set(validAttempt(ALICE, { accuracyPercent: 150 })));

  await assertSucceeds(aliceDb.doc(`users/${ALICE}/testAttempts/${attemptId}`).delete());
});
