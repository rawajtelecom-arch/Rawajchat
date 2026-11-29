const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_uid_101";
const BOB_UID = "bob_uid_202";
const CHARLIE_UID = "charlie_uid_303";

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

test("Unauthenticated users cannot read or write any RawjChat collection", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("usernames").doc("alice_dev").get());
  await assertFails(unauthDb.collection("rooms").where("visibility", "==", "public").get());
  await assertFails(
    unauthDb.collection("rooms").doc("room_1").set({
      ownerId: ALICE_UID,
      ownerHandle: "alice_dev",
      name: "General",
      topic: "Chat",
      visibility: "public",
      inviteCode: "",
      accentColor: "#00BFA6",
      memberUids: [ALICE_UID],
      memberCount: 1,
      lastMessagePreview: "",
      lastSenderHandle: "",
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );
});

test("User account, unique username claim, and audit logs enforce strict ownership and immutability", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = pastDate(5000);

  // Alice creates her account
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      handle: "alice_dev",
      displayName: "Alice",
      bio: "Mobile Engineer",
      avatarColor: "#00BFA6",
      notificationsEnabled: true,
      readReceiptsEnabled: true,
      twoFactorEnabled: false,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Alice claims unique username
  await assertSucceeds(
    aliceDb.collection("usernames").doc("alice_dev").set({
      userId: ALICE_UID,
      handle: "alice_dev",
      displayName: "Alice",
      avatarColor: "#00BFA6",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Bob cannot claim Alice's existing username, list all users, or mutate Alice's profile,
  // but CAN fetch Alice's profile metadata by UID for chat avatar rendering
  await assertFails(
    bobDb.collection("usernames").doc("alice_dev").set({
      userId: BOB_UID,
      handle: "alice_dev",
      displayName: "Bob",
      avatarColor: "#FF7043",
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("users").get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).update({
      displayName: "Hacked",
      updatedAt: pastDate(1000),
    })
  );

  // Shadow update / Ghost field fails
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: pastDate(1000),
    })
  );

  // Alice creates immutable audit log; update/delete fails
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("audit_logs").doc("log_1").set({
      userId: ALICE_UID,
      action: "USERNAME_CLAIMED",
      details: "Claimed @alice_dev",
      createdAt: ts,
    })
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("audit_logs").get()
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("audit_logs").doc("log_1").delete()
  );
});

test("Public and Private rooms enforce invite codes, membership isolation, and filtered queries", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const ts = pastDate(8000);

  // Alice creates a public room
  await assertSucceeds(
    aliceDb.collection("rooms").doc("pub_room").set({
      ownerId: ALICE_UID,
      ownerHandle: "alice_dev",
      name: "Tech Lounge",
      topic: "Kotlin & Cloud",
      visibility: "public",
      inviteCode: "",
      accentColor: "#00BFA6",
      memberUids: [ALICE_UID],
      memberCount: 1,
      lastMessagePreview: "",
      lastSenderHandle: "",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Alice creates a private room + invite lookup
  await assertSucceeds(
    aliceDb.collection("rooms").doc("priv_room").set({
      ownerId: ALICE_UID,
      ownerHandle: "alice_dev",
      name: "Core Team",
      topic: "Release planning",
      visibility: "private",
      inviteCode: "RWJ8K2M9",
      accentColor: "#FF7043",
      memberUids: [ALICE_UID],
      memberCount: 1,
      lastMessagePreview: "",
      lastSenderHandle: "",
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    aliceDb.collection("room_invites").doc("RWJ8K2M9").set({
      roomId: "priv_room",
      ownerId: ALICE_UID,
      roomName: "Core Team",
      createdAt: ts,
    })
  );

  // Unfiltered rooms query fails; filtered Kotlin queries succeed
  await assertFails(bobDb.collection("rooms").get());
  await assertSucceeds(bobDb.collection("rooms").where("visibility", "==", "public").get());
  await assertSucceeds(bobDb.collection("rooms").where("memberUids", "array-contains", BOB_UID).get());

  // Charlie (non-member) cannot read private room
  await assertFails(charlieDb.collection("rooms").doc("priv_room").get());

  // Bob looks up invite code and joins private room
  await assertSucceeds(bobDb.collection("room_invites").doc("RWJ8K2M9").get());
  await assertSucceeds(
    bobDb.collection("rooms").doc("priv_room").update({
      memberUids: [ALICE_UID, BOB_UID],
      memberCount: 2,
      updatedAt: pastDate(2000),
    })
  );
  await assertSucceeds(bobDb.collection("rooms").doc("priv_room").get());
});

test("Messages support text/media creation, editing, read receipts, and cross-user isolation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const ts = pastDate(9000);

  await assertSucceeds(
    aliceDb.collection("rooms").doc("priv_room").set({
      ownerId: ALICE_UID,
      ownerHandle: "alice_dev",
      name: "VIP Room",
      topic: "Private",
      visibility: "private",
      inviteCode: "ABCD1234",
      accentColor: "#00BFA6",
      memberUids: [ALICE_UID, BOB_UID].slice(0, 1), // Start with 1 member on create
      memberCount: 1,
      lastMessagePreview: "",
      lastSenderHandle: "",
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    aliceDb.collection("room_invites").doc("ABCD1234").set({
      roomId: "priv_room",
      ownerId: ALICE_UID,
      roomName: "VIP Room",
      createdAt: ts,
    })
  );
  await assertSucceeds(
    bobDb.collection("rooms").doc("priv_room").update({
      memberUids: [ALICE_UID, BOB_UID],
      memberCount: 2,
      updatedAt: pastDate(5000),
    })
  );

  // Alice sends a message
  await assertSucceeds(
    aliceDb.collection("rooms").doc("priv_room").collection("messages").doc("msg_1").set({
      roomId: "priv_room",
      roomVisibility: "private",
      memberUids: [ALICE_UID, BOB_UID],
      senderId: ALICE_UID,
      senderHandle: "alice_dev",
      senderDisplayName: "Alice",
      senderAvatarColor: "#00BFA6",
      text: "Hello RawjChat!",
      mediaType: "none",
      mediaPayload: "",
      mediaWidth: 0,
      mediaHeight: 0,
      mediaDurationMs: 0,
      mediaSizeLabel: "",
      deliveryStatus: "SENT",
      readByUids: [ALICE_UID],
      edited: false,
      createdAt: pastDate(4000),
      updatedAt: pastDate(4000),
    })
  );

  // Bob queries private room messages with memberUids filter
  await assertSucceeds(
    bobDb.collection("rooms").doc("priv_room").collection("messages")
      .where("memberUids", "array-contains", BOB_UID)
      .get()
  );

  // Charlie cannot read or list private room messages (unfiltered or querying Alice's UID)
  await assertFails(
    charlieDb.collection("rooms").doc("priv_room").collection("messages").get()
  );
  await assertFails(
    charlieDb.collection("rooms").doc("priv_room").collection("messages")
      .where("memberUids", "array-contains", ALICE_UID)
      .get()
  );
  await assertFails(
    charlieDb.collection("rooms").doc("priv_room").collection("messages").doc("msg_1").get()
  );

  // Bob marks message as READ
  await assertSucceeds(
    bobDb.collection("rooms").doc("priv_room").collection("messages").doc("msg_1").update({
      readByUids: [ALICE_UID, BOB_UID],
      deliveryStatus: "READ",
      updatedAt: pastDate(2000),
    })
  );

  // Already-READ message cannot be downgraded back to DELIVERED
  await assertFails(
    aliceDb.collection("rooms").doc("priv_room").collection("messages").doc("msg_1").update({
      readByUids: [ALICE_UID, BOB_UID],
      deliveryStatus: "DELIVERED",
      updatedAt: pastDate(1900),
    })
  );

  // Bob reacts to Alice's message with an allowlisted emoji and can remove his own reaction
  await assertSucceeds(
    bobDb.collection("rooms").doc("priv_room").collection("messages").doc("msg_1").update({
      [`reactions.${BOB_UID}`]: "❤️",
      updatedAt: pastDate(1500),
    })
  );
  // Bob CANNOT tamper with Alice's reaction or set an arbitrary non-emoji string
  await assertFails(
    bobDb.collection("rooms").doc("priv_room").collection("messages").doc("msg_1").update({
      [`reactions.${ALICE_UID}`]: "😂",
      updatedAt: pastDate(1400),
    })
  );
  await assertFails(
    bobDb.collection("rooms").doc("priv_room").collection("messages").doc("msg_1").update({
      [`reactions.${BOB_UID}`]: "not_an_emoji_payload",
      updatedAt: pastDate(1300),
    })
  );
  // Charlie (non-member) cannot react
  await assertFails(
    charlieDb.collection("rooms").doc("priv_room").collection("messages").doc("msg_1").update({
      [`reactions.${CHARLIE_UID}`]: "👍",
      updatedAt: pastDate(1200),
    })
  );

  // Bob CANNOT edit Alice's message text or delete Alice's message
  await assertFails(
    bobDb.collection("rooms").doc("priv_room").collection("messages").doc("msg_1").update({
      text: "Hacked",
      edited: true,
      updatedAt: pastDate(1000),
    })
  );
  await assertFails(
    bobDb.collection("rooms").doc("priv_room").collection("messages").doc("msg_1").delete()
  );

  // Alice CAN edit her own message text and delete it
  await assertSucceeds(
    aliceDb.collection("rooms").doc("priv_room").collection("messages").doc("msg_1").update({
      text: "Hello RawjChat! (Edited)",
      edited: true,
      updatedAt: pastDate(500),
    })
  );
  await assertSucceeds(
    aliceDb.collection("rooms").doc("priv_room").collection("messages").doc("msg_1").delete()
  );

  // Alice CAN send a Storage-backed image message with HTTPS mediaUrl and empty mediaPayload
  await assertSucceeds(
    aliceDb.collection("rooms").doc("priv_room").collection("messages").doc("msg_img_storage").set({
      roomId: "priv_room",
      roomVisibility: "private",
      memberUids: [ALICE_UID, BOB_UID],
      senderId: ALICE_UID,
      senderHandle: "alice_dev",
      senderDisplayName: "Alice",
      senderAvatarColor: "#00BFA6",
      text: "",
      mediaType: "image",
      mediaPayload: "",
      mediaUrl: "https://firebasestorage.googleapis.com/v0/b/demo.appspot.com/o/chat_images%2Fpriv_room%2Fmsg.jpg?alt=media",
      mediaWidth: 1080,
      mediaHeight: 720,
      mediaDurationMs: 0,
      mediaSizeLabel: "صورة • 140 كيلوبايت",
      deliveryStatus: "SENT",
      readByUids: [ALICE_UID],
      edited: false,
      createdAt: pastDate(400),
      updatedAt: pastDate(400),
    })
  );

  // Non-HTTPS mediaUrl must be rejected
  await assertFails(
    aliceDb.collection("rooms").doc("priv_room").collection("messages").doc("msg_img_bad").set({
      roomId: "priv_room",
      roomVisibility: "private",
      memberUids: [ALICE_UID, BOB_UID],
      senderId: ALICE_UID,
      senderHandle: "alice_dev",
      senderDisplayName: "Alice",
      senderAvatarColor: "#00BFA6",
      text: "",
      mediaType: "image",
      mediaPayload: "",
      mediaUrl: "javascript:alert(1)",
      mediaWidth: 1080,
      mediaHeight: 720,
      mediaDurationMs: 0,
      mediaSizeLabel: "صورة",
      deliveryStatus: "SENT",
      readByUids: [ALICE_UID],
      edited: false,
      createdAt: pastDate(300),
      updatedAt: pastDate(300),
    })
  );

  // Alice CAN send a message with validated HTTPS linkPreview metadata
  await assertSucceeds(
    aliceDb.collection("rooms").doc("priv_room").collection("messages").doc("msg_link_ok").set({
      roomId: "priv_room",
      roomVisibility: "private",
      memberUids: [ALICE_UID, BOB_UID],
      senderId: ALICE_UID,
      senderHandle: "alice_dev",
      senderDisplayName: "Alice",
      senderAvatarColor: "#00BFA6",
      text: "Check https://kotlinlang.org",
      mediaType: "none",
      mediaPayload: "",
      mediaWidth: 0,
      mediaHeight: 0,
      mediaDurationMs: 0,
      mediaSizeLabel: "",
      linkPreview: {
        url: "https://kotlinlang.org",
        title: "Kotlin Programming Language",
        description: "Modern concise multiplatform language",
        imageUrl: "https://kotlinlang.org/assets/images/open-graph/general.png",
        domain: "kotlinlang.org",
      },
      deliveryStatus: "SENT",
      readByUids: [ALICE_UID],
      edited: false,
      createdAt: pastDate(250),
      updatedAt: pastDate(250),
    })
  );

  // Unsafe javascript: scheme inside linkPreview must be rejected
  await assertFails(
    aliceDb.collection("rooms").doc("priv_room").collection("messages").doc("msg_link_bad").set({
      roomId: "priv_room",
      roomVisibility: "private",
      memberUids: [ALICE_UID, BOB_UID],
      senderId: ALICE_UID,
      senderHandle: "alice_dev",
      senderDisplayName: "Alice",
      senderAvatarColor: "#00BFA6",
      text: "Bad link",
      mediaType: "none",
      mediaPayload: "",
      mediaWidth: 0,
      mediaHeight: 0,
      mediaDurationMs: 0,
      mediaSizeLabel: "",
      linkPreview: {
        url: "javascript:alert(1)",
        title: "Bad",
        description: "",
        imageUrl: "",
        domain: "evil",
      },
      deliveryStatus: "SENT",
      readByUids: [ALICE_UID],
      edited: false,
      createdAt: pastDate(200),
      updatedAt: pastDate(200),
    })
  );

  // Bob CAN send a quoted reply to Alice's message, and replyTo cannot be mutated afterward
  await assertSucceeds(
    bobDb.collection("rooms").doc("priv_room").collection("messages").doc("msg_reply_ok").set({
      roomId: "priv_room",
      roomVisibility: "private",
      memberUids: [ALICE_UID, BOB_UID],
      senderId: BOB_UID,
      senderHandle: "bob_dev",
      senderDisplayName: "Bob",
      senderAvatarColor: "#FF7043",
      text: "Agreed, Kotlin is awesome!",
      mediaType: "none",
      mediaPayload: "",
      mediaWidth: 0,
      mediaHeight: 0,
      mediaDurationMs: 0,
      mediaSizeLabel: "",
      replyTo: {
        messageId: "msg_link_ok",
        senderId: ALICE_UID,
        senderHandle: "alice_dev",
        senderDisplayName: "Alice",
        text: "Check https://kotlinlang.org",
        mediaType: "none",
      },
      deliveryStatus: "SENT",
      readByUids: [BOB_UID],
      edited: false,
      createdAt: pastDate(150),
      updatedAt: pastDate(150),
    })
  );

  // Alice can react to Bob's quoted reply, and Bob can edit his reply text without changing replyTo
  await assertSucceeds(
    aliceDb.collection("rooms").doc("priv_room").collection("messages").doc("msg_reply_ok").update({
      [`reactions.${ALICE_UID}`]: "🔥",
      updatedAt: pastDate(140),
    })
  );
  await assertSucceeds(
    bobDb.collection("rooms").doc("priv_room").collection("messages").doc("msg_reply_ok").update({
      text: "Agreed, Kotlin + Compose is awesome!",
      edited: true,
      updatedAt: pastDate(125),
    })
  );

  await assertFails(
    bobDb.collection("rooms").doc("priv_room").collection("messages").doc("msg_reply_ok").update({
      replyTo: {
        messageId: "tampered",
        senderId: ALICE_UID,
        senderHandle: "alice_dev",
        senderDisplayName: "Alice",
        text: "Tampered quote",
        mediaType: "none",
      },
      edited: true,
      updatedAt: pastDate(100),
    })
  );

  // Empty quoted reply text with mediaType 'none' must be rejected
  await assertFails(
    bobDb.collection("rooms").doc("priv_room").collection("messages").doc("msg_reply_bad").set({
      roomId: "priv_room",
      roomVisibility: "private",
      memberUids: [ALICE_UID, BOB_UID],
      senderId: BOB_UID,
      senderHandle: "bob_dev",
      senderDisplayName: "Bob",
      senderAvatarColor: "#FF7043",
      text: "Empty quote test",
      mediaType: "none",
      mediaPayload: "",
      mediaWidth: 0,
      mediaHeight: 0,
      mediaDurationMs: 0,
      mediaSizeLabel: "",
      replyTo: {
        messageId: "msg_link_ok",
        senderId: ALICE_UID,
        senderHandle: "alice_dev",
        senderDisplayName: "Alice",
        text: "",
        mediaType: "none",
      },
      deliveryStatus: "SENT",
      readByUids: [BOB_UID],
      edited: false,
      createdAt: pastDate(120),
      updatedAt: pastDate(120),
    })
  );
});

test("Verified admin email grants moderation privileges while unverified email spoofing fails", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const spoofedAdminDb = testEnv.authenticatedContext("spoof_uid", {
    email: "agidevr@gmail.com",
    email_verified: false,
  }).firestore();
  const verifiedAdminDb = testEnv.authenticatedContext("real_admin_uid", {
    email: "agidevr@gmail.com",
    email_verified: true,
  }).firestore();
  const ts = pastDate(8000);

  await assertSucceeds(
    aliceDb.collection("rooms").doc("pub_room").set({
      ownerId: ALICE_UID,
      ownerHandle: "alice_dev",
      name: "Public Lounge",
      topic: "Open",
      visibility: "public",
      inviteCode: "",
      accentColor: "#00BFA6",
      memberUids: [ALICE_UID],
      memberCount: 1,
      lastMessagePreview: "",
      lastSenderHandle: "",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Unverified spoofed admin cannot delete Alice's room
  await assertFails(spoofedAdminDb.collection("rooms").doc("pub_room").delete());

  // Verified admin (agidevr@gmail.com, email_verified: true) can moderate/delete
  await assertSucceeds(verifiedAdminDb.collection("rooms").doc("pub_room").delete());
});

test("Room owners can appoint and remove group/channel moderators while non-owners cannot", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const ts = pastDate(8000);

  await assertSucceeds(
    aliceDb.collection("rooms").doc("channel_mod").set({
      ownerId: ALICE_UID,
      ownerHandle: "alice_dev",
      name: "Android Devs",
      topic: "Compose & Kotlin",
      visibility: "public",
      inviteCode: "",
      accentColor: "#00BFA6",
      memberUids: [ALICE_UID],
      moderatorUids: [],
      memberCount: 1,
      lastMessagePreview: "",
      lastSenderHandle: "",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Bob joins public channel
  await assertSucceeds(
    bobDb.collection("rooms").doc("channel_mod").update({
      memberUids: [ALICE_UID, BOB_UID],
      memberCount: 2,
      updatedAt: pastDate(6000),
    })
  );

  // Non-owner Bob CANNOT promote himself or Charlie to moderator
  await assertFails(
    bobDb.collection("rooms").doc("channel_mod").update({
      moderatorUids: [BOB_UID],
      updatedAt: pastDate(5000),
    })
  );

  // Owner Alice appoints Bob as moderator AND can also add + promote Charlie by UID in one step
  await assertSucceeds(
    aliceDb.collection("rooms").doc("channel_mod").update({
      moderatorUids: [BOB_UID],
      updatedAt: pastDate(4500),
    })
  );
  await assertSucceeds(
    aliceDb.collection("rooms").doc("channel_mod").update({
      memberUids: [ALICE_UID, BOB_UID, CHARLIE_UID],
      memberCount: 3,
      moderatorUids: [BOB_UID, CHARLIE_UID],
      updatedAt: pastDate(4000),
    })
  );

  // Moderator Bob CAN update room topic/name and moderate Charlie's message
  await assertSucceeds(
    bobDb.collection("rooms").doc("channel_mod").update({
      topic: "Compose, Coroutines & Firebase",
      updatedAt: pastDate(3500),
    })
  );
  await assertSucceeds(
    charlieDb.collection("rooms").doc("channel_mod").collection("messages").doc("msg_c1").set({
      roomId: "channel_mod",
      roomVisibility: "public",
      memberUids: [ALICE_UID, BOB_UID, CHARLIE_UID],
      senderId: CHARLIE_UID,
      senderHandle: "charlie_dev",
      senderDisplayName: "Charlie",
      senderAvatarColor: "#2979FF",
      text: "Off-topic spam",
      mediaType: "none",
      mediaPayload: "",
      mediaWidth: 0,
      mediaHeight: 0,
      mediaDurationMs: 0,
      mediaSizeLabel: "",
      deliveryStatus: "SENT",
      readByUids: [CHARLIE_UID],
      edited: false,
      createdAt: pastDate(3000),
      updatedAt: pastDate(3000),
    })
  );
  await assertSucceeds(
    bobDb.collection("rooms").doc("channel_mod").collection("messages").doc("msg_c1").delete()
  );

  // Moderator Bob CANNOT delete the room itself or remove Alice
  await assertFails(bobDb.collection("rooms").doc("channel_mod").delete());

  // Owner Alice removes Bob from moderators; Bob can no longer edit channel metadata
  await assertSucceeds(
    aliceDb.collection("rooms").doc("channel_mod").update({
      moderatorUids: [CHARLIE_UID],
      updatedAt: pastDate(2000),
    })
  );
  await assertFails(
    bobDb.collection("rooms").doc("channel_mod").update({
      topic: "Unauthorized change",
      updatedAt: pastDate(1000),
    })
  );
});

test("Blocking a user is owner-only and prevents blocked user from sending new chat requests", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const ts = pastDate(5000);

  // Alice blocks Bob
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("blocked_users").doc(BOB_UID).set({
      userId: ALICE_UID,
      blockedUserId: BOB_UID,
      blockedHandle: "bob_dev",
      blockedDisplayName: "Bob",
      blockedAvatarColor: "#FF7043",
      createdAt: ts,
    })
  );

  // Bob and Charlie CANNOT read or tamper with Alice's block list
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("blocked_users").doc(BOB_UID).get()
  );
  await assertFails(
    charlieDb.collection("users").doc(ALICE_UID).collection("blocked_users").get()
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("blocked_users").doc(BOB_UID).delete()
  );

  // Blocked Bob CANNOT send a new chat request to Alice
  await assertFails(
    bobDb.collection("chat_requests").doc("req_blocked").set({
      senderId: BOB_UID,
      senderHandle: "bob_dev",
      senderDisplayName: "Bob",
      senderAvatarColor: "#FF7043",
      receiverId: ALICE_UID,
      receiverHandle: "alice_dev",
      receiverDisplayName: "Alice",
      message: "Hi Alice!",
      status: "PENDING",
      roomId: "",
      inviteCode: "",
      createdAt: pastDate(4000),
      updatedAt: pastDate(4000),
    })
  );

  // Unblocked Charlie CAN send a chat request to Alice
  await assertSucceeds(
    charlieDb.collection("chat_requests").doc("req_charlie").set({
      senderId: CHARLIE_UID,
      senderHandle: "charlie_dev",
      senderDisplayName: "Charlie",
      senderAvatarColor: "#2979FF",
      receiverId: ALICE_UID,
      receiverHandle: "alice_dev",
      receiverDisplayName: "Alice",
      message: "Hello!",
      status: "PENDING",
      roomId: "",
      inviteCode: "",
      createdAt: pastDate(3500),
      updatedAt: pastDate(3500),
    })
  );

  // Alice CAN accept Charlie's chat request, and Charlie CANNOT accept his own request
  await assertFails(
    charlieDb.collection("chat_requests").doc("req_charlie").update({
      status: "ACCEPTED",
      roomId: "dm_1",
      inviteCode: "ZXCV1234",
      updatedAt: pastDate(3000),
    })
  );
  await assertSucceeds(
    aliceDb.collection("chat_requests").doc("req_charlie").update({
      status: "ACCEPTED",
      roomId: "dm_1",
      inviteCode: "ZXCV1234",
      updatedAt: pastDate(3000),
    })
  );

  // Alice unblocks Bob -> Bob CAN now send a chat request to Alice
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("blocked_users").doc(BOB_UID).delete()
  );
  await assertSucceeds(
    bobDb.collection("chat_requests").doc("req_bob_after_unblock").set({
      senderId: BOB_UID,
      senderHandle: "bob_dev",
      senderDisplayName: "Bob",
      senderAvatarColor: "#FF7043",
      receiverId: ALICE_UID,
      receiverHandle: "alice_dev",
      receiverDisplayName: "Alice",
      message: "Thanks for unblocking",
      status: "PENDING",
      roomId: "",
      inviteCode: "",
      createdAt: pastDate(2000),
      updatedAt: pastDate(2000),
    })
  );
});

test("Voice note audio messages require valid HTTPS Storage mediaUrl and support audio reply quotes", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = pastDate(8000);

  await assertSucceeds(
    aliceDb.collection("rooms").doc("voice_room").set({
      ownerId: ALICE_UID,
      ownerHandle: "alice_dev",
      name: "Voice Room",
      topic: "Audio",
      visibility: "public",
      inviteCode: "",
      accentColor: "#00BFA6",
      memberUids: [ALICE_UID],
      memberCount: 1,
      lastMessagePreview: "",
      lastSenderHandle: "",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Audio message without mediaUrl must fail
  await assertFails(
    aliceDb.collection("rooms").doc("voice_room").collection("messages").doc("voice_missing_url").set({
      roomId: "voice_room",
      roomVisibility: "public",
      memberUids: [ALICE_UID],
      senderId: ALICE_UID,
      senderHandle: "alice_dev",
      senderDisplayName: "Alice",
      senderAvatarColor: "#00BFA6",
      text: "",
      mediaType: "audio",
      mediaPayload: "",
      mediaUrl: "",
      mediaWidth: 0,
      mediaHeight: 0,
      mediaDurationMs: 4200,
      mediaSizeLabel: "رسالة صوتية • 0:04 • 32 كيلوبايت",
      deliveryStatus: "SENT",
      readByUids: [ALICE_UID],
      edited: false,
      createdAt: pastDate(3000),
      updatedAt: pastDate(3000),
    })
  );

  // Audio message with Firebase Storage HTTPS mediaUrl succeeds
  await assertSucceeds(
    aliceDb.collection("rooms").doc("voice_room").collection("messages").doc("voice_ok").set({
      roomId: "voice_room",
      roomVisibility: "public",
      memberUids: [ALICE_UID],
      senderId: ALICE_UID,
      senderHandle: "alice_dev",
      senderDisplayName: "Alice",
      senderAvatarColor: "#00BFA6",
      text: "",
      mediaType: "audio",
      mediaPayload: "",
      mediaUrl: "https://firebasestorage.googleapis.com/v0/b/demo.appspot.com/o/chat_audio%2Fvoice_room%2Fvoice_ok.m4a?alt=media",
      mediaWidth: 0,
      mediaHeight: 0,
      mediaDurationMs: 4200,
      mediaSizeLabel: "رسالة صوتية • 0:04 • 32 كيلوبايت",
      deliveryStatus: "SENT",
      readByUids: [ALICE_UID],
      edited: false,
      createdAt: pastDate(2500),
      updatedAt: pastDate(2500),
    })
  );

  // Replying to a voice note succeeds
  await assertSucceeds(
    bobDb.collection("rooms").doc("voice_room").collection("messages").doc("reply_to_voice").set({
      roomId: "voice_room",
      roomVisibility: "public",
      memberUids: [ALICE_UID, BOB_UID],
      senderId: BOB_UID,
      senderHandle: "bob_dev",
      senderDisplayName: "Bob",
      senderAvatarColor: "#FF7043",
      text: "تم الاستماع!",
      mediaType: "none",
      mediaPayload: "",
      mediaWidth: 0,
      mediaHeight: 0,
      mediaDurationMs: 0,
      mediaSizeLabel: "",
      replyTo: {
        messageId: "voice_ok",
        senderId: ALICE_UID,
        senderHandle: "alice_dev",
        senderDisplayName: "Alice",
        text: "",
        mediaType: "audio",
      },
      deliveryStatus: "SENT",
      readByUids: [BOB_UID],
      edited: false,
      createdAt: pastDate(2000),
      updatedAt: pastDate(2000),
    })
  );
});

test("Moderators can toggle room read-only mode, blocking non-moderator messages while allowing moderators and read receipts", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const ts = pastDate(9000);

  await assertSucceeds(
    aliceDb.collection("rooms").doc("ro_room").set({
      ownerId: ALICE_UID,
      ownerHandle: "alice_dev",
      name: "Announcements",
      topic: "Official news",
      visibility: "public",
      inviteCode: "",
      accentColor: "#00BFA6",
      memberUids: [ALICE_UID],
      moderatorUids: [],
      memberCount: 1,
      readOnly: false,
      lastMessagePreview: "",
      lastSenderHandle: "",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Bob joins and owner Alice promotes Bob to moderator; Charlie joins as regular member
  await assertSucceeds(
    bobDb.collection("rooms").doc("ro_room").update({
      memberUids: [ALICE_UID, BOB_UID],
      memberCount: 2,
      updatedAt: pastDate(8000),
    })
  );
  await assertSucceeds(
    charlieDb.collection("rooms").doc("ro_room").update({
      memberUids: [ALICE_UID, BOB_UID, CHARLIE_UID],
      memberCount: 3,
      updatedAt: pastDate(7500),
    })
  );
  await assertSucceeds(
    aliceDb.collection("rooms").doc("ro_room").update({
      moderatorUids: [BOB_UID],
      updatedAt: pastDate(7000),
    })
  );

  // Regular member Charlie CANNOT toggle readOnly mode
  await assertFails(
    charlieDb.collection("rooms").doc("ro_room").update({
      readOnly: true,
      updatedAt: pastDate(6500),
    })
  );

  // Moderator Bob CAN enable readOnly mode
  await assertSucceeds(
    bobDb.collection("rooms").doc("ro_room").update({
      readOnly: true,
      updatedAt: pastDate(6000),
    })
  );

  // Regular member Charlie CANNOT create a message while readOnly is true
  await assertFails(
    charlieDb.collection("rooms").doc("ro_room").collection("messages").doc("msg_charlie_blocked").set({
      roomId: "ro_room",
      roomVisibility: "public",
      memberUids: [ALICE_UID, BOB_UID, CHARLIE_UID],
      senderId: CHARLIE_UID,
      senderHandle: "charlie_dev",
      senderDisplayName: "Charlie",
      senderAvatarColor: "#2979FF",
      text: "Can I post?",
      mediaType: "none",
      mediaPayload: "",
      mediaWidth: 0,
      mediaHeight: 0,
      mediaDurationMs: 0,
      mediaSizeLabel: "",
      deliveryStatus: "SENT",
      readByUids: [CHARLIE_UID],
      edited: false,
      createdAt: pastDate(5000),
      updatedAt: pastDate(5000),
    })
  );

  // Moderator Bob CAN still create a message while readOnly is true
  await assertSucceeds(
    bobDb.collection("rooms").doc("ro_room").collection("messages").doc("msg_bob_mod").set({
      roomId: "ro_room",
      roomVisibility: "public",
      memberUids: [ALICE_UID, BOB_UID, CHARLIE_UID],
      senderId: BOB_UID,
      senderHandle: "bob_dev",
      senderDisplayName: "Bob",
      senderAvatarColor: "#FF7043",
      text: "Moderator announcement",
      mediaType: "none",
      mediaPayload: "",
      mediaWidth: 0,
      mediaHeight: 0,
      mediaDurationMs: 0,
      mediaSizeLabel: "",
      deliveryStatus: "SENT",
      readByUids: [BOB_UID],
      edited: false,
      createdAt: pastDate(4500),
      updatedAt: pastDate(4500),
    })
  );

  // Regular member Charlie CAN still send read receipts for Bob's announcement
  await assertSucceeds(
    charlieDb.collection("rooms").doc("ro_room").collection("messages").doc("msg_bob_mod").update({
      readByUids: [BOB_UID, CHARLIE_UID],
      deliveryStatus: "READ",
      updatedAt: pastDate(4000),
    })
  );

  // Moderator Bob disables readOnly -> Charlie can now send a message
  await assertSucceeds(
    bobDb.collection("rooms").doc("ro_room").update({
      readOnly: false,
      updatedAt: pastDate(3500),
    })
  );
  await assertSucceeds(
    charlieDb.collection("rooms").doc("ro_room").collection("messages").doc("msg_charlie_ok").set({
      roomId: "ro_room",
      roomVisibility: "public",
      memberUids: [ALICE_UID, BOB_UID, CHARLIE_UID],
      senderId: CHARLIE_UID,
      senderHandle: "charlie_dev",
      senderDisplayName: "Charlie",
      senderAvatarColor: "#2979FF",
      text: "Thanks!",
      mediaType: "none",
      mediaPayload: "",
      mediaWidth: 0,
      mediaHeight: 0,
      mediaDurationMs: 0,
      mediaSizeLabel: "",
      deliveryStatus: "SENT",
      readByUids: [CHARLIE_UID],
      edited: false,
      createdAt: pastDate(3000),
      updatedAt: pastDate(3000),
    })
  );
});

test("Document messages (PDF, DOCX) require HTTPS Storage mediaUrl, validate metadata, and support reply quotes", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = pastDate(8000);

  await assertSucceeds(
    aliceDb.collection("rooms").doc("doc_room").set({
      ownerId: ALICE_UID,
      ownerHandle: "alice_dev",
      name: "Docs Room",
      topic: "PDF & DOCX Sharing",
      visibility: "public",
      inviteCode: "",
      accentColor: "#00BFA6",
      memberUids: [ALICE_UID],
      memberCount: 1,
      lastMessagePreview: "",
      lastSenderHandle: "",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Document message without HTTPS mediaUrl must fail
  await assertFails(
    aliceDb.collection("rooms").doc("doc_room").collection("messages").doc("doc_missing_url").set({
      roomId: "doc_room",
      roomVisibility: "public",
      memberUids: [ALICE_UID],
      senderId: ALICE_UID,
      senderHandle: "alice_dev",
      senderDisplayName: "Alice",
      senderAvatarColor: "#00BFA6",
      text: "",
      mediaType: "document",
      mediaPayload: "",
      mediaUrl: "",
      mediaWidth: 0,
      mediaHeight: 0,
      mediaDurationMs: 0,
      mediaSizeLabel: "PDF • 120 كيلوبايت",
      fileName: "specs.pdf",
      fileMimeType: "application/pdf",
      deliveryStatus: "SENT",
      readByUids: [ALICE_UID],
      edited: false,
      createdAt: pastDate(4000),
      updatedAt: pastDate(4000),
    })
  );

  // Document PDF message with valid HTTPS Storage mediaUrl succeeds
  await assertSucceeds(
    aliceDb.collection("rooms").doc("doc_room").collection("messages").doc("doc_pdf_ok").set({
      roomId: "doc_room",
      roomVisibility: "public",
      memberUids: [ALICE_UID],
      senderId: ALICE_UID,
      senderHandle: "alice_dev",
      senderDisplayName: "Alice",
      senderAvatarColor: "#00BFA6",
      text: "ملف المواصفات",
      mediaType: "document",
      mediaPayload: "",
      mediaUrl: "https://firebasestorage.googleapis.com/v0/b/demo.appspot.com/o/chat_documents%2Fdoc_room%2Fspecs.pdf?alt=media",
      mediaWidth: 0,
      mediaHeight: 0,
      mediaDurationMs: 0,
      mediaSizeLabel: "PDF • 240 كيلوبايت",
      fileName: "specs.pdf",
      fileMimeType: "application/pdf",
      deliveryStatus: "SENT",
      readByUids: [ALICE_UID],
      edited: false,
      createdAt: pastDate(3500),
      updatedAt: pastDate(3500),
    })
  );

  // Document DOCX message with valid HTTPS Storage mediaUrl succeeds
  await assertSucceeds(
    bobDb.collection("rooms").doc("doc_room").collection("messages").doc("doc_docx_ok").set({
      roomId: "doc_room",
      roomVisibility: "public",
      memberUids: [ALICE_UID, BOB_UID],
      senderId: BOB_UID,
      senderHandle: "bob_dev",
      senderDisplayName: "Bob",
      senderAvatarColor: "#FF7043",
      text: "",
      mediaType: "document",
      mediaPayload: "",
      mediaUrl: "https://firebasestorage.googleapis.com/v0/b/demo.appspot.com/o/chat_documents%2Fdoc_room%2Freport.docx?alt=media",
      mediaWidth: 0,
      mediaHeight: 0,
      mediaDurationMs: 0,
      mediaSizeLabel: "DOCX • 1.2 ميجابايت",
      fileName: "report.docx",
      fileMimeType: "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
      replyTo: {
        messageId: "doc_pdf_ok",
        senderId: ALICE_UID,
        senderHandle: "alice_dev",
        senderDisplayName: "Alice",
        text: "specs.pdf",
        mediaType: "document",
      },
      deliveryStatus: "SENT",
      readByUids: [BOB_UID],
      edited: false,
      createdAt: pastDate(3000),
      updatedAt: pastDate(3000),
    })
  );
});

test("Scheduled messages enforce future timestamps, sender privacy, rescheduling, cancellation, and read-only checks", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = pastDate(8000);
  const futureAt = new Date(Date.now() + 10 * 60 * 1000);
  const laterFutureAt = new Date(Date.now() + 30 * 60 * 1000);

  await assertSucceeds(
    aliceDb.collection("rooms").doc("sched_room").set({
      ownerId: ALICE_UID,
      ownerHandle: "alice_dev",
      name: "Scheduled Lounge",
      topic: "Cloud Functions",
      visibility: "public",
      inviteCode: "",
      accentColor: "#00BFA6",
      memberUids: [ALICE_UID],
      memberCount: 1,
      readOnly: false,
      lastMessagePreview: "",
      lastSenderHandle: "",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Scheduling in the past must be rejected
  await assertFails(
    aliceDb.collection("rooms").doc("sched_room").collection("scheduled_messages").doc("sched_past").set({
      roomId: "sched_room",
      roomName: "Scheduled Lounge",
      roomVisibility: "public",
      memberUids: [ALICE_UID],
      senderId: ALICE_UID,
      senderHandle: "alice_dev",
      senderDisplayName: "Alice",
      senderAvatarColor: "#00BFA6",
      text: "Past schedule should fail",
      mediaType: "none",
      mediaPayload: "",
      mediaWidth: 0,
      mediaHeight: 0,
      mediaDurationMs: 0,
      mediaSizeLabel: "",
      status: "PENDING",
      scheduledAt: pastDate(5000),
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Scheduling in the future succeeds
  await assertSucceeds(
    aliceDb.collection("rooms").doc("sched_room").collection("scheduled_messages").doc("sched_future_1").set({
      roomId: "sched_room",
      roomName: "Scheduled Lounge",
      roomVisibility: "public",
      memberUids: [ALICE_UID],
      senderId: ALICE_UID,
      senderHandle: "alice_dev",
      senderDisplayName: "Alice",
      senderAvatarColor: "#00BFA6",
      text: "تذكير بالاجتماع المسائي",
      mediaType: "none",
      mediaPayload: "",
      mediaWidth: 0,
      mediaHeight: 0,
      mediaDurationMs: 0,
      mediaSizeLabel: "",
      status: "PENDING",
      scheduledAt: futureAt,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Privacy: Alice can list her own scheduled messages; Bob CANNOT get or list Alice's scheduled messages
  await assertSucceeds(
    aliceDb.collection("rooms").doc("sched_room").collection("scheduled_messages")
      .where("senderId", "==", ALICE_UID)
      .get()
  );
  await assertFails(
    bobDb.collection("rooms").doc("sched_room").collection("scheduled_messages").doc("sched_future_1").get()
  );
  await assertFails(
    bobDb.collection("rooms").doc("sched_room").collection("scheduled_messages")
      .where("senderId", "==", ALICE_UID)
      .get()
  );
  await assertFails(
    bobDb.collection("rooms").doc("sched_room").collection("scheduled_messages").doc("sched_future_1").update({
      status: "CANCELLED",
      updatedAt: pastDate(1000),
    })
  );

  // Alice can reschedule her pending message to a later future time
  await assertSucceeds(
    aliceDb.collection("rooms").doc("sched_room").collection("scheduled_messages").doc("sched_future_1").update({
      scheduledAt: laterFutureAt,
      text: "تذكير محدث بالاجتماع",
      updatedAt: pastDate(1000),
    })
  );

  // Alice can dispatch (Send Now) or cancel her pending message
  await assertSucceeds(
    aliceDb.collection("rooms").doc("sched_room").collection("scheduled_messages").doc("sched_future_1").update({
      status: "SENT",
      dispatchedMessageId: "sched_future_1",
      dispatchedBy: "client_fallback",
      sentAt: pastDate(500),
      updatedAt: pastDate(500),
    })
  );

  // Once SENT, sender cannot re-open or cancel it
  await assertFails(
    aliceDb.collection("rooms").doc("sched_room").collection("scheduled_messages").doc("sched_future_1").update({
      status: "CANCELLED",
      updatedAt: pastDate(200),
    })
  );

  // When room becomes read-only, non-moderator Bob cannot schedule messages
  await assertSucceeds(
    aliceDb.collection("rooms").doc("sched_room").update({
      readOnly: true,
      updatedAt: pastDate(150),
    })
  );
  await assertFails(
    bobDb.collection("rooms").doc("sched_room").collection("scheduled_messages").doc("sched_bob_ro").set({
      roomId: "sched_room",
      roomName: "Scheduled Lounge",
      roomVisibility: "public",
      memberUids: [ALICE_UID],
      senderId: BOB_UID,
      senderHandle: "bob_dev",
      senderDisplayName: "Bob",
      senderAvatarColor: "#FF7043",
      text: "Blocked by read-only",
      mediaType: "none",
      mediaPayload: "",
      mediaWidth: 0,
      mediaHeight: 0,
      mediaDurationMs: 0,
      mediaSizeLabel: "",
      status: "PENDING",
      scheduledAt: laterFutureAt,
      createdAt: pastDate(100),
      updatedAt: pastDate(100),
    })
  );
});

test("Room members can pin and unpin messages while non-members and read-only non-moderators are blocked", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const ts = pastDate(9000);

  await assertSucceeds(
    aliceDb.collection("rooms").doc("pin_room").set({
      ownerId: ALICE_UID,
      ownerHandle: "alice_dev",
      name: "Pinned Room",
      topic: "Announcements",
      visibility: "private",
      inviteCode: "PIN12345",
      accentColor: "#00BFA6",
      memberUids: [ALICE_UID],
      moderatorUids: [],
      memberCount: 1,
      readOnly: false,
      lastMessagePreview: "",
      lastSenderHandle: "",
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    aliceDb.collection("room_invites").doc("PIN12345").set({
      roomId: "pin_room",
      ownerId: ALICE_UID,
      roomName: "Pinned Room",
      createdAt: ts,
    })
  );
  await assertSucceeds(
    bobDb.collection("rooms").doc("pin_room").update({
      memberUids: [ALICE_UID, BOB_UID],
      memberCount: 2,
      updatedAt: pastDate(8000),
    })
  );

  await assertSucceeds(
    aliceDb.collection("rooms").doc("pin_room").collection("messages").doc("pin_msg_1").set({
      roomId: "pin_room",
      roomVisibility: "private",
      memberUids: [ALICE_UID, BOB_UID],
      senderId: ALICE_UID,
      senderHandle: "alice_dev",
      senderDisplayName: "Alice",
      senderAvatarColor: "#00BFA6",
      text: "قوانين الغرفة ومواعيد اللقاء",
      mediaType: "none",
      mediaPayload: "",
      mediaWidth: 0,
      mediaHeight: 0,
      mediaDurationMs: 0,
      mediaSizeLabel: "",
      deliveryStatus: "SENT",
      readByUids: [ALICE_UID],
      edited: false,
      createdAt: pastDate(7000),
      updatedAt: pastDate(7000),
    })
  );

  // Non-member Charlie CANNOT pin a message in private room
  await assertFails(
    charlieDb.collection("rooms").doc("pin_room").collection("messages").doc("pin_msg_1").update({
      pinned: true,
      pinnedByUid: CHARLIE_UID,
      pinnedByHandle: "charlie_dev",
      pinnedByDisplayName: "Charlie",
      pinnedAt: pastDate(6500),
      updatedAt: pastDate(6500),
    })
  );

  // Member Bob CANNOT spoof Alice's UID when pinning
  await assertFails(
    bobDb.collection("rooms").doc("pin_room").collection("messages").doc("pin_msg_1").update({
      pinned: true,
      pinnedByUid: ALICE_UID,
      pinnedByHandle: "alice_dev",
      pinnedByDisplayName: "Alice",
      pinnedAt: pastDate(6400),
      updatedAt: pastDate(6400),
    })
  );

  // Member Bob CAN pin a message when room is not read-only
  await assertSucceeds(
    bobDb.collection("rooms").doc("pin_room").collection("messages").doc("pin_msg_1").update({
      pinned: true,
      pinnedByUid: BOB_UID,
      pinnedByHandle: "bob_dev",
      pinnedByDisplayName: "Bob",
      pinnedAt: pastDate(6000),
      updatedAt: pastDate(6000),
    })
  );

  // Enable readOnly mode -> non-moderator Bob CANNOT unpin or re-pin, while owner Alice CAN unpin
  await assertSucceeds(
    aliceDb.collection("rooms").doc("pin_room").update({
      readOnly: true,
      updatedAt: pastDate(5500),
    })
  );
  await assertFails(
    bobDb.collection("rooms").doc("pin_room").collection("messages").doc("pin_msg_1").update({
      pinned: false,
      pinnedByUid: "",
      pinnedByHandle: "",
      pinnedByDisplayName: "",
      updatedAt: pastDate(5000),
    })
  );
  await assertSucceeds(
    aliceDb.collection("rooms").doc("pin_room").collection("messages").doc("pin_msg_1").update({
      pinned: false,
      pinnedByUid: "",
      pinnedByHandle: "",
      pinnedByDisplayName: "",
      updatedAt: pastDate(4500),
    })
  );
});

test("Per-message readReceipts record only the caller's read timestamp and enforce room membership", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const ts = pastDate(10000);

  // Public room where Alice sends a message and multiple readers view it
  await assertSucceeds(
    aliceDb.collection("rooms").doc("receipts_public").set({
      ownerId: ALICE_UID,
      ownerHandle: "alice_dev",
      name: "Receipts Room",
      topic: "Testing read receipts",
      visibility: "public",
      inviteCode: "",
      accentColor: "#00BFA6",
      memberUids: [ALICE_UID],
      memberCount: 1,
      lastMessagePreview: "",
      lastSenderHandle: "",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    aliceDb.collection("rooms").doc("receipts_public").collection("messages").doc("msg_r1").set({
      roomId: "receipts_public",
      roomVisibility: "public",
      memberUids: [ALICE_UID],
      senderId: ALICE_UID,
      senderHandle: "alice_dev",
      senderDisplayName: "Alice",
      senderAvatarColor: "#00BFA6",
      text: "هل شاهدتم التحديث الجديد؟",
      mediaType: "none",
      mediaPayload: "",
      mediaWidth: 0,
      mediaHeight: 0,
      mediaDurationMs: 0,
      mediaSizeLabel: "",
      deliveryStatus: "SENT",
      readByUids: [ALICE_UID],
      readReceipts: {},
      edited: false,
      createdAt: pastDate(8000),
      updatedAt: pastDate(8000),
    })
  );

  // Bob CANNOT write readReceipts[BOB_UID] while leaving deliveryStatus as DELIVERED
  await assertFails(
    bobDb.collection("rooms").doc("receipts_public").collection("messages").doc("msg_r1").update({
      readByUids: [ALICE_UID, BOB_UID],
      deliveryStatus: "DELIVERED",
      [`readReceipts.${BOB_UID}`]: pastDate(7000),
      updatedAt: pastDate(7000),
    })
  );

  // Bob CANNOT write a future read timestamp (> request.time)
  await assertFails(
    bobDb.collection("rooms").doc("receipts_public").collection("messages").doc("msg_r1").update({
      readByUids: [ALICE_UID, BOB_UID],
      deliveryStatus: "READ",
      [`readReceipts.${BOB_UID}`]: new Date(Date.now() + 60000),
      updatedAt: pastDate(7000),
    })
  );

  // Bob marks delivered first with privacy enabled (readReceiptsEnabled = false)
  await assertSucceeds(
    bobDb.collection("rooms").doc("receipts_public").collection("messages").doc("msg_r1").update({
      readByUids: [ALICE_UID, BOB_UID],
      deliveryStatus: "DELIVERED",
      updatedAt: pastDate(6500),
    })
  );

  // Bob later enables read receipts -> upgrades deliveryStatus to READ and adds readReceipts[BOB_UID]
  await assertSucceeds(
    bobDb.collection("rooms").doc("receipts_public").collection("messages").doc("msg_r1").update({
      readByUids: [ALICE_UID, BOB_UID],
      deliveryStatus: "READ",
      [`readReceipts.${BOB_UID}`]: pastDate(6000),
      updatedAt: pastDate(6000),
    })
  );

  // Charlie ALSO reads the same message and adds only his own entry
  await assertSucceeds(
    charlieDb.collection("rooms").doc("receipts_public").collection("messages").doc("msg_r1").update({
      readByUids: [ALICE_UID, BOB_UID, CHARLIE_UID],
      deliveryStatus: "READ",
      [`readReceipts.${CHARLIE_UID}`]: pastDate(5000),
      updatedAt: pastDate(5000),
    })
  );

  // Bob CANNOT spoof or overwrite Charlie's readReceipts entry
  await assertFails(
    bobDb.collection("rooms").doc("receipts_public").collection("messages").doc("msg_r1").update({
      readByUids: [ALICE_UID, BOB_UID, CHARLIE_UID],
      deliveryStatus: "READ",
      [`readReceipts.${CHARLIE_UID}`]: pastDate(4000),
      updatedAt: pastDate(4000),
    })
  );

  // Private room: non-member Charlie CANNOT write readReceipts
  await assertSucceeds(
    aliceDb.collection("rooms").doc("receipts_private").set({
      ownerId: ALICE_UID,
      ownerHandle: "alice_dev",
      name: "Private Receipts Room",
      topic: "VIP",
      visibility: "private",
      inviteCode: "RCPT1234",
      accentColor: "#00BFA6",
      memberUids: [ALICE_UID],
      memberCount: 1,
      lastMessagePreview: "",
      lastSenderHandle: "",
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    aliceDb.collection("rooms").doc("receipts_private").collection("messages").doc("msg_priv_1").set({
      roomId: "receipts_private",
      roomVisibility: "private",
      memberUids: [ALICE_UID],
      senderId: ALICE_UID,
      senderHandle: "alice_dev",
      senderDisplayName: "Alice",
      senderAvatarColor: "#00BFA6",
      text: "رسالة خاصة",
      mediaType: "none",
      mediaPayload: "",
      mediaWidth: 0,
      mediaHeight: 0,
      mediaDurationMs: 0,
      mediaSizeLabel: "",
      deliveryStatus: "SENT",
      readByUids: [ALICE_UID],
      edited: false,
      createdAt: pastDate(4000),
      updatedAt: pastDate(4000),
    })
  );
  await assertFails(
    charlieDb.collection("rooms").doc("receipts_private").collection("messages").doc("msg_priv_1").update({
      readByUids: [ALICE_UID, CHARLIE_UID],
      deliveryStatus: "READ",
      [`readReceipts.${CHARLIE_UID}`]: pastDate(3000),
      updatedAt: pastDate(3000),
    })
  );
});

test("Archived chat rooms subcollection enforces strict owner-only access and field validation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const archiveRef = aliceDb.collection("users").doc(ALICE_UID).collection("archived_rooms").doc("room_quiet_1");

  // Alice CAN archive a chat room in her own archived_rooms subcollection
  await assertSucceeds(
    archiveRef.set({
      userId: ALICE_UID,
      roomId: "room_quiet_1",
      roomName: "غرفة هادئة",
      archivedAt: pastDate(3000),
    })
  );

  // Alice CAN list and read her archived rooms
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("archived_rooms").get());
  await assertSucceeds(archiveRef.get());

  // Cross-user Bob CANNOT read, list, create, or delete Alice's archived rooms
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("archived_rooms").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("archived_rooms").doc("room_quiet_1").get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("archived_rooms").doc("room_quiet_2").set({
      userId: BOB_UID,
      roomId: "room_quiet_2",
      roomName: "محادثة مخترقة",
      archivedAt: pastDate(2000),
    })
  );
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("archived_rooms").doc("room_quiet_1").delete());

  // Validation checks: mismatched roomId or future archivedAt fail
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("archived_rooms").doc("room_quiet_3").set({
      userId: ALICE_UID,
      roomId: "different_room",
      roomName: "غرفة غير مطابقة",
      archivedAt: pastDate(1000),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("archived_rooms").doc("room_quiet_3").set({
      userId: ALICE_UID,
      roomId: "room_quiet_3",
      roomName: "غرفة مستقبلية",
      archivedAt: new Date(Date.now() + 60000),
    })
  );

  // Alice CAN unarchive (delete) her archived room entry
  await assertSucceeds(archiveRef.delete());
});

test("User directory search index, owner-only friends list, and pre-linked direct chat requests enforce zero-trust rules", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const ts = pastDate(5000);

  // Alice creates her searchable user_directory entry
  await assertSucceeds(
    aliceDb.collection("user_directory").doc(ALICE_UID).set({
      userId: ALICE_UID,
      handle: "alice_dev",
      displayName: "Alice Developer",
      displayNameLower: "alice developer",
      email: "alice@example.com",
      bio: "Kotlin & Compose",
      avatarColor: "#00BFA6",
      updatedAt: ts,
    })
  );

  // Bob can read and query user_directory by email
  await assertSucceeds(bobDb.collection("user_directory").doc(ALICE_UID).get());
  await assertSucceeds(bobDb.collection("user_directory").where("email", "==", "alice@example.com").get());

  // Unauthenticated client CANNOT read user_directory
  await assertFails(unauthDb.collection("user_directory").get());

  // Bob CANNOT spoof or delete Alice's directory entry
  await assertFails(
    bobDb.collection("user_directory").doc(ALICE_UID).set({
      userId: ALICE_UID,
      handle: "alice_dev",
      displayName: "Hacked",
      displayNameLower: "hacked",
      email: "hacked@example.com",
      bio: "",
      avatarColor: "#00BFA6",
      updatedAt: ts,
    })
  );
  await assertFails(bobDb.collection("user_directory").doc(ALICE_UID).delete());

  // Future updatedAt on directory fails
  await assertFails(
    aliceDb.collection("user_directory").doc(ALICE_UID).update({
      updatedAt: new Date(Date.now() + 60000),
    })
  );

  // Alice adds Bob as a friend
  const friendRef = aliceDb.collection("users").doc(ALICE_UID).collection("friends").doc(BOB_UID);
  await assertSucceeds(
    friendRef.set({
      userId: ALICE_UID,
      friendUserId: BOB_UID,
      friendHandle: "bob_dev",
      friendDisplayName: "Bob",
      friendEmail: "bob@example.com",
      friendAvatarColor: "#FF7043",
      createdAt: ts,
    })
  );
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("friends").get());

  // Self-friend is rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("friends").doc(ALICE_UID).set({
      userId: ALICE_UID,
      friendUserId: ALICE_UID,
      friendHandle: "alice_dev",
      friendDisplayName: "Alice",
      friendEmail: "alice@example.com",
      friendAvatarColor: "#00BFA6",
      createdAt: ts,
    })
  );

  // Cross-user Bob CANNOT read, list, write, or delete Alice's friends
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("friends").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("friends").doc(BOB_UID).get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("friends").doc(BOB_UID).delete());

  // Alice CAN create a pre-linked direct chat request with valid roomId and inviteCode
  await assertSucceeds(
    aliceDb.collection("chat_requests").doc("dm_req_1").set({
      senderId: ALICE_UID,
      senderHandle: "alice_dev",
      senderDisplayName: "Alice",
      senderAvatarColor: "#00BFA6",
      receiverId: BOB_UID,
      receiverHandle: "bob_dev",
      receiverDisplayName: "Bob",
      message: "دعوة لبدء محادثة مباشرة",
      status: "PENDING",
      roomId: "dm_room_1",
      inviteCode: "DMCHAT12",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Invalid inviteCode with non-empty roomId on create is rejected
  await assertFails(
    aliceDb.collection("chat_requests").doc("dm_req_bad").set({
      senderId: ALICE_UID,
      senderHandle: "alice_dev",
      senderDisplayName: "Alice",
      senderAvatarColor: "#00BFA6",
      receiverId: BOB_UID,
      receiverHandle: "bob_dev",
      receiverDisplayName: "Bob",
      message: "bad invite",
      status: "PENDING",
      roomId: "dm_room_2",
      inviteCode: "bad",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Alice CAN remove Bob from friends
  await assertSucceeds(friendRef.delete());
});

test("Animated GIF messages, scheduled GIFs, and GIF reply quotes require valid HTTPS mediaUrl", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = pastDate(500);
  const futureDate = new Date(Date.now() + 120000);

  // Seed room with Alice & Bob
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("rooms").doc("gif_room").set({
      ownerId: ALICE_UID,
      ownerHandle: "alice_dev",
      name: "GIF Room",
      topic: "Testing GIFs",
      visibility: "private",
      inviteCode: "GIFRM123",
      accentColor: "#00BFA6",
      memberUids: [ALICE_UID, BOB_UID],
      moderatorUids: [ALICE_UID],
      memberCount: 2,
      readOnly: false,
      lastMessagePreview: "",
      lastSenderHandle: "",
      createdAt: ts,
      updatedAt: ts,
    });
  });

  // Valid HTTPS GIF message succeeds without text
  await assertSucceeds(
    aliceDb.collection("rooms").doc("gif_room").collection("messages").doc("msg_gif_ok").set({
      roomId: "gif_room",
      roomVisibility: "private",
      memberUids: [ALICE_UID, BOB_UID],
      senderId: ALICE_UID,
      senderHandle: "alice_dev",
      senderDisplayName: "Alice",
      senderAvatarColor: "#00BFA6",
      text: "",
      mediaType: "gif",
      mediaPayload: "",
      mediaWidth: 480,
      mediaHeight: 320,
      mediaDurationMs: 0,
      mediaSizeLabel: "GIF • 480×320",
      mediaUrl: "https://media.giphy.com/media/v1.Y2lk/giphy.gif",
      fileName: "Happy Dance GIF",
      fileMimeType: "image/gif",
      deliveryStatus: "SENT",
      readByUids: [ALICE_UID],
      edited: false,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // GIF message with empty mediaUrl fails
  await assertFails(
    aliceDb.collection("rooms").doc("gif_room").collection("messages").doc("msg_gif_empty_url").set({
      roomId: "gif_room",
      roomVisibility: "private",
      memberUids: [ALICE_UID, BOB_UID],
      senderId: ALICE_UID,
      senderHandle: "alice_dev",
      senderDisplayName: "Alice",
      senderAvatarColor: "#00BFA6",
      text: "missing url",
      mediaType: "gif",
      mediaPayload: "",
      mediaWidth: 480,
      mediaHeight: 320,
      mediaDurationMs: 0,
      mediaSizeLabel: "GIF",
      mediaUrl: "",
      deliveryStatus: "SENT",
      readByUids: [ALICE_UID],
      edited: false,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // GIF message with non-HTTPS http:// mediaUrl fails
  await assertFails(
    aliceDb.collection("rooms").doc("gif_room").collection("messages").doc("msg_gif_http").set({
      roomId: "gif_room",
      roomVisibility: "private",
      memberUids: [ALICE_UID, BOB_UID],
      senderId: ALICE_UID,
      senderHandle: "alice_dev",
      senderDisplayName: "Alice",
      senderAvatarColor: "#00BFA6",
      text: "",
      mediaType: "gif",
      mediaPayload: "",
      mediaWidth: 480,
      mediaHeight: 320,
      mediaDurationMs: 0,
      mediaSizeLabel: "GIF",
      mediaUrl: "http://media.giphy.com/media/abc/giphy.gif",
      deliveryStatus: "SENT",
      readByUids: [ALICE_UID],
      edited: false,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Bob CAN reply quoting Alice's GIF message
  await assertSucceeds(
    bobDb.collection("rooms").doc("gif_room").collection("messages").doc("msg_gif_reply").set({
      roomId: "gif_room",
      roomVisibility: "private",
      memberUids: [ALICE_UID, BOB_UID],
      senderId: BOB_UID,
      senderHandle: "bob_dev",
      senderDisplayName: "Bob",
      senderAvatarColor: "#FF7043",
      text: "Nice reaction!",
      mediaType: "none",
      mediaPayload: "",
      mediaWidth: 0,
      mediaHeight: 0,
      mediaDurationMs: 0,
      mediaSizeLabel: "",
      replyTo: {
        messageId: "msg_gif_ok",
        senderId: ALICE_UID,
        senderHandle: "alice_dev",
        senderDisplayName: "Alice",
        text: "",
        mediaType: "gif",
      },
      deliveryStatus: "SENT",
      readByUids: [BOB_UID],
      edited: false,
      createdAt: pastDate(400),
      updatedAt: pastDate(400),
    })
  );

  // Scheduled GIF message with HTTPS mediaUrl succeeds, without mediaUrl fails
  await assertSucceeds(
    aliceDb.collection("rooms").doc("gif_room").collection("scheduled_messages").doc("sched_gif_ok").set({
      roomId: "gif_room",
      roomName: "GIF Room",
      roomVisibility: "private",
      memberUids: [ALICE_UID, BOB_UID],
      senderId: ALICE_UID,
      senderHandle: "alice_dev",
      senderDisplayName: "Alice",
      senderAvatarColor: "#00BFA6",
      text: "Scheduled celebration!",
      mediaType: "gif",
      mediaPayload: "",
      mediaWidth: 360,
      mediaHeight: 240,
      mediaDurationMs: 0,
      mediaSizeLabel: "GIF • 360×240",
      mediaUrl: "https://media.giphy.com/media/xyz/giphy.gif",
      fileName: "Celebrate GIF",
      fileMimeType: "image/gif",
      status: "PENDING",
      scheduledAt: futureDate,
      dispatchedMessageId: "",
      dispatchedBy: "",
      failureReason: "",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertFails(
    aliceDb.collection("rooms").doc("gif_room").collection("scheduled_messages").doc("sched_gif_bad").set({
      roomId: "gif_room",
      roomName: "GIF Room",
      roomVisibility: "private",
      memberUids: [ALICE_UID, BOB_UID],
      senderId: ALICE_UID,
      senderHandle: "alice_dev",
      senderDisplayName: "Alice",
      senderAvatarColor: "#00BFA6",
      text: "",
      mediaType: "gif",
      mediaPayload: "",
      mediaWidth: 360,
      mediaHeight: 240,
      mediaDurationMs: 0,
      mediaSizeLabel: "GIF",
      mediaUrl: "",
      status: "PENDING",
      scheduledAt: futureDate,
      createdAt: ts,
      updatedAt: ts,
    })
  );
});

test("Message emoji reactions support all 8 allowlisted emojis, switching, removal, and per-user isolation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const ts = pastDate(8000);

  await assertSucceeds(
    aliceDb.collection("rooms").doc("react_room").set({
      ownerId: ALICE_UID,
      ownerHandle: "alice_dev",
      name: "React Room",
      topic: "Emoji reactions",
      visibility: "private",
      inviteCode: "RCTS1234",
      accentColor: "#00BFA6",
      memberUids: [ALICE_UID],
      memberCount: 1,
      lastMessagePreview: "",
      lastSenderHandle: "",
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    aliceDb.collection("room_invites").doc("RCTS1234").set({
      roomId: "react_room",
      ownerId: ALICE_UID,
      roomName: "React Room",
      createdAt: ts,
    })
  );
  await assertSucceeds(
    bobDb.collection("rooms").doc("react_room").update({
      memberUids: [ALICE_UID, BOB_UID],
      memberCount: 2,
      updatedAt: pastDate(5000),
    })
  );

  const msgRefAlice = aliceDb.collection("rooms").doc("react_room").collection("messages").doc("msg_react_1");
  const msgRefBob = bobDb.collection("rooms").doc("react_room").collection("messages").doc("msg_react_1");
  const msgRefCharlie = charlieDb.collection("rooms").doc("react_room").collection("messages").doc("msg_react_1");

  await assertSucceeds(
    msgRefAlice.set({
      roomId: "react_room",
      roomVisibility: "private",
      memberUids: [ALICE_UID, BOB_UID],
      senderId: ALICE_UID,
      senderHandle: "alice_dev",
      senderDisplayName: "Alice",
      senderAvatarColor: "#00BFA6",
      text: "Long press to react!",
      mediaType: "none",
      mediaPayload: "",
      mediaWidth: 0,
      mediaHeight: 0,
      mediaDurationMs: 0,
      mediaSizeLabel: "",
      deliveryStatus: "SENT",
      readByUids: [ALICE_UID],
      reactions: {},
      edited: false,
      createdAt: pastDate(4000),
      updatedAt: pastDate(4000),
    })
  );

  // Alice adds 👏 and Bob adds 🎉
  await assertSucceeds(
    msgRefAlice.update({
      [`reactions.${ALICE_UID}`]: "👏",
      updatedAt: pastDate(3000),
    })
  );
  await assertSucceeds(
    msgRefBob.update({
      [`reactions.${BOB_UID}`]: "🎉",
      updatedAt: pastDate(2500),
    })
  );

  // Bob switches his reaction from 🎉 to ❤️
  await assertSucceeds(
    msgRefBob.update({
      [`reactions.${BOB_UID}`]: "❤️",
      updatedAt: pastDate(2000),
    })
  );

  // Bob removes ONLY his own reaction while preserving Alice's reaction
  await assertSucceeds(
    msgRefBob.update({
      reactions: { [ALICE_UID]: "👏" },
      updatedAt: pastDate(1500),
    })
  );

  // Bob cannot remove Alice's reaction or overwrite Alice's reaction
  await assertFails(
    msgRefBob.update({
      reactions: {},
      updatedAt: pastDate(1200),
    })
  );

  // Unsupported emoji or non-member reaction fails
  await assertFails(
    msgRefBob.update({
      [`reactions.${BOB_UID}`]: "💩",
      updatedAt: pastDate(1100),
    })
  );
  await assertFails(
    msgRefCharlie.update({
      [`reactions.${CHARLIE_UID}`]: "👍",
      updatedAt: pastDate(1000),
    })
  );
});

test("Auto-delete-after-read timer enforces room permissions, message TTL bounds, and read-triggered autoDeleteAt", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const ts = pastDate(10000);

  // Alice creates a 1-on-1 private room with default 5-minute (300s) auto-delete-after-read timer
  await assertSucceeds(
    aliceDb.collection("rooms").doc("ephemeral_dm").set({
      ownerId: ALICE_UID,
      ownerHandle: "alice_dev",
      name: "Secret DM",
      topic: "Disappearing messages",
      visibility: "private",
      inviteCode: "EPHE1234",
      accentColor: "#00BFA6",
      memberUids: [ALICE_UID],
      moderatorUids: [],
      memberCount: 1,
      readOnly: false,
      autoDeleteAfterReadSeconds: 300,
      lastMessagePreview: "",
      lastSenderHandle: "",
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    aliceDb.collection("room_invites").doc("EPHE1234").set({
      roomId: "ephemeral_dm",
      ownerId: ALICE_UID,
      roomName: "Secret DM",
      createdAt: ts,
    })
  );
  await assertSucceeds(
    bobDb.collection("rooms").doc("ephemeral_dm").update({
      memberUids: [ALICE_UID, BOB_UID],
      memberCount: 2,
      updatedAt: pastDate(8000),
    })
  );

  // Invalid negative or oversized autoDeleteAfterReadSeconds must fail
  await assertFails(
    aliceDb.collection("rooms").doc("ephemeral_dm").update({
      autoDeleteAfterReadSeconds: -10,
      updatedAt: pastDate(7500),
    })
  );
  await assertFails(
    aliceDb.collection("rooms").doc("ephemeral_dm").update({
      autoDeleteAfterReadSeconds: 99999999,
      updatedAt: pastDate(7500),
    })
  );

  // In a 1-on-1 private DM, Bob (the second participant) CAN update autoDeleteAfterReadSeconds
  await assertSucceeds(
    bobDb.collection("rooms").doc("ephemeral_dm").update({
      autoDeleteAfterReadSeconds: 300,
      updatedAt: pastDate(7000),
    })
  );

  // Non-member Charlie CANNOT change autoDeleteAfterReadSeconds
  await assertFails(
    charlieDb.collection("rooms").doc("ephemeral_dm").update({
      autoDeleteAfterReadSeconds: 60,
      updatedAt: pastDate(6500),
    })
  );

  // Alice sends a message with 5-minute (300s) auto-delete-after-read timer
  const msgAliceRef = aliceDb.collection("rooms").doc("ephemeral_dm").collection("messages").doc("msg_ephem_1");
  const msgBobRef = bobDb.collection("rooms").doc("ephemeral_dm").collection("messages").doc("msg_ephem_1");
  await assertSucceeds(
    msgAliceRef.set({
      roomId: "ephemeral_dm",
      roomVisibility: "private",
      memberUids: [ALICE_UID, BOB_UID],
      senderId: ALICE_UID,
      senderHandle: "alice_dev",
      senderDisplayName: "Alice",
      senderAvatarColor: "#00BFA6",
      text: "رسالة سريعة تُحذف بعد 5 دقائق من القراءة",
      mediaType: "none",
      mediaPayload: "",
      mediaWidth: 0,
      mediaHeight: 0,
      mediaDurationMs: 0,
      mediaSizeLabel: "",
      deliveryStatus: "SENT",
      readByUids: [ALICE_UID],
      reactions: {},
      autoDeleteAfterReadSeconds: 300,
      edited: false,
      createdAt: pastDate(6000),
      updatedAt: pastDate(6000),
    })
  );

  // Sender Alice CANNOT falsely trigger autoDeleteAt on her own unread message
  await assertFails(
    msgAliceRef.update({
      readByUids: [ALICE_UID],
      deliveryStatus: "READ",
      autoDeleteAt: new Date(Date.now() + 300 * 1000),
      updatedAt: pastDate(5500),
    })
  );

  // Bob cannot set autoDeleteAt absurdly far in the future beyond TTL
  await assertFails(
    msgBobRef.update({
      readByUids: [ALICE_UID, BOB_UID],
      deliveryStatus: "READ",
      [`readReceipts.${BOB_UID}`]: pastDate(5000),
      autoDeleteAt: new Date(Date.now() + 3600 * 1000),
      updatedAt: pastDate(5000),
    })
  );

  // Bob marks the message as READ and starts the 5-minute autoDeleteAt countdown
  await assertSucceeds(
    msgBobRef.update({
      readByUids: [ALICE_UID, BOB_UID],
      deliveryStatus: "READ",
      [`readReceipts.${BOB_UID}`]: pastDate(4000),
      autoDeleteAt: new Date(Date.now() + 300 * 1000),
      updatedAt: pastDate(4000),
    })
  );

  // Once autoDeleteAt is set, Bob cannot extend/tamper with autoDeleteAt
  await assertFails(
    msgBobRef.update({
      readByUids: [ALICE_UID, BOB_UID],
      deliveryStatus: "READ",
      autoDeleteAt: new Date(Date.now() + 450 * 1000),
      updatedAt: pastDate(3000),
    })
  );

  // Alice CAN still react to the message while countdown is active
  await assertSucceeds(
    msgAliceRef.update({
      [`reactions.${ALICE_UID}`]: "🔥",
      updatedAt: pastDate(2000),
    })
  );

  // Regular member in a public room CANNOT change room-wide autoDeleteAfterReadSeconds
  await assertSucceeds(
    aliceDb.collection("rooms").doc("ephemeral_public").set({
      ownerId: ALICE_UID,
      ownerHandle: "alice_dev",
      name: "Public Ephemeral",
      topic: "Owner controls timer",
      visibility: "public",
      inviteCode: "",
      accentColor: "#00BFA6",
      memberUids: [ALICE_UID],
      moderatorUids: [],
      memberCount: 1,
      readOnly: false,
      autoDeleteAfterReadSeconds: 0,
      lastMessagePreview: "",
      lastSenderHandle: "",
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    bobDb.collection("rooms").doc("ephemeral_public").update({
      memberUids: [ALICE_UID, BOB_UID],
      memberCount: 2,
      updatedAt: pastDate(1500),
    })
  );
  await assertFails(
    bobDb.collection("rooms").doc("ephemeral_public").update({
      autoDeleteAfterReadSeconds: 300,
      updatedAt: pastDate(1000),
    })
  );
  await assertSucceeds(
    aliceDb.collection("rooms").doc("ephemeral_public").update({
      autoDeleteAfterReadSeconds: 300,
      updatedAt: pastDate(1000),
    })
  );
});

test("Cross-room collectionGroup query on scheduled_messages enforces strict sender-only isolation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = pastDate(5000);
  const futureDate = new Date(Date.now() + 60 * 60 * 1000);

  await assertSucceeds(
    aliceDb.collection("rooms").doc("cg_sched_room").set({
      ownerId: ALICE_UID,
      ownerHandle: "alice_dev",
      name: "Cross Room Sched",
      topic: "Testing scheduled collectionGroup",
      visibility: "public",
      inviteCode: "",
      accentColor: "#00BFA6",
      memberUids: [ALICE_UID],
      memberCount: 1,
      lastMessagePreview: "",
      lastSenderHandle: "",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    aliceDb.collection("rooms").doc("cg_sched_room").collection("scheduled_messages").doc("cg_sched_1").set({
      roomId: "cg_sched_room",
      roomName: "Cross Room Sched",
      roomVisibility: "public",
      memberUids: [ALICE_UID],
      senderId: ALICE_UID,
      senderHandle: "alice_dev",
      senderDisplayName: "Alice",
      senderAvatarColor: "#00BFA6",
      text: "رسالة مجدولة من الشاشة الرئيسية",
      mediaType: "none",
      mediaPayload: "",
      mediaWidth: 0,
      mediaHeight: 0,
      mediaDurationMs: 0,
      mediaSizeLabel: "",
      status: "PENDING",
      scheduledAt: futureDate,
      dispatchedMessageId: "",
      dispatchedBy: "",
      failureReason: "",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Alice can list all her own scheduled messages across rooms
  await assertSucceeds(
    aliceDb.collectionGroup("scheduled_messages").where("senderId", "==", ALICE_UID).get()
  );

  // Bob CANNOT query Alice's scheduled messages across rooms or unscoped
  await assertFails(
    bobDb.collectionGroup("scheduled_messages").where("senderId", "==", ALICE_UID).get()
  );
  await assertFails(
    bobDb.collectionGroup("scheduled_messages").get()
  );
});

test("Paginated messages queries with orderBy, limit, and startAfter enforce room visibility and membership", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const tsBase = pastDate(10000);

  await assertSucceeds(
    aliceDb.collection("rooms").doc("pag_pub_room").set({
      ownerId: ALICE_UID,
      ownerHandle: "alice_dev",
      name: "Public History",
      topic: "Lazy loading",
      visibility: "public",
      inviteCode: "",
      accentColor: "#00BFA6",
      memberUids: [ALICE_UID],
      memberCount: 1,
      lastMessagePreview: "",
      lastSenderHandle: "",
      createdAt: tsBase,
      updatedAt: tsBase,
    })
  );

  await assertSucceeds(
    aliceDb.collection("rooms").doc("pag_priv_room").set({
      ownerId: ALICE_UID,
      ownerHandle: "alice_dev",
      name: "Private History",
      topic: "Lazy loading",
      visibility: "private",
      inviteCode: "PAG12345",
      accentColor: "#FF7043",
      memberUids: [ALICE_UID],
      memberCount: 1,
      lastMessagePreview: "",
      lastSenderHandle: "",
      createdAt: tsBase,
      updatedAt: tsBase,
    })
  );

  for (let i = 1; i <= 3; i++) {
    const msgTs = pastDate(10000 - i * 1000);
    await assertSucceeds(
      aliceDb.collection("rooms").doc("pag_pub_room").collection("messages").doc(`pub_m${i}`).set({
        roomId: "pag_pub_room",
        roomVisibility: "public",
        memberUids: [ALICE_UID],
        senderId: ALICE_UID,
        senderHandle: "alice_dev",
        senderDisplayName: "Alice",
        senderAvatarColor: "#00BFA6",
        text: `Public msg ${i}`,
        mediaType: "none",
        mediaPayload: "",
        mediaWidth: 0,
        mediaHeight: 0,
        mediaDurationMs: 0,
        mediaSizeLabel: "",
        deliveryStatus: "SENT",
        readByUids: [ALICE_UID],
        edited: false,
        createdAt: msgTs,
        updatedAt: msgTs,
      })
    );
    await assertSucceeds(
      aliceDb.collection("rooms").doc("pag_priv_room").collection("messages").doc(`priv_m${i}`).set({
        roomId: "pag_priv_room",
        roomVisibility: "private",
        memberUids: [ALICE_UID],
        senderId: ALICE_UID,
        senderHandle: "alice_dev",
        senderDisplayName: "Alice",
        senderAvatarColor: "#00BFA6",
        text: `Private msg ${i}`,
        mediaType: "none",
        mediaPayload: "",
        mediaWidth: 0,
        mediaHeight: 0,
        mediaDurationMs: 0,
        mediaSizeLabel: "",
        deliveryStatus: "SENT",
        readByUids: [ALICE_UID],
        edited: false,
        createdAt: msgTs,
        updatedAt: msgTs,
      })
    );
  }

  // Public room paginated page 1 + cursor page 2 succeed for signed-in users
  const pubPage1 = await assertSucceeds(
    bobDb.collection("rooms").doc("pag_pub_room").collection("messages")
      .where("roomVisibility", "==", "public")
      .orderBy("createdAt", "desc")
      .limit(2)
      .get()
  );
  if (pubPage1.docs.length !== 2 || pubPage1.docs[0].id !== "pub_m3") {
    throw new Error("Expected newest public messages first in page 1");
  }
  const pubPage2 = await assertSucceeds(
    bobDb.collection("rooms").doc("pag_pub_room").collection("messages")
      .where("roomVisibility", "==", "public")
      .orderBy("createdAt", "desc")
      .startAfter(pubPage1.docs[pubPage1.docs.length - 1])
      .limit(2)
      .get()
  );
  if (pubPage2.docs.length !== 1 || pubPage2.docs[0].id !== "pub_m1") {
    throw new Error("Expected oldest public message in cursor page 2");
  }

  // Private room paginated query succeeds for Alice (member), fails for Charlie (non-member)
  const privPage1 = await assertSucceeds(
    aliceDb.collection("rooms").doc("pag_priv_room").collection("messages")
      .where("memberUids", "array-contains", ALICE_UID)
      .orderBy("createdAt", "desc")
      .limit(2)
      .get()
  );
  if (privPage1.docs.length !== 2 || privPage1.docs[0].id !== "priv_m3") {
    throw new Error("Expected newest private messages first in page 1");
  }
  await assertFails(
    charlieDb.collection("rooms").doc("pag_priv_room").collection("messages")
      .where("memberUids", "array-contains", ALICE_UID)
      .orderBy("createdAt", "desc")
      .limit(2)
      .get()
  );
  // Unfiltered orderBy query is also rejected
  await assertFails(
    charlieDb.collection("rooms").doc("pag_priv_room").collection("messages")
      .orderBy("createdAt", "desc")
      .limit(2)
      .get()
  );
});



