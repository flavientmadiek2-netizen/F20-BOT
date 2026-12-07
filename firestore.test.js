const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("/usr/local/lib/node_modules/@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_f20_123";
const BOB_UID = "bob_f20_456";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function validProfilePayload(uid, createdAt, updatedAt) {
  return {
    userId: uid,
    email: `${uid}@gmail.com`,
    displayName: "F20 Operator",
    totalFollows: 10,
    totalChecks: 8,
    totalSkipped: 1,
    totalSessionEarningsUsd: 0.025,
    relaunchLinkOnReturn: true,
    keepOverlayInBackground: true,
    defaultLinkDelaySeconds: 1,
    defaultVerifyDelaySeconds: 2,
    overlayTaskClickDelayMs: 600,
    overlayReturnDelayMs: 3000,
    installedVersionCode: 2,
    installedVersionName: "1.1.0",
    createdAt,
    updatedAt,
  };
}

function validMacroRulePayload(uid, createdAt, updatedAt) {
  return {
    userId: uid,
    name: "TurboAbonnes Rapide",
    platform: "TURBO_ABONNES",
    targetUrl: "https://app.turboabonnes.com/tasks",
    linkDelaySeconds: 1,
    linkDelayMs: 350,
    verifyDelaySeconds: 3,
    returnDelayMs: 3000,
    autoFollowInTarget: true,
    autoVerify: true,
    autoSkipBroken: true,
    humanJitter: true,
    targetUrlPattern: "instagram.com",
    networkFilter: "ALL",
    relaunchLinkOnReturn: true,
    sessionDurationMinutes: 60,
    targetTasksGoal: 60,
    verifyButtonKeywords: ["Vérifier mon abonnement"],
    skipButtonKeywords: ["Annuler la tâche"],
    actionButtonKeywords: ["Suivre"],
    openTaskButtonKeywords: ["Commencer"],
    builtIn: true,
    createdAt,
    updatedAt,
  };
}

function validTaskPayload(uid, createdAt) {
  return {
    userId: uid,
    platformName: "TurboAbonnes",
    network: "TikTok",
    taskType: "FOLLOW",
    targetHandle: "@creator_demo",
    rewardUsd: 0.0022,
    durationSec: 4.5,
    validated: true,
    createdAt,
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

test("Unauthenticated users are denied across all paths", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const past = new Date(Date.now() - 2000);
  await assertFails(unauthDb.collection("f20Users").doc(ALICE_UID).get());
  await assertFails(
    unauthDb.collection("f20Users").doc(ALICE_UID).set(validProfilePayload(ALICE_UID, past, past))
  );
  await assertFails(
    unauthDb.collection("f20Users").doc(ALICE_UID).collection("macroRules").get()
  );
  await assertFails(
    unauthDb.collection("f20Users").doc(ALICE_UID).collection("validatedTasks").get()
  );
});

test("Owner can create, read, and partially update own UserSyncProfile; cross-user and extra keys denied", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 10000);

  await assertSucceeds(
    aliceDb.collection("f20Users").doc(ALICE_UID).set(validProfilePayload(ALICE_UID, created, created))
  );
  await assertSucceeds(aliceDb.collection("f20Users").doc(ALICE_UID).get());

  // Listing /users is forbidden
  await assertFails(aliceDb.collection("f20Users").get());

  // Partial update preserving createdAt succeeds
  await assertSucceeds(
    aliceDb.collection("f20Users").doc(ALICE_UID).update({
      totalFollows: 15,
      totalChecks: 12,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Tampering createdAt or injecting shadow field fails
  await assertFails(
    aliceDb.collection("f20Users").doc(ALICE_UID).update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    aliceDb.collection("f20Users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Cross-user access fails
  await assertFails(bobDb.collection("f20Users").doc(ALICE_UID).get());
  await assertFails(
    bobDb.collection("f20Users").doc(ALICE_UID).update({
      totalFollows: 99,
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Owner can sync, list, update, and delete own macroRules; rejects id field, future timestamps, and cross-user reads", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 10000);

  await assertSucceeds(
    aliceDb
      .collection("f20Users")
      .doc(ALICE_UID)
      .collection("macroRules")
      .doc("preset_turbo_abonnes")
      .set(validMacroRulePayload(ALICE_UID, created, created))
  );

  await assertSucceeds(
    aliceDb.collection("f20Users").doc(ALICE_UID).collection("macroRules").get()
  );

  await assertSucceeds(
    aliceDb
      .collection("f20Users")
      .doc(ALICE_UID)
      .collection("macroRules")
      .doc("preset_turbo_abonnes")
      .update({
        linkDelayMs: 500,
        returnDelayMs: 3200,
        updatedAt: new Date(Date.now() - 1000),
      })
  );

  // Reject `@DocumentId` 'id' key, future timestamps, and invalid platform enum
  await assertFails(
    aliceDb
      .collection("f20Users")
      .doc(ALICE_UID)
      .collection("macroRules")
      .doc("bad_rule_id")
      .set({
        id: "bad_rule_id",
        ...validMacroRulePayload(ALICE_UID, created, created),
      })
  );
  await assertFails(
    aliceDb
      .collection("f20Users")
      .doc(ALICE_UID)
      .collection("macroRules")
      .doc("future_rule")
      .set(validMacroRulePayload(ALICE_UID, new Date(Date.now() + 60000), created))
  );
  await assertFails(
    aliceDb
      .collection("f20Users")
      .doc(ALICE_UID)
      .collection("macroRules")
      .doc("bad_enum")
      .set({
        ...validMacroRulePayload(ALICE_UID, created, created),
        platform: "INVALID_PLATFORM",
      })
  );

  // Cross-user list/read/write denied
  await assertFails(
    bobDb.collection("f20Users").doc(ALICE_UID).collection("macroRules").get()
  );
  await assertFails(
    bobDb
      .collection("f20Users")
      .doc(ALICE_UID)
      .collection("macroRules")
      .doc("preset_turbo_abonnes")
      .delete()
  );

  // Owner delete succeeds
  await assertSucceeds(
    aliceDb
      .collection("f20Users")
      .doc(ALICE_UID)
      .collection("macroRules")
      .doc("preset_turbo_abonnes")
      .delete()
  );

  // macro_instagram_turbo exact Playwright/ADB configuration create + update
  await assertSucceeds(
    aliceDb
      .collection("f20Users")
      .doc(ALICE_UID)
      .collection("macroRules")
      .doc("macro_instagram_turbo")
      .set({
        userId: ALICE_UID,
        name: "F20_BOT_Instagram_TurboMob_MAJ",
        platform: "TURBO_ABONNES",
        targetUrl: "https://app.turboabonnes.com/",
        linkDelaySeconds: 3,
        linkDelayMs: 3000,
        verifyDelaySeconds: 2,
        returnDelayMs: 2000,
        autoFollowInTarget: true,
        autoVerify: true,
        autoSkipBroken: true,
        humanJitter: true,
        targetUrlPattern: "instagram.com",
        networkFilter: "INSTAGRAM",
        relaunchLinkOnReturn: true,
        sessionDurationMinutes: 60,
        targetTasksGoal: 20,
        verifyButtonKeywords: ["Vérifier mon abonnement", "Vérifier"],
        skipButtonKeywords: ["Tâche suivante"],
        actionButtonKeywords: ["Suivre", "S'abonner"],
        openTaskButtonKeywords: ["Commencer"],
        builtIn: false,
        createdAt: created,
        updatedAt: created,
      })
  );
  await assertSucceeds(
    aliceDb
      .collection("f20Users")
      .doc(ALICE_UID)
      .collection("macroRules")
      .doc("macro_instagram_turbo")
      .update({
        targetTasksGoal: 20,
        updatedAt: new Date(Date.now() - 1000),
      })
  );
});

test("Console-created legacy macroRules/profile doc missing createdAt can be repaired once by owner, then createdAt stays immutable", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx
      .firestore()
      .collection("f20Users")
      .doc(ALICE_UID)
      .collection("macroRules")
      .doc("macro_tiktok_turbo")
      .set({
        name: "Manual Console Draft",
      });
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 3000);
  await assertSucceeds(
    aliceDb
      .collection("f20Users")
      .doc(ALICE_UID)
      .collection("macroRules")
      .doc("macro_tiktok_turbo")
      .set(validMacroRulePayload(ALICE_UID, created, created))
  );

  await assertFails(
    aliceDb
      .collection("f20Users")
      .doc(ALICE_UID)
      .collection("macroRules")
      .doc("macro_tiktok_turbo")
      .update({
        createdAt: new Date(Date.now() - 1000),
        updatedAt: new Date(Date.now() - 1000),
      })
  );
});

test("Owner can log and list validatedTasks; immutable update blocked; cross-user blocked", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb
      .collection("f20Users")
      .doc(ALICE_UID)
      .collection("validatedTasks")
      .doc("task_001")
      .set(validTaskPayload(ALICE_UID, created))
  );

  await assertSucceeds(
    aliceDb.collection("f20Users").doc(ALICE_UID).collection("validatedTasks").get()
  );

  // Immutable update blocked
  await assertFails(
    aliceDb
      .collection("f20Users")
      .doc(ALICE_UID)
      .collection("validatedTasks")
      .doc("task_001")
      .update({ rewardUsd: 999 })
  );

  // Cross-user read blocked
  await assertFails(
    bobDb.collection("f20Users").doc(ALICE_UID).collection("validatedTasks").get()
  );
});

test("Signed-in user can read /appUpdates/latest; unauthenticated reads, collection list, and client writes denied", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();

  // Reading before any release document is published must succeed (not PERMISSION_DENIED)
  await assertSucceeds(aliceDb.collection("appUpdates").doc("latest").get());

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("appUpdates").doc("latest").set({
      latestVersionCode: 3,
      latestVersionName: "1.2.0",
      downloadUrl: "https://example.com/f20bot-release",
      releaseNotes: "Nouvelles macros Firestore + MAJ auto",
      mandatory: false,
      minSupportedVersionCode: 1,
    });
  });

  await assertSucceeds(aliceDb.collection("appUpdates").doc("latest").get());
  await assertFails(unauthDb.collection("appUpdates").doc("latest").get());
  await assertFails(aliceDb.collection("appUpdates").doc("other").get());
  await assertFails(aliceDb.collection("appUpdates").get());
  await assertFails(
    aliceDb.collection("appUpdates").doc("latest").set({
      latestVersionCode: 99,
      latestVersionName: "9.9.9",
      downloadUrl: "https://evil.example.com",
      releaseNotes: "hijack",
      mandatory: true,
    })
  );
});

test("Owner can sync and download own /appReleases/latest; rejects unsafe URLs and cross-user access", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("f20Users").doc(ALICE_UID).collection("appReleases").doc("latest").set({
      userId: ALICE_UID,
      latestVersionCode: 4,
      latestVersionName: "1.3.0",
      downloadUrl: "https://example.com/f20bot-v1.3.0.apk",
      releaseNotes: "TikTok Web Ordi + Inter Bold",
      mandatory: false,
      minSupportedVersionCode: 1,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection("f20Users").doc(ALICE_UID).collection("appReleases").doc("latest").update({
      latestVersionCode: 5,
      latestVersionName: "1.4.0",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject unsafe non-HTTPS URLs
  await assertFails(
    aliceDb.collection("f20Users").doc(ALICE_UID).collection("appReleases").doc("unsafe").set({
      userId: ALICE_UID,
      latestVersionCode: 5,
      latestVersionName: "1.4.0",
      downloadUrl: "javascript:alert(1)",
      releaseNotes: "bad",
      mandatory: false,
      minSupportedVersionCode: 1,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Reject createdAt tampering
  await assertFails(
    aliceDb.collection("f20Users").doc(ALICE_UID).collection("appReleases").doc("latest").update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Cross-user read/write denied
  await assertFails(
    bobDb.collection("f20Users").doc(ALICE_UID).collection("appReleases").doc("latest").get()
  );
  await assertFails(
    bobDb.collection("f20Users").doc(ALICE_UID).collection("appReleases").doc("latest").update({
      downloadUrl: "https://evil.example.com/apk",
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("macroRules validates every keyword element (indices 0..7) and rejects empty, oversized, or >8 items", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 5000);
  const full8 = Array.from({ length: 8 }, (_, i) => `kw_${i}`);
  const full8Updated = Array.from({ length: 8 }, (_, i) => `kw2_${i}`);

  // Positive: 8 valid keywords on ALL 4 lists succeed on create + full update, and empty optional list succeeds
  await assertSucceeds(
    aliceDb.collection("f20Users").doc(ALICE_UID).collection("macroRules").doc("kw_valid_8").set({
      ...validMacroRulePayload(ALICE_UID, created, created),
      verifyButtonKeywords: full8,
      skipButtonKeywords: full8,
      actionButtonKeywords: full8,
      openTaskButtonKeywords: full8,
    })
  );
  await assertSucceeds(
    aliceDb.collection("f20Users").doc(ALICE_UID).collection("macroRules").doc("kw_valid_8").update({
      verifyButtonKeywords: full8Updated,
      skipButtonKeywords: full8Updated,
      actionButtonKeywords: full8Updated,
      openTaskButtonKeywords: [],
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Negative: empty string at index 1 fails
  await assertFails(
    aliceDb.collection("f20Users").doc(ALICE_UID).collection("macroRules").doc("kw_bad_empty").set({
      ...validMacroRulePayload(ALICE_UID, created, created),
      actionButtonKeywords: ["Suivre", ""],
    })
  );

  // Negative: non-string element at index 1 fails (matches attached test case)
  await assertFails(
    aliceDb.collection("f20Users").doc(ALICE_UID).collection("macroRules").doc("bad_keyword_type").set({
      ...validMacroRulePayload(ALICE_UID, created, created),
      verifyButtonKeywords: ["Vérifier", 123],
    })
  );

  // Negative: oversized (>100 chars) keyword at index 1 fails (matches attached test case)
  await assertFails(
    aliceDb.collection("f20Users").doc(ALICE_UID).collection("macroRules").doc("bad_keyword_length").set({
      ...validMacroRulePayload(ALICE_UID, created, created),
      actionButtonKeywords: ["Suivre", "x".repeat(101)],
    })
  );

  // Negative: >8 items fails
  await assertFails(
    aliceDb.collection("f20Users").doc(ALICE_UID).collection("macroRules").doc("kw_bad_count").set({
      ...validMacroRulePayload(ALICE_UID, created, created),
      actionButtonKeywords: Array.from({ length: 9 }, (_, i) => `kw_${i}`),
    })
  );
});
