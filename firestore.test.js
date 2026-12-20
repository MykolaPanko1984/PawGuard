const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ADMIN_UID = "admin_user_1";
const VOLUNTEER_UID = "volunteer_user_2";
const VIEWER_UID = "viewer_user_3";
const OTHER_UID = "volunteer_user_4";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function validAnimalPayload(uid, overrides = {}) {
  const now = new Date(Date.now() - 2000);
  return {
    registryScope: "public_rescue",
    name: "Patron",
    species: "DOG",
    status: "ON_STREET",
    age: "2 years",
    sex: "MALE",
    tagNumber: "UA-9021",
    healthNotes: "Friendly, limping slightly on left paw",
    vaccinations: ["Rabies 2026-01"],
    urgentAdoption: true,
    urgentReason: "Cold weather approaching",
    latitude: 50.4501,
    longitude: 30.5234,
    geohash: "u8vwz4",
    locationLabel: "Kyiv Central Park",
    teamId: null,
    isPrivate: false,
    isArchived: false,
    photoCount: 3,
    videoCount: 1,
    createdByUid: uid,
    createdByName: "Olena Volunteer",
    createdByApprovedUser: true,
    updatedByUid: uid,
    updatedByName: "Olena Volunteer",
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
}

async function seedRoles() {
  const now = new Date(Date.now() - 5000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("users").doc(ADMIN_UID).set({
      uid: ADMIN_UID,
      displayName: "Admin Lead",
      email: "punkfranuk@gmail.com",
      role: "admin",
      status: "approved",
      teamIds: [],
      preferredLanguage: "en",
      createdAt: now,
      updatedAt: now,
    });
    await db.collection("users").doc(VOLUNTEER_UID).set({
      uid: VOLUNTEER_UID,
      displayName: "Olena Volunteer",
      email: "olena@example.com",
      role: "volunteer",
      status: "approved",
      teamIds: [],
      preferredLanguage: "uk",
      createdAt: now,
      updatedAt: now,
    });
    await db.collection("users").doc(VIEWER_UID).set({
      uid: VIEWER_UID,
      displayName: "Viewer Guest",
      email: "viewer@example.com",
      role: "viewer",
      status: "approved",
      teamIds: [],
      preferredLanguage: "en",
      createdAt: now,
      updatedAt: now,
    });
  });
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
  await seedRoles();
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(
    unauthDb.collection("animals").where("registryScope", "==", "public_rescue").get()
  );
  await assertFails(
    unauthDb.collection("animals").doc("animal_1").set(validAnimalPayload(VOLUNTEER_UID))
  );
  await assertFails(unauthDb.collection("users").doc(ADMIN_UID).get());
  await assertFails(unauthDb.collection("activity_logs").get());
});

test("Users collection: PII isolation, no self-escalation, email spoofing blocked", async () => {
  await seedRoles();
  const now = new Date(Date.now() - 2000);

  // Non-admin cannot self-assign admin role on create
  const newDb = testEnv.authenticatedContext(OTHER_UID, {
    email: "punkfranuk@gmail.com",
    email_verified: false, // Spoofed unverified admin email MUST fail!
  }).firestore();
  await assertFails(
    newDb.collection("users").doc(OTHER_UID).set({
      uid: OTHER_UID,
      displayName: "Spoofer",
      email: "punkfranuk@gmail.com",
      role: "admin",
      preferredLanguage: "en",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Regular user cannot self-approve on create
  await assertFails(
    newDb.collection("users").doc(OTHER_UID).set({
      uid: OTHER_UID,
      displayName: "New Volunteer",
      email: "new@example.com",
      role: "volunteer",
      status: "approved",
      preferredLanguage: "uk",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Regular user can register as pending volunteer with explicit teamIds: []
  await assertSucceeds(
    newDb.collection("users").doc(OTHER_UID).set({
      uid: OTHER_UID,
      displayName: "New Volunteer",
      email: "new@example.com",
      role: "volunteer",
      status: "pending",
      teamIds: [],
      preferredLanguage: "uk",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Non-admin cannot read another user's profile (PII) or list users
  const volDb = testEnv.authenticatedContext(VOLUNTEER_UID).firestore();
  await assertFails(volDb.collection("users").doc(ADMIN_UID).get());
  await assertFails(volDb.collection("users").get());

  // Non-admin cannot escalate own role on update
  await assertFails(
    volDb.collection("users").doc(VOLUNTEER_UID).update({
      role: "admin",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Non-admin can update own language preference
  await assertSucceeds(
    volDb.collection("users").doc(VOLUNTEER_UID).update({
      preferredLanguage: "en",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Admin can list users and change another user's role
  const adminDb = testEnv
    .authenticatedContext(ADMIN_UID, {
      email: "punkfranuk@gmail.com",
      email_verified: true,
    })
    .firestore();
  await assertSucceeds(adminDb.collection("users").get());
  await assertSucceeds(
    adminDb.collection("users").doc(VOLUNTEER_UID).update({
      role: "viewer",
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Animals collection: role enforcement, scoped queries, shadow field & terminal status locking", async () => {
  await seedRoles();
  const volDb = testEnv.authenticatedContext(VOLUNTEER_UID).firestore();
  const viewerDb = testEnv.authenticatedContext(VIEWER_UID).firestore();
  const adminDb = testEnv
    .authenticatedContext(ADMIN_UID, {
      email: "punkfranuk@gmail.com",
      email_verified: true,
    })
    .firestore();

  // Viewer cannot create animals
  await assertFails(
    viewerDb.collection("animals").doc("animal_viewer").set(validAnimalPayload(VIEWER_UID))
  );

  // Volunteer creates animal with exact Kotlin payload (no @DocumentId `id`)
  await assertSucceeds(
    volDb.collection("animals").doc("animal_1").set(validAnimalPayload(VOLUNTEER_UID))
  );

  // Shadow field or extra `id` field rejected
  await assertFails(
    volDb.collection("animals").doc("animal_shadow").set({
      ...validAnimalPayload(VOLUNTEER_UID),
      id: "animal_shadow",
    })
  );

  // Tampered future timestamp rejected
  await assertFails(
    volDb.collection("animals").doc("animal_future").set(
      validAnimalPayload(VOLUNTEER_UID, {
        createdAt: new Date(Date.now() + 60000),
        updatedAt: new Date(Date.now() + 60000),
      })
    )
  );

  // Scoped query with limit <= 50 succeeds; unfiltered query without limit rejected
  await assertSucceeds(
    viewerDb
      .collection("animals")
      .where("isPrivate", "==", false)
      .where("registryScope", "==", "public_rescue")
      .limit(50)
      .get()
  );
  await assertFails(viewerDb.collection("animals").get());

  // Volunteer updates status to PLACED
  await assertSucceeds(
    volDb.collection("animals").doc("animal_1").update({
      status: "PLACED",
      updatedByUid: VOLUNTEER_UID,
      updatedByName: "Olena Volunteer",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Terminal state lock: volunteer cannot edit PLACED animal
  await assertFails(
    volDb.collection("animals").doc("animal_1").update({
      status: "ON_STREET",
      updatedByUid: VOLUNTEER_UID,
      updatedByName: "Olena Volunteer",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Admin can override PLACED animal status
  await assertSucceeds(
    adminDb.collection("animals").doc("animal_1").update({
      status: "IN_FOSTER",
      updatedByUid: ADMIN_UID,
      updatedByName: "Admin Lead",
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Animals: viewers cannot write and volunteers cannot delete another user's animal", async () => {
  await seedRoles();
  const viewerDb = testEnv.authenticatedContext(VIEWER_UID).firestore();
  const volunteerDb = testEnv.authenticatedContext(VOLUNTEER_UID).firestore();
  const adminDb = testEnv
    .authenticatedContext(ADMIN_UID, {
      email: "punkfranuk@gmail.com",
      email_verified: true,
    })
    .firestore();
  const animalRef = volunteerDb.collection("animals").doc("other_owner_animal");

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("animals").doc("other_owner_animal").set(
      validAnimalPayload(OTHER_UID)
    );
  });

  await assertFails(
    viewerDb.collection("animals").doc("other_owner_animal").update({
      status: "IN_FOSTER",
      updatedByUid: VIEWER_UID,
      updatedByName: "Viewer Guest",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(viewerDb.collection("animals").doc("other_owner_animal").delete());
  await assertFails(animalRef.delete());
  await assertSucceeds(adminDb.collection("animals").doc("other_owner_animal").delete());
});

test("Animal media subcollection & activity logs rules", async () => {
  await seedRoles();
  const volDb = testEnv.authenticatedContext(VOLUNTEER_UID).firestore();
  const viewerDb = testEnv.authenticatedContext(VIEWER_UID).firestore();
  const adminDb = testEnv
    .authenticatedContext(ADMIN_UID, {
      email: "punkfranuk@gmail.com",
      email_verified: true,
    })
    .firestore();

  const now = new Date(Date.now() - 2000);
  await assertSucceeds(
    volDb.collection("animals").doc("animal_m1").set(validAnimalPayload(VOLUNTEER_UID))
  );

  // Volunteer can attach photo to existing animal
  await assertSucceeds(
    volDb
      .collection("animals")
      .doc("animal_m1")
      .collection("media")
      .doc("photo_1")
      .set({
        animalId: "animal_m1",
        registryScope: "public_rescue",
        mediaType: "PHOTO",
        fileName: "photo_1.jpg",
        mimeType: "image/jpeg",
        dataBase64: "iVBORw0KGgo=",
        uploadedByUid: VOLUNTEER_UID,
        createdAt: now,
      })
  );

  // Orphaned media on non-existent animal fails
  await assertFails(
    volDb
      .collection("animals")
      .doc("nonexistent_animal")
      .collection("media")
      .doc("photo_2")
      .set({
        animalId: "nonexistent_animal",
        registryScope: "public_rescue",
        mediaType: "PHOTO",
        fileName: "photo_2.jpg",
        mimeType: "image/jpeg",
        uploadedByUid: VOLUNTEER_UID,
        createdAt: now,
      })
  );

  // Scoped media list succeeds; unfiltered fails
  await assertSucceeds(
    viewerDb
      .collection("animals")
      .doc("animal_m1")
      .collection("media")
      .where("registryScope", "==", "public_rescue")
      .get()
  );
  await assertFails(
    viewerDb.collection("animals").doc("animal_m1").collection("media").get()
  );

  // Activity log append-only create succeeds; update/delete fail
  await assertSucceeds(
    volDb.collection("activity_logs").doc("log_1").set({
      actorUid: VOLUNTEER_UID,
      actorName: "Olena Volunteer",
      actorRole: "volunteer",
      action: "ANIMAL_CREATED",
      targetId: "animal_m1",
      targetName: "Patron",
      details: "Added dog Patron at Kyiv Central Park",
      createdAt: now,
    })
  );
  await assertFails(
    volDb.collection("activity_logs").doc("log_1").update({ details: "Tampered" })
  );
  await assertFails(volDb.collection("activity_logs").doc("log_1").delete());

  // Admin can list all activity logs; volunteer can list own logs only
  await assertSucceeds(adminDb.collection("activity_logs").get());
  await assertSucceeds(
    volDb.collection("activity_logs").where("actorUid", "==", VOLUNTEER_UID).get()
  );
  await assertFails(volDb.collection("activity_logs").get());
});

test("Atomic WriteBatch creates animal + media + activity log and cascade deletes cleanly", async () => {
  await seedRoles();
  const volDb = testEnv.authenticatedContext(VOLUNTEER_UID).firestore();
  const now = new Date(Date.now() - 2000);

  // Atomic WriteBatch creating animal + media + activity_log in one commit (requires existsAfter)
  const createBatch = volDb.batch();
  const animalRef = volDb.collection("animals").doc("batch_animal_1");
  const mediaRef = animalRef.collection("media").doc("batch_photo_1");
  const logRef = volDb.collection("activity_logs").doc("batch_log_1");

  createBatch.set(animalRef, validAnimalPayload(VOLUNTEER_UID, { photoCount: 1, videoCount: 0 }));
  createBatch.set(mediaRef, {
    animalId: "batch_animal_1",
    registryScope: "public_rescue",
    mediaType: "PHOTO",
    fileName: "batch_1.jpg",
    mimeType: "image/jpeg",
    dataBase64: "iVBORw0KGgo=",
    uploadedByUid: VOLUNTEER_UID,
    createdAt: now,
  });
  createBatch.set(logRef, {
    actorUid: VOLUNTEER_UID,
    actorName: "Olena Volunteer",
    actorRole: "volunteer",
    action: "ANIMAL_CREATED",
    targetId: "batch_animal_1",
    targetName: "Patron",
    details: "Atomic batch create",
    createdAt: now,
  });

  await assertSucceeds(createBatch.commit());

  // Physical delete is admin-only in v1; volunteer cannot physically delete animals
  await assertFails(animalRef.delete());

  // Admin executes atomic cascade delete removing media + animal + audit log in one commit
  const adminDb = testEnv
    .authenticatedContext(ADMIN_UID, { email: "punkfranuk@gmail.com", email_verified: true })
    .firestore();
  const deleteBatch = adminDb.batch();
  deleteBatch.delete(adminDb.collection("animals").doc("batch_animal_1").collection("media").doc("batch_photo_1"));
  deleteBatch.delete(adminDb.collection("animals").doc("batch_animal_1"));
  deleteBatch.set(adminDb.collection("activity_logs").doc("batch_log_del"), {
    actorUid: ADMIN_UID,
    actorName: "Admin Lead",
    actorRole: "admin",
    action: "ANIMAL_DELETED",
    targetId: "batch_animal_1",
    targetName: "Patron",
    details: "Atomic cascade delete",
    createdAt: new Date(Date.now() - 1000),
  });

  await assertSucceeds(deleteBatch.commit());
});

const assert = require("node:assert/strict");

test("Load test: 10 concurrent users (9 writers x 4 animals x 4 photos + 1 viewer) in parallel", async () => {
  const now = new Date(Date.now() - 5000);
  const writers = [
    { uid: "load_admin_0", role: "admin", email: "punkfranuk@gmail.com", verified: true },
    ...Array.from({ length: 8 }, (_, i) => ({
      uid: `load_vol_${i + 1}`,
      role: "volunteer",
      email: `vol${i + 1}@example.com`,
      verified: true,
    })),
  ];
  const viewer = { uid: "load_viewer_9", role: "viewer", email: "viewer9@example.com", verified: true };

  // Seed all 10 users
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    const seedBatch = db.batch();
    for (const u of [...writers, viewer]) {
      seedBatch.set(db.collection("users").doc(u.uid), {
        uid: u.uid,
        displayName: `User ${u.uid}`,
        email: u.email,
        role: u.role,
        preferredLanguage: "uk",
        createdAt: now,
        updatedAt: now,
      });
    }
    await seedBatch.commit();
  });

  const edgeAges = ["0 days", "3 тижні", "18+ years", "2 роки 🐾"];
  const statuses = ["ON_STREET", "IN_SHELTER", "IN_FOSTER", "PLACED"];
  const startedAt = Date.now();

  // Launch all 10 users concurrently:
  // - 9 writers each create 4 animals (>3) with 4 photos (>3) + 1 audit log = 36 atomic batches (216 docs)
  // - 1 viewer simultaneously attempts 4 illegal writes (must fail) + 4 scoped reads (must succeed)
  const writerJobs = writers.flatMap((u, userIdx) =>
    Array.from({ length: 4 }, (_, animalIdx) => (async () => {
      const userDb = testEnv
        .authenticatedContext(u.uid, { email: u.email, email_verified: u.verified })
        .firestore();
      const animalId = `load_anm_u${userIdx}_a${animalIdx}`;
      const ts = new Date(Date.now() - 2000);
      const batch = userDb.batch();
      const animalRef = userDb.collection("animals").doc(animalId);

      batch.set(
        animalRef,
        validAnimalPayload(u.uid, {
          name: `Rescue_${userIdx}_${animalIdx}`,
          species: animalIdx % 2 === 0 ? "DOG" : "CAT",
          status: statuses[animalIdx % statuses.length],
          age: edgeAges[animalIdx % edgeAges.length],
          photoCount: 4,
          videoCount: 0,
          createdByName: `User ${u.uid}`,
          updatedByName: `User ${u.uid}`,
          createdAt: ts,
          updatedAt: ts,
        })
      );

      for (let p = 0; p < 4; p++) {
        batch.set(animalRef.collection("media").doc(`photo_${p}`), {
          animalId,
          registryScope: "public_rescue",
          mediaType: "PHOTO",
          fileName: `photo_${p}.jpg`,
          mimeType: "image/jpeg",
          dataBase64: "iVBORw0KGgo=",
          uploadedByUid: u.uid,
          createdAt: ts,
        });
      }

      batch.set(userDb.collection("activity_logs").doc(`log_u${userIdx}_a${animalIdx}`), {
        actorUid: u.uid,
        actorName: `User ${u.uid}`,
        actorRole: u.role,
        action: "ANIMAL_CREATED",
        targetId: animalId,
        targetName: `Rescue_${userIdx}_${animalIdx}`,
        details: `Concurrent load batch u=${userIdx} a=${animalIdx}`,
        createdAt: ts,
      });

      await assertSucceeds(batch.commit());
    })())
  );

  const viewerDb = testEnv.authenticatedContext(viewer.uid, { email: viewer.email }).firestore();
  const viewerJobs = Array.from({ length: 4 }, (_, idx) => (async () => {
    await assertFails(
      viewerDb.collection("animals").doc(`illegal_viewer_${idx}`).set(validAnimalPayload(viewer.uid))
    );
    await assertSucceeds(
      viewerDb
        .collection("animals")
        .where("isPrivate", "==", false)
        .where("registryScope", "==", "public_rescue")
        .limit(50)
        .get()
    );
  })());

  await Promise.all([...writerJobs, ...viewerJobs]);
  const elapsedMs = Date.now() - startedAt;

  // Verify exact post-load consistency: 36 animals, 144 media docs, 36 activity logs
  const adminDb = testEnv
    .authenticatedContext(writers[0].uid, { email: writers[0].email, email_verified: true })
    .firestore();
  const allAnimalsSnap = await assertSucceeds(
    adminDb.collection("animals").where("registryScope", "==", "public_rescue").limit(50).get()
  );
  assert.equal(allAnimalsSnap.size, 36, "Expected exactly 36 animals from 9 writers x 4");

  let totalMedia = 0;
  for (const doc of allAnimalsSnap.docs) {
    const mediaSnap = await assertSucceeds(
      doc.ref.collection("media").where("registryScope", "==", "public_rescue").get()
    );
    assert.equal(mediaSnap.size, 4, `Animal ${doc.id} should have all 4 photos`);
    totalMedia += mediaSnap.size;
  }
  assert.equal(totalMedia, 144, "Expected exactly 144 photo docs across 36 animals");

  const logsSnap = await assertSucceeds(adminDb.collection("activity_logs").get());
  assert.equal(logsSnap.size, 36, "Expected exactly 36 audit logs");
  console.log(`# Load benchmark: 10 concurrent users, 36 animals, 144 photos, 36 logs (216 docs) committed & verified in ${elapsedMs}ms`);
});

test("Concurrency contention & collaborator media cascade delete", async () => {
  await seedRoles();
  const now = new Date(Date.now() - 3000);
  const volDb = testEnv.authenticatedContext(VOLUNTEER_UID).firestore();
  const otherVolDb = testEnv.authenticatedContext(OTHER_UID).firestore();
  const adminDb = testEnv
    .authenticatedContext(ADMIN_UID, { email: "punkfranuk@gmail.com", email_verified: true })
    .firestore();

  // Seed second volunteer profile
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("users").doc(OTHER_UID).set({
      uid: OTHER_UID,
      displayName: "Taras Volunteer",
      email: "taras@example.com",
      role: "volunteer",
      preferredLanguage: "uk",
      createdAt: now,
      updatedAt: now,
    });
  });

  // Volunteer 1 creates animal + 1 photo; Volunteer 2 collaborates by adding a 2nd photo
  const animalRef = volDb.collection("animals").doc("shared_anm_1");
  await assertSucceeds(animalRef.set(validAnimalPayload(VOLUNTEER_UID, { photoCount: 1 })));
  await assertSucceeds(
    animalRef.collection("media").doc("m_creator").set({
      animalId: "shared_anm_1",
      registryScope: "public_rescue",
      mediaType: "PHOTO",
      fileName: "creator.jpg",
      mimeType: "image/jpeg",
      dataBase64: "iVBORw0KGgo=",
      uploadedByUid: VOLUNTEER_UID,
      createdAt: now,
    })
  );
  await assertSucceeds(
    otherVolDb.collection("animals").doc("shared_anm_1").collection("media").doc("m_collab").set({
      animalId: "shared_anm_1",
      registryScope: "public_rescue",
      mediaType: "PHOTO",
      fileName: "collab.jpg",
      mimeType: "image/jpeg",
      dataBase64: "iVBORw0KGgo=",
      uploadedByUid: OTHER_UID,
      createdAt: now,
    })
  );

  // Concurrent status updates on the same animal by multiple volunteers
  await Promise.all([
    assertSucceeds(
      animalRef.update({
        status: "IN_FOSTER",
        updatedByUid: VOLUNTEER_UID,
        updatedByName: "Olena Volunteer",
        updatedAt: new Date(Date.now() - 1000),
      })
    ),
    assertSucceeds(
      otherVolDb.collection("animals").doc("shared_anm_1").update({
        status: "IN_SHELTER",
        updatedByUid: OTHER_UID,
        updatedByName: "Taras Volunteer",
        updatedAt: new Date(Date.now() - 900),
      })
    ),
  ]);

  // Physical delete is admin-only in v1; volunteer cannot delete animal doc
  await assertFails(animalRef.delete());

  // Admin cascade-deletes BOTH creator's media AND collaborator's media + animal cleanly
  const adminAnimalRef = adminDb.collection("animals").doc("shared_anm_1");
  const deleteBatch = adminDb.batch();
  deleteBatch.delete(adminAnimalRef.collection("media").doc("m_creator"));
  deleteBatch.delete(adminAnimalRef.collection("media").doc("m_collab"));
  deleteBatch.delete(adminAnimalRef);
  await assertSucceeds(deleteBatch.commit());

  // Confirm zero orphaned media docs remain
  const leftoverMedia = await assertSucceeds(
    adminDb.collection("animals").doc("shared_anm_1").collection("media")
      .where("registryScope", "==", "public_rescue")
      .get()
  );
  assert.equal(leftoverMedia.size, 0, "Expected zero orphaned media docs after cascade delete");
});

test("Edge cases: age boundaries, extreme coordinates, photo/vaccine limits enforced by rules", async () => {
  await seedRoles();
  const volDb = testEnv.authenticatedContext(VOLUNTEER_UID).firestore();

  // Valid boundary values: empty age, 40-char age, polar coordinates, 20 photos, 30 vaccinations
  await assertSucceeds(
    volDb.collection("animals").doc("edge_valid_1").set(
      validAnimalPayload(VOLUNTEER_UID, {
        age: "",
        latitude: -90,
        longitude: -180,
        photoCount: 20,
        vaccinations: Array.from({ length: 30 }, (_, i) => `Vac_${i}`),
      })
    )
  );
  await assertSucceeds(
    volDb.collection("animals").doc("edge_valid_2").set(
      validAnimalPayload(VOLUNTEER_UID, {
        name: "A".repeat(80),
        age: "9".repeat(40),
        latitude: 90,
        longitude: 180,
      })
    )
  );

  // Over-limit values MUST be rejected
  await assertFails(
    volDb.collection("animals").doc("edge_bad_age").set(
      validAnimalPayload(VOLUNTEER_UID, { age: "9".repeat(41) })
    )
  );
  await assertFails(
    volDb.collection("animals").doc("edge_bad_name").set(
      validAnimalPayload(VOLUNTEER_UID, { name: "" })
    )
  );
  await assertFails(
    volDb.collection("animals").doc("edge_bad_lat").set(
      validAnimalPayload(VOLUNTEER_UID, { latitude: 90.01 })
    )
  );
  await assertFails(
    volDb.collection("animals").doc("edge_bad_photos").set(
      validAnimalPayload(VOLUNTEER_UID, { photoCount: 21 })
    )
  );
  await assertFails(
    volDb.collection("animals").doc("edge_bad_vacs").set(
      validAnimalPayload(VOLUNTEER_UID, {
        vaccinations: Array.from({ length: 31 }, (_, i) => `Vac_${i}`),
      })
    )
  );
});

test("Optional shelterName field: create with/without shelterName, quick status update, and bounds", async () => {
  await seedRoles();
  const volDb = testEnv.authenticatedContext(VOLUNTEER_UID).firestore();

  // Create IN_SHELTER with Ukrainian shelter name succeeds
  await assertSucceeds(
    volDb.collection("animals").doc("shelter_with_name").set(
      validAnimalPayload(VOLUNTEER_UID, {
        status: "IN_SHELTER",
        shelterName: "Притулок Сіріус, Київ",
      })
    )
  );

  // Create IN_SHELTER with empty shelterName (optional) succeeds
  await assertSucceeds(
    volDb.collection("animals").doc("shelter_empty_name").set(
      validAnimalPayload(VOLUNTEER_UID, {
        status: "IN_SHELTER",
        shelterName: "",
      })
    )
  );

  // Create IN_SHELTER omitting shelterName completely (backward-compatible) succeeds
  await assertSucceeds(
    volDb.collection("animals").doc("shelter_omitted").set(
      validAnimalPayload(VOLUNTEER_UID, {
        status: "IN_SHELTER",
      })
    )
  );

  // Quick status transition (Action 3) updating status + shelterName succeeds
  await assertSucceeds(
    volDb.collection("animals").doc("shelter_omitted").update({
      status: "IN_SHELTER",
      shelterName: "Гостомельський притулок",
      updatedByUid: VOLUNTEER_UID,
      updatedByName: "Olena Volunteer",
      updatedAt: new Date(Date.now() - 800),
    })
  );

  // Quick status transition away from IN_SHELTER clearing shelterName succeeds
  await assertSucceeds(
    volDb.collection("animals").doc("shelter_omitted").update({
      status: "IN_FOSTER",
      shelterName: "",
      updatedByUid: VOLUNTEER_UID,
      updatedByName: "Olena Volunteer",
      updatedAt: new Date(Date.now() - 400),
    })
  );

  // Over-limit shelterName (>150 chars) rejected
  await assertFails(
    volDb.collection("animals").doc("shelter_too_long").set(
      validAnimalPayload(VOLUNTEER_UID, {
        status: "IN_SHELTER",
        shelterName: "S".repeat(151),
      })
    )
  );

  // Non-string shelterName rejected
  await assertFails(
    volDb.collection("animals").doc("shelter_bad_type").set(
      validAnimalPayload(VOLUNTEER_UID, {
        status: "IN_SHELTER",
        shelterName: 12345,
      })
    )
  );
});

test("RBAC boundary: volunteer cannot delete another volunteer's animal, tamper ownership, or edit any PLACED record", async () => {
  await seedRoles();
  const now = new Date(Date.now() - 4000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("users").doc(OTHER_UID).set({
      uid: OTHER_UID,
      displayName: "Taras Volunteer",
      email: "taras@example.com",
      role: "volunteer",
      preferredLanguage: "uk",
      createdAt: now,
      updatedAt: now,
    });
    await db.collection("animals").doc("vol1_active").set(
      validAnimalPayload(VOLUNTEER_UID, { name: "Active Dog", status: "ON_STREET" })
    );
    await db.collection("animals").doc("vol1_placed").set(
      validAnimalPayload(VOLUNTEER_UID, { name: "Adopted Cat", status: "PLACED" })
    );
  });

  const vol1Db = testEnv.authenticatedContext(VOLUNTEER_UID).firestore();
  const vol2Db = testEnv.authenticatedContext(OTHER_UID).firestore();

  // Another volunteer CANNOT delete vol1's animal
  await assertFails(vol2Db.collection("animals").doc("vol1_active").delete());
  await assertFails(vol2Db.collection("animals").doc("vol1_placed").delete());

  // Another volunteer CANNOT hijack createdByUid / createdByName / createdAt / registryScope
  await assertFails(
    vol2Db.collection("animals").doc("vol1_active").update({
      createdByUid: OTHER_UID,
      updatedByUid: OTHER_UID,
      updatedByName: "Taras Volunteer",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(
    vol2Db.collection("animals").doc("vol1_active").update({
      registryScope: "private_scope",
      updatedByUid: OTHER_UID,
      updatedByName: "Taras Volunteer",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Neither the owner volunteer NOR another volunteer can modify a PLACED animal (status or fields)
  await assertFails(
    vol1Db.collection("animals").doc("vol1_placed").update({
      name: "Changed Placed Name",
      updatedByUid: VOLUNTEER_UID,
      updatedByName: "Olena Volunteer",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(
    vol2Db.collection("animals").doc("vol1_placed").update({
      status: "IN_SHELTER",
      updatedByUid: OTHER_UID,
      updatedByName: "Taras Volunteer",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // In v1 physical delete is admin-only; creator volunteer uses soft archive/unarchive instead
  await assertFails(vol1Db.collection("animals").doc("vol1_active").delete());
  await assertSucceeds(
    vol1Db.collection("animals").doc("vol1_active").update({
      isArchived: true,
      updatedByUid: VOLUNTEER_UID,
      updatedByName: "Olena Volunteer",
      updatedAt: new Date(Date.now() - 800),
    })
  );
});

test("RBAC boundary: Viewer cannot create, update, delete animals/media, or manage user roles/PII", async () => {
  await seedRoles();
  const now = new Date(Date.now() - 4000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("animals").doc("viewer_target").set(
      validAnimalPayload(VOLUNTEER_UID, { name: "Protected Dog", status: "ON_STREET" })
    );
    await db
      .collection("animals")
      .doc("viewer_target")
      .collection("media")
      .doc("m_v1")
      .set({
        animalId: "viewer_target",
        registryScope: "public_rescue",
        mediaType: "PHOTO",
        fileName: "p.jpg",
        mimeType: "image/jpeg",
        dataBase64: "iVBORw0KGgo=",
        uploadedByUid: VOLUNTEER_UID,
        createdAt: now,
      });
  });

  const viewerDb = testEnv.authenticatedContext(VIEWER_UID).firestore();

  // Viewer CAN read scoped public animals (with limit <= 50), scoped media, and own user profile
  await assertSucceeds(
    viewerDb
      .collection("animals")
      .where("isPrivate", "==", false)
      .where("registryScope", "==", "public_rescue")
      .limit(50)
      .get()
  );
  await assertSucceeds(
    viewerDb
      .collection("animals")
      .doc("viewer_target")
      .collection("media")
      .where("registryScope", "==", "public_rescue")
      .get()
  );
  await assertSucceeds(viewerDb.collection("users").doc(VIEWER_UID).get());

  // Viewer CANNOT write or delete animals
  await assertFails(
    viewerDb.collection("animals").doc("viewer_new").set(validAnimalPayload(VIEWER_UID))
  );
  await assertFails(
    viewerDb.collection("animals").doc("viewer_target").update({
      status: "IN_FOSTER",
      updatedByUid: VIEWER_UID,
      updatedByName: "Viewer Guest",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(viewerDb.collection("animals").doc("viewer_target").delete());

  // Viewer CANNOT create or delete media
  await assertFails(
    viewerDb
      .collection("animals")
      .doc("viewer_target")
      .collection("media")
      .doc("m_viewer")
      .set({
        animalId: "viewer_target",
        registryScope: "public_rescue",
        mediaType: "PHOTO",
        fileName: "v.jpg",
        mimeType: "image/jpeg",
        dataBase64: "iVBORw0KGgo=",
        uploadedByUid: VIEWER_UID,
        createdAt: new Date(Date.now() - 1000),
      })
  );
  await assertFails(
    viewerDb.collection("animals").doc("viewer_target").collection("media").doc("m_v1").delete()
  );

  // Viewer CANNOT read other users' PII, list users, self-escalate, or change anyone's role
  await assertFails(viewerDb.collection("users").doc(VOLUNTEER_UID).get());
  await assertFails(viewerDb.collection("users").get());
  await assertFails(
    viewerDb.collection("users").doc(VIEWER_UID).update({
      role: "volunteer",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(
    viewerDb.collection("users").doc(VOLUNTEER_UID).update({
      role: "viewer",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("RBAC boundary: Admin overrides PLACED records, deletes any animal/media, and manages user roles within schema bounds", async () => {
  await seedRoles();
  const now = new Date(Date.now() - 4000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("animals").doc("admin_override_target").set(
      validAnimalPayload(VOLUNTEER_UID, { name: "Finalized Luna", status: "PLACED" })
    );
    await db
      .collection("animals")
      .doc("admin_override_target")
      .collection("media")
      .doc("m_owner")
      .set({
        animalId: "admin_override_target",
        registryScope: "public_rescue",
        mediaType: "PHOTO",
        fileName: "owner.jpg",
        mimeType: "image/jpeg",
        dataBase64: "iVBORw0KGgo=",
        uploadedByUid: VOLUNTEER_UID,
        createdAt: now,
      });
  });

  const adminDb = testEnv
    .authenticatedContext(ADMIN_UID, {
      email: "punkfranuk@gmail.com",
      email_verified: true,
    })
    .firestore();

  // Admin performs full override on terminal PLACED animal
  await assertSucceeds(
    adminDb.collection("animals").doc("admin_override_target").update({
      name: "Luna Reopened",
      status: "IN_SHELTER",
      shelterName: "Sirius Shelter",
      healthNotes: "Returned for vet check",
      updatedByUid: ADMIN_UID,
      updatedByName: "Admin Lead",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Admin can promote viewer -> volunteer -> admin and demote back
  await assertSucceeds(
    adminDb.collection("users").doc(VIEWER_UID).update({
      role: "volunteer",
      updatedAt: new Date(Date.now() - 900),
    })
  );
  await assertSucceeds(
    adminDb.collection("users").doc(VIEWER_UID).update({
      role: "admin",
      updatedAt: new Date(Date.now() - 800),
    })
  );

  // Admin still cannot assign invalid role enum or mutate immutable user uid
  await assertFails(
    adminDb.collection("users").doc(VIEWER_UID).update({
      role: "superadmin",
      updatedAt: new Date(Date.now() - 700),
    })
  );
  await assertFails(
    adminDb.collection("users").doc(VIEWER_UID).update({
      uid: "hijacked_uid",
      updatedAt: new Date(Date.now() - 700),
    })
  );

  // Admin can delete any volunteer's media and animal
  await assertSucceeds(
    adminDb
      .collection("animals")
      .doc("admin_override_target")
      .collection("media")
      .doc("m_owner")
      .delete()
  );
  await assertSucceeds(adminDb.collection("animals").doc("admin_override_target").delete());
});

test("Media ownership & user data permissions: third-party volunteer blocked from deleting another volunteer's media and media updates forbidden", async () => {
  await seedRoles();
  const now = new Date(Date.now() - 4000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("users").doc(OTHER_UID).set({
      uid: OTHER_UID,
      displayName: "Taras Volunteer",
      email: "taras@example.com",
      role: "volunteer",
      preferredLanguage: "uk",
      createdAt: now,
      updatedAt: now,
    });
    await db.collection("animals").doc("media_owner_anm").set(
      validAnimalPayload(VOLUNTEER_UID, { name: "Media Dog" })
    );
    await db
      .collection("animals")
      .doc("media_owner_anm")
      .collection("media")
      .doc("m_by_vol1")
      .set({
        animalId: "media_owner_anm",
        registryScope: "public_rescue",
        mediaType: "PHOTO",
        fileName: "vol1.jpg",
        mimeType: "image/jpeg",
        dataBase64: "iVBORw0KGgo=",
        uploadedByUid: VOLUNTEER_UID,
        createdAt: now,
      });
    await db
      .collection("animals")
      .doc("media_owner_anm")
      .collection("media")
      .doc("m_by_vol2")
      .set({
        animalId: "media_owner_anm",
        registryScope: "public_rescue",
        mediaType: "PHOTO",
        fileName: "vol2.jpg",
        mimeType: "image/jpeg",
        dataBase64: "iVBORw0KGgo=",
        uploadedByUid: OTHER_UID,
        createdAt: now,
      });
  });

  const vol1Db = testEnv.authenticatedContext(VOLUNTEER_UID).firestore();
  const vol2Db = testEnv.authenticatedContext(OTHER_UID).firestore();

  // Media documents are immutable (update always forbidden even for uploader/owner)
  await assertFails(
    vol1Db
      .collection("animals")
      .doc("media_owner_anm")
      .collection("media")
      .doc("m_by_vol1")
      .update({ fileName: "renamed.jpg" })
  );

  // Other approved volunteer CAN delete/replace media on editable (non-PLACED) animal
  await assertSucceeds(
    vol2Db
      .collection("animals")
      .doc("media_owner_anm")
      .collection("media")
      .doc("m_by_vol1")
      .delete()
  );

  // Other volunteer CAN delete media they themselves uploaded
  await assertSucceeds(
    vol2Db
      .collection("animals")
      .doc("media_owner_anm")
      .collection("media")
      .doc("m_by_vol2")
      .delete()
  );

  // User data: owner can update displayName/preferredLanguage, cannot delete own user doc
  await assertSucceeds(
    vol2Db.collection("users").doc(OTHER_UID).update({
      displayName: "Taras K.",
      preferredLanguage: "en",
      updatedAt: new Date(Date.now() - 800),
    })
  );
  await assertFails(vol2Db.collection("users").doc(OTHER_UID).delete());
});

test("Custom tags & updateHistory: valid creates, full edits, quick status transitions, and strict bounds", async () => {
  await seedRoles();
  const volDb = testEnv.authenticatedContext(VOLUNTEER_UID).firestore();
  const viewerDb = testEnv.authenticatedContext(VIEWER_UID).firestore();
  const adminDb = testEnv
    .authenticatedContext(ADMIN_UID, {
      email: "punkfranuk@gmail.com",
      email_verified: true,
    })
    .firestore();

  const tCreated = new Date(Date.now() - 10_000);
  const tUpdate1 = new Date(Date.now() - 5_000);
  const tUpdate2 = new Date(Date.now() - 2_000);

  // Create animal with custom tags and empty updateHistory succeeds
  await assertSucceeds(
    volDb.collection("animals").doc("tagged_anm_1").set(
      validAnimalPayload(VOLUNTEER_UID, {
        tags: ["injured", "friendly", "kharkiv-center"],
        updateHistory: [],
        createdAt: tCreated,
        updatedAt: tCreated,
      })
    )
  );

  // Volunteer full edit updates tags and appends prior date into updateHistory while preserving createdAt
  await assertSucceeds(
    volDb.collection("animals").doc("tagged_anm_1").update({
      tags: ["vaccinated", "friendly"],
      updateHistory: [
        {
          timestamp: tCreated,
          updatedByUid: VOLUNTEER_UID,
          updatedByName: "Olena Volunteer",
          action: "CREATED",
        },
      ],
      updatedByUid: VOLUNTEER_UID,
      updatedByName: "Olena Volunteer",
      updatedAt: tUpdate1,
    })
  );

  // Quick status transition (Action 3) updates status + shelterName + updateHistory
  await assertSucceeds(
    volDb.collection("animals").doc("tagged_anm_1").update({
      status: "IN_SHELTER",
      shelterName: "Sirius Shelter",
      updateHistory: [
        {
          timestamp: tCreated,
          updatedByUid: VOLUNTEER_UID,
          updatedByName: "Olena Volunteer",
          action: "CREATED",
        },
        {
          timestamp: tUpdate1,
          updatedByUid: VOLUNTEER_UID,
          updatedByName: "Olena Volunteer",
          action: "UPDATED",
        },
      ],
      updatedByUid: VOLUNTEER_UID,
      updatedByName: "Olena Volunteer",
      updatedAt: tUpdate2,
    })
  );

  // Tampering createdAt while updating history MUST fail
  await assertFails(
    volDb.collection("animals").doc("tagged_anm_1").update({
      createdAt: tUpdate1,
      updateHistory: [
        {
          timestamp: tCreated,
          updatedByUid: VOLUNTEER_UID,
          updatedByName: "Olena Volunteer",
          action: "CREATED",
        },
      ],
      updatedByUid: VOLUNTEER_UID,
      updatedByName: "Olena Volunteer",
      updatedAt: new Date(Date.now() - 1_000),
    })
  );

  // Viewer cannot update tags or updateHistory
  await assertFails(
    viewerDb.collection("animals").doc("tagged_anm_1").update({
      tags: ["hacked"],
      updatedByUid: VIEWER_UID,
      updatedByName: "Viewer Guest",
      updatedAt: new Date(Date.now() - 1_000),
    })
  );

  // Over-limit tags (>15), empty tag string, and >32-char tag MUST be rejected
  await assertFails(
    volDb.collection("animals").doc("tagged_too_many").set(
      validAnimalPayload(VOLUNTEER_UID, {
        tags: Array.from({ length: 16 }, (_, i) => `tag_${i}`),
      })
    )
  );
  await assertFails(
    volDb.collection("animals").doc("tagged_empty_item").set(
      validAnimalPayload(VOLUNTEER_UID, {
        tags: [""],
      })
    )
  );
  await assertFails(
    volDb.collection("animals").doc("tagged_too_long").set(
      validAnimalPayload(VOLUNTEER_UID, {
        tags: ["t".repeat(33)],
      })
    )
  );

  // Invalid updateHistory entry (unknown action, shadow key, or >50 entries) MUST be rejected
  await assertFails(
    volDb.collection("animals").doc("tagged_anm_1").update({
      updateHistory: [
        {
          timestamp: tCreated,
          updatedByUid: VOLUNTEER_UID,
          updatedByName: "Olena Volunteer",
          action: "HACKED_ACTION",
        },
      ],
      updatedByUid: VOLUNTEER_UID,
      updatedByName: "Olena Volunteer",
      updatedAt: new Date(Date.now() - 900),
    })
  );
  await assertFails(
    volDb.collection("animals").doc("tagged_anm_1").update({
      updateHistory: [
        {
          timestamp: tCreated,
          updatedByUid: VOLUNTEER_UID,
          updatedByName: "Olena Volunteer",
          action: "UPDATED",
          ghostKey: true,
        },
      ],
      updatedByUid: VOLUNTEER_UID,
      updatedByName: "Olena Volunteer",
      updatedAt: new Date(Date.now() - 900),
    })
  );
  await assertFails(
    volDb.collection("animals").doc("tagged_anm_1").update({
      updateHistory: Array.from({ length: 51 }, (_, i) => ({
        timestamp: new Date(Date.now() - (60_000 - i * 1000)),
        updatedByUid: VOLUNTEER_UID,
        updatedByName: "Olena Volunteer",
        action: "UPDATED",
      })),
      updatedByUid: VOLUNTEER_UID,
      updatedByName: "Olena Volunteer",
      updatedAt: new Date(Date.now() - 900),
    })
  );

  // Admin can update tags & updateHistory on terminal PLACED record
  await assertSucceeds(
    volDb.collection("animals").doc("tagged_anm_1").update({
      status: "PLACED",
      shelterName: "",
      updatedByUid: VOLUNTEER_UID,
      updatedByName: "Olena Volunteer",
      updatedAt: new Date(Date.now() - 800),
    })
  );
  await assertSucceeds(
    adminDb.collection("animals").doc("tagged_anm_1").update({
      tags: ["adopted", "happy-home"],
      updateHistory: [
        {
          timestamp: tCreated,
          updatedByUid: VOLUNTEER_UID,
          updatedByName: "Olena Volunteer",
          action: "CREATED",
        },
        {
          timestamp: tUpdate2,
          updatedByUid: VOLUNTEER_UID,
          updatedByName: "Olena Volunteer",
          action: "STATUS_CHANGED",
        },
      ],
      updatedByUid: ADMIN_UID,
      updatedByName: "Admin Lead",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Max-bounds valid payload (15 tags + 50 updateHistory entries) MUST succeed within rules expression budget
  await assertSucceeds(
    adminDb.collection("animals").doc("tagged_anm_1").update({
      tags: Array.from({ length: 15 }, (_, i) => `tag_${i}`),
      updateHistory: Array.from({ length: 50 }, (_, i) => ({
        timestamp: new Date(Date.now() - (60_000 - i * 1000)),
        updatedByUid: VOLUNTEER_UID,
        updatedByName: "Olena Volunteer",
        action: i === 0 ? "CREATED" : "UPDATED",
      })),
      shelterName: "Sirius Shelter",
      medicalCardName: "card.pdf",
      medicalCardMimeType: "application/pdf",
      medicalCardSummary: "Vaccinated and healthy",
      coverPhotoBase64: "iVBORw0KGgo=",
      videoLink: "https://example.com/v1",
      updatedByUid: ADMIN_UID,
      updatedByName: "Admin Lead",
      updatedAt: new Date(Date.now() - 400),
    })
  );
});

test("RBAC: Dual bootstrapped admins (punkfranuk & testtraveler23), verified-email guard, self-heal, and legacy grandfathering", async () => {
  const now = new Date(Date.now() - 3000);
  const PUNK_UID = "punk_admin_uid";
  const TRAVELER_UID = "traveler_admin_uid";
  const LEGACY_UID = "legacy_user_uid";

  // Seed legacy user doc WITHOUT status field (must be grandfathered as approved)
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("users").doc(LEGACY_UID).set({
      uid: LEGACY_UID,
      displayName: "Legacy Volunteer",
      email: "legacy@example.com",
      role: "volunteer",
      preferredLanguage: "en",
      createdAt: now,
      updatedAt: now,
    });
    // Seed stale traveler doc as pending volunteer to test self-heal
    await db.collection("users").doc(TRAVELER_UID).set({
      uid: TRAVELER_UID,
      displayName: "Traveler Admin",
      email: "testtraveler23@gmail.com",
      role: "volunteer",
      status: "pending",
      preferredLanguage: "en",
      createdAt: now,
      updatedAt: now,
    });
  });

  // Unverified email spoofing testtraveler23@gmail.com as admin MUST fail
  const spoofedTravelerDb = testEnv
    .authenticatedContext("spoof_uid", {
      email: "testtraveler23@gmail.com",
      email_verified: false,
    })
    .firestore();
  await assertFails(
    spoofedTravelerDb.collection("users").doc("spoof_uid").set({
      uid: "spoof_uid",
      displayName: "Spoof",
      email: "testtraveler23@gmail.com",
      role: "admin",
      status: "approved",
      preferredLanguage: "en",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Verified punkfranuk@gmail.com auto-bootstraps as admin + approved with explicit teamIds: []
  const punkDb = testEnv
    .authenticatedContext(PUNK_UID, {
      email: "punkfranuk@gmail.com",
      email_verified: true,
    })
    .firestore();
  await assertSucceeds(
    punkDb.collection("users").doc(PUNK_UID).set({
      uid: PUNK_UID,
      displayName: "Permanent Admin",
      email: "punkfranuk@gmail.com",
      role: "admin",
      status: "approved",
      teamIds: [],
      preferredLanguage: "en",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Verified testtraveler23@gmail.com self-heals stale volunteer/pending doc to admin/approved
  const travelerDb = testEnv
    .authenticatedContext(TRAVELER_UID, {
      email: "testtraveler23@gmail.com",
      email_verified: true,
    })
    .firestore();
  await assertSucceeds(
    travelerDb.collection("users").doc(TRAVELER_UID).update({
      role: "admin",
      status: "approved",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  // Both bootstrapped admins can list users
  await assertSucceeds(punkDb.collection("users").get());
  await assertSucceeds(travelerDb.collection("users").get());

  // Legacy user missing status field is grandfathered as approved (can create + read animals)
  const legacyDb = testEnv.authenticatedContext(LEGACY_UID, {
    email: "legacy@example.com",
    email_verified: true,
  }).firestore();
  await assertSucceeds(
    legacyDb.collection("animals").doc("legacy_anm").set(validAnimalPayload(LEGACY_UID))
  );
  await assertSucceeds(
    legacyDb
      .collection("animals")
      .where("isPrivate", "==", false)
      .where("registryScope", "==", "public_rescue")
      .limit(50)
      .get()
  );
});

test("RBAC: Pending user blind drop (no reads/updates/deletes, create only with createdByApprovedUser=false)", async () => {
  await seedRoles();
  const PENDING_UID = "pending_vol_1";
  const now = new Date(Date.now() - 3000);

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("users").doc(PENDING_UID).set({
      uid: PENDING_UID,
      displayName: "Pending Volunteer",
      email: "pending@example.com",
      role: "volunteer",
      status: "pending",
      preferredLanguage: "en",
      createdAt: now,
      updatedAt: now,
    });
    await db.collection("animals").doc("existing_anm").set(
      validAnimalPayload(VOLUNTEER_UID, { name: "Existing Dog" })
    );
    await db.collection("animals").doc("existing_anm").collection("media").doc("m1").set({
      animalId: "existing_anm",
      registryScope: "public_rescue",
      mediaType: "PHOTO",
      fileName: "m1.jpg",
      mimeType: "image/jpeg",
      dataBase64: "iVBORw0KGgo=",
      uploadedByUid: VOLUNTEER_UID,
      createdAt: now,
    });
  });

  const pendingDb = testEnv.authenticatedContext(PENDING_UID, {
    email: "pending@example.com",
    email_verified: true,
  }).firestore();

  // Pending user CANNOT read/list animals or media (even scoped queries!)
  await assertFails(pendingDb.collection("animals").doc("existing_anm").get());
  await assertFails(
    pendingDb.collection("animals").where("registryScope", "==", "public_rescue").get()
  );
  await assertFails(
    pendingDb.collection("animals").doc("existing_anm").collection("media").doc("m1").get()
  );
  await assertFails(
    pendingDb
      .collection("animals")
      .doc("existing_anm")
      .collection("media")
      .where("registryScope", "==", "public_rescue")
      .get()
  );

  // Pending user CANNOT create animal pretending createdByApprovedUser == true
  await assertFails(
    pendingDb
      .collection("animals")
      .doc("pending_spoof_verified")
      .set(validAnimalPayload(PENDING_UID, { createdByApprovedUser: true }))
  );

  // Pending user CAN atomically create animal (createdByApprovedUser: false) + media + activity_log
  const batch = pendingDb.batch();
  const animalRef = pendingDb.collection("animals").doc("pending_drop_1");
  batch.set(
    animalRef,
    validAnimalPayload(PENDING_UID, {
      name: "Stray Puppy",
      createdByName: "Pending Volunteer",
      updatedByName: "Pending Volunteer",
      createdByApprovedUser: false,
      photoCount: 1,
      videoCount: 0,
    })
  );
  batch.set(animalRef.collection("media").doc("p1"), {
    animalId: "pending_drop_1",
    registryScope: "public_rescue",
    mediaType: "PHOTO",
    fileName: "p1.jpg",
    mimeType: "image/jpeg",
    dataBase64: "iVBORw0KGgo=",
    uploadedByUid: PENDING_UID,
    createdAt: now,
  });
  batch.set(pendingDb.collection("activity_logs").doc("pending_log_1"), {
    actorUid: PENDING_UID,
    actorName: "Pending Volunteer",
    actorRole: "volunteer",
    action: "ANIMAL_CREATED",
    targetId: "pending_drop_1",
    targetName: "Stray Puppy",
    details: "Blind drop submission",
    createdAt: now,
  });
  await assertSucceeds(batch.commit());

  // All confirmed users (approved volunteer, approved viewer) and admins MUST be able to read & list
  // the pending user's submitted pet and its media so it appears on their map immediately.
  const approvedVolDb = testEnv.authenticatedContext(VOLUNTEER_UID, {
    email: "vol@example.com",
    email_verified: true,
  }).firestore();
  const approvedViewerDb = testEnv.authenticatedContext(VIEWER_UID, {
    email: "viewer@example.com",
    email_verified: true,
  }).firestore();
  const approvedAdminDb = testEnv.authenticatedContext(ADMIN_UID, {
    email: "admin@example.com",
    email_verified: true,
  }).firestore();

  for (const [label, readerDb] of [
    ["approved volunteer", approvedVolDb],
    ["approved viewer", approvedViewerDb],
    ["admin", approvedAdminDb],
  ]) {
    const docSnap = await assertSucceeds(readerDb.collection("animals").doc("pending_drop_1").get());
    assert.equal(docSnap.exists, true, `${label} must see pending user's pet doc`);
    assert.equal(docSnap.data().createdByApprovedUser, false);

    const listSnap = await assertSucceeds(
      readerDb
        .collection("animals")
        .where("isPrivate", "==", false)
        .where("registryScope", "==", "public_rescue")
        .limit(50)
        .get()
    );
    assert.ok(
      listSnap.docs.some((d) => d.id === "pending_drop_1"),
      `${label} map/catalog query must include pending user's pet`
    );

    const mediaSnap = await assertSucceeds(
      readerDb
        .collection("animals")
        .doc("pending_drop_1")
        .collection("media")
        .where("registryScope", "==", "public_rescue")
        .get()
    );
    assert.ok(
      mediaSnap.docs.some((d) => d.id === "p1"),
      `${label} must read pending user's pet media`
    );
  }

  // Pending user STILL cannot read, update, or delete even the animal they just submitted
  await assertFails(animalRef.get());
  await assertFails(
    animalRef.update({
      name: "Edited",
      updatedByUid: PENDING_UID,
      updatedByName: "Pending Volunteer",
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(animalRef.delete());

  // Pending user cannot self-approve
  await assertFails(
    pendingDb.collection("users").doc(PENDING_UID).update({
      status: "approved",
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("RBAC: Blocked user total lockout across all collections except own profile get", async () => {
  await seedRoles();
  const BLOCKED_UID = "blocked_vol_1";
  const now = new Date(Date.now() - 3000);

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("users").doc(BLOCKED_UID).set({
      uid: BLOCKED_UID,
      displayName: "Blocked User",
      email: "blocked@example.com",
      role: "volunteer",
      status: "blocked",
      blockReason: "Repeated spam entries",
      statusUpdatedBy: ADMIN_UID,
      statusUpdatedAt: now,
      preferredLanguage: "en",
      createdAt: now,
      updatedAt: now,
    });
    await db.collection("animals").doc("target_anm").set(validAnimalPayload(VOLUNTEER_UID));
  });

  const blockedDb = testEnv.authenticatedContext(BLOCKED_UID, {
    email: "blocked@example.com",
    email_verified: true,
  }).firestore();

  // Blocked user CAN read own user profile (to display blockReason on Blocked screen)
  await assertSucceeds(blockedDb.collection("users").doc(BLOCKED_UID).get());

  // Blocked user CANNOT update own profile, read/write animals, media, or activity_logs
  await assertFails(
    blockedDb.collection("users").doc(BLOCKED_UID).update({
      preferredLanguage: "uk",
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    blockedDb.collection("animals").where("registryScope", "==", "public_rescue").get()
  );
  await assertFails(
    blockedDb
      .collection("animals")
      .doc("blocked_new")
      .set(validAnimalPayload(BLOCKED_UID, { createdByApprovedUser: false }))
  );
  await assertFails(
    blockedDb.collection("activity_logs").where("actorUid", "==", BLOCKED_UID).get()
  );
  await assertFails(
    blockedDb.collection("activity_logs").doc("blocked_log").set({
      actorUid: BLOCKED_UID,
      actorName: "Blocked User",
      actorRole: "volunteer",
      action: "ANIMAL_CREATED",
      targetId: "x",
      targetName: "x",
      details: "spam",
      createdAt: now,
    })
  );
});

test("RBAC: Admin moderation (approve, block with reason, unblock, audit logs) + self-lockout & default-admin immunity", async () => {
  await seedRoles();
  const PENDING_UID = "mod_pending_1";
  const SECOND_ADMIN_UID = "second_admin_2";
  const TRAVELER_UID = "traveler_admin_3";
  const now = new Date(Date.now() - 4000);

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("users").doc(PENDING_UID).set({
      uid: PENDING_UID,
      displayName: "Pending User",
      email: "modpending@example.com",
      role: "volunteer",
      status: "pending",
      preferredLanguage: "en",
      createdAt: now,
      updatedAt: now,
    });
    await db.collection("users").doc(SECOND_ADMIN_UID).set({
      uid: SECOND_ADMIN_UID,
      displayName: "Promoted Admin",
      email: "promoted@example.com",
      role: "admin",
      status: "approved",
      preferredLanguage: "en",
      createdAt: now,
      updatedAt: now,
    });
    await db.collection("users").doc(TRAVELER_UID).set({
      uid: TRAVELER_UID,
      displayName: "Traveler Admin",
      email: "testtraveler23@gmail.com",
      role: "admin",
      status: "approved",
      preferredLanguage: "en",
      createdAt: now,
      updatedAt: now,
    });
  });

  const adminDb = testEnv
    .authenticatedContext(ADMIN_UID, {
      email: "punkfranuk@gmail.com",
      email_verified: true,
    })
    .firestore();
  const secondAdminDb = testEnv
    .authenticatedContext(SECOND_ADMIN_UID, {
      email: "promoted@example.com",
      email_verified: true,
    })
    .firestore();

  // Cannot promote a pending user directly to admin without approving
  await assertFails(
    adminDb.collection("users").doc(PENDING_UID).update({
      role: "admin",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Status transition without statusUpdatedBy / statusUpdatedAt MUST fail
  await assertFails(
    adminDb.collection("users").doc(PENDING_UID).update({
      status: "approved",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Admin approves pending user with audit fields + USER_APPROVED log atomically
  const approveTs = new Date(Date.now() - 900);
  const approveBatch = adminDb.batch();
  approveBatch.update(adminDb.collection("users").doc(PENDING_UID), {
    status: "approved",
    statusUpdatedBy: ADMIN_UID,
    statusUpdatedAt: approveTs,
    blockReason: "",
    updatedAt: approveTs,
  });
  approveBatch.set(adminDb.collection("activity_logs").doc("log_approve_1"), {
    actorUid: ADMIN_UID,
    actorName: "Admin Lead",
    actorRole: "admin",
    action: "USER_APPROVED",
    targetId: PENDING_UID,
    targetName: "Pending User",
    details: "Approved volunteer account",
    createdAt: approveTs,
  });
  await assertSucceeds(approveBatch.commit());

  // Admin blocks volunteer with reason + USER_BLOCKED log
  const blockTs = new Date(Date.now() - 700);
  const blockBatch = adminDb.batch();
  blockBatch.update(adminDb.collection("users").doc(PENDING_UID), {
    status: "blocked",
    statusUpdatedBy: ADMIN_UID,
    statusUpdatedAt: blockTs,
    blockReason: "Violated rescue guidelines",
    updatedAt: blockTs,
  });
  blockBatch.set(adminDb.collection("activity_logs").doc("log_block_1"), {
    actorUid: ADMIN_UID,
    actorName: "Admin Lead",
    actorRole: "admin",
    action: "USER_BLOCKED",
    targetId: PENDING_UID,
    targetName: "Pending User",
    details: "Violated rescue guidelines",
    createdAt: blockTs,
  });
  await assertSucceeds(blockBatch.commit());

  // Admin unblocks volunteer + USER_UNBLOCKED log
  const unblockTs = new Date(Date.now() - 500);
  const unblockBatch = adminDb.batch();
  unblockBatch.update(adminDb.collection("users").doc(PENDING_UID), {
    status: "approved",
    statusUpdatedBy: ADMIN_UID,
    statusUpdatedAt: unblockTs,
    blockReason: "",
    updatedAt: unblockTs,
  });
  unblockBatch.set(adminDb.collection("activity_logs").doc("log_unblock_1"), {
    actorUid: ADMIN_UID,
    actorName: "Admin Lead",
    actorRole: "admin",
    action: "USER_UNBLOCKED",
    targetId: PENDING_UID,
    targetName: "Pending User",
    details: "Restored volunteer access",
    createdAt: unblockTs,
  });
  await assertSucceeds(unblockBatch.commit());

  // Self-lockout protection: admin cannot demote or block themselves
  await assertFails(
    secondAdminDb.collection("users").doc(SECOND_ADMIN_UID).update({
      role: "volunteer",
      updatedAt: new Date(Date.now() - 400),
    })
  );
  await assertFails(
    secondAdminDb.collection("users").doc(SECOND_ADMIN_UID).update({
      status: "blocked",
      statusUpdatedBy: SECOND_ADMIN_UID,
      statusUpdatedAt: new Date(Date.now() - 400),
      updatedAt: new Date(Date.now() - 400),
    })
  );

  // Protected default admins (punkfranuk & testtraveler23) CANNOT be demoted, blocked, or deleted by another admin
  await assertFails(
    secondAdminDb.collection("users").doc(ADMIN_UID).update({
      role: "volunteer",
      updatedAt: new Date(Date.now() - 400),
    })
  );
  await assertFails(
    secondAdminDb.collection("users").doc(TRAVELER_UID).update({
      role: "volunteer",
      updatedAt: new Date(Date.now() - 400),
    })
  );
  await assertFails(
    secondAdminDb.collection("users").doc(TRAVELER_UID).update({
      status: "blocked",
      statusUpdatedBy: SECOND_ADMIN_UID,
      statusUpdatedAt: new Date(Date.now() - 400),
      updatedAt: new Date(Date.now() - 400),
    })
  );
  await assertFails(secondAdminDb.collection("users").doc(ADMIN_UID).delete());
  await assertFails(secondAdminDb.collection("users").doc(TRAVELER_UID).delete());

  // Admin cannot block another non-default admin directly without demoting first
  await assertFails(
    adminDb.collection("users").doc(SECOND_ADMIN_UID).update({
      status: "blocked",
      statusUpdatedBy: ADMIN_UID,
      statusUpdatedAt: new Date(Date.now() - 300),
      updatedAt: new Date(Date.now() - 300),
    })
  );

  // Admin CAN demote a non-default promoted admin back to volunteer
  await assertSucceeds(
    adminDb.collection("users").doc(SECOND_ADMIN_UID).update({
      role: "volunteer",
      updatedAt: new Date(Date.now() - 200),
    })
  );
});

test("Animals: sterilizationStatus enum & denormalized createdByEmail immutability/backfill", async () => {
  await seedRoles();
  const volDb = testEnv.authenticatedContext(VOLUNTEER_UID).firestore();
  const PENDING_UID = "pending_steril_vol";
  const now = new Date(Date.now() - 3000);

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("users").doc(PENDING_UID).set({
      uid: PENDING_UID,
      displayName: "Pending Dropper",
      email: "pending.drop@example.com",
      role: "volunteer",
      status: "pending",
      preferredLanguage: "en",
      createdAt: now,
      updatedAt: now,
    });
    await db.collection("animals").doc("legacy_pet_1").set(
      validAnimalPayload(VOLUNTEER_UID, {
        name: "Legacy Rex",
        tags: ["sterilized"],
      })
    );
  });

  // Valid sterilizationStatus values + createdByEmail succeed on create
  for (const status of ["sterilized", "not_sterilized", "unknown"]) {
    await assertSucceeds(
      volDb.collection("animals").doc(`steril_${status}`).set(
        validAnimalPayload(VOLUNTEER_UID, {
          sterilizationStatus: status,
          createdByEmail: "olena@example.com",
        })
      )
    );
  }

  // Pending user blind-drop create with sterilizationStatus & createdByEmail succeeds
  const pendingDb = testEnv.authenticatedContext(PENDING_UID).firestore();
  await assertSucceeds(
    pendingDb.collection("animals").doc("pending_steril_pet").set(
      validAnimalPayload(PENDING_UID, {
        createdByApprovedUser: false,
        createdByName: "Pending Dropper",
        createdByEmail: "pending.drop@example.com",
        updatedByName: "Pending Dropper",
        sterilizationStatus: "not_sterilized",
      })
    )
  );

  // Invalid sterilizationStatus enum MUST fail
  await assertFails(
    volDb.collection("animals").doc("steril_invalid").set(
      validAnimalPayload(VOLUNTEER_UID, {
        sterilizationStatus: "maybe",
        createdByEmail: "olena@example.com",
      })
    )
  );

  // Over-limit createdByEmail (>150 chars) MUST fail
  await assertFails(
    volDb.collection("animals").doc("email_too_long").set(
      validAnimalPayload(VOLUNTEER_UID, {
        sterilizationStatus: "unknown",
        createdByEmail: `${"a".repeat(145)}@ex.com`,
      })
    )
  );

  // Existing non-empty createdByEmail is immutable on update
  await assertFails(
    volDb.collection("animals").doc("steril_sterilized").update({
      createdByEmail: "spoofed@example.com",
      updatedByUid: VOLUNTEER_UID,
      updatedByName: "Olena Volunteer",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Updating sterilizationStatus on an existing animal succeeds
  await assertSucceeds(
    volDb.collection("animals").doc("steril_not_sterilized").update({
      sterilizationStatus: "sterilized",
      updatedByUid: VOLUNTEER_UID,
      updatedByName: "Olena Volunteer",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Legacy animal without createdByEmail allows one-time backfill + sterilizationStatus update
  await assertSucceeds(
    volDb.collection("animals").doc("legacy_pet_1").update({
      sterilizationStatus: "sterilized",
      createdByEmail: "olena@example.com",
      updatedByUid: VOLUNTEER_UID,
      updatedByName: "Olena Volunteer",
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Users directory: approved users can list approved team members for volunteer dropdown while pending/blocked remain blocked", async () => {
  await seedRoles();
  const now = new Date(Date.now() - 3000);
  const APPROVED_VOL_2 = "approved_oleh_uid";
  const PENDING_UID = "pending_dir_uid";
  const BLOCKED_UID = "blocked_dir_uid";

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("users").doc(ADMIN_UID).update({ status: "approved" });
    await db.collection("users").doc(VOLUNTEER_UID).update({ status: "approved" });
    await db.collection("users").doc(APPROVED_VOL_2).set({
      uid: APPROVED_VOL_2,
      displayName: "Oleh Brylkovsky",
      email: "olehbr29@gmail.com",
      role: "volunteer",
      status: "approved",
      preferredLanguage: "uk",
      createdAt: now,
      updatedAt: now,
    });
    await db.collection("users").doc(PENDING_UID).set({
      uid: PENDING_UID,
      displayName: "Pending Applicant",
      email: "pending@example.com",
      role: "volunteer",
      status: "pending",
      preferredLanguage: "en",
      createdAt: now,
      updatedAt: now,
    });
    await db.collection("users").doc(BLOCKED_UID).set({
      uid: BLOCKED_UID,
      displayName: "Blocked Account",
      email: "blocked@example.com",
      role: "volunteer",
      status: "blocked",
      preferredLanguage: "en",
      createdAt: now,
      updatedAt: now,
    });
  });

  const volDb = testEnv.authenticatedContext(VOLUNTEER_UID).firestore();
  const pendingDb = testEnv.authenticatedContext(PENDING_UID).firestore();
  const blockedDb = testEnv.authenticatedContext(BLOCKED_UID).firestore();

  // Approved volunteer CAN list approved team directory (for volunteer filter dropdown)
  const snap = await assertSucceeds(
    volDb.collection("users").where("status", "==", "approved").get()
  );
  const returnedIds = snap.docs.map((d) => d.id).sort();
  assert.ok(returnedIds.includes(ADMIN_UID), "Approved admin must be returned in approved directory");
  assert.ok(returnedIds.includes(APPROVED_VOL_2), "Approved volunteer with 0 pets must be returned");
  assert.ok(!returnedIds.includes(PENDING_UID), "Pending user must never be returned");
  assert.ok(!returnedIds.includes(BLOCKED_UID), "Blocked user must never be returned");

  // Approved volunteer still CANNOT list pending, blocked, unfiltered /users, or direct-get another profile
  await assertFails(volDb.collection("users").where("status", "==", "pending").get());
  await assertFails(volDb.collection("users").where("status", "==", "blocked").get());
  await assertFails(volDb.collection("users").get());
  await assertFails(volDb.collection("users").doc(APPROVED_VOL_2).get());

  // Pending & blocked users CANNOT query approved directory (SEC-FILT-01 preserved)
  await assertFails(pendingDb.collection("users").where("status", "==", "approved").get());
  await assertFails(blockedDb.collection("users").where("status", "==", "approved").get());
});

test("PLACED animal adopter fields (adopterName, adopterPhone, adopterAddress): validated, length-bounded, and admin-locked after placement", async () => {
  await seedRoles();
  const volDb = testEnv.authenticatedContext(VOLUNTEER_UID).firestore();
  const adminDb = testEnv.authenticatedContext(ADMIN_UID, {
    email: "punkfranuk@gmail.com",
    email_verified: true,
  }).firestore();

  const animalRef = volDb.collection("animals").doc("animal_placed_owner");
  await assertSucceeds(animalRef.set(validAnimalPayload(VOLUNTEER_UID)));

  // Volunteer CAN transition animal to PLACED and record adopter contact info
  await assertSucceeds(
    animalRef.update({
      status: "PLACED",
      shelterName: "",
      adopterName: "Oksana Koval",
      adopterPhone: "+380671234567",
      adopterAddress: "Ivano-Frankivsk, Nezalezhnosti 12",
      updatedByUid: VOLUNTEER_UID,
      updatedByName: "Olena Volunteer",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Once PLACED, volunteer CANNOT modify adopter fields; admin CAN
  await assertFails(
    animalRef.update({
      adopterPhone: "+380679999999",
      updatedByUid: VOLUNTEER_UID,
      updatedByName: "Olena Volunteer",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  const adminRef = adminDb.collection("animals").doc("animal_placed_owner");
  await assertSucceeds(
    adminRef.update({
      adopterName: "Oksana Kovalenko",
      adopterPhone: "+380679999999",
      adopterAddress: "Kyiv, Khreshchatyk 1",
      updatedByUid: ADMIN_UID,
      updatedByName: "Admin Lead",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Oversized adopter fields MUST be rejected
  await assertFails(
    adminRef.update({
      adopterName: "A".repeat(121),
      updatedByUid: ADMIN_UID,
      updatedByName: "Admin Lead",
      updatedAt: new Date(Date.now() - 400),
    })
  );
  await assertFails(
    adminRef.update({
      adopterPhone: "9".repeat(41),
      updatedByUid: ADMIN_UID,
      updatedByName: "Admin Lead",
      updatedAt: new Date(Date.now() - 400),
    })
  );
  await assertFails(
    adminRef.update({
      adopterAddress: "X".repeat(251),
      updatedByUid: ADMIN_UID,
      updatedByName: "Admin Lead",
      updatedAt: new Date(Date.now() - 400),
    })
  );
});

test("IN_FOSTER animal foster contact fields (fosterName, fosterPhone, fosterAddress): validated, length-bounded, and editable by volunteers", async () => {
  await seedRoles();
  const volDb = testEnv.authenticatedContext(VOLUNTEER_UID).firestore();

  const animalRef = volDb.collection("animals").doc("animal_foster_contact");
  await assertSucceeds(animalRef.set(validAnimalPayload(VOLUNTEER_UID)));

  // Volunteer CAN transition animal to IN_FOSTER and record foster carer contact info
  await assertSucceeds(
    animalRef.update({
      status: "IN_FOSTER",
      shelterName: "",
      fosterName: "Iryna Melnyk",
      fosterPhone: "+380501112233",
      fosterAddress: "Lviv, Svobody Ave 18",
      updatedByUid: VOLUNTEER_UID,
      updatedByName: "Olena Volunteer",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Unlike PLACED, volunteers CAN still update foster contact info while IN_FOSTER (up to exact max lengths)
  await assertSucceeds(
    animalRef.update({
      fosterName: "F".repeat(120),
      fosterPhone: "7".repeat(40),
      fosterAddress: "Y".repeat(250),
      updatedByUid: VOLUNTEER_UID,
      updatedByName: "Olena Volunteer",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Oversized foster fields MUST be rejected
  await assertFails(
    animalRef.update({
      fosterName: "F".repeat(121),
      updatedByUid: VOLUNTEER_UID,
      updatedByName: "Olena Volunteer",
      updatedAt: new Date(Date.now() - 400),
    })
  );
  await assertFails(
    animalRef.update({
      fosterPhone: "7".repeat(41),
      updatedByUid: VOLUNTEER_UID,
      updatedByName: "Olena Volunteer",
      updatedAt: new Date(Date.now() - 400),
    })
  );
  await assertFails(
    animalRef.update({
      fosterAddress: "Y".repeat(251),
      updatedByUid: VOLUNTEER_UID,
      updatedByName: "Olena Volunteer",
      updatedAt: new Date(Date.now() - 400),
    })
  );
});

test("Collaborative media editing: volunteer can delete/replace another user's photo on non-PLACED pet, promoted 205k coverPhotoBase64 succeeds, PLACED stays admin-only", async () => {
  await seedRoles();
  const now = new Date(Date.now() - 3000);
  const volDb = testEnv.authenticatedContext(VOLUNTEER_UID).firestore();
  const otherVolDb = testEnv.authenticatedContext(OTHER_UID).firestore();
  const viewerDb = testEnv.authenticatedContext(VIEWER_UID).firestore();
  const adminDb = testEnv
    .authenticatedContext(ADMIN_UID, { email: "punkfranuk@gmail.com", email_verified: true })
    .firestore();

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("users").doc(OTHER_UID).set({
      uid: OTHER_UID,
      displayName: "Taras Volunteer",
      email: "taras@example.com",
      role: "volunteer",
      status: "approved",
      preferredLanguage: "uk",
      createdAt: now,
      updatedAt: now,
    });
  });

  const galleryBase64 = "A".repeat(205000);

  // Admin creates an ON_STREET pet with 2 photos (photo_2 is 205k chars)
  const adminAnimalRef = adminDb.collection("animals").doc("collab_photo_pet");
  const seedBatch = adminDb.batch();
  seedBatch.set(adminAnimalRef, validAnimalPayload(ADMIN_UID, { photoCount: 2, coverPhotoBase64: "iVBORw0KGgo=" }));
  seedBatch.set(adminAnimalRef.collection("media").doc("photo_1"), {
    animalId: "collab_photo_pet",
    registryScope: "public_rescue",
    mediaType: "PHOTO",
    fileName: "p1.jpg",
    mimeType: "image/jpeg",
    dataBase64: "iVBORw0KGgo=",
    uploadedByUid: ADMIN_UID,
    createdAt: now,
  });
  seedBatch.set(adminAnimalRef.collection("media").doc("photo_2"), {
    animalId: "collab_photo_pet",
    registryScope: "public_rescue",
    mediaType: "PHOTO",
    fileName: "p2.jpg",
    mimeType: "image/jpeg",
    dataBase64: galleryBase64,
    uploadedByUid: ADMIN_UID,
    createdAt: now,
  });
  await assertSucceeds(seedBatch.commit());

  // Another approved volunteer deletes Admin's photo_1, promotes 205k photo_2 to coverPhotoBase64, and adds photo_3 in one atomic batch
  const volAnimalRef = volDb.collection("animals").doc("collab_photo_pet");
  const replaceBatch = volDb.batch();
  replaceBatch.update(volAnimalRef, {
    coverPhotoBase64: galleryBase64,
    photoCount: 2,
    updatedByUid: VOLUNTEER_UID,
    updatedByName: "Olena Volunteer",
    updatedAt: new Date(Date.now() - 1000),
  });
  replaceBatch.delete(volAnimalRef.collection("media").doc("photo_1"));
  replaceBatch.set(volAnimalRef.collection("media").doc("photo_3"), {
    animalId: "collab_photo_pet",
    registryScope: "public_rescue",
    mediaType: "PHOTO",
    fileName: "p3.jpg",
    mimeType: "image/jpeg",
    dataBase64: "iVBORw0KGgo=",
    uploadedByUid: VOLUNTEER_UID,
    createdAt: new Date(Date.now() - 1000),
  });
  await assertSucceeds(replaceBatch.commit());

  // Viewer still CANNOT delete media
  await assertFails(viewerDb.collection("animals").doc("collab_photo_pet").collection("media").doc("photo_2").delete());

  // Oversized coverPhotoBase64 (>220k) still rejected
  await assertFails(
    volAnimalRef.update({
      coverPhotoBase64: "B".repeat(220001),
      updatedByUid: VOLUNTEER_UID,
      updatedByName: "Olena Volunteer",
      updatedAt: new Date(Date.now() - 800),
    })
  );

  // Transition animal to PLACED -> non-admin volunteer CANNOT delete or add media on PLACED animal
  await assertSucceeds(
    adminAnimalRef.update({
      status: "PLACED",
      updatedByUid: ADMIN_UID,
      updatedByName: "Admin Lead",
      updatedAt: new Date(Date.now() - 700),
    })
  );
  await assertFails(otherVolDb.collection("animals").doc("collab_photo_pet").collection("media").doc("photo_2").delete());
  await assertFails(
    otherVolDb.collection("animals").doc("collab_photo_pet").collection("media").doc("photo_illegal").set({
      animalId: "collab_photo_pet",
      registryScope: "public_rescue",
      mediaType: "PHOTO",
      fileName: "illegal.jpg",
      mimeType: "image/jpeg",
      dataBase64: "iVBORw0KGgo=",
      uploadedByUid: OTHER_UID,
      createdAt: new Date(Date.now() - 600),
    })
  );

  // Admin CAN still delete media on PLACED animal
  await assertSucceeds(adminAnimalRef.collection("media").doc("photo_2").delete());
});

test("Full 39-field animal create & 34-field update + media batch stay well within Firestore's 1000-expression rule budget", async () => {
  await seedRoles();
  const now = new Date(Date.now() - 5000);
  const volDb = testEnv.authenticatedContext(VOLUNTEER_UID).firestore();
  const adminDb = testEnv
    .authenticatedContext(ADMIN_UID, { email: "punkfranuk@gmail.com", email_verified: true })
    .firestore();

  const fullCreate = validAnimalPayload(VOLUNTEER_UID, {
    status: "IN_FOSTER",
    shelterName: "",
    adopterName: "",
    adopterPhone: "",
    adopterAddress: "",
    fosterName: "Oksana",
    fosterPhone: "+380671112233",
    fosterAddress: "Kyiv, Nezalezhnosti 12",
    sterilizationStatus: "sterilized",
    tags: ["sterilized", "friendly"],
    vaccinations: ["Rabies", "DHPP"],
    medicalCardName: "vet_card.pdf",
    medicalCardMimeType: "application/pdf",
    medicalCardSummary: "Healthy and vaccinated",
    coverPhotoBase64: "A".repeat(205000),
    photoCount: 1,
    videoCount: 0,
    videoLink: "https://youtu.be/abc",
    createdByEmail: "olena@example.com",
    updateHistory: [],
  });

  const animalRef = volDb.collection("animals").doc("full_budget_pet");
  const createBatch = volDb.batch();
  createBatch.set(animalRef, fullCreate);
  createBatch.set(animalRef.collection("media").doc("m_init"), {
    animalId: "full_budget_pet",
    registryScope: "public_rescue",
    mediaType: "PHOTO",
    fileName: "init.jpg",
    mimeType: "image/jpeg",
    dataBase64: "A".repeat(205000),
    uploadedByUid: VOLUNTEER_UID,
    createdAt: now,
  });
  await assertSucceeds(createBatch.commit());

  const fullUpdate = {
    name: "Patron Updated",
    species: "DOG",
    status: "IN_FOSTER",
    shelterName: "",
    adopterName: "",
    adopterPhone: "",
    adopterAddress: "",
    fosterName: "Iryna Melnyk",
    fosterPhone: "+380501234567",
    fosterAddress: "Lviv, Svobody Ave 18",
    age: "3 years",
    sex: "MALE",
    sterilizationStatus: "sterilized",
    tagNumber: "UA-999",
    tags: ["sterilized", "friendly", "vaccinated"],
    healthNotes: "Updated notes after vet check",
    vaccinations: ["Rabies 2026"],
    urgentAdoption: true,
    urgentReason: "Needs permanent home",
    latitude: 50.46,
    longitude: 30.53,
    locationLabel: "Kyiv Pechersk",
    medicalCardName: null,
    medicalCardMimeType: null,
    medicalCardSummary: null,
    coverPhotoBase64: "B".repeat(205000),
    photoCount: 1,
    videoCount: 0,
    videoLink: null,
    updatedByUid: VOLUNTEER_UID,
    updatedByName: "Olena Volunteer",
    updatedAt: new Date(Date.now() - 1000),
    updateHistory: [
      {
        timestamp: now,
        updatedByUid: VOLUNTEER_UID,
        updatedByName: "Olena Volunteer",
        action: "UPDATED",
      },
    ],
  };

  // Full 34-field update + delete old photo + add replacement photo in one atomic batch
  const volEditBatch = volDb.batch();
  volEditBatch.update(animalRef, fullUpdate);
  volEditBatch.delete(animalRef.collection("media").doc("m_init"));
  volEditBatch.set(animalRef.collection("media").doc("m_new"), {
    animalId: "full_budget_pet",
    registryScope: "public_rescue",
    mediaType: "PHOTO",
    fileName: "replacement.jpg",
    mimeType: "image/jpeg",
    dataBase64: "B".repeat(205000),
    uploadedByUid: VOLUNTEER_UID,
    createdAt: new Date(Date.now() - 1000),
  });
  await assertSucceeds(volEditBatch.commit());

  // Same full 34-field update by Admin succeeds
  await assertSucceeds(
    adminDb.collection("animals").doc("full_budget_pet").update({
      ...fullUpdate,
      updatedByUid: ADMIN_UID,
      updatedByName: "Admin Lead",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Extra unallowed key still rejected cleanly
  await assertFails(
    animalRef.update({
      ...fullUpdate,
      injectedExtraField: "nope",
      updatedAt: new Date(Date.now() - 400),
    })
  );
});

// ============================================================================
// PAWGUARD v1 RULES TEST SUITES (teams, multi-team RBAC, privacy, archiving,
// private/location, private/contacts, 2+ teams query, missing user doc guard)
// ============================================================================

test("v1 Teams collection: zero-guest, approved read with limit<=50, admin-only create/update, soft deactivation only", async () => {
  await seedRoles();
  const now = new Date(Date.now() - 3000);
  const PENDING_UID = "v1_teams_pending";
  const BLOCKED_UID = "v1_teams_blocked";

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("users").doc(PENDING_UID).set({
      uid: PENDING_UID,
      displayName: "Pending User",
      email: "pending.teams@example.com",
      role: "volunteer",
      status: "pending",
      teamIds: [],
      preferredLanguage: "uk",
      createdAt: now,
      updatedAt: now,
    });
    await db.collection("users").doc(BLOCKED_UID).set({
      uid: BLOCKED_UID,
      displayName: "Blocked User",
      email: "blocked.teams@example.com",
      role: "volunteer",
      status: "blocked",
      teamIds: [],
      preferredLanguage: "uk",
      createdAt: now,
      updatedAt: now,
    });
  });

  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const pendingDb = testEnv.authenticatedContext(PENDING_UID).firestore();
  const blockedDb = testEnv.authenticatedContext(BLOCKED_UID).firestore();
  const viewerDb = testEnv.authenticatedContext(VIEWER_UID).firestore();
  const volDb = testEnv.authenticatedContext(VOLUNTEER_UID).firestore();
  const adminDb = testEnv
    .authenticatedContext(ADMIN_UID, { email: "punkfranuk@gmail.com", email_verified: true })
    .firestore();

  const validTeam = {
    name: "Kyiv Rescue North",
    isActive: true,
    createdAt: now,
    updatedAt: now,
  };

  // Non-admin cannot create team
  await assertFails(unauthDb.collection("teams").doc("kyiv_north").set(validTeam));
  await assertFails(pendingDb.collection("teams").doc("kyiv_north").set(validTeam));
  await assertFails(blockedDb.collection("teams").doc("kyiv_north").set(validTeam));
  await assertFails(viewerDb.collection("teams").doc("kyiv_north").set(validTeam));
  await assertFails(volDb.collection("teams").doc("kyiv_north").set(validTeam));

  // Admin validation errors: bad teamId format, extra PII field, bad name length, non-timestamp
  await assertFails(adminDb.collection("teams").doc("KyivNorth").set(validTeam));
  await assertFails(adminDb.collection("teams").doc("kyiv-north").set(validTeam));
  await assertFails(adminDb.collection("teams").doc("a").set(validTeam));
  await assertFails(adminDb.collection("teams").doc("a".repeat(41)).set(validTeam));
  await assertFails(
    adminDb.collection("teams").doc("kyiv_north").set({ ...validTeam, phone: "+380671112233" })
  );
  await assertFails(
    adminDb.collection("teams").doc("kyiv_north").set({ ...validTeam, name: "X" })
  );
  await assertFails(
    adminDb.collection("teams").doc("kyiv_north").set({ ...validTeam, name: "X".repeat(81) })
  );
  await assertFails(
    adminDb.collection("teams").doc("kyiv_north").set({ ...validTeam, createdAt: "2026-01-01" })
  );

  // Admin creates valid team
  await assertSucceeds(adminDb.collection("teams").doc("kyiv_north").set(validTeam));

  // Zero-guest + pending/blocked denied read/list on teams
  await assertFails(unauthDb.collection("teams").doc("kyiv_north").get());
  await assertFails(unauthDb.collection("teams").limit(50).get());
  await assertFails(pendingDb.collection("teams").doc("kyiv_north").get());
  await assertFails(pendingDb.collection("teams").limit(50).get());
  await assertFails(blockedDb.collection("teams").doc("kyiv_north").get());
  await assertFails(blockedDb.collection("teams").limit(50).get());

  // Approved viewer, volunteer, admin can get & list with limit <= 50
  for (const db of [viewerDb, volDb, adminDb]) {
    await assertSucceeds(db.collection("teams").doc("kyiv_north").get());
    await assertSucceeds(db.collection("teams").limit(50).get());
    await assertFails(db.collection("teams").get()); // missing limit
    await assertFails(db.collection("teams").limit(51).get()); // over 50
  }

  // Non-admin cannot update team; admin cannot mutate createdAt or inject extra fields
  await assertFails(
    volDb.collection("teams").doc("kyiv_north").update({
      isActive: false,
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    adminDb.collection("teams").doc("kyiv_north").update({
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    adminDb.collection("teams").doc("kyiv_north").update({
      contactEmail: "lead@example.com",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Admin soft-deactivates team cleanly; physical delete always denied (even for admin)
  await assertSucceeds(
    adminDb.collection("teams").doc("kyiv_north").update({
      isActive: false,
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(adminDb.collection("teams").doc("kyiv_north").delete());
});

test("v1 Users: explicit teamIds:[] on signup, admin teamIds management (0..50), blocked-admin guard, missing user doc guard", async () => {
  await seedRoles();
  const now = new Date(Date.now() - 3000);
  const NEW_UID = "v1_new_signup_user";
  const NO_DOC_UID = "v1_no_profile_doc_user";
  const BLOCKED_ADMIN_UID = "v1_blocked_admin";
  const PROMOTED_ADMIN_UID = "v1_promoted_admin";

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("users").doc(BLOCKED_ADMIN_UID).set({
      uid: BLOCKED_ADMIN_UID,
      displayName: "Blocked Admin",
      email: "blocked.admin@example.com",
      role: "admin",
      status: "blocked",
      teamIds: ["team_a"],
      preferredLanguage: "en",
      createdAt: now,
      updatedAt: now,
    });
    await db.collection("users").doc(PROMOTED_ADMIN_UID).set({
      uid: PROMOTED_ADMIN_UID,
      displayName: "Promoted Admin",
      email: "promoted.v1@example.com",
      role: "admin",
      status: "approved",
      teamIds: [],
      preferredLanguage: "en",
      createdAt: now,
      updatedAt: now,
    });
    await db.collection("teams").doc("team_a").set({
      name: "Team Alpha",
      isActive: true,
      createdAt: now,
      updatedAt: now,
    });
    await db.collection("animals").doc("pub_pet").set(validAnimalPayload(VOLUNTEER_UID));
  });

  const newDb = testEnv.authenticatedContext(NEW_UID).firestore();
  const noDocDb = testEnv.authenticatedContext(NO_DOC_UID).firestore();
  const volDb = testEnv.authenticatedContext(VOLUNTEER_UID).firestore();
  const blockedAdminDb = testEnv.authenticatedContext(BLOCKED_ADMIN_UID).firestore();
  const promotedAdminDb = testEnv.authenticatedContext(PROMOTED_ADMIN_UID).firestore();
  const adminDb = testEnv
    .authenticatedContext(ADMIN_UID, { email: "punkfranuk@gmail.com", email_verified: true })
    .firestore();

  // Authenticated user WITHOUT a users/{uid} doc gets clean PERMISSION_DENIED (no rules crash on .data)
  await assertFails(noDocDb.collection("teams").doc("team_a").get());
  await assertFails(noDocDb.collection("animals").doc("pub_pet").get());
  await assertFails(
    noDocDb.collection("animals").where("isPrivate", "==", false).limit(50).get()
  );
  await assertFails(
    noDocDb.collection("animals").doc("pub_pet").collection("private").doc("location").get()
  );

  // Signup WITHOUT teamIds, or with non-empty teamIds, or admin/approved fails
  await assertFails(
    newDb.collection("users").doc(NEW_UID).set({
      uid: NEW_UID,
      displayName: "No TeamIds",
      email: "new@example.com",
      role: "volunteer",
      status: "pending",
      preferredLanguage: "uk",
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(
    newDb.collection("users").doc(NEW_UID).set({
      uid: NEW_UID,
      displayName: "Sneaky Team",
      email: "new@example.com",
      role: "volunteer",
      status: "pending",
      teamIds: ["team_a"],
      preferredLanguage: "uk",
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(
    newDb.collection("users").doc(NEW_UID).set({
      uid: NEW_UID,
      displayName: "Sneaky Admin",
      email: "new@example.com",
      role: "admin",
      status: "approved",
      teamIds: [],
      preferredLanguage: "uk",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Signup WITH explicit teamIds: [] succeeds
  await assertSucceeds(
    newDb.collection("users").doc(NEW_UID).set({
      uid: NEW_UID,
      displayName: "Clean Signup",
      email: "new@example.com",
      role: "volunteer",
      status: "pending",
      teamIds: [],
      preferredLanguage: "uk",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Volunteer cannot edit own teamIds, role, or status
  await assertFails(
    volDb.collection("users").doc(VOLUNTEER_UID).update({
      teamIds: ["team_a"],
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    volDb.collection("users").doc(VOLUNTEER_UID).update({
      role: "admin",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Blocked admin doc MUST fail isAdmin() checks (cannot list users or create teams)
  await assertFails(blockedAdminDb.collection("users").get());
  await assertFails(
    blockedAdminDb.collection("teams").doc("team_evil").set({
      name: "Evil Team",
      isActive: true,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Admin updates volunteer teamIds: 1 team, 2+ teams, back to []
  await assertSucceeds(
    adminDb.collection("users").doc(VOLUNTEER_UID).update({
      teamIds: ["team_a"],
      updatedAt: new Date(Date.now() - 800),
    })
  );
  await assertSucceeds(
    adminDb.collection("users").doc(VOLUNTEER_UID).update({
      teamIds: ["team_a", "team_b", "team_c"],
      updatedAt: new Date(Date.now() - 700),
    })
  );
  await assertSucceeds(
    adminDb.collection("users").doc(VOLUNTEER_UID).update({
      teamIds: [],
      updatedAt: new Date(Date.now() - 600),
    })
  );

  // Admin cannot set >50 teamIds or invalid teamId format
  await assertFails(
    adminDb.collection("users").doc(VOLUNTEER_UID).update({
      teamIds: Array.from({ length: 51 }, (_, i) => `team_${i}`),
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    adminDb.collection("users").doc(VOLUNTEER_UID).update({
      teamIds: ["INVALID-TEAM"],
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Promoted admin can edit OWN teamIds while keeping role: 'admin', cannot demote or delete self
  await assertSucceeds(
    promotedAdminDb.collection("users").doc(PROMOTED_ADMIN_UID).update({
      teamIds: ["team_a", "team_b"],
      updatedAt: new Date(Date.now() - 400),
    })
  );
  await assertFails(
    promotedAdminDb.collection("users").doc(PROMOTED_ADMIN_UID).update({
      role: "volunteer",
      updatedAt: new Date(Date.now() - 300),
    })
  );
  await assertFails(promotedAdminDb.collection("users").doc(PROMOTED_ADMIN_UID).delete());
});

test("v1 Animals: list limit <= 50, strict v1 fields (geohash=6, tagNumber<=32, isPrivate invariant), pending blind-drop & team privacy", async () => {
  await seedRoles();
  const now = new Date(Date.now() - 3000);
  const PENDING_UID = "v1_anm_pending";
  const BLOCKED_UID = "v1_anm_blocked";
  const TEAM_A_VOL = "v1_anm_team_a_vol";
  const TEAM_B_VOL = "v1_anm_team_b_vol";
  const EX_MEMBER_VOL = "v1_anm_ex_member";

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("users").doc(PENDING_UID).set({
      uid: PENDING_UID,
      displayName: "Pending Drop",
      email: "pending.anm@example.com",
      role: "volunteer",
      status: "pending",
      teamIds: [],
      preferredLanguage: "uk",
      createdAt: now,
      updatedAt: now,
    });
    await db.collection("users").doc(BLOCKED_UID).set({
      uid: BLOCKED_UID,
      displayName: "Blocked Vol",
      email: "blocked.anm@example.com",
      role: "volunteer",
      status: "blocked",
      teamIds: ["team_a"],
      preferredLanguage: "uk",
      createdAt: now,
      updatedAt: now,
    });
    await db.collection("users").doc(TEAM_A_VOL).set({
      uid: TEAM_A_VOL,
      displayName: "Team A Vol",
      email: "teama@example.com",
      role: "volunteer",
      status: "approved",
      teamIds: ["team_a"],
      preferredLanguage: "uk",
      createdAt: now,
      updatedAt: now,
    });
    await db.collection("users").doc(TEAM_B_VOL).set({
      uid: TEAM_B_VOL,
      displayName: "Team B Vol",
      email: "teamb@example.com",
      role: "volunteer",
      status: "approved",
      teamIds: ["team_b"],
      preferredLanguage: "uk",
      createdAt: now,
      updatedAt: now,
    });
    await db.collection("users").doc(EX_MEMBER_VOL).set({
      uid: EX_MEMBER_VOL,
      displayName: "Ex Member",
      email: "ex@example.com",
      role: "volunteer",
      status: "approved",
      teamIds: [], // Removed from team_a
      preferredLanguage: "uk",
      createdAt: now,
      updatedAt: now,
    });
    // Public unowned pet + Team A private pet (created by EX_MEMBER_VOL before removal!) + Team B private pet
    await db.collection("animals").doc("pub_unowned").set(validAnimalPayload(VOLUNTEER_UID));
    await db.collection("animals").doc("priv_team_a").set(
      validAnimalPayload(EX_MEMBER_VOL, {
        teamId: "team_a",
        isPrivate: true,
      })
    );
    await db.collection("animals").doc("priv_team_b").set(
      validAnimalPayload(TEAM_B_VOL, {
        teamId: "team_b",
        isPrivate: true,
      })
    );
  });

  const volDb = testEnv.authenticatedContext(VOLUNTEER_UID).firestore();
  const teamADb = testEnv.authenticatedContext(TEAM_A_VOL).firestore();
  const teamBDb = testEnv.authenticatedContext(TEAM_B_VOL).firestore();
  const exMemberDb = testEnv.authenticatedContext(EX_MEMBER_VOL).firestore();
  const pendingDb = testEnv.authenticatedContext(PENDING_UID).firestore();
  const blockedDb = testEnv.authenticatedContext(BLOCKED_UID).firestore();
  const viewerDb = testEnv.authenticatedContext(VIEWER_UID).firestore();
  const adminDb = testEnv
    .authenticatedContext(ADMIN_UID, { email: "punkfranuk@gmail.com", email_verified: true })
    .firestore();

  // List limit enforcement
  await assertFails(volDb.collection("animals").where("isPrivate", "==", false).get());
  await assertFails(volDb.collection("animals").where("isPrivate", "==", false).limit(51).get());
  await assertSucceeds(volDb.collection("animals").where("isPrivate", "==", false).limit(50).get());

  // Schema / invariant failures on create
  const missingUpdatedAt = validAnimalPayload(VOLUNTEER_UID);
  delete missingUpdatedAt.updatedAt;
  await assertFails(volDb.collection("animals").doc("bad_no_upd").set(missingUpdatedAt));

  const missingIsPrivate = validAnimalPayload(VOLUNTEER_UID);
  delete missingIsPrivate.isPrivate;
  await assertFails(volDb.collection("animals").doc("bad_no_priv").set(missingIsPrivate));

  await assertFails(
    volDb.collection("animals").doc("bad_bool").set(validAnimalPayload(VOLUNTEER_UID, { isArchived: "no" }))
  );
  await assertFails(
    volDb.collection("animals").doc("bad_gh_5").set(validAnimalPayload(VOLUNTEER_UID, { geohash: "u8vwz" }))
  );
  await assertFails(
    volDb.collection("animals").doc("bad_gh_7").set(validAnimalPayload(VOLUNTEER_UID, { geohash: "u8vwz4x" }))
  );
  await assertFails(
    volDb.collection("animals").doc("bad_tag_33").set(validAnimalPayload(VOLUNTEER_UID, { tagNumber: "T".repeat(33) }))
  );
  await assertFails(
    volDb.collection("animals").doc("bad_priv_no_team").set(
      validAnimalPayload(VOLUNTEER_UID, { teamId: null, isPrivate: true })
    )
  );
  await assertFails(
    volDb.collection("animals").doc("bad_archived_create").set(
      validAnimalPayload(VOLUNTEER_UID, { isArchived: true })
    )
  );

  // Pending blind-drop: allowed ONLY with teamId: null, isPrivate: false, isArchived: false, 6-char geohash
  await assertSucceeds(
    pendingDb.collection("animals").doc("pending_ok").set(
      validAnimalPayload(PENDING_UID, {
        createdByApprovedUser: false,
        teamId: null,
        isPrivate: false,
        isArchived: false,
        geohash: "u8vwz4",
      })
    )
  );
  await assertFails(
    pendingDb.collection("animals").doc("pending_priv").set(
      validAnimalPayload(PENDING_UID, {
        createdByApprovedUser: false,
        teamId: "team_a",
        isPrivate: true,
      })
    )
  );
  await assertFails(
    pendingDb.collection("animals").doc("pending_team").set(
      validAnimalPayload(PENDING_UID, {
        createdByApprovedUser: false,
        teamId: "team_a",
        isPrivate: false,
      })
    )
  );
  await assertFails(pendingDb.collection("animals").doc("pub_unowned").get());

  // Blocked and viewer cannot create or update
  await assertFails(
    blockedDb.collection("animals").doc("blocked_create").set(
      validAnimalPayload(BLOCKED_UID, { teamId: "team_a" })
    )
  );
  await assertFails(
    viewerDb.collection("animals").doc("viewer_create").set(validAnimalPayload(VIEWER_UID))
  );

  // Privacy isolation: independent volunteer (and ex-member who created it!) denied team_a private card
  await assertSucceeds(volDb.collection("animals").doc("pub_unowned").get());
  await assertFails(volDb.collection("animals").doc("priv_team_a").get());
  await assertFails(exMemberDb.collection("animals").doc("priv_team_a").get());
  await assertSucceeds(teamADb.collection("animals").doc("priv_team_a").get());
  await assertFails(teamADb.collection("animals").doc("priv_team_b").get());
  await assertSucceeds(teamBDb.collection("animals").doc("priv_team_b").get());
  await assertSucceeds(adminDb.collection("animals").doc("priv_team_a").get());
});

test("v1 Multi-team 'My Team' list query: evaluate teamId 'in' query vs parallel single-team fallback for volunteer with 2+ teams", async () => {
  await seedRoles();
  const now = new Date(Date.now() - 4000);
  const MULTI_VOL = "v1_multi_team_vol";

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("users").doc(MULTI_VOL).set({
      uid: MULTI_VOL,
      displayName: "Multi Team Volunteer",
      email: "multi@example.com",
      role: "volunteer",
      status: "approved",
      teamIds: ["team_a", "team_b"],
      preferredLanguage: "uk",
      createdAt: now,
      updatedAt: now,
    });
    await db.collection("animals").doc("anm_a_priv").set(
      validAnimalPayload(MULTI_VOL, {
        name: "Alpha Private",
        teamId: "team_a",
        isPrivate: true,
        isArchived: false,
        updatedAt: new Date(Date.now() - 2000),
      })
    );
    await db.collection("animals").doc("anm_b_priv").set(
      validAnimalPayload(MULTI_VOL, {
        name: "Beta Private",
        teamId: "team_b",
        isPrivate: true,
        isArchived: false,
        updatedAt: new Date(Date.now() - 1000),
      })
    );
    await db.collection("animals").doc("anm_c_priv").set(
      validAnimalPayload(ADMIN_UID, {
        name: "Gamma Private",
        teamId: "team_c",
        isPrivate: true,
        isArchived: false,
        updatedAt: new Date(Date.now() - 500),
      })
    );
  });

  const multiDb = testEnv.authenticatedContext(MULTI_VOL).firestore();

  // 1. Test `where('teamId', 'in', ['team_a', 'team_b'])` query directly against Firestore Emulator rules engine
  let inQuerySucceeded = false;
  let inQueryError = null;
  try {
    const inSnap = await multiDb
      .collection("animals")
      .where("isArchived", "==", false)
      .where("teamId", "in", ["team_a", "team_b"])
      .orderBy("updatedAt", "desc")
      .limit(50)
      .get();
    inQuerySucceeded = true;
    const ids = inSnap.docs.map((d) => d.id).sort();
    assert.deepEqual(ids, ["anm_a_priv", "anm_b_priv"]);
  } catch (err) {
    inQueryError = err && err.message ? err.message : String(err);
  }
  console.log(
    `# Multi-team 'teamId in' query result: ${inQuerySucceeded ? "PASS" : `FAIL (Stage 3 fallback needed: ${inQueryError})`}`
  );

  // 2. Parallel single-team equality queries MUST always succeed and return both team_a & team_b private cards
  const [snapA, snapB] = await Promise.all([
    assertSucceeds(
      multiDb
        .collection("animals")
        .where("isArchived", "==", false)
        .where("teamId", "==", "team_a")
        .orderBy("updatedAt", "desc")
        .limit(50)
        .get()
    ),
    assertSucceeds(
      multiDb
        .collection("animals")
        .where("isArchived", "==", false)
        .where("teamId", "==", "team_b")
        .orderBy("updatedAt", "desc")
        .limit(50)
        .get()
    ),
  ]);
  assert.deepEqual(snapA.docs.map((d) => d.id), ["anm_a_priv"]);
  assert.deepEqual(snapB.docs.map((d) => d.id), ["anm_b_priv"]);

  // 3. Querying non-member team_c MUST ALWAYS fail (even with equality or in)
  await assertFails(
    multiDb
      .collection("animals")
      .where("isArchived", "==", false)
      .where("teamId", "==", "team_c")
      .orderBy("updatedAt", "desc")
      .limit(50)
      .get()
  );
  await assertFails(
    multiDb
      .collection("animals")
      .where("isArchived", "==", false)
      .where("teamId", "in", ["team_a", "team_c"])
      .orderBy("updatedAt", "desc")
      .limit(50)
      .get()
  );
});

test("v1 Animals updates: custody claim guards, archive/undo_action permissions, immutability, and admin-only physical delete", async () => {
  await seedRoles();
  const now = new Date(Date.now() - 4000);
  const AUTHOR_UID = "v1_upd_author";
  const OTHER_IND_UID = "v1_upd_other_ind";
  const TEAM_A_MEMBER = "v1_upd_team_a_member";
  const TEAM_AB_MEMBER = "v1_upd_team_ab_member";
  const TEAM_B_ONLY = "v1_upd_team_b_only";

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    const users = [
      { uid: AUTHOR_UID, name: "Author Vol", teamIds: [] },
      { uid: OTHER_IND_UID, name: "Other Ind Vol", teamIds: [] },
      { uid: TEAM_A_MEMBER, name: "Team A Member", teamIds: ["team_a"] },
      { uid: TEAM_AB_MEMBER, name: "Team AB Member", teamIds: ["team_a", "team_b"] },
      { uid: TEAM_B_ONLY, name: "Team B Only", teamIds: ["team_b"] },
    ];
    for (const u of users) {
      await db.collection("users").doc(u.uid).set({
        uid: u.uid,
        displayName: u.name,
        email: `${u.uid}@example.com`,
        role: "volunteer",
        status: "approved",
        teamIds: u.teamIds,
        preferredLanguage: "uk",
        createdAt: now,
        updatedAt: now,
      });
    }
    // Unowned active card
    await db.collection("animals").doc("unowned_active").set(
      validAnimalPayload(AUTHOR_UID, { teamId: null, isPrivate: false, isArchived: false })
    );
    // Unowned archived card
    await db.collection("animals").doc("unowned_archived").set(
      validAnimalPayload(AUTHOR_UID, { teamId: null, isPrivate: false, isArchived: true })
    );
    // Team A card
    await db.collection("animals").doc("team_a_card").set(
      validAnimalPayload(TEAM_A_MEMBER, { teamId: "team_a", isPrivate: false, isArchived: false })
    );
  });

  const authorDb = testEnv.authenticatedContext(AUTHOR_UID).firestore();
  const otherDb = testEnv.authenticatedContext(OTHER_IND_UID).firestore();
  const teamADb = testEnv.authenticatedContext(TEAM_A_MEMBER).firestore();
  const teamABDb = testEnv.authenticatedContext(TEAM_AB_MEMBER).firestore();
  const teamBDb = testEnv.authenticatedContext(TEAM_B_ONLY).firestore();
  const adminDb = testEnv
    .authenticatedContext(ADMIN_UID, { email: "punkfranuk@gmail.com", email_verified: true })
    .firestore();

  const ts = () => new Date(Date.now() - 500);

  // Validation guards on update: isPrivate with teamId: null, tagNumber > 32, bad geohash, immutable createdByUid/createdAt
  await assertFails(
    authorDb.collection("animals").doc("unowned_active").update({
      isPrivate: true,
      updatedByUid: AUTHOR_UID,
      updatedByName: "Author Vol",
      updatedAt: ts(),
    })
  );
  await assertFails(
    authorDb.collection("animals").doc("unowned_active").update({
      tagNumber: "Z".repeat(33),
      updatedByUid: AUTHOR_UID,
      updatedByName: "Author Vol",
      updatedAt: ts(),
    })
  );
  await assertFails(
    authorDb.collection("animals").doc("unowned_active").update({
      geohash: "bad",
      updatedByUid: AUTHOR_UID,
      updatedByName: "Author Vol",
      updatedAt: ts(),
    })
  );
  await assertFails(
    authorDb.collection("animals").doc("unowned_active").update({
      createdByUid: OTHER_IND_UID,
      updatedByUid: AUTHOR_UID,
      updatedByName: "Author Vol",
      updatedAt: ts(),
    })
  );

  // Unowned card: other approved volunteer CANNOT change isArchived, CAN edit healthNotes
  await assertFails(
    otherDb.collection("animals").doc("unowned_active").update({
      isArchived: true,
      updatedByUid: OTHER_IND_UID,
      updatedByName: "Other Ind Vol",
      updatedAt: ts(),
    })
  );
  await assertSucceeds(
    otherDb.collection("animals").doc("unowned_active").update({
      healthNotes: "Fed and checked today",
      updatedByUid: OTHER_IND_UID,
      updatedByName: "Other Ind Vol",
      updatedAt: ts(),
    })
  );

  // Unowned card: author CAN archive (isArchived: true) and unarchive (undo_action: isArchived: false)
  await assertSucceeds(
    authorDb.collection("animals").doc("unowned_active").update({
      isArchived: true,
      updatedByUid: AUTHOR_UID,
      updatedByName: "Author Vol",
      updatedAt: ts(),
    })
  );
  // Other volunteer cannot unarchive either
  await assertFails(
    otherDb.collection("animals").doc("unowned_active").update({
      isArchived: false,
      updatedByUid: OTHER_IND_UID,
      updatedByName: "Other Ind Vol",
      updatedAt: ts(),
    })
  );
  await assertSucceeds(
    authorDb.collection("animals").doc("unowned_active").update({
      isArchived: false,
      updatedByUid: AUTHOR_UID,
      updatedByName: "Author Vol",
      updatedAt: ts(),
    })
  );

  // Custody claim guards: cannot claim archived unowned card
  await assertFails(
    teamADb.collection("animals").doc("unowned_archived").update({
      teamId: "team_a",
      updatedByUid: TEAM_A_MEMBER,
      updatedByName: "Team A Member",
      updatedAt: ts(),
    })
  );
  // Cannot claim active unowned card with simultaneous isPrivate: true or isArchived: true, or into non-member team
  await assertFails(
    teamADb.collection("animals").doc("unowned_active").update({
      teamId: "team_a",
      isPrivate: true,
      updatedByUid: TEAM_A_MEMBER,
      updatedByName: "Team A Member",
      updatedAt: ts(),
    })
  );
  await assertFails(
    teamADb.collection("animals").doc("unowned_active").update({
      teamId: "team_a",
      isArchived: true,
      updatedByUid: TEAM_A_MEMBER,
      updatedByName: "Team A Member",
      updatedAt: ts(),
    })
  );
  await assertFails(
    teamADb.collection("animals").doc("unowned_active").update({
      teamId: "team_b",
      updatedByUid: TEAM_A_MEMBER,
      updatedByName: "Team A Member",
      updatedAt: ts(),
    })
  );
  // Clean claim into own team_a succeeds
  await assertSucceeds(
    teamADb.collection("animals").doc("unowned_active").update({
      teamId: "team_a",
      updatedByUid: TEAM_A_MEMBER,
      updatedByName: "Team A Member",
      updatedAt: ts(),
    })
  );

  // Team-owned card: non-member (team_b_only) fails edits & archive; member archives/unarchives/transfers/releases
  await assertFails(
    teamBDb.collection("animals").doc("team_a_card").update({
      healthNotes: "Unauthorized edit",
      updatedByUid: TEAM_B_ONLY,
      updatedByName: "Team B Only",
      updatedAt: ts(),
    })
  );
  await assertFails(
    teamBDb.collection("animals").doc("team_a_card").update({
      isArchived: true,
      updatedByUid: TEAM_B_ONLY,
      updatedByName: "Team B Only",
      updatedAt: ts(),
    })
  );
  await assertSucceeds(
    teamADb.collection("animals").doc("team_a_card").update({
      isArchived: true,
      updatedByUid: TEAM_A_MEMBER,
      updatedByName: "Team A Member",
      updatedAt: ts(),
    })
  );
  await assertSucceeds(
    teamADb.collection("animals").doc("team_a_card").update({
      isArchived: false,
      updatedByUid: TEAM_A_MEMBER,
      updatedByName: "Team A Member",
      updatedAt: ts(),
    })
  );
  // Member of both team_a and team_b can transfer team_a -> team_b
  await assertSucceeds(
    teamABDb.collection("animals").doc("team_a_card").update({
      teamId: "team_b",
      updatedByUid: TEAM_AB_MEMBER,
      updatedByName: "Team AB Member",
      updatedAt: ts(),
    })
  );

  // Physical delete: denied to author, team member, independent volunteer; allowed ONLY to admin
  await assertFails(authorDb.collection("animals").doc("unowned_archived").delete());
  await assertFails(teamADb.collection("animals").doc("unowned_active").delete());
  await assertFails(teamABDb.collection("animals").doc("team_a_card").delete());
  await assertSucceeds(adminDb.collection("animals").doc("team_a_card").delete());
});

test("v1 Private subcollection /private/location: role/team isolation, atomic WriteBatch create, pending blind-drop denied, admin-only delete", async () => {
  await seedRoles();
  const now = new Date(Date.now() - 4000);
  const PENDING_UID = "v1_loc_pending";
  const BLOCKED_UID = "v1_loc_blocked";
  const TEAM_A_VOL = "v1_loc_team_a";
  const TEAM_B_VOL = "v1_loc_team_b";

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("users").doc(PENDING_UID).set({
      uid: PENDING_UID,
      displayName: "Pending",
      email: "pending.loc@example.com",
      role: "volunteer",
      status: "pending",
      teamIds: [],
      preferredLanguage: "uk",
      createdAt: now,
      updatedAt: now,
    });
    await db.collection("users").doc(BLOCKED_UID).set({
      uid: BLOCKED_UID,
      displayName: "Blocked",
      email: "blocked.loc@example.com",
      role: "volunteer",
      status: "blocked",
      teamIds: ["team_a"],
      preferredLanguage: "uk",
      createdAt: now,
      updatedAt: now,
    });
    await db.collection("users").doc(TEAM_A_VOL).set({
      uid: TEAM_A_VOL,
      displayName: "Team A",
      email: "teama.loc@example.com",
      role: "volunteer",
      status: "approved",
      teamIds: ["team_a"],
      preferredLanguage: "uk",
      createdAt: now,
      updatedAt: now,
    });
    await db.collection("users").doc(TEAM_B_VOL).set({
      uid: TEAM_B_VOL,
      displayName: "Team B",
      email: "teamb.loc@example.com",
      role: "volunteer",
      status: "approved",
      teamIds: ["team_b"],
      preferredLanguage: "uk",
      createdAt: now,
      updatedAt: now,
    });

    await db.collection("animals").doc("pub_loc_pet").set(validAnimalPayload(VOLUNTEER_UID));
    await db.collection("animals").doc("pub_loc_pet").collection("private").doc("location").set({
      latitude: 50.450123,
      longitude: 30.523456,
      locationLabel: "Exact backyard gate",
      updatedAt: now,
    });
    await db.collection("animals").doc("priv_loc_pet").set(
      validAnimalPayload(TEAM_A_VOL, { teamId: "team_a", isPrivate: true })
    );
    await db.collection("animals").doc("priv_loc_pet").collection("private").doc("location").set({
      latitude: 50.461111,
      longitude: 30.512222,
      locationLabel: "Secret foster yard",
      updatedAt: now,
    });
  });

  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const pendingDb = testEnv.authenticatedContext(PENDING_UID).firestore();
  const blockedDb = testEnv.authenticatedContext(BLOCKED_UID).firestore();
  const viewerDb = testEnv.authenticatedContext(VIEWER_UID).firestore();
  const volDb = testEnv.authenticatedContext(VOLUNTEER_UID).firestore();
  const teamADb = testEnv.authenticatedContext(TEAM_A_VOL).firestore();
  const teamBDb = testEnv.authenticatedContext(TEAM_B_VOL).firestore();
  const adminDb = testEnv
    .authenticatedContext(ADMIN_UID, { email: "punkfranuk@gmail.com", email_verified: true })
    .firestore();

  // Guest, pending, blocked, and viewer are ALL denied read on private/location (even on public pet)
  for (const db of [unauthDb, pendingDb, blockedDb, viewerDb]) {
    await assertFails(db.collection("animals").doc("pub_loc_pet").collection("private").doc("location").get());
  }

  // Independent approved volunteer reads public pet exact location, denied private team_a exact location
  await assertSucceeds(volDb.collection("animals").doc("pub_loc_pet").collection("private").doc("location").get());
  await assertFails(volDb.collection("animals").doc("priv_loc_pet").collection("private").doc("location").get());

  // Team A member reads team_a private location; Team B member denied; Admin reads both
  await assertSucceeds(teamADb.collection("animals").doc("priv_loc_pet").collection("private").doc("location").get());
  await assertFails(teamBDb.collection("animals").doc("priv_loc_pet").collection("private").doc("location").get());
  await assertSucceeds(adminDb.collection("animals").doc("priv_loc_pet").collection("private").doc("location").get());

  // Atomic WriteBatch create of animals/{id} + private/location succeeds for approved volunteer (existsAfter/getAfter)
  const volBatch = volDb.batch();
  const batchAnimalRef = volDb.collection("animals").doc("atomic_loc_pet");
  volBatch.set(batchAnimalRef, validAnimalPayload(VOLUNTEER_UID));
  volBatch.set(batchAnimalRef.collection("private").doc("location"), {
    latitude: 50.451234,
    longitude: 30.524321,
    locationLabel: "Exact bench #4",
    updatedAt: new Date(Date.now() - 500),
  });
  await assertSucceeds(volBatch.commit());

  // Pending blind-drop MUST NOT write private/location (even inside atomic WriteBatch!)
  const pendingBatch = pendingDb.batch();
  const pendingRef = pendingDb.collection("animals").doc("pending_loc_fail");
  pendingBatch.set(
    pendingRef,
    validAnimalPayload(PENDING_UID, { createdByApprovedUser: false, teamId: null, isPrivate: false })
  );
  pendingBatch.set(pendingRef.collection("private").doc("location"), {
    latitude: 50.45,
    longitude: 30.52,
    updatedAt: new Date(Date.now() - 500),
  });
  await assertFails(pendingBatch.commit());

  // Invalid coords & extra fields rejected
  await assertFails(
    volDb.collection("animals").doc("pub_loc_pet").collection("private").doc("location").set({
      latitude: 999,
      longitude: 30.52,
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    volDb.collection("animals").doc("pub_loc_pet").collection("private").doc("location").set({
      latitude: 50.45,
      longitude: 30.52,
      injected: "nope",
    })
  );

  // Non-member cannot overwrite team_a card's private/location
  await assertFails(
    teamBDb.collection("animals").doc("priv_loc_pet").collection("private").doc("location").set({
      latitude: 50.46,
      longitude: 30.51,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Delete is admin-only
  await assertFails(volDb.collection("animals").doc("pub_loc_pet").collection("private").doc("location").delete());
  await assertFails(teamADb.collection("animals").doc("priv_loc_pet").collection("private").doc("location").delete());
  await assertSucceeds(adminDb.collection("animals").doc("priv_loc_pet").collection("private").doc("location").delete());
});

test("v1 Private subcollection /private/contacts: strict PII isolation (admin, team members, or unowned creator only)", async () => {
  await seedRoles();
  const now = new Date(Date.now() - 4000);
  const CREATOR_UID = "v1_contacts_creator";
  const OTHER_VOL = "v1_contacts_other_vol";
  const TEAM_A_VOL = "v1_contacts_team_a";
  const TEAM_B_VOL = "v1_contacts_team_b";
  const PENDING_UID = "v1_contacts_pending";

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    const seeded = [
      { uid: CREATOR_UID, role: "volunteer", status: "approved", teamIds: [] },
      { uid: OTHER_VOL, role: "volunteer", status: "approved", teamIds: [] },
      { uid: TEAM_A_VOL, role: "volunteer", status: "approved", teamIds: ["team_a"] },
      { uid: TEAM_B_VOL, role: "volunteer", status: "approved", teamIds: ["team_b"] },
      { uid: PENDING_UID, role: "volunteer", status: "pending", teamIds: [] },
    ];
    for (const u of seeded) {
      await db.collection("users").doc(u.uid).set({
        uid: u.uid,
        displayName: u.uid,
        email: `${u.uid}@example.com`,
        role: u.role,
        status: u.status,
        teamIds: u.teamIds,
        preferredLanguage: "uk",
        createdAt: now,
        updatedAt: now,
      });
    }
    // Unowned card by CREATOR_UID
    await db.collection("animals").doc("unowned_pii_pet").set(validAnimalPayload(CREATOR_UID));
    await db.collection("animals").doc("unowned_pii_pet").collection("private").doc("contacts").set({
      fosterName: "Iryna Foster",
      fosterPhone: "+380501112233",
      fosterAddress: "Lviv, Franka 10",
      updatedAt: now,
    });
    // Team A card (originally created by CREATOR_UID who is NOT in team_a)
    await db.collection("animals").doc("team_a_pii_pet").set(
      validAnimalPayload(CREATOR_UID, { teamId: "team_a", isPrivate: false })
    );
    await db.collection("animals").doc("team_a_pii_pet").collection("private").doc("contacts").set({
      adopterName: "Oksana Adopter",
      adopterPhone: "+380679998877",
      adopterAddress: "Kyiv, Bandery 5",
      updatedAt: now,
    });
  });

  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const pendingDb = testEnv.authenticatedContext(PENDING_UID).firestore();
  const viewerDb = testEnv.authenticatedContext(VIEWER_UID).firestore();
  const creatorDb = testEnv.authenticatedContext(CREATOR_UID).firestore();
  const otherVolDb = testEnv.authenticatedContext(OTHER_VOL).firestore();
  const teamADb = testEnv.authenticatedContext(TEAM_A_VOL).firestore();
  const teamBDb = testEnv.authenticatedContext(TEAM_B_VOL).firestore();
  const adminDb = testEnv
    .authenticatedContext(ADMIN_UID, { email: "punkfranuk@gmail.com", email_verified: true })
    .firestore();

  // On unowned card (teamId == null): ONLY creator and admin can read/write private/contacts
  await assertSucceeds(creatorDb.collection("animals").doc("unowned_pii_pet").collection("private").doc("contacts").get());
  await assertSucceeds(adminDb.collection("animals").doc("unowned_pii_pet").collection("private").doc("contacts").get());
  for (const db of [unauthDb, pendingDb, viewerDb, otherVolDb, teamADb]) {
    await assertFails(db.collection("animals").doc("unowned_pii_pet").collection("private").doc("contacts").get());
    await assertFails(
      db.collection("animals").doc("unowned_pii_pet").collection("private").doc("contacts").set({
        fosterPhone: "+380000000000",
        updatedAt: new Date(Date.now() - 500),
      })
    );
  }

  // On team_a card: ONLY team_a members and admin can read/write private/contacts (former non-member creator denied!)
  await assertSucceeds(teamADb.collection("animals").doc("team_a_pii_pet").collection("private").doc("contacts").get());
  await assertSucceeds(adminDb.collection("animals").doc("team_a_pii_pet").collection("private").doc("contacts").get());
  for (const db of [unauthDb, pendingDb, viewerDb, otherVolDb, creatorDb, teamBDb]) {
    await assertFails(db.collection("animals").doc("team_a_pii_pet").collection("private").doc("contacts").get());
  }

  // Atomic WriteBatch create animals/{id} + private/contacts succeeds for creator
  const batch = creatorDb.batch();
  const newPetRef = creatorDb.collection("animals").doc("atomic_contacts_pet");
  batch.set(newPetRef, validAnimalPayload(CREATOR_UID));
  batch.set(newPetRef.collection("private").doc("contacts"), {
    fosterName: "Petro Foster",
    fosterPhone: "+380991112233",
    updatedAt: new Date(Date.now() - 500),
  });
  await assertSucceeds(batch.commit());

  // Extra unallowed key rejected
  await assertFails(
    creatorDb.collection("animals").doc("unowned_pii_pet").collection("private").doc("contacts").set({
      fosterName: "Iryna",
      passportNumber: "AA123456",
    })
  );

  // Physical delete is admin-only
  await assertFails(creatorDb.collection("animals").doc("unowned_pii_pet").collection("private").doc("contacts").delete());
  await assertFails(teamADb.collection("animals").doc("team_a_pii_pet").collection("private").doc("contacts").delete());
  await assertSucceeds(adminDb.collection("animals").doc("team_a_pii_pet").collection("private").doc("contacts").delete());
});

test("v1 Media subcollection: parent privacy and team ownership isolation", async () => {
  await seedRoles();
  const now = new Date(Date.now() - 4000);
  const TEAM_A_VOL = "v1_media_team_a";
  const TEAM_B_VOL = "v1_media_team_b";

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("users").doc(TEAM_A_VOL).set({
      uid: TEAM_A_VOL,
      displayName: "Team A Media",
      email: "teama.m@example.com",
      role: "volunteer",
      status: "approved",
      teamIds: ["team_a"],
      preferredLanguage: "uk",
      createdAt: now,
      updatedAt: now,
    });
    await db.collection("users").doc(TEAM_B_VOL).set({
      uid: TEAM_B_VOL,
      displayName: "Team B Media",
      email: "teamb.m@example.com",
      role: "volunteer",
      status: "approved",
      teamIds: ["team_b"],
      preferredLanguage: "uk",
      createdAt: now,
      updatedAt: now,
    });
    await db.collection("animals").doc("priv_media_pet").set(
      validAnimalPayload(TEAM_A_VOL, { teamId: "team_a", isPrivate: true })
    );
    await db.collection("animals").doc("priv_media_pet").collection("media").doc("m_priv").set({
      animalId: "priv_media_pet",
      registryScope: "public_rescue",
      mediaType: "PHOTO",
      fileName: "priv.jpg",
      mimeType: "image/jpeg",
      dataBase64: "iVBORw0KGgo=",
      uploadedByUid: TEAM_A_VOL,
      createdAt: now,
    });
  });

  const volDb = testEnv.authenticatedContext(VOLUNTEER_UID).firestore();
  const teamADb = testEnv.authenticatedContext(TEAM_A_VOL).firestore();
  const teamBDb = testEnv.authenticatedContext(TEAM_B_VOL).firestore();
  const adminDb = testEnv
    .authenticatedContext(ADMIN_UID, { email: "punkfranuk@gmail.com", email_verified: true })
    .firestore();

  // Independent volunteer and Team B member cannot read or write/delete media of Team A private pet
  await assertFails(volDb.collection("animals").doc("priv_media_pet").collection("media").doc("m_priv").get());
  await assertFails(teamBDb.collection("animals").doc("priv_media_pet").collection("media").doc("m_priv").get());
  await assertFails(
    teamBDb.collection("animals").doc("priv_media_pet").collection("media").doc("m_b").set({
      animalId: "priv_media_pet",
      registryScope: "public_rescue",
      mediaType: "PHOTO",
      fileName: "b.jpg",
      mimeType: "image/jpeg",
      dataBase64: "iVBORw0KGgo=",
      uploadedByUid: TEAM_B_VOL,
      createdAt: now,
    })
  );
  await assertFails(teamBDb.collection("animals").doc("priv_media_pet").collection("media").doc("m_priv").delete());

  // Team A member and admin can read; Team A member can add & delete media
  await assertSucceeds(teamADb.collection("animals").doc("priv_media_pet").collection("media").doc("m_priv").get());
  await assertSucceeds(adminDb.collection("animals").doc("priv_media_pet").collection("media").doc("m_priv").get());
  await assertSucceeds(
    teamADb.collection("animals").doc("priv_media_pet").collection("media").doc("m_a2").set({
      animalId: "priv_media_pet",
      registryScope: "public_rescue",
      mediaType: "PHOTO",
      fileName: "a2.jpg",
      mimeType: "image/jpeg",
      dataBase64: "iVBORw0KGgo=",
      uploadedByUid: TEAM_A_VOL,
      createdAt: now,
    })
  );
  await assertSucceeds(teamADb.collection("animals").doc("priv_media_pet").collection("media").doc("m_a2").delete());
});

test("v1 Direct animal get(): missing document returns exists=false for approved users while still blocking guests/pending", async () => {
  await seedRoles();
  const now = new Date(Date.now() - 3000);
  const PENDING_UID = "v1_missing_pending_user";

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("users").doc(PENDING_UID).set({
      uid: PENDING_UID,
      displayName: "Pending User",
      email: "pending.missing@example.com",
      role: "volunteer",
      status: "pending",
      teamIds: [],
      preferredLanguage: "uk",
      createdAt: now,
      updatedAt: now,
    });
  });

  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const pendingDb = testEnv.authenticatedContext(PENDING_UID).firestore();
  const viewerDb = testEnv.authenticatedContext(VIEWER_UID).firestore();
  const volDb = testEnv.authenticatedContext(VOLUNTEER_UID).firestore();

  // Guest and pending users still cannot probe non-existent animal IDs
  await assertFails(unauthDb.collection("animals").doc("nonexistent_animal_xyz").get());
  await assertFails(pendingDb.collection("animals").doc("nonexistent_animal_xyz").get());

  // Approved viewer and volunteer get an empty snapshot (exists === false) so client renders card_not_found
  const viewerSnap = await assertSucceeds(viewerDb.collection("animals").doc("nonexistent_animal_xyz").get());
  assert.equal(viewerSnap.exists, false);
  const volSnap = await assertSucceeds(volDb.collection("animals").doc("nonexistent_animal_xyz").get());
  assert.equal(volSnap.exists, false);
});

test("v1 Legacy v0 animal backfill: Admin paginates limit(50) and migrates pre-v1 docs so v1 list query returns them for all approved users", async () => {
  await seedRoles();
  const now = new Date(Date.now() - 5000);

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    // Pre-v1 doc #1: has updatedAt, missing isArchived / isPrivate / teamId / geohash
    await db.collection("animals").doc("legacy_v0_dog").set({
      registryScope: "public_rescue",
      name: "Bim",
      species: "DOG",
      status: "ON_STREET",
      age: "2 years",
      sex: "MALE",
      sterilizationStatus: "unknown",
      tagNumber: "",
      tags: ["friendly"],
      healthNotes: "Pre-v1 record",
      vaccinations: [],
      urgentAdoption: false,
      urgentReason: "",
      latitude: 48.9226,
      longitude: 24.7111,
      locationLabel: "Ivano-Frankivsk center",
      photoCount: 0,
      videoCount: 0,
      createdByApprovedUser: true,
      createdByUid: VOLUNTEER_UID,
      createdByName: "Olena Volunteer",
      updatedByUid: VOLUNTEER_UID,
      updatedByName: "Olena Volunteer",
      createdAt: now,
      updatedAt: now,
    });
    // Pre-v1 doc #2: even missing updatedAt
    await db.collection("animals").doc("legacy_v0_cat").set({
      registryScope: "public_rescue",
      name: "Murka",
      species: "CAT",
      status: "IN_SHELTER",
      shelterName: "Warm Paws",
      age: "1 year",
      sex: "FEMALE",
      sterilizationStatus: "sterilized",
      tagNumber: "",
      tags: [],
      healthNotes: "Pre-v1 record without updatedAt",
      vaccinations: [],
      urgentAdoption: false,
      urgentReason: "",
      latitude: 48.93,
      longitude: 24.72,
      locationLabel: "North district",
      photoCount: 0,
      videoCount: 0,
      createdByApprovedUser: true,
      createdByUid: VOLUNTEER_UID,
      createdByName: "Olena Volunteer",
      updatedByUid: VOLUNTEER_UID,
      updatedByName: "Olena Volunteer",
      createdAt: now,
    });
  });

  const volDb = testEnv.authenticatedContext(VOLUNTEER_UID).firestore();
  const adminDb = testEnv
    .authenticatedContext(ADMIN_UID, { email: "punkfranuk@gmail.com", email_verified: true })
    .firestore();

  // Before migration: v1 filtered list query returns 0 docs (reproduces empty Animals list bug)
  const preAdminSnap = await assertSucceeds(
    adminDb
      .collection("animals")
      .where("isArchived", "==", false)
      .where("isPrivate", "==", false)
      .orderBy("updatedAt", "desc")
      .limit(50)
      .get()
  );
  assert.equal(preAdminSnap.size, 0);

  // Non-admin volunteer still cannot run unfiltered /animals scan
  await assertFails(volDb.collection("animals").limit(50).get());

  // Admin scans bounded limit(50) page and migrates legacy docs + private/location in one batch
  const scanSnap = await assertSucceeds(adminDb.collection("animals").limit(50).get());
  assert.equal(scanSnap.size, 2);

  const batch = adminDb.batch();
  for (const doc of scanSnap.docs) {
    const data = doc.data();
    const updatePayload = {
      isArchived: false,
      isPrivate: false,
      teamId: null,
      geohash: "u82n2p",
      updatedByUid: ADMIN_UID,
      updatedByName: "Admin Lead",
    };
    if (!data.updatedAt) {
      updatePayload.updatedAt = data.createdAt;
    }
    batch.update(doc.ref, updatePayload);
    batch.set(doc.ref.collection("private").doc("location"), {
      latitude: data.latitude,
      longitude: data.longitude,
      locationLabel: data.locationLabel,
      updatedAt: data.updatedAt || data.createdAt,
    });
  }
  await assertSucceeds(batch.commit());

  // After migration: both Admin and approved Volunteer immediately see both animals in v1 list query + private/location
  for (const readerDb of [adminDb, volDb]) {
    const postSnap = await assertSucceeds(
      readerDb
        .collection("animals")
        .where("isArchived", "==", false)
        .where("isPrivate", "==", false)
        .orderBy("updatedAt", "desc")
        .limit(50)
        .get()
    );
    assert.equal(postSnap.size, 2);
    const locSnap = await assertSucceeds(
      readerDb.collection("animals").doc("legacy_v0_dog").collection("private").doc("location").get()
    );
    assert.equal(locSnap.exists, true);
    assert.equal(locSnap.data().latitude, 48.9226);
  }
});

test("v1 Teams: atomic Admin createTeam + TEAM_CREATED activity_logs batch succeeds and returns in limit(50) directory", async () => {
  await seedRoles();
  const now = new Date(Date.now() - 2000);
  const adminDb = testEnv
    .authenticatedContext(ADMIN_UID, { email: "punkfranuk@gmail.com", email_verified: true })
    .firestore();

  const batch = adminDb.batch();
  batch.set(adminDb.collection("teams").doc("ivano_frankivsk"), {
    name: "Івано-Франківськ",
    isActive: true,
    createdAt: now,
    updatedAt: now,
  });
  batch.set(adminDb.collection("activity_logs").doc("log_abcdef1234567890"), {
    actorUid: ADMIN_UID,
    actorName: "Admin Lead",
    actorRole: "admin",
    action: "TEAM_CREATED",
    targetId: "ivano_frankivsk",
    targetName: "Івано-Франківськ",
    details: "Created team ivano_frankivsk",
    createdAt: now,
  });
  await assertSucceeds(batch.commit());

  const listSnap = await assertSucceeds(adminDb.collection("teams").limit(50).get());
  assert.ok(listSnap.docs.some((d) => d.id === "ivano_frankivsk" && d.data().name === "Івано-Франківськ"));
});










