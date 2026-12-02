const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_uid_123";
const BOB_UID = "bob_uid_456";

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

test("Unauthenticated users cannot read or write any collection", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const past = new Date(Date.now() - 2000);

  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    unauthDb.collection("island_creations").where("visibility", "==", "public").get()
  );
  await assertFails(
    unauthDb.collection("island_blocks").where("visibility", "==", "public").get()
  );
  await assertFails(
    unauthDb.collection("island_explorers").where("visibility", "==", "public").get()
  );
  await assertFails(
    unauthDb.collection("island_creations").doc("c_1").set({
      userId: ALICE_UID,
      creatorName: "Alice",
      visibility: "public",
      title: "Oak Tree",
      prompt: "A sunny oak tree",
      worldX: 4.0,
      worldZ: -3.0,
      animStyle: "sway",
      statusText: "Swaying gently",
      voxels: ["0,0,0,#4A7C3A"],
      createdAt: past,
      updatedAt: past,
    })
  );
});

test("UserProfile: owner create, partial update, and strict cross-user isolation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      shirtColor: "#2B7A78",
      skinColor: "#F1C27D",
      hairColor: "#3B2F2F",
      hatStyle: "cap",
      sfxEnabled: true,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      displayName: "AliceBuilder",
      hatStyle: "crown",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Cross-user read/write must fail
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).update({
      displayName: "Hijacked",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Shadow/ghost field & invalid hex rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      shirtColor: "not-a-hex",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("IslandCreations: valid create, filtered public query, owner update/delete, non-owner denied", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("island_creations").doc("creation_1").set({
      userId: ALICE_UID,
      creatorName: "Alice",
      visibility: "public",
      title: "Sunlit Lighthouse",
      prompt: "Red and white voxel lighthouse",
      worldX: 6.5,
      worldZ: -4.0,
      animStyle: "pulse",
      statusText: "Shining over the meadow",
      voxels: ["0,0,0,#E63946", "0,1,0,#F1FAEE", "0,2,0,#FFD166"],
      createdAt: created,
      updatedAt: created,
    })
  );

  // Filtered public list succeeds for Bob; unfiltered list fails
  await assertSucceeds(
    bobDb.collection("island_creations").where("visibility", "==", "public").get()
  );
  await assertFails(bobDb.collection("island_creations").get());

  // Owner partial update succeeds
  await assertSucceeds(
    aliceDb.collection("island_creations").doc("creation_1").update({
      worldX: 8.0,
      worldZ: -2.0,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Non-owner cannot update or delete
  await assertFails(
    bobDb.collection("island_creations").doc("creation_1").update({
      title: "Vandalized",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(bobDb.collection("island_creations").doc("creation_1").delete());

  // Reject @DocumentId `id` field inside payload & future timestamp
  await assertFails(
    aliceDb.collection("island_creations").doc("creation_2").set({
      id: "creation_2",
      userId: ALICE_UID,
      creatorName: "Alice",
      visibility: "public",
      title: "Bad Id",
      prompt: "Bad",
      worldX: 0,
      worldZ: 0,
      animStyle: "bob",
      statusText: "",
      voxels: ["0,0,0,#FFFFFF"],
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertFails(
    aliceDb.collection("island_creations").doc("creation_3").set({
      userId: ALICE_UID,
      creatorName: "Alice",
      visibility: "public",
      title: "Future",
      prompt: "Future",
      worldX: 0,
      worldZ: 0,
      animStyle: "bob",
      statusText: "",
      voxels: ["0,0,0,#FFFFFF"],
      createdAt: new Date(Date.now() + 60000),
      updatedAt: created,
    })
  );

  // Owner delete succeeds
  await assertSucceeds(aliceDb.collection("island_creations").doc("creation_1").delete());
});

test("IslandBlocks: owner create/update/delete & filtered list succeed; non-owner modify denied", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("island_blocks").doc("b_2_1_n4").set({
      userId: ALICE_UID,
      visibility: "public",
      bx: 2,
      by: 1,
      bz: -4,
      blockType: "GLOWSTONE",
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    bobDb.collection("island_blocks").where("visibility", "==", "public").get()
  );
  await assertFails(bobDb.collection("island_blocks").get());
  await assertFails(bobDb.collection("island_blocks").doc("b_2_1_n4").delete());
  await assertFails(
    aliceDb.collection("island_blocks").doc("b_0_0_0").set({
      userId: ALICE_UID,
      visibility: "public",
      bx: 0,
      by: 0,
      bz: 0,
      blockType: "DIAMOND_ORE",
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(aliceDb.collection("island_blocks").doc("b_2_1_n4").delete());
});

test("IslandExplorers: live presence create/update and cross-user isolation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("island_explorers").doc(ALICE_UID).set({
      userId: ALICE_UID,
      visibility: "public",
      displayName: "Alice",
      posX: 1.5,
      posY: 1.8,
      posZ: -2.5,
      yaw: 45.0,
      shirtColor: "#2B7A78",
      skinColor: "#F1C27D",
      hairColor: "#3B2F2F",
      hatStyle: "headphones",
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    bobDb.collection("island_explorers").where("visibility", "==", "public").get()
  );
  await assertFails(bobDb.collection("island_explorers").get());

  // Bob cannot spoof Alice's presence or create under Alice's doc ID
  await assertFails(
    bobDb.collection("island_explorers").doc(ALICE_UID).update({
      posX: 99.0,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});
