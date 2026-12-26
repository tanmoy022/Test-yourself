const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");
const {
  initializeTestEnvironment,
  assertSucceeds,
  assertFails,
} = require("@firebase/rules-unit-testing");

const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const RULES_PATH = "./firestore.rules";
const ADMIN_SEED_ID = "a".repeat(64);

let testEnv;

function sampleSharedQuestion(hash = ADMIN_SEED_ID, overrides = {}) {
  const now = new Date(Date.now() - 1000);
  return {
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
    examCycle: "2024-25",
    admissionYear: "2024",
    originalNumber: 12,
    questionType: "MCQ",
    origin: "AUTHENTIC_PAST",
    verificationStatus: "VERIFIED",
    reviewStatus: "APPROVED",
    sourceName: "Official Admission Booklet",
    sourceUrl: "https://admission.cu.ac.bd",
    sourceYear: "2024",
    verificationNote: "Verified against official booklet.",
    publishedAt: now,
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

test("unauthenticated users can read and list sharedQuestions without signing in", async () => {
  // Seed as administrator (security rules disabled)
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().doc(`sharedQuestions/${ADMIN_SEED_ID}`).set(sampleSharedQuestion());
  });

  const publicDb = testEnv.unauthenticatedContext().firestore();
  const docSnap = await assertSucceeds(publicDb.doc(`sharedQuestions/${ADMIN_SEED_ID}`).get());
  if (!docSnap.exists) {
    throw new Error("Expected seeded shared question to be readable without auth");
  }
  const listSnap = await assertSucceeds(publicDb.collection("sharedQuestions").get());
  if (listSnap.size !== 1) {
    throw new Error(`Expected 1 shared question, got ${listSnap.size}`);
  }
});

test("all client writes (create, update, delete) to sharedQuestions are denied", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().doc(`sharedQuestions/${ADMIN_SEED_ID}`).set(sampleSharedQuestion());
  });

  const publicDb = testEnv.unauthenticatedContext().firestore();
  const authedDb = testEnv.authenticatedContext("some_regular_user").firestore();

  const newId = "b".repeat(64);
  await assertFails(publicDb.doc(`sharedQuestions/${newId}`).set(sampleSharedQuestion(newId)));
  await assertFails(publicDb.doc(`sharedQuestions/${ADMIN_SEED_ID}`).update({ questionText: "Tampered" }));
  await assertFails(publicDb.doc(`sharedQuestions/${ADMIN_SEED_ID}`).delete());

  // Even an authenticated regular client cannot modify sharedQuestions
  await assertFails(authedDb.doc(`sharedQuestions/${newId}`).set(sampleSharedQuestion(newId)));
  await assertFails(authedDb.doc(`sharedQuestions/${ADMIN_SEED_ID}`).update({ verificationStatus: "VERIFIED" }));
  await assertFails(authedDb.doc(`sharedQuestions/${ADMIN_SEED_ID}`).delete());
});

test("personal user data collections and arbitrary paths are completely blocked", async () => {
  const publicDb = testEnv.unauthenticatedContext().firestore();
  const authedDb = testEnv.authenticatedContext("alice").firestore();

  await assertFails(publicDb.doc("users/alice").get());
  await assertFails(publicDb.doc("users/alice").set({ themeMode: "black_white" }));
  await assertFails(authedDb.doc("users/alice").get());
  await assertFails(authedDb.doc("users/alice").set({ themeMode: "black_white" }));
  await assertFails(authedDb.collection("users/alice/questions").get());
  await assertFails(authedDb.collection("users/alice/testAttempts").get());
  await assertFails(publicDb.collection("otherCollection").get());
  await assertFails(authedDb.doc("otherCollection/doc1").set({ hello: "world" }));
});
