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

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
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

function pastDate(offsetMs = 5000) {
  return new Date(Date.now() - offsetMs);
}

test("Unauthenticated users cannot read or write any collection", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("gigs").get()
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("services").get()
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Hacker",
      payoutHandle: "@hacker",
      payoutPlatform: "Venmo",
      weeklyGoalCents: 50000,
      defaultNote: "Thanks",
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );
});

test("UserProfile create, partial update, shadow field block, and cross-user isolation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = pastDate(10000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      payoutHandle: "@alice-m",
      payoutPlatform: "Venmo",
      weeklyGoalCents: 50000,
      defaultNote: "Thanks for supporting my side business!",
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      payoutHandle: "@alice-work",
      weeklyGoalCents: 75000,
      updatedAt: pastDate(1000),
    })
  );

  // Reject ghost field on update
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: pastDate(500),
    })
  );

  // Reject cross-user read and write
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).update({
      payoutHandle: "@bob-hijack",
      updatedAt: pastDate(500),
    })
  );
});

test("Gig lifecycle: create DRAFT, edit, mark REQUESTED, mark PAID, and enforce terminal lock", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const gigs = aliceDb.collection("users").doc(ALICE_UID).collection("gigs");
  const created = pastDate(10000);

  // Empty list query matches repository observeGigs()
  await assertSucceeds(gigs.get());

  // Valid create (no @DocumentId `id` field, no paidAt)
  await assertSucceeds(
    gigs.doc("gig_1").set({
      userId: ALICE_UID,
      title: "Backyard Lawn Mowing",
      clientName: "Sarah Jenkins",
      category: "YARD_WORK",
      amountCents: 4500,
      hoursWorked: 1.5,
      status: "DRAFT",
      notes: "Front and back yard with edging",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Reject create with @DocumentId `id` field
  await assertFails(
    gigs.doc("gig_bad_id").set({
      id: "gig_bad_id",
      userId: ALICE_UID,
      title: "Bad Gig",
      clientName: "Client",
      category: "OTHER",
      amountCents: 1000,
      hoursWorked: 1,
      status: "DRAFT",
      notes: "",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Reject create directly in PAID state
  await assertFails(
    gigs.doc("gig_bad_paid").set({
      userId: ALICE_UID,
      title: "Fake Paid",
      clientName: "Client",
      category: "OTHER",
      amountCents: 1000,
      hoursWorked: 1,
      status: "PAID",
      notes: "",
      paidAt: created,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Reject future timestamp
  await assertFails(
    gigs.doc("gig_future").set({
      userId: ALICE_UID,
      title: "Future Gig",
      clientName: "Client",
      category: "OTHER",
      amountCents: 1000,
      hoursWorked: 1,
      status: "DRAFT",
      notes: "",
      createdAt: new Date(Date.now() + 60000),
      updatedAt: new Date(Date.now() + 60000),
    })
  );

  // Action 1: Edit details while DRAFT
  await assertSucceeds(
    gigs.doc("gig_1").update({
      title: "Lawn Mowing + Blowing",
      amountCents: 5500,
      updatedAt: pastDate(4000),
    })
  );

  // Reject immutable createdAt edit
  await assertFails(
    gigs.doc("gig_1").update({
      createdAt: pastDate(2000),
      updatedAt: pastDate(2000),
    })
  );

  // Action 2: Mark REQUESTED
  await assertSucceeds(
    gigs.doc("gig_1").update({
      status: "REQUESTED",
      requestedAt: pastDate(3000),
      updatedAt: pastDate(3000),
    })
  );

  // Action 3: Mark PAID (terminal)
  await assertSucceeds(
    gigs.doc("gig_1").update({
      status: "PAID",
      paidAt: pastDate(1000),
      updatedAt: pastDate(1000),
    })
  );

  // Terminal state lock: updating PAID gig MUST fail
  await assertFails(
    gigs.doc("gig_1").update({
      amountCents: 99900,
      updatedAt: pastDate(500),
    })
  );
  await assertFails(
    gigs.doc("gig_1").update({
      status: "DRAFT",
      updatedAt: pastDate(500),
    })
  );

  // Delete still permitted for owner
  await assertSucceeds(gigs.doc("gig_1").delete());
});

test("ServiceOffering CRUD and cross-user denial", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const services = aliceDb.collection("users").doc(ALICE_UID).collection("services");
  const created = pastDate(10000);

  await assertSucceeds(services.get());

  await assertSucceeds(
    services.doc("svc_1").set({
      userId: ALICE_UID,
      title: "Resume Polish",
      category: "FREELANCE",
      rateCents: 4000,
      billingUnit: "FLAT",
      description: "ATS formatting and phrasing feedback",
      estimatedMinutes: 60,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    services.doc("svc_1").update({
      rateCents: 4500,
      updatedAt: pastDate(1000),
    })
  );

  // Invalid rate rejected
  await assertFails(
    services.doc("svc_1").update({
      rateCents: 0,
      updatedAt: pastDate(500),
    })
  );

  // Bob cannot list, read, or delete Alice's services
  const bobViewOfAlice = bobDb.collection("users").doc(ALICE_UID).collection("services");
  await assertFails(bobViewOfAlice.get());
  await assertFails(bobViewOfAlice.doc("svc_1").get());
  await assertFails(bobViewOfAlice.doc("svc_1").delete());
});
