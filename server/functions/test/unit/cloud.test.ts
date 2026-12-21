// المنصات السحابية: التشفير، وتوقيع Tuya، وتحويل ردود SmartThings وTuya إلى أجهزة التطبيق.
import { test } from "node:test";
import assert from "node:assert/strict";
import { createHash, createHmac, randomBytes } from "node:crypto";
import { CloudAuthError, Fetch, SmartThings, Tuya, tuyaSign, tuyaStringToSign } from "../../src/cloud";
import { open, platformsFrom, seal, tokenKeyFrom } from "../../src/cloudService";

/** fetch وهمي: يسجّل الطلبات ويرد حسب المسار. */
function fake(routes: Record<string, unknown>, status = 200) {
  const calls: { url: string; init?: RequestInit }[] = [];
  const fetcher: Fetch = async (url, init) => {
    calls.push({ url, init });
    const path = new URL(url).pathname;
    const body = routes[path] ?? routes[`${init?.method ?? "GET"} ${path}`] ?? {};
    return new Response(JSON.stringify(body), { status, headers: { "Content-Type": "application/json" } });
  };
  return { fetcher, calls };
}

const tokens = { access: "acc", refresh: "ref", expiresAt: Date.now() + 3600_000, extra: { uid: "tu1" } };

test("tokens are sealed per user and platform", () => {
  const key = randomBytes(32);
  const sealed = seal(key, "u1:tuya", tokens);
  assert.ok(!sealed.includes("acc"));
  assert.deepEqual(open(key, "u1:tuya", sealed), tokens);
  // نقل المستند لمستخدم آخر يفشل فك التشفير
  assert.throws(() => open(key, "u2:tuya", sealed));
  assert.equal(tokenKeyFrom({ tokenKey: randomBytes(16).toString("base64") }), null);
  assert.equal(tokenKeyFrom({}), null);
});

test("only fully configured platforms are enabled", () => {
  assert.deepEqual(Object.keys(platformsFrom({}, "https://cb")), []);
  const both = platformsFrom({
    smartthings: { clientId: "c", clientSecret: "s" },
    tuya: { clientId: "c", clientSecret: "s", host: "https://openapi.tuyaeu.com/", authUrl: "https://auth.example/oauth?client_id=c" },
  }, "https://cb");
  assert.deepEqual(Object.keys(both).sort(), ["smartthings", "tuya"]);
  assert.deepEqual(Object.keys(platformsFrom({ tuya: { clientId: "c", clientSecret: "s", host: "", authUrl: "" } }, "x")), []);
});

test("tuya signature follows the documented string to sign", () => {
  const sts = tuyaStringToSign("GET", "/v1.0/token?grant_type=2&code=abc", "");
  const empty = createHash("sha256").update("").digest("hex");
  // الاستعلام مرتب أبجديًا، وسطر الرؤوس فارغ
  assert.equal(sts, `GET\n${empty}\n\n/v1.0/token?code=abc&grant_type=2`);
  const expected = createHmac("sha256", "secret").update("cidtok1700n1" + sts).digest("hex").toUpperCase();
  assert.equal(tuyaSign("secret", "cid", "tok", "1700", "n1", sts), expected);
});

test("smartthings: authorize URL, token exchange and devices", async () => {
  const { fetcher, calls } = fake({
    "/oauth/token": { access_token: "a1", refresh_token: "r1", expires_in: 86400 },
    "/v1/devices": {
      items: [
        { deviceId: "d1", label: "Lamp", components: [{ id: "main", capabilities: [{ id: "switch" }], categories: [{ name: "Light" }] }] },
        { deviceId: "d2", name: "Door", components: [{ id: "main", capabilities: [{ id: "contactSensor" }], categories: [{ name: "ContactSensor" }] }] },
      ],
    },
    "/v1/devices/d1/status": { components: { main: { switch: { switch: { value: "on" } } } } },
    "/v1/scenes": { items: [{ sceneId: "s1", sceneName: "Movie" }] },
  });
  const st = new SmartThings("cid", "csec", "https://cb", fetcher);
  const url = new URL(st.authorizeUrl("state123"));
  assert.equal(url.searchParams.get("state"), "state123");
  assert.equal(url.searchParams.get("redirect_uri"), "https://cb");
  const t = await st.exchange("code1");
  assert.equal(t.access, "a1");
  assert.match(String((calls[0].init?.headers as Record<string, string>).Authorization), /^Basic /);
  assert.deepEqual(await st.devices(t), [
    { id: "d1", name: "Lamp", kind: "LIGHT", on: true },
    { id: "d2", name: "Door", kind: "SENSOR", on: null },
  ]);
  assert.deepEqual(await st.scenes(t), [{ id: "s1", name: "Movie" }]);
  await st.command(t, "d1", "power", "off");
  const body = JSON.parse(String(calls.at(-1)?.init?.body));
  assert.deepEqual(body.commands[0], { component: "main", capability: "switch", command: "off" });
});

test("tuya: devices, power uses the device's switch code, scenes carry the home", async () => {
  const { fetcher, calls } = fake({
    "/v1.0/users/tu1/devices": { success: true, result: [{ id: "t1", name: "Plug", category: "cz", status: [{ code: "switch_1", value: false }] }] },
    "/v1.0/devices/t1": { success: true, result: { status: [{ code: "countdown_1" }, { code: "switch_1" }] } },
    "/v1.0/devices/t1/commands": { success: true, result: true },
    "/v1.0/users/tu1/homes": { success: true, result: [{ home_id: 7 }] },
    "/v1.0/homes/7/scenes": { success: true, result: [{ scene_id: "sc", name: "Night" }] },
  });
  const tuya = new Tuya("cid", "sec", "https://openapi.tuyaeu.com", "https://auth.example/oauth", "https://cb", fetcher, () => 1700);
  assert.deepEqual(await tuya.devices(tokens), [{ id: "t1", name: "Plug", kind: "PLUG", on: false }]);
  await tuya.command(tokens, "t1", "power", "on");
  assert.deepEqual(JSON.parse(String(calls.at(-1)?.init?.body)), { commands: [{ code: "switch_1", value: true }] });
  const h = calls.at(-1)?.init?.headers as Record<string, string>;
  assert.equal(h.access_token, "acc");
  assert.equal(h.sign_method, "HMAC-SHA256");
  assert.deepEqual(await tuya.scenes(tokens), [{ id: "7:sc", name: "Night" }]);
  assert.equal(new URL(tuya.authorizeUrl("st")).searchParams.get("redirect_uri"), "https://cb");
});

test("tuya: expired token codes become auth errors", async () => {
  const { fetcher } = fake({ "/v1.0/users/tu1/devices": { success: false, code: 1010 } });
  const tuya = new Tuya("cid", "sec", "https://h", "https://a", "https://cb", fetcher);
  await assert.rejects(tuya.devices(tokens), CloudAuthError);
});
