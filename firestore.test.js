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
    locationLabel: "Kyiv Central Park",
    photoCount: 3,
    videoCount: 1,
    createdByUid: uid,
    createdByName: "Olena Volunteer",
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
      preferredLanguage: "en",
      createdAt: now,
      updatedAt: now,
    });
    await db.collection("users").doc(VOLUNTEER_UID).set({
      uid: VOLUNTEER_UID,
      displayName: "Olena Volunteer",
      email: "olena@example.com",
      role: "volunteer",
      preferredLanguage: "uk",
      createdAt: now,
      updatedAt: now,
    });
    await db.collection("users").doc(VIEWER_UID).set({
      uid: VIEWER_UID,
      displayName: "Viewer Guest",
      email: "viewer@example.com",
      role: "viewer",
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

  // Regular user can register as volunteer
  await assertSucceeds(
    newDb.collection("users").doc(OTHER_UID).set({
      uid: OTHER_UID,
      displayName: "New Volunteer",
      email: "new@example.com",
      role: "volunteer",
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

  // Scoped query succeeds; unfiltered query rejected
  await assertSucceeds(
    viewerDb.collection("animals").where("registryScope", "==", "public_rescue").get()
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

  // Atomic cascade delete removing media + animal + audit log in one commit
  const deleteBatch = volDb.batch();
  deleteBatch.delete(mediaRef);
  deleteBatch.delete(animalRef);
  deleteBatch.set(volDb.collection("activity_logs").doc("batch_log_del"), {
    actorUid: VOLUNTEER_UID,
    actorName: "Olena Volunteer",
    actorRole: "volunteer",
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
      viewerDb.collection("animals").where("registryScope", "==", "public_rescue").get()
    );
  })());

  await Promise.all([...writerJobs, ...viewerJobs]);
  const elapsedMs = Date.now() - startedAt;

  // Verify exact post-load consistency: 36 animals, 144 media docs, 36 activity logs
  const adminDb = testEnv
    .authenticatedContext(writers[0].uid, { email: writers[0].email, email_verified: true })
    .firestore();
  const allAnimalsSnap = await assertSucceeds(
    adminDb.collection("animals").where("registryScope", "==", "public_rescue").get()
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

  // Creator (Volunteer 1) cascade-deletes BOTH own media AND collaborator's media + animal cleanly
  const deleteBatch = volDb.batch();
  deleteBatch.delete(animalRef.collection("media").doc("m_creator"));
  deleteBatch.delete(animalRef.collection("media").doc("m_collab"));
  deleteBatch.delete(animalRef);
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

  // Creator volunteer CAN delete their own animal
  await assertSucceeds(vol1Db.collection("animals").doc("vol1_active").delete());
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

  // Viewer CAN read scoped animals, scoped media, and own user profile
  await assertSucceeds(
    viewerDb.collection("animals").where("registryScope", "==", "public_rescue").get()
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

  // Other volunteer CANNOT delete vol1's media on vol1's animal
  await assertFails(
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




