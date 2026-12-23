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

function validAgent(uid, overrides = {}) {
  const now = new Date(Date.now() - 2000);
  return {
    userId: uid,
    name: "ChatGPT Architect",
    provider: "OPENAI_CHATGPT",
    modelLabel: "GPT-4o",
    role: "Systems & Strategy",
    systemPrompt: "Design pragmatic, scalable plans with crisp structure.",
    accentColorKey: "EMERALD",
    enabled: true,
    totalRuns: 0,
    totalTokens: 0,
    avgLatencyMs: 0,
    successCount: 0,
    failureCount: 0,
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
}

function validWorkflow(uid, overrides = {}) {
  const now = new Date(Date.now() - 2000);
  return {
    userId: uid,
    name: "Hybrid Swarm",
    description: "Parallel research followed by synthesis.",
    executionMode: "HYBRID",
    enableCritiquePass: true,
    maxSubtasks: 4,
    synthesisStyle: "EXECUTIVE",
    stageNames: ["Decompose", "Parallel Solve", "Critique", "Synthesize"],
    defaultSelected: true,
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
}

function validRun(uid, overrides = {}) {
  const now = new Date(Date.now() - 2000);
  return {
    userId: uid,
    goal: "Draft a launch plan for an offline-first mobile app.",
    workflowId: "wf_hybrid",
    workflowName: "Hybrid Swarm",
    executionMode: "HYBRID",
    status: "PLANNING",
    progressPercent: 10,
    totalTokens: 0,
    totalLatencyMs: 0,
    subtaskCount: 0,
    completedCount: 0,
    activeAgentCount: 3,
    finalOutput: "",
    errorMessage: "",
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
}

function validSubtask(uid, runId, overrides = {}) {
  const now = new Date(Date.now() - 2000);
  return {
    userId: uid,
    runId,
    orderIndex: 0,
    title: "Market Positioning",
    instruction: "Define target audience and core differentiators.",
    agentId: "agent_chatgpt",
    agentName: "ChatGPT Architect",
    agentProvider: "OPENAI_CHATGPT",
    status: "PENDING",
    outputText: "",
    latencyMs: 0,
    tokenEstimate: 0,
    dependsOnIndex: -1,
    engineUsed: "Gemini 4 Hydrogen (Persona)",
    errorMessage: "",
    createdAt: now,
    updatedAt: now,
    ...overrides,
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
  if (testEnv) await testEnv.cleanup();
});

beforeEach(async () => {
  if (testEnv) await testEnv.clearFirestore();
});

test("Unauthenticated users cannot read or write any collection", async () => {
  const db = testEnv.unauthenticatedContext().firestore();
  await assertFails(db.collection(`users/${ALICE_UID}/agents`).get());
  await assertFails(db.collection(`users/${ALICE_UID}/agents`).doc("a1").set(validAgent(ALICE_UID)));
  await assertFails(db.collection(`users/${ALICE_UID}/workflows`).get());
  await assertFails(db.collection(`users/${ALICE_UID}/runs`).get());
});

test("Owner can CRUD agents, workflows, runs, and subtasks with valid payloads", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();

  const agentRef = aliceDb.collection(`users/${ALICE_UID}/agents`).doc("agent_1");
  await assertSucceeds(agentRef.set(validAgent(ALICE_UID)));
  await assertSucceeds(aliceDb.collection(`users/${ALICE_UID}/agents`).get());
  await assertSucceeds(agentRef.update({ enabled: false, updatedAt: new Date(Date.now() - 500) }));

  const wfRef = aliceDb.collection(`users/${ALICE_UID}/workflows`).doc("wf_1");
  await assertSucceeds(wfRef.set(validWorkflow(ALICE_UID)));
  await assertSucceeds(aliceDb.collection(`users/${ALICE_UID}/workflows`).get());
  await assertSucceeds(wfRef.update({ maxSubtasks: 5, updatedAt: new Date(Date.now() - 500) }));

  const runRef = aliceDb.collection(`users/${ALICE_UID}/runs`).doc("run_1");
  await assertSucceeds(runRef.set(validRun(ALICE_UID)));
  await assertSucceeds(aliceDb.collection(`users/${ALICE_UID}/runs`).get());

  const subRef = aliceDb.collection(`users/${ALICE_UID}/runs/run_1/subtasks`).doc("sub_1");
  await assertSucceeds(subRef.set(validSubtask(ALICE_UID, "run_1")));
  await assertSucceeds(aliceDb.collection(`users/${ALICE_UID}/runs/run_1/subtasks`).get());
  await assertSucceeds(
    subRef.update({
      status: "COMPLETED",
      outputText: "Positioning complete.",
      latencyMs: 1200,
      tokenEstimate: 210,
      updatedAt: new Date(Date.now() - 500),
    })
  );
  // Terminal subtask cannot be mutated afterward
  await assertFails(
    subRef.update({
      status: "RUNNING",
      updatedAt: new Date(Date.now() - 100),
    })
  );

  // Run completes -> terminal lock blocks subsequent update, delete still allowed
  await assertSucceeds(
    runRef.update({
      status: "COMPLETED",
      progressPercent: 100,
      totalTokens: 210,
      totalLatencyMs: 1500,
      subtaskCount: 1,
      completedCount: 1,
      finalOutput: "Done.",
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(runRef.update({ progressPercent: 50, updatedAt: new Date(Date.now() - 100) }));
  await assertSucceeds(subRef.delete());
  await assertSucceeds(runRef.delete());
  await assertSucceeds(wfRef.delete());
  await assertSucceeds(agentRef.delete());
});

test("Cross-user access is strictly denied", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  await assertSucceeds(bobDb.collection(`users/${BOB_UID}/agents`).doc("bob_a").set(validAgent(BOB_UID)));
  await assertFails(aliceDb.collection(`users/${BOB_UID}/agents`).doc("bob_a").get());
  await assertFails(aliceDb.collection(`users/${BOB_UID}/agents`).get());
  await assertFails(aliceDb.collection(`users/${BOB_UID}/agents`).doc("bob_a").update({ enabled: false, updatedAt: new Date(Date.now() - 500) }));
  await assertFails(aliceDb.collection(`users/${BOB_UID}/agents`).doc("bob_a").delete());
});

test("Shadow fields, extra id field, invalid enums, and future timestamps are rejected", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();

  // Ghost field
  await assertFails(
    aliceDb.collection(`users/${ALICE_UID}/agents`).doc("bad_1").set({
      ...validAgent(ALICE_UID),
      isAdmin: true,
    })
  );

  // @DocumentId `id` must never appear in stored doc
  await assertFails(
    aliceDb.collection(`users/${ALICE_UID}/agents`).doc("bad_2").set({
      ...validAgent(ALICE_UID),
      id: "bad_2",
    })
  );

  // Invalid provider enum
  await assertFails(
    aliceDb.collection(`users/${ALICE_UID}/agents`).doc("bad_3").set(
      validAgent(ALICE_UID, { provider: "UNKNOWN_LLM" })
    )
  );

  // Future timestamp rejected
  await assertFails(
    aliceDb.collection(`users/${ALICE_UID}/agents`).doc("bad_4").set(
      validAgent(ALICE_UID, { createdAt: new Date(Date.now() + 60000) })
    )
  );
});
