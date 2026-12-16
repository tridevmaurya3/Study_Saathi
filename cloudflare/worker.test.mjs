import assert from "node:assert/strict";
import { generateKeyPairSync, sign } from "node:crypto";
import test from "node:test";
import worker from "./worker.mjs";

const project = "study-saathi-cloud";
const { privateKey, publicKey } = generateKeyPairSync("rsa", { modulusLength: 2048 });
const trustedKey = { ...publicKey.export({ format: "jwk" }), kid: "test-key" };
const now = Math.floor(Date.now() / 1000);
const claims = {
  aud: project, iss: `https://securetoken.google.com/${project}`,
  sub: "test-student", iat: now, auth_time: now, exp: now + 600,
};

function token(overrides = {}, key = privateKey) {
  const encode = (value) => Buffer.from(JSON.stringify(value)).toString("base64url");
  const signed = `${encode({ alg: "RS256", kid: trustedKey.kid })}.${encode({ ...claims, ...overrides })}`;
  return `${signed}.${sign("sha256", Buffer.from(signed), key).toString("base64url")}`;
}

function ask(idToken, ai, prompt = "हिंदी में बताओ कि ब्लैक होल क्या है।") {
  return worker.fetch(new Request("https://example.workers.dev/ask", {
    method: "POST",
    headers: idToken ? { Authorization: `Bearer ${idToken}` } : {},
    body: JSON.stringify({ prompt }),
  }), { FIREBASE_PROJECT_ID: project, AI: { run: ai } });
}

globalThis.fetch = async (url) => {
  assert.match(url, /^https:\/\/www\.googleapis\.com\//);
  return Response.json({ keys: [trustedKey] }, { headers: { "cache-control": "max-age=60" } });
};

test("forwards a Hindi question and returns Hindi output", async () => {
  const answer = "ब्लैक होल बहुत अधिक गुरुत्वाकर्षण वाला क्षेत्र है।";
  const response = await ask(token(), async (model, options) => {
    assert.match(model, /llama-3\.1-8b/);
    assert.match(options.messages[0].content, /Hindi/);
    assert.match(options.messages[1].content, /ब्लैक होल/);
    return { response: answer };
  });
  assert.equal(response.status, 200);
  assert.equal((await response.json()).answer, answer);
});

test("Cloudflare quota exhaustion returns HTTP 429 and quota code", async () => {
  const response = await ask(token(), async () => {
    throw new Error("3036: daily free allocation exhausted");
  });
  assert.equal(response.status, 429);
  assert.deepEqual(await response.json(), { error: "quota" });
});

test("missing, expired, wrong-project and forged tokens never call Workers AI", async () => {
  const otherKey = generateKeyPairSync("rsa", { modulusLength: 2048 }).privateKey;
  for (const value of [null, token({ exp: now - 1 }), token({ aud: "other" }), token({}, otherKey)]) {
    assert.equal((await ask(value, () => assert.fail("AI called"))).status, 401);
  }
});

test("empty model output and transient provider errors are distinguishable", async () => {
  assert.equal((await ask(token(), async () => ({ response: " " }))).status, 502);
  assert.equal((await ask(token(), async () => { throw new Error("backend unavailable"); })).status, 503);
});

test("oversized prompts never reach the model", async () => {
  assert.equal((await ask(token(), () => assert.fail("AI called"), "x".repeat(24001))).status, 400);
});

test("bounded Hindi/Sanskrit history and chapter evidence use exactly one model call", async () => {
  const context = "Student: गुरुः किम्?\nTutor: गुरुः शिक्षकः।\n".repeat(70).slice(0, 3600);
  const reference = ("[[VERIFIED_BOOK_PAGE page=12]]\nगुरुः शिष्यम् पाठयति।\n[[END_VERIFIED_BOOK_PAGE]]\n")
    .repeat(100).slice(0, 11000);
  const prompt = "Previous conversation:\n" + context + "\nApproved reference:\n" + reference +
    "\nCurrent question: इसके उदाहरण बताओ और पृष्ठ संख्या लिखो।";
  let calls = 0;
  const response = await ask(token(), async (_model, options) => {
    calls++;
    assert.equal(options.messages[1].content, prompt);
    assert.equal(options.max_tokens, 1000);
    return { response: "गुरुः शिष्यम् पाठयति। पृष्ठ १२" };
  }, prompt);
  assert.equal(response.status, 200);
  assert.equal(calls, 1);
});
