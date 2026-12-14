const model = "@cf/meta/llama-3.1-8b-instruct-fp8-fast";
const keyUrl = "https://www.googleapis.com/service_accounts/v1/jwk/securetoken@system.gserviceaccount.com";
let cachedKeys = [];
let keysExpireAt = 0;

function decode(segment) {
  const base64 = segment.replaceAll("-", "+").replaceAll("_", "/");
  return Uint8Array.from(atob(base64), (character) => character.charCodeAt(0));
}

async function verify(token, project) {
  const parts = token.split(".");
  if (parts.length !== 3 || token.length > 8192) return false;
  let header;
  let claims;
  try {
    header = JSON.parse(new TextDecoder().decode(decode(parts[0])));
    claims = JSON.parse(new TextDecoder().decode(decode(parts[1])));
  } catch {
    return false;
  }
  const now = Math.floor(Date.now() / 1000);
  if (header?.alg !== "RS256" || typeof header.kid !== "string" ||
      claims?.aud !== project || claims.iss !== `https://securetoken.google.com/${project}` ||
      typeof claims.sub !== "string" || !claims.sub || claims.sub.length > 128 ||
      !Number.isInteger(claims.exp) || claims.exp <= now ||
      !Number.isInteger(claims.iat) || claims.iat > now ||
      !Number.isInteger(claims.auth_time) || claims.auth_time > now) return false;

  if (Date.now() >= keysExpireAt) {
    const response = await fetch(keyUrl);
    if (!response.ok) throw new Error("Firebase signing keys unavailable");
    cachedKeys = (await response.json()).keys;
    const ttl = Number(response.headers.get("cache-control")?.match(/max-age=(\d+)/)?.[1] ?? 0);
    keysExpireAt = Date.now() + ttl * 1000;
  }
  const jwk = cachedKeys.find((key) => key.kid === header.kid && key.kty === "RSA");
  if (!jwk) return false;
  const key = await crypto.subtle.importKey("jwk", jwk,
    { name: "RSASSA-PKCS1-v1_5", hash: "SHA-256" }, false, ["verify"]);
  try {
    return await crypto.subtle.verify("RSASSA-PKCS1-v1_5", key, decode(parts[2]),
      new TextEncoder().encode(`${parts[0]}.${parts[1]}`));
  } catch {
    return false;
  }
}

export default {
  async fetch(request, env) {
    if (new URL(request.url).pathname !== "/ask") return new Response(null, { status: 404 });
    if (request.method !== "POST") return new Response(null, { status: 405, headers: { Allow: "POST" } });
    const authorization = request.headers.get("Authorization") ?? "";
    if (!authorization.startsWith("Bearer ")) return Response.json({ error: "sign_in" }, { status: 401 });

    try {
      if (!await verify(authorization.slice(7), env.FIREBASE_PROJECT_ID)) {
        return Response.json({ error: "sign_in" }, { status: 401 });
      }
      const body = await request.text();
      if (body.length > 32000) return Response.json({ error: "invalid_question" }, { status: 400 });
      let prompt;
      try {
        prompt = JSON.parse(body)?.prompt;
      } catch {
        return Response.json({ error: "invalid_question" }, { status: 400 });
      }
      if (typeof prompt !== "string" || !prompt.trim() || prompt.length > 24000) {
        return Response.json({ error: "invalid_question" }, { status: 400 });
      }
      const result = await env.AI.run(model, {
        messages: [
          { role: "system", content: "You are a school tutor. Explain accurately in the requested language; for Hindi, write in Devanagari. Follow the student's grade level. Never invent a textbook citation. If the reference lacks a fact, say so. Keep answers concise and age appropriate." },
          { role: "user", content: prompt },
        ],
        max_tokens: 1000,
        temperature: 0.2,
      });
      if (typeof result?.response !== "string" || !result.response.trim()) {
        return Response.json({ error: "empty_answer" }, { status: 502 });
      }
      return Response.json({ answer: result.response.trim(), model });
    } catch (error) {
      const detail = String(error?.message ?? "");
      if (Number(error?.status ?? error?.statusCode) === 429 ||
          /\b(?:3036|429)\b|quota|rate.limit|daily.*allocation/i.test(detail)) {
        return Response.json({ error: "quota" }, { status: 429 });
      }
      return Response.json({ error: "unavailable" }, { status: 503 });
    }
  },
};
