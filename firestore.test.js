const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_creator_123";
const BOB_UID = "bob_creator_456";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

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

test("Unauthenticated user cannot read or write user voices, clips, or pack reviews", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection(`users/${ALICE_UID}/voices`).get());
  await assertFails(unauthDb.collection(`users/${ALICE_UID}/clips`).get());
  await assertFails(unauthDb.collection("pack_reviews").where("visibility", "==", "public").get());
  await assertFails(
    unauthDb.collection("pack_reviews").doc("rev_unauth").set({
      userId: ALICE_UID,
      voiceId: "pack_hindi_aarav",
      authorAlias: "Anon",
      stars: 5,
      tag: "Reels Ready",
      comment: "Unauthorized",
      visibility: "public",
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Owner can create, update, list, and delete their own cloned voices; cross-user denied", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 5000);

  const voiceRef = aliceDb.collection(`users/${ALICE_UID}/voices`).doc("clone_punjabi_1");
  await assertSucceeds(
    voiceRef.set({
      userId: ALICE_UID,
      name: "Simran Clone",
      regionLabel: "Punjabi",
      languageTag: "pa-IN",
      accentStyle: "Malwa Punjabi",
      description: "Custom creator voice",
      category: "CLONED",
      engineType: "GEMINI_HYBRID",
      geminiVoiceName: "Kore",
      stylePrompt: "Warm Punjabi vlog cadence",
      pitch: 1.05,
      speed: 1.02,
      downloadState: "DOWNLOADED",
      userRating: 5,
      topTags: "Patiala,Vlog",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Partial update allowed for owner
  await assertSucceeds(
    voiceRef.update({
      downloadState: "DOWNLOADED",
      userRating: 4,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject immutable createdAt tamper or ghost field
  await assertFails(
    voiceRef.update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    aliceDb.collection(`users/${ALICE_UID}/voices`).doc("clone_ghost").set({
      id: "clone_ghost",
      userId: ALICE_UID,
      name: "Ghost",
      regionLabel: "Hindi",
      languageTag: "hi-IN",
      category: "CLONED",
      engineType: "GEMINI_HYBRID",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Owner list succeeds; Bob cannot read or write Alice's voices
  await assertSucceeds(aliceDb.collection(`users/${ALICE_UID}/voices`).get());
  await assertFails(bobDb.collection(`users/${ALICE_UID}/voices`).get());
  await assertFails(bobDb.collection(`users/${ALICE_UID}/voices`).doc("clone_punjabi_1").get());
  await assertFails(bobDb.collection(`users/${ALICE_UID}/voices`).doc("clone_punjabi_1").delete());
});

test("Owner can create and list generated clip metadata; cross-user denied", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 3000);

  await assertSucceeds(
    aliceDb.collection(`users/${ALICE_UID}/clips`).doc("clip_hindi_1").set({
      userId: ALICE_UID,
      voiceId: "pack_hindi_aarav",
      voiceName: "Aarav • Delhi Creator",
      languageTag: "hi-IN",
      scriptText: "Namaste dosto, swagat hai aapka!",
      vibe: "Creator Hype",
      engineLabel: "Gemini Flash TTS (Free)",
      durationMs: 4200,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(aliceDb.collection(`users/${ALICE_UID}/clips`).get());
  await assertFails(bobDb.collection(`users/${ALICE_UID}/clips`).get());
});

test("Signed-in creators can query public pack_reviews and manage only their own reviews", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 4000);

  const revRef = aliceDb.collection("pack_reviews").doc("rev_alice_1");
  await assertSucceeds(
    revRef.set({
      userId: ALICE_UID,
      voiceId: "pack_bhojpuri_ravi",
      authorAlias: "AliceCreates",
      stars: 5,
      tag: "Desi Swag",
      comment: "Authentic Banarasi Bhojpuri timing!",
      visibility: "public",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Valid filtered query succeeds; unfiltered list fails
  await assertSucceeds(bobDb.collection("pack_reviews").where("visibility", "==", "public").get());
  await assertFails(bobDb.collection("pack_reviews").get());

  // Bob cannot modify or delete Alice's review
  await assertFails(
    bobDb.collection("pack_reviews").doc("rev_alice_1").update({
      stars: 1,
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(bobDb.collection("pack_reviews").doc("rev_alice_1").delete());

  // Reject out-of-bounds star rating & future timestamp
  await assertFails(
    bobDb.collection("pack_reviews").doc("rev_bob_bad").set({
      userId: BOB_UID,
      voiceId: "pack_marathi_kalyani",
      authorAlias: "Bob",
      stars: 6,
      tag: "Clear",
      comment: "Invalid star count",
      visibility: "public",
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertFails(
    bobDb.collection("pack_reviews").doc("rev_bob_future").set({
      userId: BOB_UID,
      voiceId: "pack_marathi_kalyani",
      authorAlias: "Bob",
      stars: 5,
      tag: "Clear",
      comment: "Future timestamp",
      visibility: "public",
      createdAt: new Date(Date.now() + 60000),
      updatedAt: new Date(Date.now() + 60000),
    })
  );
});
