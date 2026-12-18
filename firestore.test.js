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
  const past = new Date(Date.now() - 1000);

  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      accountStatus: "active",
      themePreference: "dark",
      createdAt: past,
      updatedAt: past,
      lastLoginAt: past,
    })
  );
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("bots").get());
});

test("UserProfile: owner can create, read, update, and link Discord; cross-user and shadow updates fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 10000);
  const nowPast = new Date(Date.now() - 1000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      email: "alice@example.com",
      displayName: "Alice",
      accountStatus: "active",
      themePreference: "dark",
      discordLinked: false,
      createdAt: created,
      updatedAt: created,
      lastLoginAt: created,
    })
  );

  // Link Discord OAuth2 profile via partial update
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      discordUserId: "998877665544332211",
      discordUsername: "alice_dev",
      discordGlobalName: "Alice Dev",
      discordAvatarUrl: "https://cdn.discordapp.com/avatars/998877665544332211/abc.png",
      discordLinked: true,
      discordLinkedAt: nowPast,
      updatedAt: nowPast,
    })
  );

  // Shadow update trying to mutate immutable createdAt or accountStatus must fail
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      accountStatus: "suspended",
      updatedAt: nowPast,
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      createdAt: nowPast,
      updatedAt: nowPast,
    })
  );

  // Future timestamp tampering must fail
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      themePreference: "light",
      updatedAt: new Date(Date.now() + 60000),
    })
  );

  // Cross-user read & write must fail
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).update({
      displayName: "Hijacked",
      updatedAt: nowPast,
    })
  );
});

test("BotInstance, Modules, Commands, and Snapshots: full owner CRUD and cross-user isolation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 10000);
  const nowPast = new Date(Date.now() - 1000);

  const botRef = aliceDb.collection("users").doc(ALICE_UID).collection("bots").doc("bot_1");

  // Create BotInstance (no `@DocumentId` `id` key in payload)
  await assertSucceeds(
    botRef.set({
      userId: ALICE_UID,
      applicationId: "123456789012345678",
      discordBotUserId: "123456789012345678",
      name: "NexMod",
      description: "Moderation and utility bot",
      avatarUrl: "https://cdn.discordapp.com/embed/avatars/0.png",
      tokenHint: "••••ABCD",
      prefix: "!",
      presenceStatus: "online",
      activityType: "watching",
      activityText: "over your server",
      guildCount: 3,
      guildNames: ["Dev Lounge", "NexBot Test"],
      verificationStatus: "verified",
      lastVerifiedAt: created,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Reject payload containing redundant `@DocumentId` `id` field
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("bots").doc("bot_bad").set({
      id: "bot_bad",
      userId: ALICE_UID,
      applicationId: "1234567890",
      discordBotUserId: "1234567890",
      name: "BadBot",
      tokenHint: "••••1234",
      prefix: "!",
      presenceStatus: "online",
      activityType: "none",
      guildCount: 0,
      verificationStatus: "verified",
      createdAt: created,
      updatedAt: created,
    })
  );

  // List bots (even empty for Bob) succeeds for owner
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("bots").get());
  await assertSucceeds(bobDb.collection("users").doc(BOB_UID).collection("bots").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("bots").get());

  // Module create & update
  const modRef = botRef.collection("modules").doc("moderation");
  await assertSucceeds(
    modRef.set({
      userId: ALICE_UID,
      botId: "bot_1",
      moduleType: "moderation",
      enabled: true,
      summary: "Anti-spam & link guard enabled",
      settings: {
        antiSpam: "true",
        antiLink: "true",
        slowmodeSeconds: "5",
      },
      listItems: ["badword1", "discord.gg"],
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    modRef.update({
      enabled: false,
      summary: "Paused",
      settings: { antiSpam: "false" },
      listItems: [],
      updatedAt: nowPast,
    })
  );

  // Command create with strict slash name validation & update
  const cmdRef = botRef.collection("commands").doc("cmd_ban");
  await assertSucceeds(
    cmdRef.set({
      userId: ALICE_UID,
      botId: "bot_1",
      name: "ban_member",
      description: "Ban a member with reason",
      commandType: "slash",
      enabled: true,
      ephemeral: true,
      requiredPermission: "moderator",
      cooldownSeconds: 5,
      responseText: "Member banned.",
      useEmbed: true,
      embedTitle: "Moderation Action",
      embedDescription: "The user has been banned.",
      embedColorHex: "#EF4444",
      embedFooter: "NexMod Security",
      options: [
        { name: "target", description: "User to ban", type: "USER", required: true }
      ],
      syncedToDiscord: false,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Invalid slash command name (uppercase/spaces) must fail
  await assertFails(
    botRef.collection("commands").doc("cmd_invalid").set({
      userId: ALICE_UID,
      botId: "bot_1",
      name: "Invalid Name!",
      description: "Invalid",
      commandType: "slash",
      enabled: true,
      ephemeral: false,
      requiredPermission: "everyone",
      cooldownSeconds: 0,
      responseText: "hi",
      useEmbed: false,
      embedTitle: "",
      embedDescription: "",
      embedColorHex: "#5865F2",
      embedFooter: "",
      options: [],
      syncedToDiscord: false,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Snapshot create (immutable: update denied)
  const snapRef = botRef.collection("snapshots").doc("snap_1");
  await assertSucceeds(
    snapRef.set({
      userId: ALICE_UID,
      botId: "bot_1",
      label: "v1.0 Initial Setup",
      moduleCount: 1,
      commandCount: 1,
      configJson: "{\"prefix\":\"!\"}",
      createdAt: created,
    })
  );
  await assertFails(snapRef.update({ label: "tampered" }));

  // Cross-user isolation on nested subcollections
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("bots").doc("bot_1").collection("commands").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("bots").doc("bot_1").collection("modules").doc("moderation").delete());
});
