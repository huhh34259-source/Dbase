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

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function pastTime(offsetMs = 5000) {
  return new Date(Date.now() - offsetMs);
}

function futureTime(offsetMs = 60000) {
  return new Date(Date.now() + offsetMs);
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

test("Unauthenticated user: cannot read or write any warehouse collection", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("materials").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("materials").doc("BHN-001").set({
      userId: ALICE_UID,
      nama: "Tepung Terigu",
      kategori: "Bahan Kering",
      stok: 50,
      stokMinimum: 10,
      satuan: "kg",
      gudang: "Gudang Utama",
      rak: "R-01",
      bin: "B-1",
      hpp: 14000,
      deleted: false,
      createdAt: pastTime(),
      updatedAt: pastTime(),
    })
  );
  await assertFails(unauthDb.collection("materials").get());
});

test("Owner materials CRUD: Kotlin-mirrored payload without id succeeds, ghost/tampered payloads fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = pastTime(10000);

  // Valid create (no @DocumentId `id` field)
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("materials").doc("BHN-100").set({
      userId: ALICE_UID,
      barcode: "8991234567890",
      nama: "Gula Pasir Kristal",
      kategori: "Bahan Kering",
      stok: 85.5,
      stokMinimum: 20,
      satuan: "kg",
      gudang: "Gudang Utama",
      rak: "R-02",
      bin: "B-3",
      hpp: 16500,
      supplierName: "PT Pangan Jaya",
      tanggalKadaluarsa: "2027-06-30",
      syncStatus: "SYNCED",
      deleted: false,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Partial update of mutable fields only
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("materials").doc("BHN-100").update({
      stok: 72.0,
      syncStatus: "SYNCED",
      updatedAt: pastTime(1000),
    })
  );

  // Subcollection list query
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("materials").where("deleted", "==", false).get()
  );

  // Reject ghost `id` field on fresh create
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("materials").doc("BHN-101").set({
      id: "BHN-101",
      userId: ALICE_UID,
      nama: "Minyak Goreng",
      kategori: "Cairan",
      stok: 30,
      stokMinimum: 5,
      satuan: "L",
      gudang: "Gudang Utama",
      rak: "R-01",
      bin: "B-2",
      hpp: 18000,
      deleted: false,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Reject immutable createdAt modification
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("materials").doc("BHN-100").update({
      createdAt: pastTime(200),
      updatedAt: pastTime(200),
    })
  );

  // Reject future timestamp
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("materials").doc("BHN-102").set({
      userId: ALICE_UID,
      nama: "Garam Halus",
      kategori: "Bahan Kering",
      stok: 10,
      stokMinimum: 2,
      satuan: "kg",
      gudang: "Gudang Utama",
      rak: "R-01",
      bin: "B-1",
      hpp: 8000,
      deleted: false,
      createdAt: futureTime(),
      updatedAt: futureTime(),
    })
  );

  // Reject oversized name
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("materials").doc("BHN-103").set({
      userId: ALICE_UID,
      nama: "X".repeat(160),
      kategori: "Bahan Kering",
      stok: 10,
      stokMinimum: 2,
      satuan: "kg",
      gudang: "Gudang Utama",
      rak: "R-01",
      bin: "B-1",
      hpp: 8000,
      deleted: false,
      createdAt: created,
      updatedAt: created,
    })
  );
});

test("Cross-user isolation: Alice cannot read or modify Bob's materials or suppliers", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("users").doc(BOB_UID).collection("materials").doc("BHN-BOB").set({
      userId: BOB_UID,
      nama: "Kopi Arabika",
      kategori: "Minuman",
      stok: 12,
      stokMinimum: 3,
      satuan: "kg",
      gudang: "Gudang B",
      rak: "R-01",
      bin: "B-1",
      hpp: 120000,
      deleted: false,
      createdAt: pastTime(10000),
      updatedAt: pastTime(10000),
    });
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("materials").doc("BHN-BOB").get());
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("materials").get());
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).collection("materials").doc("BHN-BOB").update({
      stok: 0,
      updatedAt: pastTime(500),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).collection("materials").doc("BHN-HIJACK").set({
      userId: ALICE_UID,
      nama: "Hijack",
      kategori: "Test",
      stok: 1,
      stokMinimum: 1,
      satuan: "kg",
      gudang: "Gudang A",
      rak: "R-01",
      bin: "B-1",
      hpp: 1000,
      deleted: false,
      createdAt: pastTime(1000),
      updatedAt: pastTime(1000),
    })
  );
});

test("Secondary subcollections (movements, suppliers, purchases, opnames, activity_logs, team_members) enforce schema", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = pastTime(8000);

  // Movement create + approval update
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("movements").doc("MUT-001").set({
      userId: ALICE_UID,
      bahanId: "BHN-100",
      bahanNama: "Gula Pasir",
      tipe: "KELUAR",
      jumlah: 60,
      satuan: "kg",
      stokSebelum: 100,
      stokSesudah: 100,
      lokasiGudang: "Gudang Utama / R-01 / B-1",
      catatan: "Batch produksi 12",
      actorEmail: "staff@example.com",
      actorRole: "STAFF",
      approvalStatus: "PENDING_APPROVAL",
      timestampMs: Date.now() - 1000,
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("movements").doc("MUT-001").update({
      approvalStatus: "APPROVED",
      stokSesudah: 40,
      approvedBy: "admin@example.com",
      updatedAt: pastTime(500),
    })
  );

  // Supplier
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("suppliers").doc("SUP-001").set({
      userId: ALICE_UID,
      nama: "PT Sumber Bahan",
      kategoriUtama: "Bahan Kering",
      phoneWa: "08123456789",
      email: "sales@sumber.co.id",
      alamat: "Jakarta",
      leadTimeHari: 2,
      catatan: "Prioritas",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Purchase
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("purchases").doc("PO-001").set({
      userId: ALICE_UID,
      supplierId: "SUP-001",
      supplierNama: "PT Sumber Bahan",
      bahanId: "BHN-100",
      bahanNama: "Gula Pasir",
      qty: 50,
      satuan: "kg",
      hargaPerUnit: 16000,
      totalHarga: 800000,
      noReferensi: "INV-99",
      tanggalMs: Date.now() - 1000,
      actorEmail: "admin@example.com",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Opname
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("opnames").doc("OPN-001").set({
      userId: ALICE_UID,
      bahanId: "BHN-100",
      bahanNama: "Gula Pasir",
      gudang: "Gudang Utama",
      rakBin: "R-01 / B-1",
      stokSistem: 40,
      stokFisik: 39,
      selisih: -1,
      nilaiSelisih: -16500,
      satuan: "kg",
      catatan: "Susut kemasan",
      actorEmail: "staff@example.com",
      timestampMs: Date.now() - 1000,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Activity Log (create succeeds, update fails because logs are immutable)
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("activity_logs").doc("LOG-001").set({
      userId: ALICE_UID,
      actorEmail: "admin@example.com",
      actorRole: "ADMIN",
      action: "TAMBAH_BAHAN",
      targetName: "Gula Pasir",
      detail: "85.5 kg",
      timestampMs: Date.now() - 1000,
      createdAt: created,
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("activity_logs").doc("LOG-001").update({
      action: "TAMPERED",
    })
  );

  // Team member
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("team_members").doc("mem_1").set({
      userId: ALICE_UID,
      memberEmail: "staff@example.com",
      displayName: "Budi Staff",
      role: "STAFF",
      assignedGudang: "Semua Gudang",
      active: true,
      createdAt: created,
      updatedAt: created,
    })
  );

  // List queries succeed for owner
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("movements").get());
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("suppliers").get());
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("purchases").get());
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("opnames").get());
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("activity_logs").get());
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("team_members").get());
});
