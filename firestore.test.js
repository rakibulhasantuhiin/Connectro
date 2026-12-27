const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_uid_1";
const BOB_UID = "bob_uid_2";
const CHARLIE_UID = "charlie_uid_3";
const ADMIN_UID = "admin_uid_0";
const ADMIN_EMAIL = "rakibulhasantohin@gmail.com";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function pastDate(msOffset = 5000) {
  return new Date(Date.now() - msOffset);
}

function futureDate(msOffset = 24 * 60 * 60 * 1000) {
  return new Date(Date.now() + msOffset);
}

function validUserPayload(uid, username = "", privacy = "PUBLIC", completed = false) {
  const now = pastDate(5000);
  return {
    uid,
    displayName: "User " + uid,
    displayNameLower: ("user " + uid).toLowerCase(),
    username,
    birthYear: 1998,
    bio: "Hello on Connectro",
    accountPrivacy: privacy,
    verified: false,
    banned: false,
    online: true,
    profileCompleted: completed,
    discoverable: completed,
    followersCount: 0,
    followingCount: 0,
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

test("Unauthenticated user cannot read or write any collection", async () => {
  const unauth = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauth.collection("users").where("discoverable", "==", true).get());
  await assertFails(unauth.collection("users").doc(ALICE_UID).set(validUserPayload(ALICE_UID)));
  await assertFails(unauth.collection("chats").where("memberUids", "array-contains", ALICE_UID).get());
  await assertFails(unauth.collection("stories").where("visibility", "==", "PUBLIC").get());
  await assertFails(unauth.collection("notifications").where("userId", "==", ALICE_UID).get());
});

test("Users, PII isolation, and shadow update prevention", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID, { email: "bob@example.com", email_verified: true }).firestore();
  const adminDb = testEnv.authenticatedContext(ADMIN_UID, { email: ADMIN_EMAIL, email_verified: true }).firestore();

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set(validUserPayload(ALICE_UID, "alice_01", "PUBLIC", true))
  );
  await assertSucceeds(
    aliceDb.collection("userPrivate").doc(ALICE_UID).set({
      userId: ALICE_UID,
      email: "alice@example.com",
      createdAt: pastDate(5000),
      updatedAt: pastDate(5000),
    })
  );

  // Bob cannot read Alice's private PII doc, but can read public profile and discoverable list
  await assertFails(bobDb.collection("userPrivate").doc(ALICE_UID).get());
  await assertSucceeds(bobDb.collection("users").doc(ALICE_UID).get());
  await assertSucceeds(bobDb.collection("users").where("discoverable", "==", true).get());
  // Unfiltered users list fails for non-admin
  await assertFails(bobDb.collection("users").get());

  // Admin can read userPrivate and unfiltered users list
  await assertSucceeds(adminDb.collection("userPrivate").doc(ALICE_UID).get());
  await assertSucceeds(adminDb.collection("users").get());

  // Shadow update: Alice cannot set verified=true or banned=true on herself
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      verified: true,
      updatedAt: pastDate(1000),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      banned: true,
      updatedAt: pastDate(1000),
    })
  );

  // Valid partial update by Alice succeeds
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      bio: "Updated Connectro bio",
      updatedAt: pastDate(1000),
    })
  );
});

test("Admin role and email spoofing guard", async () => {
  const spoofedAdmin = testEnv.authenticatedContext("spoof_uid", { email: ADMIN_EMAIL, email_verified: false }).firestore();
  const realAdmin = testEnv.authenticatedContext(ADMIN_UID, { email: ADMIN_EMAIL, email_verified: true }).firestore();

  await assertFails(
    spoofedAdmin.collection("admins").doc("spoof_uid").set({
      userId: "spoof_uid",
      email: ADMIN_EMAIL,
      role: "ADMIN",
      createdAt: pastDate(1000),
    })
  );

  await assertSucceeds(
    realAdmin.collection("admins").doc(ADMIN_UID).set({
      userId: ADMIN_UID,
      email: ADMIN_EMAIL,
      role: "ADMIN",
      createdAt: pastDate(1000),
    })
  );
});

test("Unique lowercase username reservation and ownership enforcement", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  await assertSucceeds(
    aliceDb.collection("usernames").doc("alice_dev").set({
      uid: ALICE_UID,
      username: "alice_dev",
      createdAt: pastDate(2000),
    })
  );

  // Uppercase or invalid chars rejected
  await assertFails(
    bobDb.collection("usernames").doc("AliceDev").set({
      uid: BOB_UID,
      username: "AliceDev",
      createdAt: pastDate(2000),
    })
  );

  // Bob cannot list/scrape usernames or delete Alice's username
  await assertFails(bobDb.collection("usernames").get());
  await assertFails(bobDb.collection("usernames").doc("alice_dev").delete());

  // Alice can get and delete her own username
  await assertSucceeds(bobDb.collection("usernames").doc("alice_dev").get());
  await assertSucceeds(aliceDb.collection("usernames").doc("alice_dev").delete());
});

test("Chats and Messages: member isolation, pagination query alignment, and reply/delete", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();

  const chatId = `dm_${ALICE_UID}_${BOB_UID}`;
  const now = pastDate(5000);

  // Mirror ChatRepository.getOrCreateDirectChat checking non-existent blocks & DM doc before creating
  const block1 = await assertSucceeds(aliceDb.collection("blocks").doc(`${ALICE_UID}_${BOB_UID}`).get());
  const block2 = await assertSucceeds(aliceDb.collection("blocks").doc(`${BOB_UID}_${ALICE_UID}`).get());
  if (block1.exists || block2.exists) {
    throw new Error("Expected no blocks initially");
  }
  const existingChat = await assertSucceeds(aliceDb.collection("chats").doc(chatId).get());
  if (existingChat.exists) {
    throw new Error("Expected chat to not exist initially");
  }

  // Regular user can read analytics/summary without PERMISSION_DENIED, but cannot list analytics
  await assertSucceeds(aliceDb.collection("analytics").doc("summary").get());
  await assertFails(aliceDb.collection("analytics").get());

  await assertSucceeds(
    aliceDb.collection("chats").doc(chatId).set({
      type: "DIRECT",
      title: "",
      memberUids: [ALICE_UID, BOB_UID],
      adminUids: [ALICE_UID, BOB_UID],
      createdBy: ALICE_UID,
      lastMessageText: "",
      lastMessageType: "NONE",
      lastMessageSenderId: "",
      typingUids: [],
      createdAt: now,
      updatedAt: now,
    })
  );

  const msgId = "9982000000000_abc123";
  await assertSucceeds(
    aliceDb.collection("chats").doc(chatId).collection("messages").doc(msgId).set({
      chatId,
      senderId: ALICE_UID,
      senderName: "Alice",
      memberUids: [ALICE_UID, BOB_UID],
      type: "TEXT",
      text: "Hey Bob!",
      deliveredTo: [ALICE_UID],
      seenBy: [ALICE_UID],
      deleted: false,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Member query succeeds; unfiltered query and direct doc get by non-member fail
  await assertSucceeds(
    bobDb.collection("chats").doc(chatId).collection("messages").where("memberUids", "array-contains", BOB_UID).limit(30).get()
  );
  await assertFails(
    charlieDb.collection("chats").doc(chatId).collection("messages").get()
  );
  const charlieSnap = await assertSucceeds(
    charlieDb.collection("chats").doc(chatId).collection("messages").where("memberUids", "array-contains", CHARLIE_UID).get()
  );
  if (!charlieSnap.empty) {
    throw new Error("Non-member should not receive any messages");
  }
  await assertFails(
    charlieDb.collection("chats").doc(chatId).collection("messages").doc(msgId).get()
  );

  // Bob can mark delivered/seen, cannot edit Alice's text
  await assertSucceeds(
    bobDb.collection("chats").doc(chatId).collection("messages").doc(msgId).update({
      deliveredTo: [ALICE_UID, BOB_UID],
      seenBy: [ALICE_UID, BOB_UID],
      updatedAt: pastDate(1000),
    })
  );
  await assertFails(
    bobDb.collection("chats").doc(chatId).collection("messages").doc(msgId).update({
      text: "Tampered text",
      updatedAt: pastDate(1000),
    })
  );

  // Alice can send a Storage-backed voice message up to 5 MB; >5 MB fails
  await assertSucceeds(
    aliceDb.collection("chats").doc(chatId).collection("messages").doc("9982000000001_voice1").set({
      chatId,
      senderId: ALICE_UID,
      senderName: "Alice",
      memberUids: [ALICE_UID, BOB_UID],
      type: "VOICE",
      text: "Voice message",
      mediaData: "https://firebasestorage.googleapis.com/v0/b/demo/o/voice.m4a?alt=media",
      mediaMimeType: "audio/mp4",
      mediaSizeBytes: 2500000,
      audioDurationMs: 12000,
      waveform: [12, 40, 80, 35],
      deliveredTo: [ALICE_UID],
      seenBy: [ALICE_UID],
      deleted: false,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(
    aliceDb.collection("chats").doc(chatId).collection("messages").doc("9982000000002_voice2").set({
      chatId,
      senderId: ALICE_UID,
      senderName: "Alice",
      memberUids: [ALICE_UID, BOB_UID],
      type: "VOICE",
      text: "Voice message",
      mediaData: "https://firebasestorage.googleapis.com/v0/b/demo/o/too_big.m4a?alt=media",
      mediaMimeType: "audio/mp4",
      mediaSizeBytes: 6000000,
      audioDurationMs: 12000,
      deliveredTo: [ALICE_UID],
      seenBy: [ALICE_UID],
      deleted: false,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Alice can soft-delete her own message
  await assertSucceeds(
    aliceDb.collection("chats").doc(chatId).collection("messages").doc(msgId).update({
      deleted: true,
      text: "Message deleted",
      updatedAt: pastDate(500),
    })
  );
});

test("Stories privacy, 24h expiry, and storyViews enforcement", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("users").doc(ALICE_UID).set(validUserPayload(ALICE_UID, "alice", "PRIVATE", true));
    await db.collection("follows").doc(`${BOB_UID}_${ALICE_UID}`).set({
      followerId: BOB_UID,
      followingId: ALICE_UID,
      createdAt: pastDate(10000),
    });
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();

  const storyId = "story_private_1";
  await assertSucceeds(
    aliceDb.collection("stories").doc(storyId).set({
      userId: ALICE_UID,
      authorName: "Alice",
      authorUsername: "alice",
      authorVerified: false,
      mediaType: "IMAGE",
      mediaData: "base64imagedata",
      caption: "Private story",
      visibility: "FOLLOWERS",
      createdAt: pastDate(2000),
      expiresAt: futureDate(23 * 60 * 60 * 1000),
    })
  );

  // Approved follower Bob can read private story; Charlie cannot
  await assertSucceeds(bobDb.collection("stories").doc(storyId).get());
  await assertFails(charlieDb.collection("stories").doc(storyId).get());

  // Cannot create story with 10-year expiry
  await assertFails(
    aliceDb.collection("stories").doc("story_long").set({
      userId: ALICE_UID,
      authorName: "Alice",
      authorUsername: "alice",
      authorVerified: false,
      mediaType: "IMAGE",
      mediaData: "base64imagedata",
      caption: "Too long",
      visibility: "PUBLIC",
      createdAt: pastDate(2000),
      expiresAt: futureDate(365 * 24 * 60 * 60 * 1000),
    })
  );

  // Story view recording and owner query
  await assertSucceeds(
    bobDb.collection("storyViews").doc(`${storyId}_${BOB_UID}`).set({
      storyId,
      storyOwnerId: ALICE_UID,
      viewerId: BOB_UID,
      viewerName: "Bob",
      viewerUsername: "bob",
      viewedAt: pastDate(1000),
    })
  );
  await assertSucceeds(
    aliceDb.collection("storyViews").where("storyOwnerId", "==", ALICE_UID).get()
  );
  await assertFails(
    charlieDb.collection("storyViews").where("storyOwnerId", "==", ALICE_UID).get()
  );
});

test("Follow requests for private accounts, verification requests, reports, and admin moderation", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("users").doc(ALICE_UID).set(validUserPayload(ALICE_UID, "alice", "PRIVATE", true));
    await db.collection("users").doc(BOB_UID).set(validUserPayload(BOB_UID, "bob", "PUBLIC", true));
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const adminDb = testEnv.authenticatedContext(ADMIN_UID, { email: ADMIN_EMAIL, email_verified: true }).firestore();

  // Direct follow on private account rejected
  await assertFails(
    bobDb.collection("follows").doc(`${BOB_UID}_${ALICE_UID}`).set({
      followerId: BOB_UID,
      followingId: ALICE_UID,
      createdAt: pastDate(1000),
    })
  );

  // Direct follow on public account succeeds
  await assertSucceeds(
    aliceDb.collection("follows").doc(`${ALICE_UID}_${BOB_UID}`).set({
      followerId: ALICE_UID,
      followingId: BOB_UID,
      publicFollowingId: BOB_UID,
      createdAt: pastDate(1000),
    })
  );

  // Follow request on private account -> accept -> follow succeeds
  const reqId = `${BOB_UID}_${ALICE_UID}`;
  await assertSucceeds(
    bobDb.collection("followRequests").doc(reqId).set({
      fromUid: BOB_UID,
      toUid: ALICE_UID,
      fromName: "Bob",
      fromUsername: "bob",
      status: "PENDING",
      createdAt: pastDate(2000),
      updatedAt: pastDate(2000),
    })
  );
  await assertSucceeds(
    aliceDb.collection("followRequests").doc(reqId).update({
      status: "ACCEPTED",
      updatedAt: pastDate(1000),
    })
  );
  await assertSucceeds(
    aliceDb.collection("follows").doc(reqId).set({
      followerId: BOB_UID,
      followingId: ALICE_UID,
      createdAt: pastDate(500),
    })
  );

  // Verification request: user creates PENDING; cannot self-approve; admin approves
  await assertSucceeds(
    bobDb.collection("verificationRequests").doc(BOB_UID).set({
      userId: BOB_UID,
      displayName: "Bob",
      username: "bob",
      category: "Creator",
      reason: "Public community creator on Connectro",
      status: "PENDING",
      createdAt: pastDate(2000),
      updatedAt: pastDate(2000),
    })
  );
  await assertFails(
    bobDb.collection("verificationRequests").doc(BOB_UID).update({
      status: "APPROVED",
      updatedAt: pastDate(1000),
    })
  );
  await assertSucceeds(
    adminDb.collection("verificationRequests").doc(BOB_UID).update({
      status: "APPROVED",
      adminNote: "Verified creator",
      reviewedBy: ADMIN_UID,
      updatedAt: pastDate(1000),
    })
  );
  await assertSucceeds(
    adminDb.collection("users").doc(BOB_UID).update({
      verified: true,
      updatedAt: pastDate(500),
    })
  );
});

test("EmailRegistry lookup and AppConfig release update rules", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@gmail.com", email_verified: true }).firestore();
  const adminDb = testEnv.authenticatedContext(ADMIN_UID, { email: ADMIN_EMAIL, email_verified: true }).firestore();
  const validHash = "a".repeat(64);

  // Unauthenticated lookup for non-existent hash succeeds cleanly (exists == false), but list and create fail
  const missingSnap = await assertSucceeds(unauthDb.collection("emailRegistry").doc(validHash).get());
  if (missingSnap.exists) throw new Error("Expected missing hash doc");
  await assertFails(unauthDb.collection("emailRegistry").get());
  await assertFails(
    unauthDb.collection("emailRegistry").doc(validHash).set({
      ownerUid: ALICE_UID,
      registered: true,
      createdAt: pastDate(1000),
    })
  );

  // Signed-in user can register their own hash and unauthenticated quick-login check can read it
  await assertSucceeds(
    aliceDb.collection("emailRegistry").doc(validHash).set({
      ownerUid: ALICE_UID,
      registered: true,
      createdAt: pastDate(1000),
    })
  );
  await assertFails(aliceDb.collection("emailRegistry").get());
  const foundSnap = await assertSucceeds(unauthDb.collection("emailRegistry").doc(validHash).get());
  if (!foundSnap.exists) throw new Error("Expected hash doc to exist");

  // AppConfig latestRelease: regular user cannot write or inject http/javascript URL; admin can publish https release
  await assertSucceeds(aliceDb.collection("appConfig").doc("latestRelease").get());
  await assertFails(
    aliceDb.collection("appConfig").doc("latestRelease").set({
      versionCode: 2,
      versionName: "1.1",
      title: "Fake Update",
      changelog: "Unauthorized",
      downloadUrl: "https://example.com/app.apk",
      mandatory: false,
      publishedBy: ALICE_UID,
      updatedAt: pastDate(1000),
    })
  );
  await assertFails(
    adminDb.collection("appConfig").doc("latestRelease").set({
      versionCode: 2,
      versionName: "1.1",
      title: "Unsafe Link",
      changelog: "Bad scheme",
      downloadUrl: "javascript:alert(1)",
      mandatory: false,
      publishedBy: ADMIN_UID,
      updatedAt: pastDate(1000),
    })
  );
  await assertSucceeds(
    adminDb.collection("appConfig").doc("latestRelease").set({
      versionCode: 2,
      versionName: "1.1",
      title: "Connectro v1.1 Available",
      changelog: "Faster tabs, instant direct-reply notifications & Full HD stories",
      downloadUrl: "https://play.google.com/store/apps/details?id=com.aistudio.connectro",
      mandatory: false,
      publishedBy: ADMIN_UID,
      updatedAt: pastDate(1000),
    })
  );
  await assertSucceeds(aliceDb.collection("appConfig").doc("latestRelease").get());
});

test("Full birth date fields and 60-day username change cooldown enforcement", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }).firestore();

  // Initial creation with empty username
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set(validUserPayload(ALICE_UID, "", "PUBLIC", false))
  );

  // First username set succeeds with birthDay, birthMonth, and usernameChangedAt
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      username: "alice_first",
      usernameChangedAt: pastDate(1000),
      birthDay: 15,
      birthMonth: 3,
      birthYear: 1999,
      profileCompleted: true,
      discoverable: true,
      updatedAt: pastDate(500),
    })
  );

  // Changing username again immediately (within 60 days) MUST fail
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      username: "alice_second",
      usernameChangedAt: pastDate(100),
      updatedAt: pastDate(100),
    })
  );

  // Backdating usernameChangedAt without changing username MUST fail
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      usernameChangedAt: pastDate(65 * 24 * 60 * 60 * 1000),
      updatedAt: pastDate(100),
    })
  );

  // Updating DOB / bio without changing username succeeds anytime
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      birthDay: 20,
      birthMonth: 7,
      bio: "Updated bio",
      updatedAt: pastDate(50),
    })
  );

  // Simulate 61 days having passed -> username change now succeeds
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("users").doc(ALICE_UID).update({
      usernameChangedAt: pastDate(61 * 24 * 60 * 60 * 1000),
    });
  });

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      username: "alice_after60",
      usernameChangedAt: pastDate(100),
      updatedAt: pastDate(100),
    })
  );
});

test("Voice call signaling and ICE candidate participant isolation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();

  const callId = `call_${ALICE_UID}_${BOB_UID}_1`;
  const now = pastDate(2000);

  await assertSucceeds(
    aliceDb.collection("calls").doc(callId).set({
      callId,
      chatId: `dm_${ALICE_UID}_${BOB_UID}`,
      callerUid: ALICE_UID,
      callerName: "Alice",
      callerUsername: "alice",
      callerVerified: true,
      calleeUid: BOB_UID,
      calleeName: "Bob",
      calleeUsername: "bob",
      calleeVerified: false,
      memberUids: [ALICE_UID, BOB_UID],
      isVideo: true,
      status: "RINGING",
      offerSdp: "v=0\r\no=- 123 2 IN IP4 127.0.0.1\r\n",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Bob can answer and add ICE candidate; Charlie cannot read or tamper
  await assertSucceeds(
    bobDb.collection("calls").doc(callId).update({
      status: "ACCEPTED",
      answerSdp: "v=0\r\no=- 456 2 IN IP4 127.0.0.1\r\n",
      updatedAt: pastDate(500),
    })
  );
  // ICE restart SDP renegotiation during ACCEPTED call
  await assertSucceeds(
    aliceDb.collection("calls").doc(callId).update({
      offerSdp: "v=0\r\no=- 123 3 IN IP4 127.0.0.1\r\na=ice-ufrag:restart1\r\n",
      updatedAt: pastDate(300),
    })
  );
  await assertSucceeds(
    bobDb.collection("calls").doc(callId).update({
      answerSdp: "v=0\r\no=- 456 3 IN IP4 127.0.0.1\r\na=ice-ufrag:restart2\r\n",
      updatedAt: pastDate(200),
    })
  );
  await assertSucceeds(
    aliceDb.collection("calls").doc(callId).collection("candidates").doc("cand_1").set({
      senderUid: ALICE_UID,
      sdpMid: "0",
      sdpMLineIndex: 0,
      candidate: "candidate:1 1 UDP 2122252543 192.168.1.2 54321 typ host",
      createdAt: pastDate(400),
    })
  );
  // Invalid negative duration fails; valid ENDED duration succeeds; participants can list call history
  await assertFails(
    aliceDb.collection("calls").doc(callId).update({
      status: "ENDED",
      durationSec: -5,
      updatedAt: pastDate(150),
    })
  );
  await assertSucceeds(
    aliceDb.collection("calls").doc(callId).update({
      status: "ENDED",
      durationSec: 125,
      updatedAt: pastDate(100),
    })
  );
  await assertSucceeds(
    aliceDb.collection("calls").where("memberUids", "array-contains", ALICE_UID).get()
  );
  await assertFails(
    charlieDb.collection("calls").doc(callId).get()
  );

  // Admin can configure appConfig/rtcConfig TURN relay; regular users can read it but not write it
  const adminDb = testEnv.authenticatedContext(ADMIN_UID, { email: ADMIN_EMAIL, email_verified: true }).firestore();
  await assertFails(
    aliceDb.collection("appConfig").doc("rtcConfig").set({
      meteredDomain: "app.metered.live",
      meteredApiKey: "secret",
      turnUrls: "",
      turnUsername: "",
      turnCredential: "",
      forceRelay: false,
      publishedBy: ALICE_UID,
      updatedAt: pastDate(200),
    })
  );
  await assertSucceeds(
    adminDb.collection("appConfig").doc("rtcConfig").set({
      meteredDomain: "app.metered.live",
      meteredApiKey: "pub_key_123",
      turnUrls: "turn:relay.metered.ca:80,turns:relay.metered.ca:443?transport=tcp",
      turnUsername: "u1",
      turnCredential: "p1",
      forceRelay: false,
      publishedBy: ADMIN_UID,
      updatedAt: pastDate(200),
    })
  );
  await assertSucceeds(aliceDb.collection("appConfig").doc("rtcConfig").get());

  await assertFails(charlieDb.collection("calls").doc(callId).get());
  await assertFails(
    charlieDb.collection("calls").doc(callId).collection("candidates").doc("cand_bad").set({
      senderUid: CHARLIE_UID,
      sdpMid: "0",
      sdpMLineIndex: 0,
      candidate: "candidate:99",
      createdAt: pastDate(300),
    })
  );
});

test("Story reactions owner/reactor isolation and validation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();

  const storyId = "st_alice_react_1";
  const now = pastDate(2000);
  const futureExp = new Date(Date.now() + 3600_000);

  await assertSucceeds(
    aliceDb.collection("stories").doc(storyId).set({
      userId: ALICE_UID,
      authorName: "Alice",
      authorUsername: "alice",
      authorVerified: true,
      mediaType: "IMAGE",
      mediaData: "data:image/jpeg;base64,AAAA",
      caption: "Sunny day",
      visibility: "PUBLIC",
      createdAt: now,
      expiresAt: futureExp,
    })
  );

  const reactionDocId = `${storyId}_${BOB_UID}`;
  // Bob can react with LOVE and update to WOW; Charlie cannot read Bob's reaction or spoof Bob
  await assertSucceeds(
    bobDb.collection("storyReactions").doc(reactionDocId).set({
      storyId,
      storyOwnerId: ALICE_UID,
      reactorUid: BOB_UID,
      reactorName: "Bob",
      reactorUsername: "bob",
      reactionType: "LOVE",
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    bobDb.collection("storyReactions").doc(reactionDocId).update({
      reactionType: "WOW",
      updatedAt: pastDate(500),
    })
  );

  await assertSucceeds(aliceDb.collection("storyReactions").doc(reactionDocId).get());
  await assertFails(charlieDb.collection("storyReactions").doc(reactionDocId).get());
  await assertFails(
    charlieDb.collection("storyReactions").doc(`${storyId}_${BOB_UID}_spoof`).set({
      storyId,
      storyOwnerId: ALICE_UID,
      reactorUid: BOB_UID,
      reactorName: "Charlie",
      reactorUsername: "charlie",
      reactionType: "HAHA",
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(
    bobDb.collection("storyReactions").doc(`${storyId}_${BOB_UID}`).update({
      reactionType: "INVALID_REACTION",
      updatedAt: pastDate(100),
    })
  );
});

test("Inbox CALL log messages and chat lastMessageType CALL validation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();

  const chatId = "dm_alice_bob_calls";
  const now = pastDate(2000);

  await assertSucceeds(
    aliceDb.collection("chats").doc(chatId).set({
      type: "DIRECT",
      title: "",
      memberUids: [ALICE_UID, BOB_UID],
      adminUids: [ALICE_UID, BOB_UID],
      createdBy: ALICE_UID,
      lastMessageText: "",
      lastMessageType: "NONE",
      lastMessageSenderId: "",
      typingUids: [],
      createdAt: now,
      updatedAt: now,
    })
  );

  // Valid ended video call log in inbox succeeds
  await assertSucceeds(
    aliceDb.collection("chats").doc(chatId).collection("messages").doc("msg_call_1").set({
      chatId,
      senderId: ALICE_UID,
      senderName: "Alice",
      memberUids: [ALICE_UID, BOB_UID],
      type: "CALL",
      text: "Video call • 1m 24s",
      callId: "call_1700000000_ab12",
      callStatus: "ENDED",
      isVideo: true,
      callDurationSec: 84,
      ringDurationSec: 5,
      deliveredTo: [ALICE_UID],
      seenBy: [ALICE_UID],
      deleted: false,
      createdAt: pastDate(1000),
      updatedAt: pastDate(1000),
    })
  );

  await assertSucceeds(
    aliceDb.collection("chats").doc(chatId).update({
      lastMessageText: "Video call • 1m 24s",
      lastMessageType: "CALL",
      lastMessageSenderId: ALICE_UID,
      lastMessageAt: pastDate(1000),
      updatedAt: pastDate(1000),
    })
  );

  // Participant can read/list CALL message
  await assertSucceeds(
    bobDb.collection("chats").doc(chatId).collection("messages").where("memberUids", "array-contains", BOB_UID).get()
  );

  // Invalid callDurationSec (< 0) or invalid callStatus fails
  await assertFails(
    aliceDb.collection("chats").doc(chatId).collection("messages").doc("msg_call_bad_dur").set({
      chatId,
      senderId: ALICE_UID,
      senderName: "Alice",
      memberUids: [ALICE_UID, BOB_UID],
      type: "CALL",
      text: "Voice call",
      callId: "call_bad_1",
      callStatus: "ENDED",
      isVideo: false,
      callDurationSec: -1,
      deliveredTo: [ALICE_UID],
      seenBy: [ALICE_UID],
      deleted: false,
      createdAt: pastDate(500),
      updatedAt: pastDate(500),
    })
  );

  await assertFails(
    aliceDb.collection("chats").doc(chatId).collection("messages").doc("msg_call_bad_status").set({
      chatId,
      senderId: ALICE_UID,
      senderName: "Alice",
      memberUids: [ALICE_UID, BOB_UID],
      type: "CALL",
      text: "Voice call",
      callId: "call_bad_2",
      callStatus: "UNKNOWN_STATUS",
      isVideo: false,
      callDurationSec: 0,
      deliveredTo: [ALICE_UID],
      seenBy: [ALICE_UID],
      deleted: false,
      createdAt: pastDate(500),
      updatedAt: pastDate(500),
    })
  );

  // Non-member cannot post CALL message into chat
  await assertFails(
    charlieDb.collection("chats").doc(chatId).collection("messages").doc("msg_call_intruder").set({
      chatId,
      senderId: CHARLIE_UID,
      senderName: "Charlie",
      memberUids: [ALICE_UID, BOB_UID, CHARLIE_UID],
      type: "CALL",
      text: "Missed voice call",
      callId: "call_bad_3",
      callStatus: "MISSED",
      isVideo: false,
      callDurationSec: 0,
      deliveredTo: [CHARLIE_UID],
      seenBy: [CHARLIE_UID],
      deleted: false,
      createdAt: pastDate(500),
      updatedAt: pastDate(500),
    })
  );
});

test("Phone number & phoneHash saving, validation, and contact discovery query", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID, { email: "bob@example.com", email_verified: true }).firestore();
  const validHash = "a".repeat(64);

  // Save user with valid phoneNumber + phoneHash
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      ...validUserPayload(ALICE_UID, "alice_phone", "PUBLIC", true),
      phoneNumber: "+8801712345678",
      phoneHash: validHash,
    })
  );

  // Discoverable contact query by phoneHash works for another signed-in user
  await assertSucceeds(
    bobDb.collection("users")
      .where("discoverable", "==", true)
      .where("phoneHash", "in", [validHash])
      .get()
  );

  // Updating phoneNumber & clearing phoneHash succeeds
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      phoneNumber: "",
      phoneHash: "",
      updatedAt: pastDate(1000),
    })
  );

  // Invalid phoneHash fails
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      phoneNumber: "+8801712345678",
      phoneHash: "not_a_sha256",
      updatedAt: pastDate(500),
    })
  );

  // Oversized phoneNumber (> 30 chars) fails
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      phoneNumber: "1".repeat(31),
      phoneHash: validHash,
      updatedAt: pastDate(400),
    })
  );
});

test("Switching Private <-> Public account privacy succeeds without breaking counters", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID, { email: "bob@example.com", email_verified: true }).firestore();

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      ...validUserPayload(ALICE_UID, "alice_priv", "PRIVATE", true),
      phoneNumber: "+8801700000001",
      phoneHash: "b".repeat(64),
    })
  );
  await assertSucceeds(
    bobDb.collection("users").doc(BOB_UID).set(validUserPayload(BOB_UID, "bob_priv", "PUBLIC", true))
  );

  // Alice switches PRIVATE -> PUBLIC directly
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      accountPrivacy: "PUBLIC",
      updatedAt: pastDate(2000),
    })
  );

  // Full profile save with same username & phoneNumber while toggling back to PRIVATE succeeds
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      displayName: "Alice Updated",
      displayNameLower: "alice updated",
      username: "alice_priv",
      birthDay: 5,
      birthMonth: 6,
      birthYear: 1998,
      bio: "Hello",
      accountPrivacy: "PRIVATE",
      profileCompleted: true,
      discoverable: true,
      phoneNumber: "+8801700000001",
      phoneHash: "b".repeat(64),
      updatedAt: pastDate(1000),
    })
  );
});

test("Private account follow request -> reject -> re-request -> accept -> unfollow -> re-request lifecycle", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID, { email: "bob@example.com", email_verified: true }).firestore();

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      ...validUserPayload(ALICE_UID, "alice_f", "PRIVATE", true),
      phoneNumber: "+8801711111111",
      phoneHash: "c".repeat(64),
    })
  );
  await assertSucceeds(
    bobDb.collection("users").doc(BOB_UID).set(validUserPayload(BOB_UID, "bob_f", "PRIVATE", true))
  );

  const reqId = `${ALICE_UID}_${BOB_UID}`;

  // 1. Alice sends follow request to Private Bob
  await assertSucceeds(
    aliceDb.collection("followRequests").doc(reqId).set({
      fromUid: ALICE_UID,
      toUid: BOB_UID,
      fromName: "Alice",
      fromUsername: "alice_f",
      status: "PENDING",
      createdAt: pastDate(5000),
      updatedAt: pastDate(5000),
    })
  );

  // 2. Bob rejects request
  await assertSucceeds(
    bobDb.collection("followRequests").doc(reqId).update({
      status: "REJECTED",
      updatedAt: pastDate(4000),
    })
  );

  // 3. Alice re-requests Bob cleanly (updates existing REJECTED doc back to PENDING)
  await assertSucceeds(
    aliceDb.collection("followRequests").doc(reqId).update({
      fromName: "Alice",
      fromUsername: "alice_f",
      status: "PENDING",
      updatedAt: pastDate(3000),
    })
  );

  // 4. Bob accepts request, creates follow doc, and increments both counts (with phoneHash on Alice passing isValidUser!)
  await assertSucceeds(
    bobDb.collection("followRequests").doc(reqId).update({
      status: "ACCEPTED",
      updatedAt: pastDate(2000),
    })
  );
  await assertSucceeds(
    bobDb.collection("follows").doc(reqId).set({
      followerId: ALICE_UID,
      followingId: BOB_UID,
      createdAt: pastDate(2000),
    })
  );
  await assertSucceeds(
    bobDb.collection("users").doc(BOB_UID).update({
      followersCount: 1,
      updatedAt: pastDate(2000),
    })
  );
  await assertSucceeds(
    bobDb.collection("users").doc(ALICE_UID).update({
      followingCount: 1,
      updatedAt: pastDate(2000),
    })
  );

  // 5. Alice cannot accept her own follow request
  await assertFails(
    aliceDb.collection("followRequests").doc(reqId).update({
      status: "ACCEPTED",
      updatedAt: pastDate(1000),
    })
  );
});

test("Legacy docs with null optional fields or >160KB avatars succeed for profile save, follow acceptance, and seen updates", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("users").doc(ALICE_UID).set({
      ...validUserPayload(ALICE_UID, "alice_legacy", "PRIVATE", true),
      usernameChangedAt: null,
      avatarData: "a".repeat(200000),
      lastSeenAt: null,
      lastHeartbeatAt: null,
      activeSessionId: null,
      phoneNumber: null,
      phoneHash: null,
    });
    await db.collection("users").doc(BOB_UID).set({
      ...validUserPayload(BOB_UID, "bob_legacy", "PRIVATE", true),
      usernameChangedAt: null,
      phoneNumber: null,
      phoneHash: null,
    });
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID, { email: "bob@example.com", email_verified: true }).firestore();

  // 1. Alice can save profile + phone + PUBLIC privacy even with null optional fields and large legacy avatar
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      displayName: "Tawakkul Corner",
      displayNameLower: "tawakkul corner",
      username: "alice_legacy",
      birthDay: 5,
      birthMonth: 5,
      birthYear: 2006,
      bio: "",
      accountPrivacy: "PUBLIC",
      profileCompleted: true,
      discoverable: true,
      phoneNumber: "+8801636505640",
      phoneHash: "d".repeat(64),
      updatedAt: pastDate(1000),
    })
  );

  // 2. Bob sends follow request with null fromAvatar -> Alice accepts -> follows + counts succeed
  const reqId = `${BOB_UID}_${ALICE_UID}`;
  await assertSucceeds(
    bobDb.collection("followRequests").doc(reqId).set({
      fromUid: BOB_UID,
      toUid: ALICE_UID,
      fromName: "Bob",
      fromUsername: "bob_legacy",
      fromAvatar: null,
      status: "PENDING",
      createdAt: pastDate(2000),
      updatedAt: pastDate(2000),
    })
  );
  await assertSucceeds(
    aliceDb.collection("followRequests").doc(reqId).update({
      status: "ACCEPTED",
      updatedAt: pastDate(1000),
    })
  );
  await assertSucceeds(
    aliceDb.collection("follows").doc(reqId).set({
      followerId: BOB_UID,
      followingId: ALICE_UID,
      publicFollowingId: ALICE_UID,
      publicFollowerId: null,
      createdAt: pastDate(1000),
    })
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      followersCount: 1,
      updatedAt: pastDate(1000),
    })
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(BOB_UID).update({
      followingCount: 1,
      updatedAt: pastDate(1000),
    })
  );

  // 3. Message with null optional fields can still be marked seen by receiver
  const chatId = `dm_${ALICE_UID}_${BOB_UID}`;
  await assertSucceeds(
    aliceDb.collection("chats").doc(chatId).set({
      type: "DIRECT",
      title: "",
      memberUids: [ALICE_UID, BOB_UID],
      adminUids: [ALICE_UID, BOB_UID],
      createdBy: ALICE_UID,
      lastMessageText: "Hi",
      lastMessageType: "TEXT",
      lastMessageSenderId: ALICE_UID,
      lastMessageAt: null,
      typingUids: [],
      createdAt: pastDate(2000),
      updatedAt: pastDate(2000),
    })
  );
  await assertSucceeds(
    aliceDb.collection("chats").doc(chatId).collection("messages").doc("msg_null_1").set({
      chatId,
      senderId: ALICE_UID,
      senderName: "Alice",
      memberUids: [ALICE_UID, BOB_UID],
      type: "TEXT",
      text: "Hello with nulls",
      mediaData: null,
      mediaMimeType: null,
      fileName: null,
      mediaSizeBytes: null,
      audioDurationMs: null,
      waveform: null,
      replyToMessageId: null,
      replyToPreview: null,
      callId: null,
      callStatus: null,
      isVideo: null,
      callDurationSec: null,
      ringDurationSec: null,
      deliveredTo: [ALICE_UID],
      seenBy: [ALICE_UID],
      deleted: false,
      createdAt: pastDate(1000),
      updatedAt: pastDate(1000),
    })
  );
  await assertSucceeds(
    bobDb.collection("chats").doc(chatId).collection("messages").doc("msg_null_1").update({
      deliveredTo: [ALICE_UID, BOB_UID],
      seenBy: [ALICE_UID, BOB_UID],
      updatedAt: pastDate(500),
    })
  );
});

test("Message Messenger reactions and call iceRestartNonce signaling rules", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();

  const chatId = `dm_${ALICE_UID}_${BOB_UID}_react`;
  const msgId = "msg_react_1";
  const now = pastDate(3000);

  await assertSucceeds(
    aliceDb.collection("chats").doc(chatId).set({
      type: "DIRECT",
      title: "",
      memberUids: [ALICE_UID, BOB_UID],
      adminUids: [ALICE_UID, BOB_UID],
      createdBy: ALICE_UID,
      lastMessageText: "",
      lastMessageType: "NONE",
      lastMessageSenderId: "",
      typingUids: [],
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("chats").doc(chatId).collection("messages").doc(msgId).set({
      chatId,
      senderId: ALICE_UID,
      senderName: "Alice",
      memberUids: [ALICE_UID, BOB_UID],
      type: "TEXT",
      text: "React to this!",
      deliveredTo: [ALICE_UID],
      seenBy: [ALICE_UID],
      reactions: {},
      deleted: false,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Bob and Alice can react and switch/remove reactions on non-deleted messages
  await assertSucceeds(
    bobDb.collection("chats").doc(chatId).collection("messages").doc(msgId).update({
      [`reactions.${BOB_UID}`]: "❤️",
      updatedAt: pastDate(2000),
    })
  );
  await assertSucceeds(
    aliceDb.collection("chats").doc(chatId).collection("messages").doc(msgId).update({
      [`reactions.${ALICE_UID}`]: "😂",
      updatedAt: pastDate(1500),
    })
  );
  await assertSucceeds(
    bobDb.collection("chats").doc(chatId).collection("messages").doc(msgId).update({
      reactions: { [ALICE_UID]: "😂" },
      updatedAt: pastDate(1200),
    })
  );

  // Non-member Charlie cannot react
  await assertFails(
    charlieDb.collection("chats").doc(chatId).collection("messages").doc(msgId).update({
      [`reactions.${CHARLIE_UID}`]: "😡",
      updatedAt: pastDate(1000),
    })
  );

  // Soft-delete blocks subsequent reactions
  await assertSucceeds(
    aliceDb.collection("chats").doc(chatId).collection("messages").doc(msgId).update({
      deleted: true,
      text: "Message deleted",
      updatedAt: pastDate(800),
    })
  );
  await assertFails(
    bobDb.collection("chats").doc(chatId).collection("messages").doc(msgId).update({
      [`reactions.${BOB_UID}`]: "👍",
      updatedAt: pastDate(400),
    })
  );

  // Callee can request ICE restart via iceRestartNonce during an active call; outsider fails
  const callId = `call_${ALICE_UID}_${BOB_UID}_restart`;
  await assertSucceeds(
    aliceDb.collection("calls").doc(callId).set({
      callId,
      chatId,
      callerUid: ALICE_UID,
      callerName: "Alice",
      calleeUid: BOB_UID,
      calleeName: "Bob",
      memberUids: [ALICE_UID, BOB_UID],
      isVideo: true,
      status: "RINGING",
      offerSdp: "v=0\r\no=- 1 2 IN IP4 127.0.0.1\r\n",
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    bobDb.collection("calls").doc(callId).update({
      status: "ACCEPTED",
      answerSdp: "v=0\r\no=- 2 2 IN IP4 127.0.0.1\r\n",
      updatedAt: pastDate(1000),
    })
  );
  await assertSucceeds(
    bobDb.collection("calls").doc(callId).update({
      iceRestartNonce: "req_1734330000000",
      updatedAt: pastDate(500),
    })
  );
  await assertFails(
    charlieDb.collection("calls").doc(callId).update({
      iceRestartNonce: "req_hijack",
      updatedAt: pastDate(300),
    })
  );
});

test("Feed posts: create, filtered list, single reaction per user, single comment per user, share counter, and auth bounds", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const postId = "post_test_001";
  const created = pastDate(5000);

  await assertFails(unauthDb.collection("posts").where("visibility", "==", "PUBLIC").get());
  await assertFails(
    unauthDb.collection("posts").doc(postId).set({
      authorUid: ALICE_UID,
      authorName: "Alice",
      authorUsername: "alice",
      authorVerified: false,
      text: "Hello",
      visibility: "PUBLIC",
      reactionsCount: 0,
      reactionCounts: {},
      commentsCount: 0,
      sharesCount: 0,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Empty post rejected
  await assertFails(
    aliceDb.collection("posts").doc("post_empty").set({
      authorUid: ALICE_UID,
      authorName: "Alice",
      authorUsername: "alice",
      authorVerified: false,
      text: "",
      visibility: "PUBLIC",
      reactionsCount: 0,
      reactionCounts: {},
      commentsCount: 0,
      sharesCount: 0,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Valid create matching Kotlin FeedRepository payload
  await assertSucceeds(
    aliceDb.collection("posts").doc(postId).set({
      authorUid: ALICE_UID,
      authorName: "Alice",
      authorUsername: "alice",
      authorVerified: true,
      text: "Hello Connectro Pulse!",
      moodTag: "✨ Vibe",
      feeling: "😊 Happy",
      location: "Dhaka",
      cardTheme: "OCEAN",
      visibility: "PUBLIC",
      reactionsCount: 0,
      reactionCounts: {},
      commentsCount: 0,
      sharesCount: 0,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(aliceDb.collection("posts").where("visibility", "==", "PUBLIC").get());
  await assertFails(bobDb.collection("posts").get());

  // Cannot spoof another user's reaction doc ID
  await assertFails(
    bobDb.collection("posts").doc(postId).collection("reactions").doc(ALICE_UID).set({
      postId,
      userId: ALICE_UID,
      userName: "Alice",
      userUsername: "alice",
      type: "LOVE",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Single reaction per user (doc ID == BOB_UID)
  await assertSucceeds(
    bobDb.collection("posts").doc(postId).collection("reactions").doc(BOB_UID).set({
      postId,
      userId: BOB_UID,
      userName: "Bob",
      userUsername: "bob",
      type: "LOVE",
      createdAt: pastDate(4000),
      updatedAt: pastDate(4000),
    })
  );
  await assertSucceeds(
    bobDb.collection("posts").doc(postId).update({
      reactionsCount: 1,
      reactionCounts: { LOVE: 1 },
      updatedAt: pastDate(4000),
    })
  );

  // Counter jump rejected
  await assertFails(
    bobDb.collection("posts").doc(postId).update({
      reactionsCount: 5,
      reactionCounts: { LOVE: 5 },
      updatedAt: pastDate(3500),
    })
  );

  // Switch reaction LOVE -> CARE (count stays 1)
  await assertSucceeds(
    bobDb.collection("posts").doc(postId).collection("reactions").doc(BOB_UID).update({
      userName: "Bob",
      userUsername: "bob",
      type: "CARE",
      updatedAt: pastDate(3000),
    })
  );
  await assertSucceeds(
    bobDb.collection("posts").doc(postId).update({
      reactionsCount: 1,
      reactionCounts: { CARE: 1 },
      updatedAt: pastDate(3000),
    })
  );

  // Invalid reaction type rejected
  await assertFails(
    bobDb.collection("posts").doc(postId).collection("reactions").doc(BOB_UID).update({
      userName: "Bob",
      userUsername: "bob",
      type: "PARTY",
      updatedAt: pastDate(2900),
    })
  );

  // Single comment per user (doc ID == BOB_UID)
  await assertSucceeds(
    bobDb.collection("posts").doc(postId).collection("comments").doc(BOB_UID).set({
      postId,
      userId: BOB_UID,
      userName: "Bob",
      userUsername: "bob",
      userVerified: false,
      text: "Nice post!",
      edited: false,
      createdAt: pastDate(2500),
      updatedAt: pastDate(2500),
    })
  );
  await assertSucceeds(
    bobDb.collection("posts").doc(postId).update({
      commentsCount: 1,
      updatedAt: pastDate(2500),
    })
  );

  // Edit own comment allowed
  await assertSucceeds(
    bobDb.collection("posts").doc(postId).collection("comments").doc(BOB_UID).update({
      text: "Super nice post!",
      edited: true,
      updatedAt: pastDate(2000),
    })
  );

  // Second comment with random doc ID rejected
  await assertFails(
    bobDb.collection("posts").doc(postId).collection("comments").doc("second_comment_id").set({
      postId,
      userId: BOB_UID,
      userName: "Bob",
      userUsername: "bob",
      userVerified: false,
      text: "Duplicate!",
      edited: false,
      createdAt: pastDate(1500),
      updatedAt: pastDate(1500),
    })
  );

  // Share increments by +1 only
  await assertSucceeds(
    bobDb.collection("posts").doc(postId).update({
      sharesCount: 1,
      updatedAt: pastDate(1000),
    })
  );
  await assertFails(
    bobDb.collection("posts").doc(postId).update({
      sharesCount: 10,
      updatedAt: pastDate(900),
    })
  );

  // POST_REACTION notification allowed
  await assertSucceeds(
    bobDb.collection("notifications").doc("ntf_post_react_1").set({
      userId: ALICE_UID,
      actorUid: BOB_UID,
      actorName: "Bob",
      type: "POST_REACTION",
      title: "Bob reacted 🥰",
      body: "Reacted Care to your post",
      targetId: postId,
      read: false,
      createdAt: pastDate(800),
    })
  );

  // Cross-user edit/delete rejected
  await assertFails(
    bobDb.collection("posts").doc(postId).update({
      text: "Hacked",
      updatedAt: pastDate(500),
    })
  );
  await assertFails(bobDb.collection("posts").doc(postId).delete());

  // Delete comment & own post allowed
  await assertSucceeds(bobDb.collection("posts").doc(postId).collection("comments").doc(BOB_UID).delete());
  await assertSucceeds(aliceDb.collection("posts").doc(postId).delete());
});

test("Saved messages: owner-only create, list, duplicate/update denial, cross-user isolation, and delete", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  const chatId = "direct_alice_bob";
  const messageId = "999999_msg1";
  const bookmarkId = `${chatId}_${messageId}`;
  const savedAt = pastDate(2000);
  const msgCreatedAt = pastDate(10000);

  const validPayload = {
    userId: ALICE_UID,
    chatId,
    chatTitle: "Bob",
    chatType: "DIRECT",
    messageId,
    senderId: BOB_UID,
    senderName: "Bob",
    type: "TEXT",
    text: "Don't forget the meeting at 5 PM",
    messageCreatedAt: msgCreatedAt,
    savedAt,
  };

  // Unauthenticated access denied
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("savedMessages").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("savedMessages").doc(bookmarkId).set(validPayload)
  );

  // Cross-user write denied
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("savedMessages").doc(bookmarkId).set({
      ...validPayload,
      userId: BOB_UID,
    })
  );

  // Mismatched bookmarkId denied
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("savedMessages").doc("wrong_id").set(validPayload)
  );

  // Invalid chatType denied
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("savedMessages").doc(bookmarkId).set({
      ...validPayload,
      chatType: "SECRET",
    })
  );

  // Valid create & list by owner
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("savedMessages").doc(bookmarkId).set(validPayload)
  );
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("savedMessages").get());
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("savedMessages").doc(bookmarkId).get()
  );

  // Cross-user read & delete denied
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("savedMessages").get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("savedMessages").doc(bookmarkId).get()
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("savedMessages").doc(bookmarkId).delete()
  );

  // Update disallowed (immutable bookmark snapshot)
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("savedMessages").doc(bookmarkId).update({
      text: "Tampered",
    })
  );

  // Valid optional fields (media/file/audio) accepted
  const voiceMsgId = "999999_voice1";
  const voiceBookmarkId = `${chatId}_${voiceMsgId}`;
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("savedMessages").doc(voiceBookmarkId).set({
      userId: ALICE_UID,
      chatId,
      chatTitle: "Project Team",
      chatType: "GROUP",
      messageId: voiceMsgId,
      senderId: BOB_UID,
      senderName: "Bob",
      type: "VOICE",
      text: "Voice message",
      audioDurationMs: 14500,
      savedAt: pastDate(1500),
    })
  );

  // Valid feed POST bookmark (bookmarking another user's public post)
  const postId = "post_abc123";
  const postBookmarkId = `feed_${postId}`;
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("savedMessages").doc(postBookmarkId).set({
      userId: ALICE_UID,
      chatId: "feed",
      chatTitle: "Home Feed",
      chatType: "FEED",
      messageId: postId,
      senderId: BOB_UID,
      senderName: "Bob",
      type: "POST",
      text: "Check out this sunset photo!",
      messageCreatedAt: pastDate(5000),
      savedAt: pastDate(1000),
    })
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("savedMessages").doc(postBookmarkId).get()
  );

  // Owner delete succeeds
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("savedMessages").doc(bookmarkId).delete()
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("savedMessages").doc(voiceBookmarkId).delete()
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("savedMessages").doc(postBookmarkId).delete()
  );
});







