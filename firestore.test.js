const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_sosia_123";
const BOB_UID = "bob_sosia_456";
const CHARLIE_UID = "charlie_sosia_789";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

const SAMPLE_VECTOR = [0.62, 0.51, 0.58, 0.65, 0.48, 0.55, 0.71, 0.68];
const SAMPLE_LANDMARKS = [
  0.38, 0.36, 0.62, 0.36, 0.50, 0.52,
  0.41, 0.67, 0.59, 0.67, 0.50, 0.84,
  0.29, 0.51, 0.71, 0.51, 0.50, 0.22,
];
const SAMPLE_PORTRAIT_B64 = "/9j/4AAQSkZJRgABAQAAAQABAAD/2wBDAAgGBgcGBQgHBwcJCQgKDBQNDAsLDBkSEw8UHRofHh0a";

function sortedChatId(uid1, uid2) {
  return [uid1, uid2].sort().join("__");
}

function validProfilePayload(uid, visibility = "public") {
  const now = new Date(Date.now() - 2000);
  return {
    userId: uid,
    displayName: "Elena M.",
    city: "Milan",
    country: "Italy",
    latitude: 45.4642,
    longitude: 9.19,
    visibility,
    archetypeTitle: "Sculpted Mediterranean Oval",
    landmarkSummary: "Balanced interpupillary ratio with high sculpted cheekbones and a defined tapered jawline.",
    faceShape: "Oval",
    eyeShape: "Almond",
    noseProfile: "Straight",
    jawlineType: "Tapered",
    eyeColor: "Brown",
    hairColor: "Dark Brown",
    hairStyle: "Wavy",
    hairLength: "Long",
    gender: "Female",
    distinctiveTraits: ["High cheekbones", "Almond eyes", "Balanced brow arch"],
    featureVector: SAMPLE_VECTOR,
    landmarkCoords: SAMPLE_LANDMARKS,
    avatarUrl: "https://lh3.googleusercontent.com/a/example",
    portraitBase64: SAMPLE_PORTRAIT_B64,
    createdAt: now,
    updatedAt: now,
  };
}

function validScanPayload(uid) {
  return {
    userId: uid,
    archetypeTitle: "Sculpted Mediterranean Oval",
    landmarkSummary: "Symmetrical almond eye alignment with prominent cheekbones.",
    faceShape: "Oval",
    eyeShape: "Almond",
    noseProfile: "Straight",
    jawlineType: "Tapered",
    eyeColor: "Brown",
    hairColor: "Dark Brown",
    hairStyle: "Wavy",
    hairLength: "Long",
    gender: "Female",
    distinctiveTraits: ["Almond eyes", "Straight bridge"],
    featureVector: SAMPLE_VECTOR,
    landmarkCoords: SAMPLE_LANDMARKS,
    topMatchScore: 89,
    topMatchName: "Sofia R.",
    localPhotoPath: "scan_101.jpg",
    createdAt: new Date(Date.now() - 2000),
  };
}

function validChatPayload(senderUid, otherUid, text = "Ciao sosia!") {
  const now = new Date(Date.now() - 2000);
  const participants = [senderUid, otherUid].sort();
  return {
    participants,
    participantNames: {
      [senderUid]: "Elena M.",
      [otherUid]: "Marco R.",
    },
    participantCities: {
      [senderUid]: "Milan, Italy",
      [otherUid]: "Rome, Italy",
    },
    similarityPercent: 91,
    lastMessageText: text,
    lastMessageSenderId: senderUid,
    createdAt: now,
    updatedAt: now,
  };
}

function validMessagePayload(chatId, senderUid, otherUid, text = "Ciao sosia!") {
  const participants = [senderUid, otherUid].sort();
  return {
    chatId,
    senderId: senderUid,
    senderName: "Elena M.",
    participants,
    text,
    createdAt: new Date(Date.now() - 1500),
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

test("Unauthenticated users cannot read or write sosia_profiles, scans, or chats", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const chatId = sortedChatId(ALICE_UID, BOB_UID);
  await assertFails(
    unauthDb.collection("sosia_profiles").where("visibility", "==", "public").get()
  );
  await assertFails(
    unauthDb.collection("sosia_profiles").doc(ALICE_UID).set(validProfilePayload(ALICE_UID))
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("scans").get()
  );
  await assertFails(
    unauthDb.collection("sosia_chats").where("participants", "array-contains", ALICE_UID).get()
  );
  await assertFails(
    unauthDb.collection("sosia_chats").doc(chatId).collection("messages").get()
  );
});

test("Owner can create, update portraitBase64 and visibility, and delete own SosiaProfile", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const docRef = aliceDb.collection("sosia_profiles").doc(ALICE_UID);

  await assertSucceeds(docRef.set(validProfilePayload(ALICE_UID, "public")));

  // Action 1: Toggle visibility
  await assertSucceeds(
    docRef.update({
      visibility: "private",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Action 2: Update city, display name, eye/hair traits & portraitBase64
  await assertSucceeds(
    docRef.update({
      displayName: "Elena R.",
      city: "Rome",
      country: "Italy",
      latitude: 41.9028,
      longitude: 12.4964,
      eyeColor: "Hazel",
      hairColor: "Light Brown",
      hairStyle: "Straight",
      hairLength: "Medium",
      gender: "Male",
      portraitBase64: SAMPLE_PORTRAIT_B64 + "AAAA",
      visibility: "public",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Oversize portraitBase64 (> 200,000 chars), oversize hairColor (> 32 chars), or invalid gender enum must fail
  await assertFails(
    docRef.update({
      portraitBase64: "A".repeat(200001),
      updatedAt: new Date(Date.now() - 300),
    })
  );
  await assertFails(
    docRef.update({
      hairColor: "X".repeat(33),
      updatedAt: new Date(Date.now() - 250),
    })
  );
  await assertFails(
    docRef.update({
      gender: "InvalidValue",
      updatedAt: new Date(Date.now() - 200),
    })
  );

  await assertSucceeds(docRef.delete());
});

test("SosiaProfile rejects ghost fields, id field, future timestamps, spoofing, and cross-user writes", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  await assertFails(
    aliceDb.collection("sosia_profiles").doc(ALICE_UID).set({
      ...validProfilePayload(ALICE_UID),
      isVerified: true,
    })
  );

  await assertFails(
    aliceDb.collection("sosia_profiles").doc(ALICE_UID).set({
      ...validProfilePayload(ALICE_UID),
      id: ALICE_UID,
    })
  );

  await assertFails(
    aliceDb.collection("sosia_profiles").doc(ALICE_UID).set({
      ...validProfilePayload(ALICE_UID),
      createdAt: new Date(Date.now() + 60000),
    })
  );

  await assertFails(
    aliceDb.collection("sosia_profiles").doc(BOB_UID).set(validProfilePayload(BOB_UID))
  );

  await assertSucceeds(
    aliceDb.collection("sosia_profiles").doc(ALICE_UID).set(validProfilePayload(ALICE_UID, "public"))
  );
  await assertFails(
    bobDb.collection("sosia_profiles").doc(ALICE_UID).update({
      displayName: "Hijacked",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(bobDb.collection("sosia_profiles").doc(ALICE_UID).delete());
});

test("Global query returns public profiles only; unfiltered list and private cross-user reads fail", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("sosia_profiles").doc(ALICE_UID).set(validProfilePayload(ALICE_UID, "public"));
    await db.collection("sosia_profiles").doc(BOB_UID).set(validProfilePayload(BOB_UID, "private"));
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  await assertSucceeds(
    bobDb.collection("sosia_profiles").where("visibility", "==", "public").limit(50).get()
  );
  await assertFails(bobDb.collection("sosia_profiles").get());
  await assertFails(aliceDb.collection("sosia_profiles").doc(BOB_UID).get());
  await assertSucceeds(bobDb.collection("sosia_profiles").doc(BOB_UID).get());

  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  await assertSucceeds(charlieDb.collection("sosia_profiles").doc(CHARLIE_UID).get());
  await assertFails(aliceDb.collection("sosia_profiles").doc(CHARLIE_UID).get());
});

test("Private scans subcollection enforces strict owner isolation and immutable createdAt", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("scans").get());

  const scanRef = aliceDb.collection("users").doc(ALICE_UID).collection("scans").doc("scan_1");
  await assertSucceeds(scanRef.set(validScanPayload(ALICE_UID)));

  await assertSucceeds(
    scanRef.update({
      topMatchScore: 94,
      topMatchName: "Marco L.",
    })
  );

  await assertFails(
    scanRef.update({
      createdAt: new Date(Date.now() - 500),
    })
  );

  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("scans").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("scans").doc("scan_1").get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("scans").doc("scan_2").set(validScanPayload(BOB_UID))
  );
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("scans").doc("scan_1").delete());

  await assertSucceeds(scanRef.delete());
});

test("Matched Sosia 1-to-1 chats and messages enforce strict participant isolation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();

  const chatId = sortedChatId(ALICE_UID, BOB_UID);
  const aliceChatRef = aliceDb.collection("sosia_chats").doc(chatId);
  const bobChatRef = bobDb.collection("sosia_chats").doc(chatId);
  const charlieChatRef = charlieDb.collection("sosia_chats").doc(chatId);

  // Participant can check existence before creation & list empty messages subcollection
  await assertSucceeds(aliceChatRef.get());
  await assertSucceeds(
    aliceChatRef.collection("messages").where("participants", "array-contains", ALICE_UID).get()
  );

  // Third party CANNOT probe non-existent chat room between Alice and Bob
  await assertFails(charlieChatRef.get());

  // Alice starts chat and sends first message
  await assertSucceeds(aliceChatRef.set(validChatPayload(ALICE_UID, BOB_UID, "Ciao! Ci somigliamo tantissimo!")));
  await assertSucceeds(
    aliceChatRef.collection("messages").doc("msg_1").set(
      validMessagePayload(chatId, ALICE_UID, BOB_UID, "Ciao! Ci somigliamo tantissimo!")
    )
  );

  // Bob can list his chats, read messages, reply, and update lastMessageText
  await assertSucceeds(
    bobDb.collection("sosia_chats").where("participants", "array-contains", BOB_UID).get()
  );
  await assertSucceeds(
    bobChatRef.collection("messages").where("participants", "array-contains", BOB_UID).get()
  );
  await assertSucceeds(
    bobChatRef.collection("messages").doc("msg_2").set(
      validMessagePayload(chatId, BOB_UID, ALICE_UID, "Incredibile, davvero!")
    )
  );
  await assertSucceeds(
    bobChatRef.update({
      lastMessageText: "Incredibile, davvero!",
      lastMessageSenderId: BOB_UID,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Charlie cannot read, list, update, or send messages in Alice & Bob's chat
  await assertFails(charlieChatRef.get());
  await assertFails(charlieDb.collection("sosia_chats").get());
  await assertFails(
    charlieChatRef.collection("messages").where("participants", "array-contains", CHARLIE_UID).get()
  );
  await assertFails(
    charlieChatRef.collection("messages").doc("msg_3").set(
      validMessagePayload(chatId, CHARLIE_UID, ALICE_UID, "Intrusion")
    )
  );

  // Sender spoofing & immutable message edits/deletes are denied
  await assertFails(
    bobChatRef.collection("messages").doc("msg_spoof").set(
      validMessagePayload(chatId, ALICE_UID, BOB_UID, "Spoofed as Alice")
    )
  );
  await assertFails(aliceChatRef.collection("messages").doc("msg_1").update({ text: "Edited" }));
  await assertFails(aliceChatRef.collection("messages").doc("msg_1").delete());
  await assertFails(aliceChatRef.delete());
});

test("Blocked users subcollection enforces owner isolation and rejects self-blocking", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  const blockRef = aliceDb.collection("users").doc(ALICE_UID).collection("blocked_users").doc(BOB_UID);

  // Unauthenticated access denied
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("blocked_users").get()
  );

  // Alice can list and block Bob
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("blocked_users").get());
  await assertSucceeds(
    blockRef.set({
      userId: ALICE_UID,
      blockedUserId: BOB_UID,
      blockedDisplayName: "Marco R.",
      createdAt: new Date(Date.now() - 1000),
    })
  );

  // Self-blocking rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("blocked_users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      blockedUserId: ALICE_UID,
      blockedDisplayName: "Elena M.",
      createdAt: new Date(Date.now() - 1000),
    })
  );

  // Cross-user read/write/delete denied
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("blocked_users").get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("blocked_users").doc(BOB_UID).delete()
  );

  // Immutable update denied, owner delete allowed
  await assertFails(blockRef.update({ blockedDisplayName: "Changed" }));
  await assertSucceeds(blockRef.delete());
});

test("Content reports act as a strict write-only moderation dropbox", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  const validReport = {
    reporterId: ALICE_UID,
    reportedUserId: BOB_UID,
    targetType: "profile",
    reason: "inappropriate_photo",
    targetId: BOB_UID,
    details: "Offensive avatar image.",
    createdAt: new Date(Date.now() - 1000),
  };

  // Unauthenticated cannot submit or read reports
  await assertFails(unauthDb.collection("content_reports").doc("rep_unauth").set(validReport));
  await assertFails(unauthDb.collection("content_reports").get());

  // Alice can submit a valid report against Bob
  await assertSucceeds(aliceDb.collection("content_reports").doc("rep_1").set(validReport));

  // Nobody can read, list, update, or delete reports
  await assertFails(aliceDb.collection("content_reports").doc("rep_1").get());
  await assertFails(aliceDb.collection("content_reports").get());
  await assertFails(bobDb.collection("content_reports").doc("rep_1").get());
  await assertFails(aliceDb.collection("content_reports").doc("rep_1").update({ details: "Edit" }));
  await assertFails(aliceDb.collection("content_reports").doc("rep_1").delete());

  // Reject spoofed reporterId, self-report, and invalid reason enum
  await assertFails(
    bobDb.collection("content_reports").doc("rep_spoof").set(validReport)
  );
  await assertFails(
    aliceDb.collection("content_reports").doc("rep_self").set({
      ...validReport,
      reportedUserId: ALICE_UID,
    })
  );
  await assertFails(
    aliceDb.collection("content_reports").doc("rep_bad_reason").set({
      ...validReport,
      reason: "made_up_reason",
    })
  );
});

test("Admin RBAC strictly protects feature_flags, admin_config, and moderation reports", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, {
    email: "alice@example.com",
    email_verified: true,
  }).firestore();
  const unverifiedAdminDb = testEnv.authenticatedContext("spoof_admin", {
    email: "michele.gobbi@gmail.com",
    email_verified: false,
  }).firestore();
  const adminDb = testEnv.authenticatedContext("admin_michele", {
    email: "michele.gobbi@gmail.com",
    email_verified: true,
  }).firestore();
  const coAdminDb = testEnv.authenticatedContext("admin_co", {
    email: "coadmin@sosia.app",
    email_verified: true,
  }).firestore();

  const flagsPayload = {
    aiScanEnabled: true,
    dualCompareEnabled: true,
    playfulEstimatesEnabled: true,
    globalAtlasEnabled: true,
    lookalikeChatEnabled: false,
    autoPublishFirstScanEnabled: true,
    launchBoostVirtualProfilesEnabled: true,
    bannerAdsEnabled: true,
    rewardedAdsEnabled: true,
    maintenanceMode: false,
    dailyScanLimitPerUser: 10,
    designSystemTheme: "sosia_editorial",
    updatedBy: "michele.gobbi@gmail.com",
    updatedAt: new Date(Date.now() - 1000),
  };

  // Unauthenticated, regular user, and unverified email spoof CANNOT write feature_flags
  await assertFails(unauthDb.collection("app_config").doc("feature_flags").get());
  await assertFails(aliceDb.collection("app_config").doc("feature_flags").set(flagsPayload));
  await assertFails(unverifiedAdminDb.collection("app_config").doc("feature_flags").set(flagsPayload));

  // Verified root admin CAN write feature_flags (including switching to Tinder theme & toggling launch boost/ads off); signed-in user CAN read them
  await assertSucceeds(adminDb.collection("app_config").doc("feature_flags").set(flagsPayload));
  await assertSucceeds(
    adminDb.collection("app_config").doc("feature_flags").set({
      ...flagsPayload,
      launchBoostVirtualProfilesEnabled: false,
      bannerAdsEnabled: false,
      rewardedAdsEnabled: false,
      designSystemTheme: "tinder",
    })
  );
  await assertSucceeds(
    adminDb.collection("app_config").doc("feature_flags").set({
      ...flagsPayload,
      loyaltyEnabled: false,
      designSystemTheme: "matcha",
    })
  );
  await assertSucceeds(aliceDb.collection("app_config").doc("feature_flags").get());

  // Invalid dailyScanLimitPerUser or unknown designSystemTheme fails even for admin
  await assertFails(
    adminDb.collection("app_config").doc("feature_flags").set({
      ...flagsPayload,
      dailyScanLimitPerUser: 5000,
    })
  );
  await assertFails(
    adminDb.collection("app_config").doc("feature_flags").set({
      ...flagsPayload,
      designSystemTheme: "unknown_theme",
    })
  );

  // Co-admin cannot write before being added to admin_config/admins
  await assertFails(coAdminDb.collection("app_config").doc("feature_flags").set(flagsPayload));
  await assertFails(aliceDb.collection("admin_config").doc("admins").get());

  // Root admin adds co-admin email
  await assertSucceeds(
    adminDb.collection("admin_config").doc("admins").set({
      emails: ["coadmin@sosia.app"],
      updatedBy: "michele.gobbi@gmail.com",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Co-admin can now update feature flags
  await assertSucceeds(
    coAdminDb.collection("app_config").doc("feature_flags").set({
      ...flagsPayload,
      maintenanceMode: true,
      updatedBy: "coadmin@sosia.app",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Alice submits a moderation report; verified admin can read, list, and delete (resolve) it
  await assertSucceeds(
    aliceDb.collection("content_reports").doc("rep_admin_check").set({
      reporterId: ALICE_UID,
      reportedUserId: BOB_UID,
      targetType: "chat",
      reason: "harassment",
      targetId: sortedChatId(ALICE_UID, BOB_UID),
      details: "Abusive text",
      createdAt: new Date(Date.now() - 1000),
    })
  );
  await assertSucceeds(adminDb.collection("content_reports").get());
  await assertSucceeds(adminDb.collection("content_reports").doc("rep_admin_check").delete());
});

test("User telemetry and AI usage events enforce per-user write isolation and admin-only analytics reads", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, {
    email: "alice@example.com",
    email_verified: true,
  }).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID, {
    email: "bob@example.com",
    email_verified: true,
  }).firestore();
  const adminDb = testEnv.authenticatedContext("admin_michele", {
    email: "michele.gobbi@gmail.com",
    email_verified: true,
  }).firestore();

  const firstSeen = new Date(Date.now() - 5000);
  const aliceTelemetry = {
    userId: ALICE_UID,
    displayName: "Elena M.",
    appVersion: "1.0",
    locale: "it-IT",
    sessionCount: 1,
    totalAiScans: 0,
    totalDualCompares: 0,
    totalMatchInsights: 0,
    totalChatMessages: 0,
    estimatedInputTokens: 0,
    estimatedOutputTokens: 0,
    firstSeenAt: firstSeen,
    lastActiveAt: new Date(Date.now() - 2000),
  };

  // Unauthenticated denied
  await assertFails(unauthDb.collection("user_telemetry").doc(ALICE_UID).set(aliceTelemetry));
  await assertFails(unauthDb.collection("user_telemetry").get());

  // Alice creates and updates her own telemetry doc
  await assertSucceeds(aliceDb.collection("user_telemetry").doc(ALICE_UID).set(aliceTelemetry));
  await assertSucceeds(
    aliceDb.collection("user_telemetry").doc(ALICE_UID).update({
      sessionCount: 2,
      totalAiScans: 1,
      estimatedInputTokens: 1200,
      estimatedOutputTokens: 650,
      lastActiveAt: new Date(Date.now() - 1000),
    })
  );

  // Mutating firstSeenAt must fail
  await assertFails(
    aliceDb.collection("user_telemetry").doc(ALICE_UID).update({
      firstSeenAt: new Date(Date.now() - 500),
      lastActiveAt: new Date(Date.now() - 500),
    })
  );

  // Regular users CANNOT list user_telemetry or read/write another user's telemetry
  await assertFails(aliceDb.collection("user_telemetry").get());
  await assertFails(bobDb.collection("user_telemetry").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("user_telemetry").doc(ALICE_UID).delete());

  // Admin CAN list all user_telemetry
  await assertSucceeds(adminDb.collection("user_telemetry").get());

  // Alice logs an AI usage event
  const aiEvent = {
    userId: ALICE_UID,
    operation: "face_scan",
    modelName: "gemini-3.5-flash-lite",
    usedFallback: false,
    success: true,
    latencyMs: 2450,
    inputTokens: 1180,
    outputTokens: 620,
    createdAt: new Date(Date.now() - 1000),
  };
  await assertSucceeds(aliceDb.collection("ai_usage_events").doc("evt_1").set(aiEvent));

  // Spoofed userId or invalid operation fails
  await assertFails(bobDb.collection("ai_usage_events").doc("evt_spoof").set(aiEvent));
  await assertFails(
    aliceDb.collection("ai_usage_events").doc("evt_bad").set({
      ...aiEvent,
      operation: "unknown_op",
    })
  );

  // Regular users CANNOT read, list, update, or delete AI usage events
  await assertFails(aliceDb.collection("ai_usage_events").doc("evt_1").get());
  await assertFails(aliceDb.collection("ai_usage_events").get());
  await assertFails(aliceDb.collection("ai_usage_events").doc("evt_1").delete());

  // Verified admin CAN list and inspect AI usage events
  await assertSucceeds(adminDb.collection("ai_usage_events").get());
  await assertSucceeds(adminDb.collection("ai_usage_events").doc("evt_1").get());

  // Owner can delete own telemetry doc during account deletion
  await assertSucceeds(aliceDb.collection("user_telemetry").doc(ALICE_UID).delete());
});

test("User loyalty status enforces owner isolation, strict schema bounds, and public profile badge sync", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  const aliceLoyaltyRef = aliceDb.collection("users").doc(ALICE_UID).collection("loyalty").doc("status");
  const validLoyalty = {
    userId: ALICE_UID,
    currentStreak: 3,
    longestStreak: 5,
    totalCheckIns: 6,
    lastCheckInDate: "2026-12-04",
    recentCheckInDates: ["2026-12-02", "2026-12-03", "2026-12-04"],
    loyaltyTier: "seeker",
    updatedAt: new Date(Date.now() - 1000),
  };

  // Unauthenticated denied
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("loyalty").doc("status").get()
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("loyalty").doc("status").set(validLoyalty)
  );

  // Owner can read before creation, create, and update own status doc
  await assertSucceeds(aliceLoyaltyRef.get());
  await assertSucceeds(aliceLoyaltyRef.set(validLoyalty));
  await assertSucceeds(
    aliceLoyaltyRef.set({
      ...validLoyalty,
      currentStreak: 7,
      longestStreak: 7,
      totalCheckIns: 14,
      loyaltyTier: "globetrotter",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Listing loyalty subcollection or writing wrong docId is denied
  await assertFails(aliceDb.collection("users").doc(ALICE_UID).collection("loyalty").get());
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("loyalty").doc("other").set(validLoyalty)
  );

  // Invalid tier, negative streak, or >7 recent dates denied
  await assertFails(
    aliceLoyaltyRef.set({
      ...validLoyalty,
      loyaltyTier: "diamond_vip",
    })
  );
  await assertFails(
    aliceLoyaltyRef.set({
      ...validLoyalty,
      currentStreak: -1,
    })
  );
  await assertFails(
    aliceLoyaltyRef.set({
      ...validLoyalty,
      recentCheckInDates: ["1", "2", "3", "4", "5", "6", "7", "8"],
    })
  );

  // Cross-user read/write/delete denied
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("loyalty").doc("status").get()
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("loyalty").doc("status").set(validLoyalty)
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("loyalty").doc("status").delete()
  );

  // Public profile Action 3: lightweight badge sync works for owner, rejects invalid tier & cross-user
  const aliceProfileRef = aliceDb.collection("sosia_profiles").doc(ALICE_UID);
  await assertSucceeds(aliceProfileRef.set(validProfilePayload(ALICE_UID, "public")));
  await assertSucceeds(
    aliceProfileRef.update({
      loyaltyTier: "globetrotter",
      loyaltyStreakDays: 7,
      updatedAt: new Date(Date.now() - 300),
    })
  );
  await assertFails(
    aliceProfileRef.update({
      loyaltyTier: "invalid_tier",
      loyaltyStreakDays: 7,
      updatedAt: new Date(Date.now() - 200),
    })
  );
  await assertFails(
    bobDb.collection("sosia_profiles").doc(ALICE_UID).update({
      loyaltyTier: "legend",
      loyaltyStreakDays: 99,
      updatedAt: new Date(Date.now() - 100),
    })
  );

  // Owner can delete own loyalty doc during account deletion
  await assertSucceeds(aliceLoyaltyRef.delete());
});

test("Optional 192-D faceEmbedding is accepted when valid, optional for legacy profiles, and rejected when malformed", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const validEmbedding = Array.from({ length: 192 }, (_, idx) =>
    Number((Math.sin(idx + 1) * 0.1).toFixed(5))
  );

  // Create profile WITH valid 192-D embedding succeeds
  const profileRef = aliceDb.collection("sosia_profiles").doc(ALICE_UID);
  await assertSucceeds(
    profileRef.set({
      ...validProfilePayload(ALICE_UID, "public"),
      faceEmbedding: validEmbedding,
    })
  );

  // Updating profile with a new valid 192-D embedding succeeds
  await assertSucceeds(
    profileRef.update({
      faceEmbedding: validEmbedding.map((v) => Number((-v).toFixed(5))),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Saving private scan WITH valid 192-D embedding succeeds
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("scans").doc("scan_emb_1").set({
      ...validScanPayload(ALICE_UID),
      faceEmbedding: validEmbedding,
    })
  );

  // Malformed embeddings (wrong length or out of [-1, 1] range) must be rejected
  await assertFails(
    profileRef.update({
      faceEmbedding: [0.1, 0.2, 0.3],
      updatedAt: new Date(Date.now() - 250),
    })
  );
  const outOfRange = [...validEmbedding];
  outOfRange[0] = 1.5;
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("scans").doc("scan_emb_bad").set({
      ...validScanPayload(ALICE_UID),
      faceEmbedding: outOfRange,
    })
  );
});

test("Optional 12-D volumetric3dVector is accepted when valid on profiles/scans and rejected when malformed", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const validVolumetric3d = [
    0.58, 0.49, 0.52, 0.44, 0.61, 0.39,
    0.55, 0.63, 0.47, 0.51, 0.68, 0.46,
  ];

  const profileRef = aliceDb.collection("sosia_profiles").doc(ALICE_UID);
  await assertSucceeds(
    profileRef.set({
      ...validProfilePayload(ALICE_UID, "public"),
      volumetric3dVector: validVolumetric3d,
    })
  );

  // Updating profile with refreshed 12-D rigid 3D volumetric ratios succeeds
  await assertSucceeds(
    profileRef.update({
      volumetric3dVector: validVolumetric3d.map((v) => Number(Math.min(0.95, v + 0.03).toFixed(4))),
      updatedAt: new Date(Date.now() - 400),
    })
  );

  // Private scan with valid 12-D rigid 3D volumetric ratios succeeds
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("scans").doc("scan_vol3d_1").set({
      ...validScanPayload(ALICE_UID),
      volumetric3dVector: validVolumetric3d,
    })
  );

  // Wrong length (e.g. 10 instead of 12) must fail
  await assertFails(
    profileRef.update({
      volumetric3dVector: validVolumetric3d.slice(0, 10),
      updatedAt: new Date(Date.now() - 250),
    })
  );

  // Out-of-range values (< 0 or > 1) must fail
  const badVol = [...validVolumetric3d];
  badVol[11] = 1.25;
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("scans").doc("scan_vol3d_bad").set({
      ...validScanPayload(ALICE_UID),
      volumetric3dVector: badVol,
    })
  );
});




