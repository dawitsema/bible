const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_user_123";
const BOB_UID = "bob_user_456";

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

test("Unauthenticated users cannot read or write ai_usage or any user data", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const past = new Date(Date.now() - 1000);

  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("ai_usage").doc("2026-12-16").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("ai_usage").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("ai_usage").doc("2026-12-16").set({
      messageCount: 1,
      updatedAt: past,
    })
  );
});

test("Privacy guard: Firestore denies profiles, saved verses, highlights, reading plans, completions, and extra fields", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const past = new Date(Date.now() - 1000);

  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).set({
      email: "alice@example.com",
      updatedAt: past,
    })
  );
  await assertFails(aliceDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("bookmarks").doc("bsb_JHN_3_16").set({
      text: "For God so loved the world...",
      updatedAt: past,
    })
  );
  await assertFails(aliceDb.collection("users").doc(ALICE_UID).collection("highlights").get());
  await assertFails(aliceDb.collection("users").doc(ALICE_UID).collection("reading_plans").get());
  await assertFails(aliceDb.collection("users").doc(ALICE_UID).collection("completions").get());

  // Rejects extra/redundant fields inside ai_usage
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("ai_usage").doc("2026-12-16").set({
      logicalDate: "2026-12-16",
      messageCount: 1,
      dailyLimit: 15,
      updatedAt: past,
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("ai_usage").doc("2026-12-16").set({
      messageCount: 1,
      email: "alice@example.com",
      updatedAt: past,
    })
  );
});

test("Minimal AI usage enforces 2 fields, YYYY-MM-DD id, no listing, 15/day cap, monotonic increments, no deletion, and isolation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const past = new Date(Date.now() - 10000);

  const usageRef = aliceDb.collection("users").doc(ALICE_UID).collection("ai_usage").doc("2026-12-16");
  await assertSucceeds(
    usageRef.set({
      messageCount: 1,
      updatedAt: past,
    })
  );

  // Single-day get allowed, collection listing denied
  await assertSucceeds(usageRef.get());
  await assertFails(aliceDb.collection("users").doc(ALICE_UID).collection("ai_usage").get());

  // Non-date document ID denied
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("ai_usage").doc("bad_id").set({
      messageCount: 1,
      updatedAt: past,
    })
  );

  // Monotonic increment up to 15 succeeds
  await assertSucceeds(
    usageRef.update({
      messageCount: 15,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Rejects exceeding 15 messages/day
  await assertFails(
    usageRef.update({
      messageCount: 16,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Rejects rolling back or resetting messageCount
  await assertFails(
    usageRef.update({
      messageCount: 14,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Rejects deleting usage document to reset quota
  await assertFails(usageRef.delete());

  // Cross-user isolation
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("ai_usage").doc("2026-12-16").get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("ai_usage").doc("2026-12-16").update({
      messageCount: 15,
      updatedAt: new Date(Date.now() - 500),
    })
  );
});
