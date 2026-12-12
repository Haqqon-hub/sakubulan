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

test("Unauthenticated user: cannot read or write any user collections", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("month_plans").get()
  );
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("budget_categories")
      .doc("cat_1")
      .set({
        userId: ALICE_UID,
        monthKey: "2026-12",
        name: "Makan",
        allocatedAmount: 1500000,
        iconKey: "food",
        colorHex: "#0F766E",
        sortOrder: 0,
        createdAt: new Date(Date.now() - 1000),
        updatedAt: new Date(Date.now() - 1000),
      })
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("transactions").get()
  );
});

test("Authenticated owner: valid MonthPlan create, partial update, and negative guards", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);
  const planRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("month_plans")
    .doc("2026-12");

  await assertSucceeds(
    planRef.set({
      userId: ALICE_UID,
      monthKey: "2026-12",
      incomeTarget: 10000000,
      savingsTarget: 2000000,
      notes: "Fokus tabungan akhir tahun",
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    planRef.update({
      incomeTarget: 12000000,
      savingsTarget: 2500000,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // List query matching Kotlin repository
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("month_plans")
      .where("monthKey", "==", "2026-12")
      .get()
  );

  // Reject immutable createdAt modification
  await assertFails(
    planRef.update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject future timestamp
  await assertFails(
    planRef.update({
      incomeTarget: 13000000,
      updatedAt: new Date(Date.now() + 60000),
    })
  );

  // Reject ghost field on create
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("month_plans")
      .doc("2026-11")
      .set({
        id: "2026-11",
        userId: ALICE_UID,
        monthKey: "2026-11",
        incomeTarget: 8000000,
        savingsTarget: 1000000,
        createdAt: created,
        updatedAt: created,
      })
  );
});

test("Authenticated owner: valid BudgetCategory create, update, delete, and bounds", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);
  const catRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("budget_categories")
    .doc("cat_food");

  await assertSucceeds(
    catRef.set({
      userId: ALICE_UID,
      monthKey: "2026-12",
      name: "Kebutuhan Pokok",
      allocatedAmount: 2500000,
      iconKey: "food",
      colorHex: "#0F766E",
      sortOrder: 0,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    catRef.update({
      allocatedAmount: 3000000,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("budget_categories")
      .where("monthKey", "==", "2026-12")
      .get()
  );

  // Reject negative allocatedAmount
  await assertFails(
    catRef.update({
      allocatedAmount: -100,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject invalid colorHex
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("budget_categories")
      .doc("cat_bad_color")
      .set({
        userId: ALICE_UID,
        monthKey: "2026-12",
        name: "Lainnya",
        allocatedAmount: 500000,
        iconKey: "other",
        colorHex: "red",
        sortOrder: 1,
        createdAt: created,
        updatedAt: created,
      })
  );

  await assertSucceeds(catRef.delete());
});

test("Authenticated owner: valid TransactionItem create, update, and negative guards", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);
  const txRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("transactions")
    .doc("tx_1");

  await assertSucceeds(
    txRef.set({
      userId: ALICE_UID,
      monthKey: "2026-12",
      type: "EXPENSE",
      title: "Belanja Mingguan",
      amount: 350000,
      categoryId: "cat_food",
      categoryName: "Kebutuhan Pokok",
      dayOfMonth: 11,
      note: "Supermarket",
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    txRef.update({
      title: "Belanja Bulanan",
      amount: 425000,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("transactions")
      .where("monthKey", "==", "2026-12")
      .get()
  );

  // Reject zero amount
  await assertFails(
    txRef.update({
      amount: 0,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject invalid transaction type
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("transactions")
      .doc("tx_bad_type")
      .set({
        userId: ALICE_UID,
        monthKey: "2026-12",
        type: "TRANSFER",
        title: "Invalid",
        amount: 100000,
        categoryId: "",
        categoryName: "Lainnya",
        dayOfMonth: 11,
        createdAt: created,
        updatedAt: created,
      })
  );
});

test("Cross-user isolation: Alice cannot read or write Bob's financial data", async () => {
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 10000);

  await assertSucceeds(
    bobDb
      .collection("users")
      .doc(BOB_UID)
      .collection("transactions")
      .doc("bob_tx")
      .set({
        userId: BOB_UID,
        monthKey: "2026-12",
        type: "INCOME",
        title: "Gaji Bulanan",
        amount: 15000000,
        categoryId: "",
        categoryName: "Gaji",
        dayOfMonth: 1,
        createdAt: created,
        updatedAt: created,
      })
  );

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).collection("transactions").get()
  );
  await assertFails(
    aliceDb
      .collection("users")
      .doc(BOB_UID)
      .collection("transactions")
      .doc("bob_tx")
      .get()
  );
  await assertFails(
    aliceDb
      .collection("users")
      .doc(BOB_UID)
      .collection("transactions")
      .doc("bob_tx")
      .update({ amount: 1 })
  );
  await assertFails(
    aliceDb
      .collection("users")
      .doc(BOB_UID)
      .collection("transactions")
      .doc("bob_tx")
      .delete()
  );
});
