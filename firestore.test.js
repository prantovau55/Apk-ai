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
const ADMIN_UID = "admin_789";
const ADMIN_EMAIL = "sadhonlakra142@gmail.com";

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

function validProjectPayload(uid) {
  const now = new Date(Date.now() - 1000);
  return {
    userId: uid,
    appName: "My Web App",
    packageName: "com.prantovau.mywebapp",
    projectType: "LINK",
    sourceUrl: "https://example.com",
    phpServerUrl: "",
    htmlEntryFile: "index.html",
    pythonFramework: "NONE",
    versionName: "1.0.0",
    versionCode: 1,
    themePrimaryHex: "#3B82F6",
    themeAccentHex: "#8B5CF6",
    splashEnabled: true,
    navigationBarEnabled: true,
    statusBarEnabled: true,
    orientation: "PORTRAIT",
    permissions: ["android.permission.INTERNET"],
    description: "Production WebView app",
    sourceFileCount: 1,
    securityStatus: "PASSED",
    createdAt: now,
    updatedAt: now,
  };
}

test("Unauthenticated user cannot read or write profiles, projects, or server_settings", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("projects").get());
  await assertFails(unauthDb.collection("server_settings").doc("global").get());
});

test("User profile creation prevents role escalation and shadow fields", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, {
    email: "alice@example.com",
    email_verified: true,
  }).firestore();
  const now = new Date(Date.now() - 1000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      email: "alice@example.com",
      role: "USER",
      accountStatus: "ACTIVE",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Reject self-assigned ADMIN role
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).set({
      userId: BOB_UID,
      displayName: "Hacker",
      email: "hacker@example.com",
      role: "ADMIN",
      accountStatus: "ACTIVE",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Reject role update by non-admin
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      role: "ADMIN",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Allow owner to update buildServerUrl & displayName
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      displayName: "Alice Dev",
      buildServerUrl: "https://build.prantovau.dev",
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Email spoofing with unverified admin email is rejected", async () => {
  const spoofAdminDb = testEnv.authenticatedContext("spoof_1", {
    email: ADMIN_EMAIL,
    email_verified: false,
  }).firestore();
  const now = new Date(Date.now() - 1000);

  await assertFails(
    spoofAdminDb.collection("server_settings").doc("global").set({
      defaultBuildServerUrl: "https://evil.example.com",
      enforceHttpsOnly: false,
      maxUploadSizeMb: 50,
      rateLimitPerMinute: 30,
      maintenanceMode: false,
      minSupportedAppVersion: "1.0.0",
      updatedByEmail: ADMIN_EMAIL,
      updatedAt: now,
    })
  );
});

test("Verified admin can list users, suspend accounts, and update server_settings", async () => {
  const now = new Date(Date.now() - 5000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      email: "alice@example.com",
      role: "USER",
      accountStatus: "ACTIVE",
      createdAt: now,
      updatedAt: now,
    });
  });

  const adminDb = testEnv.authenticatedContext(ADMIN_UID, {
    email: ADMIN_EMAIL,
    email_verified: true,
  }).firestore();

  await assertSucceeds(adminDb.collection("users").get());
  await assertSucceeds(
    adminDb.collection("users").doc(ALICE_UID).update({
      accountStatus: "SUSPENDED",
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertSucceeds(
    adminDb.collection("server_settings").doc("global").set({
      defaultBuildServerUrl: "https://builder.prantovau.io",
      enforceHttpsOnly: true,
      maxUploadSizeMb: 100,
      rateLimitPerMinute: 20,
      maintenanceMode: false,
      minSupportedAppVersion: "1.0.0",
      updatedByEmail: ADMIN_EMAIL,
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Projects, builds, scans, and audit_logs enforce owner isolation, @DocumentId exclusion, and terminal locks", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, {
    email: "alice@example.com",
    email_verified: true,
  }).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID, {
    email: "bob@example.com",
    email_verified: true,
  }).firestore();

  const projRef = aliceDb.collection("users").doc(ALICE_UID).collection("projects").doc("proj_1");
  await assertSucceeds(projRef.set(validProjectPayload(ALICE_UID)));
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("projects").get());

  // Cross-user access denied
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("projects").doc("proj_1").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("projects").get());

  // Reject ghost "id" field
  const badPayload = { ...validProjectPayload(ALICE_UID), id: "proj_2" };
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("projects").doc("proj_2").set(badPayload)
  );

  // Build job terminal state locking
  const now = new Date(Date.now() - 2000);
  const buildRef = aliceDb.collection("users").doc(ALICE_UID).collection("builds").doc("build_1");
  await assertSucceeds(
    buildRef.set({
      userId: ALICE_UID,
      projectId: "proj_1",
      appName: "My Web App",
      packageName: "com.prantovau.mywebapp",
      buildType: "WEBVIEW_LINK",
      serverUrl: "",
      remoteJobId: "",
      status: "CONFIGURED",
      progressPercent: 100,
      apkDownloadUrl: "",
      apkSha256: "",
      logSummary: "Gradle project bundle generated.",
      errorMessage: "",
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    buildRef.update({
      status: "COMPLETED",
      progressPercent: 100,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Cannot mutate COMPLETED build job as normal user
  await assertFails(
    buildRef.update({
      status: "FAILED",
      updatedAt: new Date(Date.now() - 200),
    })
  );

  // Scans & audit logs are immutable on update
  const scanRef = aliceDb.collection("users").doc(ALICE_UID).collection("scans").doc("scan_1");
  await assertSucceeds(
    scanRef.set({
      userId: ALICE_UID,
      targetName: "sample.zip",
      targetType: "ZIP",
      riskLevel: "LOW",
      findingsCount: 0,
      findingsSummary: "No threats detected.",
      passedZipSlipCheck: true,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(scanRef.update({ riskLevel: "CRITICAL" }));

  const logRef = aliceDb.collection("users").doc(ALICE_UID).collection("audit_logs").doc("log_1");
  await assertSucceeds(
    logRef.set({
      userId: ALICE_UID,
      action: "PROJECT_CREATED",
      actorEmail: "alice@example.com",
      details: "Created Link-to-APK project My Web App",
      createdAt: now,
    })
  );
  await assertFails(logRef.update({ details: "tampered" }));
});
