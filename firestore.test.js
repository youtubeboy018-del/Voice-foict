const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_owge_1";
const BOB_UID = "bob_owge_2";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: { rules, host: emulatorHost, port: emulatorPort },
  });
});

after(async () => {
  if (testEnv) await testEnv.cleanup();
});

beforeEach(async () => {
  if (testEnv) await testEnv.clearFirestore();
});

function sampleProject(uid, now) {
  return {
    userId: uid,
    name: "Dhaka Drift City",
    description: "Open world racing city",
    skyPhase: "AFTERNOON",
    autoCycle: false,
    cycleSpeed: 1.0,
    renderQuality: "HIGH",
    chunkLoadRadius: 2,
    showColliders: false,
    showCullingMap: true,
    objectCount: 16,
    missionCount: 1,
    createdAt: now,
    updatedAt: now,
  };
}

function sampleCar(uid, projectId, now) {
  return {
    userId: uid,
    projectId,
    name: "Apex GT Coupe",
    category: "VEHICLE",
    meshPreset: "car_sports",
    posX: 4.5,
    posY: 0.0,
    posZ: 4.0,
    rotY: 0.0,
    scale: 1.0,
    colorHex: "#00E5FF",
    colliderEnabled: true,
    colliderW: 2.1,
    colliderH: 1.3,
    colliderD: 4.2,
    vehicleConfirmed: true,
    aiRigReady: false,
    aiCarReady: false,
    createdAt: now,
    updatedAt: now,
  };
}

test("Unauthenticated users cannot read or write FAYSAL OWGE projects", async () => {
  const unauth = testEnv.unauthenticatedContext().firestore();
  const now = new Date(Date.now() - 1000);
  await assertFails(unauth.collection(`users/${ALICE_UID}/projects`).get());
  await assertFails(unauth.doc(`users/${ALICE_UID}/projects/proj_1`).set(sampleProject(ALICE_UID, now)));
});

test("Owner can create, list, update settings, and add objects/missions", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = new Date(Date.now() - 5000);

  await assertSucceeds(alice.doc(`users/${ALICE_UID}/projects/proj_1`).set(sampleProject(ALICE_UID, now)));
  await assertSucceeds(alice.collection(`users/${ALICE_UID}/projects`).get());

  // Partial update matching EngineRepository.updateProjectSettings
  await assertSucceeds(
    alice.doc(`users/${ALICE_UID}/projects/proj_1`).update({
      skyPhase: "NIGHT",
      showColliders: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Add scene object (NO @DocumentId id field)
  await assertSucceeds(
    alice.doc(`users/${ALICE_UID}/projects/proj_1/objects/obj_1`).set(sampleCar(ALICE_UID, "proj_1", now))
  );
  await assertSucceeds(alice.collection(`users/${ALICE_UID}/projects/proj_1/objects`).get());

  // Apply AI vehicle profile update
  await assertSucceeds(
    alice.doc(`users/${ALICE_UID}/projects/proj_1/objects/obj_1`).update({
      aiCarReady: true,
      aiVehicleConfig: {
        flX: -0.92,
        flZ: 1.32,
        frX: 0.92,
        frZ: 1.32,
        rlX: -0.92,
        rlZ: -1.28,
        rrX: 0.92,
        rrZ: -1.28,
        wheelRadius: 0.38,
        wheelWidth: 0.28,
        wheelY: 0.38,
        suspensionHeight: 0.24,
        steeringMaxDeg: 32,
        maxSpeed: 28,
        acceleration: 18,
        grip: 0.88,
        driveType: "AWD",
        bodySummary: "4-wheel AWD tuned",
        verifiedByAi: true,
      },
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Add mission preset
  await assertSucceeds(
    alice.doc(`users/${ALICE_UID}/projects/proj_1/missions/mis_1`).set({
      userId: ALICE_UID,
      projectId: "proj_1",
      title: "Downtown Drift Race",
      presetType: "RACE",
      startX: 0.0,
      startZ: 12.0,
      startMessage: "GO!",
      finishMessage: "WIN!",
      waypoints: [{ x: 0.0, z: 26.0, message: "CP1", radius: 4.5 }],
      rewardPoints: 1500,
      timeLimitSec: 90,
      autoTrigger: true,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(alice.collection(`users/${ALICE_UID}/projects/proj_1/missions`).get());

  // Update custom mobile control icons & SMR custom phone apps
  await assertSucceeds(
    alice.doc(`users/${ALICE_UID}/projects/proj_1`).update({
      customControlIcons: {
        JOYSTICK: "/data/user/0/app/files/custom_controls/joy.png",
        JUMP: "/data/user/0/app/files/custom_controls/jump.png",
        PHONE: "/data/user/0/app/files/custom_controls/phone.png",
      },
      customPhoneApps: [
        { id: "app_1", title: "Radio", message: "City Beats FM", colorHex: "#00E5FF" },
      ],
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Add WATER volume & test unlimited scaling bounds (tiny 0.005x and giant 5000x)
  await assertSucceeds(
    alice.doc(`users/${ALICE_UID}/projects/proj_1/objects/obj_water`).set({
      userId: ALICE_UID,
      projectId: "proj_1",
      name: "Crystal Lagoon",
      category: "WATER",
      meshPreset: "water_plane",
      posX: -12.0,
      posY: 0.0,
      posZ: 18.0,
      rotY: 0.0,
      scale: 0.005,
      colorHex: "#0EA5E9",
      colliderEnabled: false,
      colliderW: 14.0,
      colliderH: 0.6,
      colliderD: 14.0,
      vehicleConfirmed: false,
      waterVolume: true,
      aiRigReady: false,
      aiCarReady: false,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    alice.doc(`users/${ALICE_UID}/projects/proj_1/objects/obj_water`).update({
      scale: 5000.0,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Cross-user access and invalid/poisoned payloads are rejected", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bob = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 5000);

  await assertSucceeds(alice.doc(`users/${ALICE_UID}/projects/proj_1`).set(sampleProject(ALICE_UID, now)));

  // Bob cannot read, update, or delete Alice's project
  await assertFails(bob.doc(`users/${ALICE_UID}/projects/proj_1`).get());
  await assertFails(bob.collection(`users/${ALICE_UID}/projects`).get());
  await assertFails(
    bob.doc(`users/${ALICE_UID}/projects/proj_1`).update({
      name: "Hijacked",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject ghost field / @DocumentId id field
  const withId = { ...sampleProject(ALICE_UID, now), id: "proj_2" };
  await assertFails(alice.doc(`users/${ALICE_UID}/projects/proj_2`).set(withId));

  // Reject future tampered timestamp
  const future = sampleProject(ALICE_UID, new Date(Date.now() + 60000));
  await assertFails(alice.doc(`users/${ALICE_UID}/projects/proj_3`).set(future));

  // Reject immutable createdAt mutation
  await assertFails(
    alice.doc(`users/${ALICE_UID}/projects/proj_1`).update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject non-positive scale
  await assertFails(
    alice.doc(`users/${ALICE_UID}/projects/proj_1/objects/bad_scale`).set({
      ...sampleCar(ALICE_UID, "proj_1", now),
      scale: 0.0,
    })
  );

  // Reject > 8 custom phone apps
  const tooManyApps = Array.from({ length: 9 }, (_, i) => ({
    id: `app_${i}`,
    title: `App ${i}`,
    message: "msg",
    colorHex: "#00E5FF",
  }));
  await assertFails(
    alice.doc(`users/${ALICE_UID}/projects/proj_1`).update({
      customPhoneApps: tooManyApps,
      updatedAt: new Date(Date.now() - 500),
    })
  );
});
