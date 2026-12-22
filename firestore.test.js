const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const DATABASE_ID = "ai-studio-android-subspark-c084316e-fff8-497f-b129-212c095d3d98";
const ALICE_UID = "alice_123";
const BOB_UID = "bob_456";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function validStyle() {
  return {
    templateId: "viral_reels",
    fontId: "anton",
    fontSizeSp: 28,
    textColorArgb: 0xffffffff,
    highlightColorArgb: 0xfffacc15,
    highlightBoxColorArgb: 0x00000000,
    backgroundColorArgb: 0x00000000,
    outlineColorArgb: 0xff000000,
    outlineEnabled: true,
    outlineWidthPx: 7,
    shadowEnabled: true,
    bold: true,
    italic: false,
    uppercase: true,
    position: "CENTER",
    wordByWordHighlight: true,
    animation: "POP",
  };
}

function validProjectPayload(uid, overrides = {}) {
  const now = new Date(Date.now() - 2000);
  return {
    userId: uid,
    title: "My Hinglish Reel",
    durationMs: 15200,
    width: 1080,
    height: 1920,
    rotationDegrees: 0,
    language: "HINGLISH",
    segmentCount: 1,
    captions: [
      {
        startMs: 0,
        endMs: 1800,
        text: "Aaj hum dekhenge ek trick",
        words: [
          { text: "Aaj", startMs: 0, endMs: 400 },
          { text: "hum", startMs: 400, endMs: 750 },
        ],
      },
    ],
    style: validStyle(),
    localVideoUri: "file:///cache/video_1.mp4",
    createdAt: now,
    updatedAt: now,
    ...overrides,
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

test("Unauthenticated users cannot read or write preferences or projects", async () => {
  const db = testEnv.unauthenticatedContext().firestore(DATABASE_ID);
  await assertFails(db.collection("users").doc(ALICE_UID).get());
  await assertFails(db.collection("users").doc(ALICE_UID).collection("projects").get());
  await assertFails(
    db
      .collection("users")
      .doc(ALICE_UID)
      .collection("projects")
      .doc("proj_1")
      .set(validProjectPayload(ALICE_UID))
  );
});

test("Owner can create, list, update, and delete caption projects", async () => {
  const db = testEnv.authenticatedContext(ALICE_UID).firestore(DATABASE_ID);
  const projRef = db.collection("users").doc(ALICE_UID).collection("projects").doc("proj_1");

  await assertSucceeds(projRef.set(validProjectPayload(ALICE_UID)));
  await assertSucceeds(projRef.get());
  await assertSucceeds(
    db
      .collection("users")
      .doc(ALICE_UID)
      .collection("projects")
      .orderBy("updatedAt", "desc")
      .get()
  );

  await assertSucceeds(
    projRef.update({
      title: "Updated Reel Title",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  await assertSucceeds(projRef.delete());
});

test("Cross-user access to projects and preferences is strictly denied", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const adminDb = ctx.firestore(DATABASE_ID);
    await adminDb
      .collection("users")
      .doc(BOB_UID)
      .collection("projects")
      .doc("bob_proj")
      .set(validProjectPayload(BOB_UID));
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore(DATABASE_ID);
  const bobProjRef = aliceDb.collection("users").doc(BOB_UID).collection("projects").doc("bob_proj");

  await assertFails(bobProjRef.get());
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("projects").get());
  await assertFails(bobProjRef.update({ title: "Hijacked", updatedAt: new Date(Date.now() - 500) }));
  await assertFails(bobProjRef.delete());
});

test("Invalid payloads, ghost fields, future timestamps, and immutable field edits fail", async () => {
  const db = testEnv.authenticatedContext(ALICE_UID).firestore(DATABASE_ID);
  const projects = db.collection("users").doc(ALICE_UID).collection("projects");

  // Extra @DocumentId 'id' ghost field must fail
  await assertFails(
    projects.doc("proj_ghost").set(validProjectPayload(ALICE_UID, { id: "proj_ghost" }))
  );

  // Spoofed userId must fail
  await assertFails(
    projects.doc("proj_spoof").set(validProjectPayload(BOB_UID))
  );

  // Future timestamp must fail
  await assertFails(
    projects.doc("proj_future").set(
      validProjectPayload(ALICE_UID, { updatedAt: new Date(Date.now() + 60000) })
    )
  );

  // Invalid language enum must fail
  await assertFails(
    projects.doc("proj_lang").set(validProjectPayload(ALICE_UID, { language: "SPANISH" }))
  );

  // Valid create, then immutable createdAt mutation must fail
  const validRef = projects.doc("proj_immutable");
  await assertSucceeds(validRef.set(validProjectPayload(ALICE_UID)));
  await assertFails(
    validRef.update({
      createdAt: new Date(Date.now() - 100),
      updatedAt: new Date(Date.now() - 100),
    })
  );
  await assertFails(
    validRef.update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 100),
    })
  );
});

test("UserPreferences CRUD enforces owner isolation and schema bounds", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore(DATABASE_ID);
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore(DATABASE_ID);
  const now = new Date(Date.now() - 1000);
  const prefRef = aliceDb.collection("users").doc(ALICE_UID);

  await assertSucceeds(
    prefRef.set({
      userId: ALICE_UID,
      displayName: "Alice",
      preferredLanguage: "HINGLISH",
      defaultTemplateId: "viral_reels",
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    prefRef.update({
      preferredLanguage: "HINDI",
      updatedAt: new Date(Date.now() - 200),
    })
  );

  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(aliceDb.collection("users").get()); // list forbidden
});
