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
const CHARLIE_UID = "charlie_uid_789";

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

test("Unauthenticated users cannot read or write any collection", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("phone_directory").doc("8801711111111").get());
  await assertFails(unauthDb.collection("chats").where("memberUids", "array-contains", ALICE_UID).get());
  await assertFails(unauthDb.collection("statuses").where("visibleToUids", "array-contains", ALICE_UID).get());
  await assertFails(unauthDb.collection("calls").where("memberUids", "array-contains", ALICE_UID).get());
});

test("UserProfile: owner create/update succeeds; cross-user & ghost field writes fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = pastDate(5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Sohan Chowdhury",
      phoneNumber: "+8801711111111",
      normalizedPhone: "8801711111111",
      about: "Available",
      appPinHash: "",
      recoveryHint: "",
      onlineStatus: true,
      showLastSeen: true,
      showReadReceipts: true,
      darkModeEnabled: false,
      lastSeenAt: ts,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      about: "In Dhaka",
      updatedAt: pastDate(1000),
    })
  );

  // Cross-user read/write blocked
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).update({ about: "Hacked", updatedAt: pastDate(500) }));

  // Shadow update with ghost field blocked
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: pastDate(500),
    })
  );

  // Future timestamp blocked
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      about: "Future",
      updatedAt: new Date(Date.now() + 60000),
    })
  );
});

test("PhoneDirectory: exact key lookup succeeds; list scraping fails; hijacking fails", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = pastDate(4000);

  await assertSucceeds(
    aliceDb.collection("phone_directory").doc("8801711111111").set({
      ownerUid: ALICE_UID,
      displayName: "Sohan Chowdhury",
      phoneNumber: "+8801711111111",
      normalizedPhone: "8801711111111",
      about: "Available",
      onlineStatus: true,
      showLastSeen: true,
      lastSeenAt: ts,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Bob can look up Alice by exact phone number
  await assertSucceeds(bobDb.collection("phone_directory").doc("8801711111111").get());

  // Bob cannot list/scrape the directory
  await assertFails(bobDb.collection("phone_directory").get());

  // Bob cannot overwrite Alice's phone entry
  await assertFails(
    bobDb.collection("phone_directory").doc("8801711111111").update({
      displayName: "Spoofed",
      updatedAt: pastDate(1000),
    })
  );
});

test("Contacts subcollection: owner only CRUD", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = pastDate(4000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("contacts").doc(BOB_UID).set({
      userId: ALICE_UID,
      friendUid: BOB_UID,
      friendName: "Rahim",
      friendPhone: "+8801811111111",
      normalizedPhone: "8801811111111",
      friendAbout: "Hey there",
      blocked: false,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("contacts").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("contacts").get());
});

test("ChatRoom & ChatMessage: member access, reactions, read ticks, delete for all, non-member denied", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const chatId = "alice_uid_123_bob_uid_456";
  const ts = pastDate(6000);

  // Checking non-existent direct chat doc before creating it must succeed (returns exists=false)
  await assertSucceeds(aliceDb.collection("chats").doc(chatId).get());

  await assertSucceeds(
    aliceDb.collection("chats").doc(chatId).set({
      memberUids: [ALICE_UID, BOB_UID],
      groupChat: false,
      title: "",
      memberNames: { [ALICE_UID]: "Sohan", [BOB_UID]: "Rahim" },
      memberPhones: { [ALICE_UID]: "+8801711111111", [BOB_UID]: "+8801811111111" },
      lastMessageText: "Assalamu Alaikum",
      lastMessageType: "TEXT",
      lastMessageSenderId: ALICE_UID,
      lastMessageAt: ts,
      typingUid: "",
      pinnedBy: [],
      mutedBy: [],
      archivedBy: [],
      disappearingHours: 0,
      wallpaperTheme: "DEFAULT",
      createdBy: ALICE_UID,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Filtered query succeeds for member; unfiltered fails
  await assertSucceeds(aliceDb.collection("chats").where("memberUids", "array-contains", ALICE_UID).get());
  await assertFails(aliceDb.collection("chats").get());

  // Non-member Charlie cannot read or write chat
  await assertFails(charlieDb.collection("chats").doc(chatId).get());

  // Message creation (NO @DocumentId `id` field)
  await assertSucceeds(
    aliceDb.collection("chats").doc(chatId).collection("messages").doc("msg_1").set({
      chatId,
      senderId: ALICE_UID,
      senderName: "Sohan",
      memberUids: [ALICE_UID, BOB_UID],
      messageType: "TEXT",
      text: "Kemon acho?",
      reactions: {},
      readBy: [ALICE_UID],
      starredBy: [],
      deletedForAll: false,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Bob can read messages with memberUids filter, react, and mark read
  await assertSucceeds(
    bobDb.collection("chats").doc(chatId).collection("messages").where("memberUids", "array-contains", BOB_UID).get()
  );
  await assertSucceeds(
    bobDb.collection("chats").doc(chatId).collection("messages").doc("msg_1").update({
      reactions: { [BOB_UID]: "❤️" },
      readBy: [ALICE_UID, BOB_UID],
      updatedAt: pastDate(1000),
    })
  );

  // Bob cannot delete Alice's message for everyone
  await assertFails(
    bobDb.collection("chats").doc(chatId).collection("messages").doc("msg_1").update({
      deletedForAll: true,
      text: "Deleted",
      updatedAt: pastDate(500),
    })
  );

  // Alice can delete her own message for everyone
  await assertSucceeds(
    aliceDb.collection("chats").doc(chatId).collection("messages").doc("msg_1").update({
      deletedForAll: true,
      text: "This message was deleted",
      updatedAt: pastDate(400),
    })
  );
});

test("Statuses & Calls: scoped reads, viewer update, terminal call lock", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const ts = pastDate(5000);

  await assertSucceeds(
    aliceDb.collection("statuses").doc("st_1").set({
      ownerUid: ALICE_UID,
      ownerName: "Sohan",
      ownerPhone: "+8801711111111",
      visibleToUids: [ALICE_UID, BOB_UID],
      statusType: "VIDEO",
      caption: "Dhaka Sunset 🔥",
      fontStyle: "BOLD",
      textColorHex: "#FFFFFF",
      stickers: ["🔥", "🌅"],
      musicTrackId: "moonlight_piano",
      musicTitle: "Moonlight Piano • Chill",
      mediaBase64: "AAAA",
      mediaDurationSec: 12,
      hasChunks: true,
      chunkCount: 1,
      backgroundHex: "#005C4B",
      taggedUids: [BOB_UID],
      taggedNames: { [BOB_UID]: "Rahim" },
      viewerUids: [ALICE_UID],
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    aliceDb.collection("statuses").doc("st_1").collection("chunks").doc("chunk_0").set({
      statusId: "st_1",
      ownerUid: ALICE_UID,
      visibleToUids: [ALICE_UID, BOB_UID],
      kind: "VIDEO",
      chunkIndex: 0,
      dataBase64: "BBBB",
      createdAt: ts,
    })
  );

  await assertSucceeds(bobDb.collection("statuses").where("visibleToUids", "array-contains", BOB_UID).get());
  await assertSucceeds(
    bobDb.collection("statuses").doc("st_1").collection("chunks")
      .where("visibleToUids", "array-contains", BOB_UID).get()
  );
  await assertSucceeds(
    bobDb.collection("statuses").doc("st_1").update({
      viewerUids: [ALICE_UID, BOB_UID],
      updatedAt: pastDate(1000),
    })
  );
  await assertFails(charlieDb.collection("statuses").doc("st_1").get());
  await assertFails(charlieDb.collection("statuses").doc("st_1").collection("chunks").doc("chunk_0").get());

  // Call flow + terminal lock
  await assertSucceeds(
    aliceDb.collection("calls").doc("call_1").set({
      callerUid: ALICE_UID,
      callerName: "Sohan",
      callerPhone: "+8801711111111",
      calleeUid: BOB_UID,
      calleeName: "Rahim",
      calleePhone: "+8801811111111",
      memberUids: [ALICE_UID, BOB_UID],
      callType: "VIDEO",
      callStatus: "RINGING",
      durationSec: 0,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    bobDb.collection("calls").doc("call_1").update({
      callStatus: "ACTIVE",
      updatedAt: pastDate(2000),
    })
  );
  await assertSucceeds(
    aliceDb.collection("calls").doc("call_1").update({
      callStatus: "ENDED",
      durationSec: 45,
      updatedAt: pastDate(1000),
    })
  );
  // Terminal state lock: once ENDED, further updates must fail
  await assertFails(
    bobDb.collection("calls").doc("call_1").update({
      callStatus: "ACTIVE",
      updatedAt: pastDate(500),
    })
  );
});

test("Admin powers: list all users, ban/unban enforcement, and global app_config", async () => {
  const adminDb = testEnv.authenticatedContext("admin_uid_1", {
    email: "sohansta918@gmail.com",
    email_verified: true,
  }).firestore();
  const oldAdminDb = testEnv.authenticatedContext("old_admin_uid", {
    email: "tgg47529@gmail.com",
    email_verified: true,
  }).firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = pastDate(5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Sohan Chowdhury",
      phoneNumber: "+8801711111111",
      normalizedPhone: "8801711111111",
      about: "Available",
      onlineStatus: true,
      showLastSeen: true,
      showReadReceipts: true,
      darkModeEnabled: false,
      banned: false,
      banReason: "",
      lastSeenAt: ts,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Regular user cannot self-ban or tamper with banned field, and cannot list /users
  await assertFails(aliceDb.collection("users").get());
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      banned: true,
      updatedAt: pastDate(1000),
    })
  );

  // Previous email must no longer have admin privileges
  await assertFails(oldAdminDb.collection("users").get());

  // New primary admin can list all users and ban Alice
  await assertSucceeds(adminDb.collection("users").get());
  await assertSucceeds(
    adminDb.collection("users").doc(ALICE_UID).update({
      banned: true,
      banReason: "Spamming",
      onlineStatus: false,
      updatedAt: pastDate(900),
    })
  );

  // Banned user can still read own profile (so app shows Ban Screen), but cannot update or create chats/statuses
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      about: "Trying while banned",
      updatedAt: pastDate(500),
    })
  );
  await assertFails(
    aliceDb.collection("statuses").doc("st_banned").set({
      ownerUid: ALICE_UID,
      ownerName: "Sohan",
      ownerPhone: "+8801711111111",
      visibleToUids: [ALICE_UID],
      caption: "Blocked",
      backgroundHex: "#005C4B",
      viewerUids: [ALICE_UID],
      createdAt: pastDate(400),
      updatedAt: pastDate(400),
    })
  );

  // Admin unbans Alice -> Alice can update again
  await assertSucceeds(
    adminDb.collection("users").doc(ALICE_UID).update({
      banned: false,
      banReason: "",
      updatedAt: pastDate(300),
    })
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      about: "Unbanned!",
      updatedAt: pastDate(200),
    })
  );

  // Admin manages global app_config; normal users can read but cannot write
  await assertSucceeds(
    adminDb.collection("app_config").doc("global").set({
      maintenanceMode: false,
      maintenanceMessage: "Scheduled update",
      broadcastBanner: "Welcome to STA SOHAN CHOWDHURY!",
      allowNewRegistrations: true,
      updatedBy: "sohansta918@gmail.com",
      updatedAt: pastDate(200),
    })
  );
  await assertSucceeds(bobDb.collection("app_config").doc("global").get());
  await assertFails(
    bobDb.collection("app_config").doc("global").update({
      maintenanceMode: true,
      updatedAt: pastDate(100),
    })
  );
});

test("Call packets subcollection: call members stream audio/video, non-members denied", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const ts = pastDate(1000);

  await assertSucceeds(
    aliceDb.collection("calls").doc("call_live").collection("packets").doc("aud_alice_0").set({
      callId: "call_live",
      senderId: ALICE_UID,
      memberUids: [ALICE_UID, BOB_UID],
      seq: 1,
      kind: "AUDIO",
      payloadBase64: "AAAA",
      createdAt: ts,
    })
  );

  // Ring buffer overwrite succeeds for sender
  await assertSucceeds(
    aliceDb.collection("calls").doc("call_live").collection("packets").doc("aud_alice_0").set({
      callId: "call_live",
      senderId: ALICE_UID,
      memberUids: [ALICE_UID, BOB_UID],
      seq: 31,
      kind: "AUDIO",
      payloadBase64: "BBBB",
      createdAt: pastDate(500),
    })
  );

  await assertSucceeds(
    bobDb.collection("calls").doc("call_live").collection("packets")
      .where("memberUids", "array-contains", BOB_UID).get()
  );

  await assertFails(
    charlieDb.collection("calls").doc("call_live").collection("packets").doc("aud_alice_0").get()
  );
});

test("Call signals subcollection: WebRTC offer/answer/ICE allowed for call members, denied for non-members", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const ts = pastDate(1000);

  await assertSucceeds(
    aliceDb.collection("calls").doc("call_rtc").collection("signals").doc("offer").set({
      callId: "call_rtc",
      senderId: ALICE_UID,
      memberUids: [ALICE_UID, BOB_UID],
      signalType: "OFFER",
      sdp: "v=0\r\no=- 123 2 IN IP4 127.0.0.1\r\n",
      sdpMid: "",
      sdpMLineIndex: 0,
      candidate: "",
      createdAt: ts,
    })
  );

  await assertSucceeds(
    bobDb.collection("calls").doc("call_rtc").collection("signals")
      .where("memberUids", "array-contains", BOB_UID).get()
  );

  await assertSucceeds(
    bobDb.collection("calls").doc("call_rtc").collection("signals").doc("ice_bob_1").set({
      callId: "call_rtc",
      senderId: BOB_UID,
      memberUids: [ALICE_UID, BOB_UID],
      signalType: "ICE",
      sdp: "",
      sdpMid: "0",
      sdpMLineIndex: 0,
      candidate: "candidate:1 1 UDP 2122252543 192.168.1.5 50000 typ host",
      createdAt: ts,
    })
  );

  await assertFails(
    charlieDb.collection("calls").doc("call_rtc").collection("signals").doc("offer").get()
  );
});



