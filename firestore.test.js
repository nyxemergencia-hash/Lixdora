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

test("Unauthenticated user cannot read or write any Lixdora user data", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("watchlist").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("history").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Guest",
      preferredAudio: "sub",
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Authenticated owner can create and update profile, watchlist, and watch history", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const past = new Date(Date.now() - 5000);
  const now = new Date(Date.now() - 1000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      preferredAudio: "sub",
      createdAt: past,
      updatedAt: past,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      preferredAudio: "lat",
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("watchlist").doc("hana-kimi").set({
      userId: ALICE_UID,
      slug: "hana-kimi",
      title: "Floreciendo para ti",
      posterUrl: "https://image.tmdb.org/t/p/w342/mlyLYuTVFnSmP2vGkTQbLMES7wU.jpg",
      contentType: "dorama",
      year: "2026",
      createdAt: past,
      updatedAt: past,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("watchlist").get()
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("history").doc("hana-kimi").set({
      userId: ALICE_UID,
      doramaSlug: "hana-kimi",
      doramaTitle: "Floreciendo para ti",
      posterUrl: "https://image.tmdb.org/t/p/w342/mlyLYuTVFnSmP2vGkTQbLMES7wU.jpg",
      episodeSlug: "hana-kimi-1x1",
      episodeTitle: "Floreciendo para ti 1x1",
      seasonNumber: 1,
      episodeNumber: 1,
      positionMs: 125000,
      durationMs: 2400000,
      createdAt: past,
      updatedAt: past,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("history").doc("hana-kimi").update({
      episodeSlug: "hana-kimi-1x2",
      episodeTitle: "Floreciendo para ti 1x2",
      episodeNumber: 2,
      positionMs: 0,
      durationMs: 2400000,
      updatedAt: now,
    })
  );
});

test("Cross-user isolation and schema tamper protections are enforced", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const past = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("watchlist").doc("hana-kimi").set({
      userId: ALICE_UID,
      slug: "hana-kimi",
      title: "Floreciendo para ti",
      posterUrl: "https://image.tmdb.org/t/p/w342/mlyLYuTVFnSmP2vGkTQbLMES7wU.jpg",
      contentType: "dorama",
      year: "2026",
      createdAt: past,
      updatedAt: past,
    })
  );

  // Bob cannot read, list, write, or delete Alice's watchlist
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("watchlist").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("watchlist").doc("hana-kimi").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("watchlist").doc("hana-kimi").delete());

  // Reject ghost "id" field (matches @DocumentId invariant) and future timestamps
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("watchlist").doc("quiz-from-god").set({
      id: "quiz-from-god",
      userId: ALICE_UID,
      slug: "quiz-from-god",
      title: "El quiz de Dios",
      posterUrl: "https://image.tmdb.org/t/p/w342/test.jpg",
      contentType: "dorama",
      year: "2026",
      createdAt: past,
      updatedAt: past,
    })
  );

  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      preferredAudio: "sub",
      createdAt: new Date(Date.now() + 60000),
      updatedAt: past,
    })
  );
});
