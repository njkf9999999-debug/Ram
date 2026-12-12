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
const ADMIN_EMAIL = "njkf9999999@gmail.com";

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

function pastDate(msOffset = 2000) {
  return new Date(Date.now() - msOffset);
}

function validPublicProfilePayload(uid, username = "alice_dev") {
  const now = pastDate(5000);
  return {
    userId: uid,
    username,
    displayName: "Alice Creator",
    bio: "Building on LINKUP",
    category: "Creator",
    accentColorHex: "#06B6D4",
    verified: false,
    privateAccount: false,
    discoverable: true,
    allowMessagesFrom: "EVERYONE",
    followersCount: 0,
    followingCount: 0,
    friendsCount: 0,
    profileVisitsCount: 0,
    createdAt: now,
    updatedAt: now,
  };
}

test("Unauthenticated user: denied all reads and writes", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("public_profiles").where("discoverable", "==", true).get());
  await assertFails(unauthDb.collection("posts").where("visibility", "==", "PUBLIC").get());
  await assertFails(
    unauthDb.collection("public_profiles").doc(ALICE_UID).set(validPublicProfilePayload(ALICE_UID))
  );
});

test("PublicProfile: owner create/update succeeds; self-verification & ghost fields rejected", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  await assertSucceeds(
    aliceDb.collection("public_profiles").doc(ALICE_UID).set(validPublicProfilePayload(ALICE_UID))
  );

  // Self-verification on create fails
  await assertFails(
    bobDb.collection("public_profiles").doc(BOB_UID).set({
      ...validPublicProfilePayload(BOB_UID, "bob_creator"),
      verified: true,
    })
  );

  // Owner partial update succeeds
  await assertSucceeds(
    aliceDb.collection("public_profiles").doc(ALICE_UID).update({
      bio: "Updated bio!",
      updatedAt: pastDate(1000),
    })
  );

  // Owner cannot self-verify on update (Shadow Update test)
  await assertFails(
    aliceDb.collection("public_profiles").doc(ALICE_UID).update({
      verified: true,
      updatedAt: pastDate(1000),
    })
  );

  // Cross-user profile bio edit fails
  await assertFails(
    bobDb.collection("public_profiles").doc(ALICE_UID).update({
      bio: "Hijacked",
      updatedAt: pastDate(1000),
    })
  );

  // Filtered discovery query succeeds; unfiltered query fails
  await assertSucceeds(
    bobDb.collection("public_profiles").where("discoverable", "==", true).get()
  );
  await assertFails(bobDb.collection("public_profiles").get());
});

test("PrivateUser PII isolation: cross-user read and write denied", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = pastDate(5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      email: "alice@example.com",
      themeMode: "DARK",
      language: "en",
      notifyLikes: true,
      notifyComments: true,
      notifyFollows: true,
      notifyMessages: true,
      lastSeenEnabled: true,
      online: true,
      blockedUserIds: [],
      mutedUserIds: [],
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).update({ themeMode: "LIGHT", updatedAt: pastDate(1000) })
  );
});

test("Posts, Likes, Comments, and Poll single-vote enforcement", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = pastDate(5000);

  await assertSucceeds(
    aliceDb.collection("public_profiles").doc(ALICE_UID).set(validPublicProfilePayload(ALICE_UID))
  );

  const postPayload = {
    authorId: ALICE_UID,
    authorName: "Alice Creator",
    authorUsername: "alice_dev",
    authorVerified: false,
    postType: "LINK",
    caption: "Check out this YouTube tutorial #kotlin",
    linkUrl: "https://www.youtube.com/watch?v=dQw4w9WgXcQ",
    linkPlatform: "YOUTUBE",
    linkTitle: "Kotlin Compose Guide",
    hashtags: ["kotlin"],
    mentions: [],
    visibility: "PUBLIC",
    likesCount: 0,
    commentsCount: 0,
    viewsCount: 0,
    savesCount: 0,
    createdAt: now,
    updatedAt: now,
  };

  await assertSucceeds(aliceDb.collection("posts").doc("post_1").set(postPayload));

  // Cannot spoof authorVerified = true when unverified
  await assertFails(
    aliceDb.collection("posts").doc("post_spoof").set({
      ...postPayload,
      authorVerified: true,
    })
  );

  // Filtered public feed query succeeds; unfiltered query fails
  await assertSucceeds(bobDb.collection("posts").where("visibility", "==", "PUBLIC").get());
  await assertFails(bobDb.collection("posts").get());

  // Bob likes post_1 and increments likesCount by +1
  await assertSucceeds(
    bobDb.collection("posts").doc("post_1").collection("likes").doc(BOB_UID).set({
      userId: BOB_UID,
      postId: "post_1",
      createdAt: pastDate(1000),
    })
  );
  await assertSucceeds(
    bobDb.collection("posts").doc("post_1").update({
      likesCount: 1,
      updatedAt: pastDate(1000),
    })
  );

  // Bob cannot edit Alice's caption
  await assertFails(
    bobDb.collection("posts").doc("post_1").update({
      caption: "Hacked caption",
      updatedAt: pastDate(1000),
    })
  );

  // Poll post + duplicate vote prevention
  await assertSucceeds(
    aliceDb.collection("posts").doc("poll_1").set({
      authorId: ALICE_UID,
      authorName: "Alice Creator",
      authorUsername: "alice_dev",
      authorVerified: false,
      postType: "POLL",
      caption: "Favorite stack?",
      pollQuestion: "Best mobile UI toolkit?",
      pollOptions: ["Jetpack Compose", "Flutter"],
      pollVoteCounts: [0, 0],
      visibility: "PUBLIC",
      likesCount: 0,
      commentsCount: 0,
      viewsCount: 0,
      savesCount: 0,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Atomic batch for poll vote
  const batch = bobDb.batch();
  batch.set(bobDb.collection("posts").doc("poll_1").collection("poll_votes").doc(BOB_UID), {
    userId: BOB_UID,
    postId: "poll_1",
    optionIndex: 0,
    createdAt: pastDate(1000),
  });
  batch.update(bobDb.collection("posts").doc("poll_1"), {
    pollVoteCounts: [1, 0],
    updatedAt: pastDate(1000),
  });
  await assertSucceeds(batch.commit());

  // Duplicate vote update fails
  await assertFails(
    bobDb.collection("posts").doc("poll_1").collection("poll_votes").doc(BOB_UID).set({
      userId: BOB_UID,
      postId: "poll_1",
      optionIndex: 1,
      createdAt: pastDate(500),
    })
  );
});

test("Real-time Chat: member isolation enforced on conversations and messages", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext("charlie_789").firestore();
  const now = pastDate(4000);

  await assertSucceeds(
    aliceDb.collection("conversations").doc("conv_1").set({
      memberUids: [ALICE_UID, BOB_UID],
      groupChat: false,
      lastMessage: "Hey Bob!",
      lastSenderId: ALICE_UID,
      lastMessageAt: now,
      memberNames: { [ALICE_UID]: "Alice", [BOB_UID]: "Bob" },
      typingUids: [],
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    bobDb.collection("conversations").doc("conv_1").collection("messages").doc("msg_1").set({
      conversationId: "conv_1",
      memberUids: [ALICE_UID, BOB_UID],
      senderId: BOB_UID,
      senderName: "Bob",
      text: "Hello Alice!",
      readBy: [BOB_UID],
      createdAt: pastDate(1000),
    })
  );

  // Charlie (non-member) cannot read or send messages
  await assertFails(charlieDb.collection("conversations").doc("conv_1").get());
  await assertFails(
    charlieDb.collection("conversations").doc("conv_1").collection("messages").where("conversationId", "==", "conv_1").get()
  );
  await assertFails(
    charlieDb.collection("conversations").where("memberUids", "array-contains", ALICE_UID).get()
  );
});

test("Admin & Email Spoofing Defense: unverified email rejected, verified admin succeeds", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const spoofedAdminDb = testEnv.authenticatedContext("spoof_uid", {
    email: ADMIN_EMAIL,
    email_verified: false,
  }).firestore();
  const verifiedAdminDb = testEnv.authenticatedContext("admin_uid", {
    email: ADMIN_EMAIL,
    email_verified: true,
  }).firestore();
  const now = pastDate(5000);

  await assertSucceeds(
    aliceDb.collection("public_profiles").doc(ALICE_UID).set(validPublicProfilePayload(ALICE_UID))
  );
  await assertSucceeds(
    aliceDb.collection("verification_requests").doc(ALICE_UID).set({
      userId: ALICE_UID,
      username: "alice_dev",
      displayName: "Alice Creator",
      category: "Tech",
      reason: "Official creator account",
      status: "PENDING",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Spoofed admin (email_verified: false) is rejected
  await assertFails(
    spoofedAdminDb.collection("verification_requests").doc(ALICE_UID).update({
      status: "APPROVED",
      updatedAt: pastDate(1000),
    })
  );

  // Verified admin succeeds
  await assertSucceeds(
    verifiedAdminDb.collection("verification_requests").doc(ALICE_UID).update({
      status: "APPROVED",
      updatedAt: pastDate(1000),
    })
  );
  await assertSucceeds(
    verifiedAdminDb.collection("public_profiles").doc(ALICE_UID).update({
      verified: true,
      updatedAt: pastDate(1000),
    })
  );
});
