const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_123";
const BOB_UID = "bob_456";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function validWorldPayload(uid, now = new Date(Date.now() - 5000)) {
  return {
    userId: uid,
    title: "The Lanterns of Oakhaven",
    sourceName: "oakhaven.pdf",
    sourceType: "PDF",
    sourceExcerpt: "Once the watchtowers kept amber light...",
    mainPlotBasis: "A failing lighthouse covenant threatens the valley's trade.",
    settingAndPlace: "Misty timber valleys and slate-roofed watchtowers.",
    timeAndEra: "Late autumn of the Third Guild Era.",
    folkloreVoice: "Fireside Fairy Tale",
    themes: ["Duty", "Memory", "Light"],
    characters: [
      {
        name: "Mara",
        archetype: "Lantern-Keeper",
        roleInMainPlot: "Guards the eastern wick",
        folkloreTrait: "Speaks to moths",
        originHook: "The night the oil froze",
      },
    ],
    taleCount: 0,
    createdAt: now,
    updatedAt: now,
  };
}

function validTalePayload(uid, worldId, now = new Date(Date.now() - 2000)) {
  return {
    userId: uid,
    worldId: worldId,
    title: "Mara and the Moth That Remembered Summer",
    epigraph: "Before the frost locks the shutter, listen to small wings.",
    storyBody: "Long ago in Oakhaven, Mara trimmed the brass wick...",
    moralProverb: "Even a tiny spark remembers the sun.",
    traditionStyle: "Fireside Fairy Tale",
    featuredCharacters: ["Mara"],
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

test("Unauthenticated user cannot read or write worlds or tales", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("worlds").get()
  );
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("worlds")
      .doc("world_1")
      .set(validWorldPayload(ALICE_UID))
  );
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("worlds")
      .doc("world_1")
      .collection("tales")
      .doc("tale_1")
      .set(validTalePayload(ALICE_UID, "world_1"))
  );
});

test("Authenticated owner can create, list, update, and delete worlds and tales", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const worldRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("worlds")
    .doc("world_1");

  await assertSucceeds(worldRef.set(validWorldPayload(ALICE_UID)));
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("worlds").get()
  );

  const taleRef = worldRef.collection("tales").doc("tale_1");
  await assertSucceeds(taleRef.set(validTalePayload(ALICE_UID, "world_1")));
  await assertSucceeds(worldRef.collection("tales").get());

  // Partial update on taleCount succeeds
  await assertSucceeds(
    worldRef.update({
      taleCount: 1,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Clean deletes succeed
  await assertSucceeds(taleRef.delete());
  await assertSucceeds(worldRef.delete());
});

test("Cross-user isolation blocks Bob from reading or writing Alice's worlds and tales", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db
      .collection("users")
      .doc(ALICE_UID)
      .collection("worlds")
      .doc("world_1")
      .set(validWorldPayload(ALICE_UID));
    await db
      .collection("users")
      .doc(ALICE_UID)
      .collection("worlds")
      .doc("world_1")
      .collection("tales")
      .doc("tale_1")
      .set(validTalePayload(ALICE_UID, "world_1"));
  });

  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("worlds").get()
  );
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("worlds")
      .doc("world_1")
      .get()
  );
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("worlds")
      .doc("world_1")
      .collection("tales")
      .get()
  );
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("worlds")
      .doc("world_1")
      .update({ taleCount: 99, updatedAt: new Date(Date.now() - 500) })
  );
});

test("Schema validation rejects @DocumentId field, future timestamps, orphaned tales, and shadow keys", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const worlds = aliceDb.collection("users").doc(ALICE_UID).collection("worlds");

  // Reject extra `id` field
  const badIdPayload = { ...validWorldPayload(ALICE_UID), id: "world_bad" };
  await assertFails(worlds.doc("world_bad").set(badIdPayload));

  // Reject future timestamp
  const futurePayload = validWorldPayload(
    ALICE_UID,
    new Date(Date.now() + 60000)
  );
  await assertFails(worlds.doc("world_future").set(futurePayload));

  // Reject shadow field
  const shadowPayload = {
    ...validWorldPayload(ALICE_UID),
    isAdmin: true,
  };
  await assertFails(worlds.doc("world_shadow").set(shadowPayload));

  // Reject orphaned tale when parent world does not exist
  await assertFails(
    worlds
      .doc("missing_world")
      .collection("tales")
      .doc("tale_orphan")
      .set(validTalePayload(ALICE_UID, "missing_world"))
  );
});
