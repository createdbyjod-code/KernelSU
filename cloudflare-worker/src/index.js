/**
 * TycoOn SU — License Key Gate, Device Registry & Remote Revoke/Reboot Worker
 * Uses Cloudflare D1 + WebCrypto ECDSA P-256 response signing.
 *
 * Required secrets (set via `wrangler secret put` or Cloudflare API):
 *   - ADMIN_TOKEN              : Strong secret token for the /admin dashboard & admin API
 *   - SIGNING_PRIVATE_KEY_JWK  : ECDSA P-256 private key JSON (JWK format)
 *
 * Required D1 binding:
 *   - DB                       : Cloudflare D1 database initialized with schema.sql
 */

const JSON_HEADERS = {
  "content-type": "application/json; charset=utf-8",
  "cache-control": "no-store",
  "access-control-allow-origin": "*",
  "access-control-allow-headers": "content-type, authorization, x-admin-token",
  "access-control-allow-methods": "GET, POST, OPTIONS",
};

function json(data, status = 200) {
  return new Response(JSON.stringify(data), { status, headers: JSON_HEADERS });
}

function normKey(raw) {
  return String(raw || "").trim().toUpperCase();
}

function normHwid(raw) {
  return String(raw || "").trim().toUpperCase().slice(0, 64);
}

function randSegment(len = 4) {
  const chars = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
  const bytes = new Uint8Array(len);
  crypto.getRandomValues(bytes);
  let out = "";
  for (let i = 0; i < len; i++) out += chars[bytes[i] % chars.length];
  return out;
}

function generateKey() {
  return `TY-${randSegment(4)}-${randSegment(4)}-${randSegment(4)}`;
}

function timingSafeEqual(a, b) {
  const sa = String(a || "");
  const sb = String(b || "");
  if (sa.length !== sb.length || sa.length === 0) return false;
  let diff = 0;
  for (let i = 0; i < sa.length; i++) {
    diff |= sa.charCodeAt(i) ^ sb.charCodeAt(i);
  }
  return diff === 0;
}

function isAdmin(request, env) {
  const expected = env.ADMIN_TOKEN;
  if (!expected) return false;
  const auth = request.headers.get("authorization") || "";
  const bearer = auth.toLowerCase().startsWith("bearer ") ? auth.slice(7).trim() : "";
  const headerToken = request.headers.get("x-admin-token") || "";
  return timingSafeEqual(bearer, expected) || timingSafeEqual(headerToken, expected);
}

// Convert WebCrypto IEEE P1363 ECDSA P-256 signature (64 bytes r||s) to ASN.1 DER for Java SHA256withECDSA
function p1363ToDer(sigBytes) {
  const trimInt = (slice) => {
    let i = 0;
    while (i < slice.length - 1 && slice[i] === 0) i++;
    const trimmed = slice.slice(i);
    if (trimmed[0] & 0x80) {
      const out = new Uint8Array(trimmed.length + 1);
      out[0] = 0;
      out.set(trimmed, 1);
      return out;
    }
    return trimmed;
  };
  const r = trimInt(sigBytes.slice(0, 32));
  const s = trimInt(sigBytes.slice(32, 64));
  const seqLen = 2 + r.length + 2 + s.length;
  const der = new Uint8Array(2 + seqLen);
  let pos = 0;
  der[pos++] = 0x30;
  der[pos++] = seqLen;
  der[pos++] = 0x02;
  der[pos++] = r.length;
  der.set(r, pos);
  pos += r.length;
  der[pos++] = 0x02;
  der[pos++] = s.length;
  der.set(s, pos);
  return der;
}

function bytesToBase64(bytes) {
  let bin = "";
  for (let i = 0; i < bytes.length; i++) bin += String.fromCharCode(bytes[i]);
  return btoa(bin);
}

let cachedPrivateKey = null;
async function getSigningKey(env) {
  if (cachedPrivateKey) return cachedPrivateKey;
  if (!env.SIGNING_PRIVATE_KEY_JWK) return null;
  const jwk = JSON.parse(env.SIGNING_PRIVATE_KEY_JWK);
  cachedPrivateKey = await crypto.subtle.importKey(
    "jwk",
    jwk,
    { name: "ECDSA", namedCurve: "P-256" },
    false,
    ["sign"]
  );
  return cachedPrivateKey;
}

async function signPayload(env, payload) {
  const canonical = [
    payload.status,
    payload.hwid,
    payload.keyCode,
    payload.command,
    String(payload.expiresAt || 0),
    payload.nonce,
    String(payload.serverTime),
  ].join("|");

  const key = await getSigningKey(env);
  if (!key) {
    throw new Error("SIGNING_PRIVATE_KEY_JWK secret is not configured");
  }
  const encoded = new TextEncoder().encode(canonical);
  const rawSig = new Uint8Array(
    await crypto.subtle.sign({ name: "ECDSA", hash: "SHA-256" }, key, encoded)
  );
  const derSig = p1363ToDer(rawSig);
  return {
    ...payload,
    signature: bytesToBase64(derSig),
  };
}

async function logEvent(db, eventType, hwid, keyCode, detail = "") {
  try {
    await db
      .prepare("INSERT INTO events (ts, event_type, hwid, key_code, detail) VALUES (?, ?, ?, ?, ?)")
      .bind(Date.now(), eventType, hwid || "", keyCode || "", String(detail).slice(0, 240))
      .run();
  } catch (_) {}
}

async function handleActivate(request, env) {
  const body = await request.json().catch(() => null);
  if (!body) return json({ error: "Invalid JSON body" }, 400);

  const keyCode = normKey(body.keyCode);
  const hwid = normHwid(body.hwid);
  const nonce = String(body.nonce || "").slice(0, 128);
  if (!keyCode || !hwid || !nonce) {
    return json({ error: "Missing keyCode, hwid, or nonce" }, 400);
  }

  const now = Date.now();
  const ip = request.headers.get("cf-connecting-ip") || "";
  const model = String(body.model || "").slice(0, 100);
  const manufacturer = String(body.manufacturer || "").slice(0, 60);
  const androidVersion = String(body.androidVersion || "").slice(0, 32);
  const appVersion = String(body.appVersion || "").slice(0, 48);
  const ksuVersion = String(body.ksuVersion || "").slice(0, 32);

  const lic = await env.DB.prepare("SELECT * FROM licenses WHERE key_code = ?").bind(keyCode).first();
  if (!lic) {
    await logEvent(env.DB, "activate_fail", hwid, keyCode, "invalid_key");
    const signed = await signPayload(env, {
      status: "invalid",
      hwid,
      keyCode,
      command: "none",
      expiresAt: 0,
      nonce,
      serverTime: now,
      message: "Invalid license key",
    });
    return json(signed, 403);
  }

  if (lic.status === "revoked") {
    await logEvent(env.DB, "activate_fail", hwid, keyCode, "key_revoked");
    const signed = await signPayload(env, {
      status: "revoked",
      hwid,
      keyCode,
      command: "none",
      expiresAt: lic.expires_at || 0,
      nonce,
      serverTime: now,
      message: "This key has been revoked",
    });
    return json(signed, 403);
  }

  if (lic.expires_at && lic.expires_at > 0 && now > lic.expires_at) {
    await logEvent(env.DB, "activate_fail", hwid, keyCode, "key_expired");
    const signed = await signPayload(env, {
      status: "expired",
      hwid,
      keyCode,
      command: "none",
      expiresAt: lic.expires_at,
      nonce,
      serverTime: now,
      message: "This key has expired",
    });
    return json(signed, 403);
  }

  // Enforce strict 1 key <-> 1 HWID binding
  if (lic.hwid && lic.hwid !== hwid) {
    await logEvent(env.DB, "activate_fail", hwid, keyCode, `bound_to_${lic.hwid}`);
    const signed = await signPayload(env, {
      status: "bound_other",
      hwid,
      keyCode,
      command: "none",
      expiresAt: lic.expires_at || 0,
      nonce,
      serverTime: now,
      message: "This key is already bound to another device",
    });
    return json(signed, 403);
  }

  // Also ensure this HWID isn't already bound to a different revoked device entry
  const existingDev = await env.DB.prepare("SELECT * FROM devices WHERE hwid = ?").bind(hwid).first();
  if (existingDev && existingDev.status === "revoked" && existingDev.key_code === keyCode) {
    const signed = await signPayload(env, {
      status: "revoked",
      hwid,
      keyCode,
      command: "none",
      expiresAt: lic.expires_at || 0,
      nonce,
      serverTime: now,
      message: "This device has been revoked by admin",
    });
    return json(signed, 403);
  }

  // Bind key to HWID if unbound
  if (!lic.hwid) {
    const bindRes = await env.DB.prepare(
      "UPDATE licenses SET hwid = ?, activated_at = ? WHERE key_code = ? AND hwid IS NULL"
    )
      .bind(hwid, now, keyCode)
      .run();
    if (!bindRes.meta || bindRes.meta.changes === 0) {
      const checkAgain = await env.DB.prepare("SELECT hwid FROM licenses WHERE key_code = ?").bind(keyCode).first();
      if (!checkAgain || checkAgain.hwid !== hwid) {
        const signed = await signPayload(env, {
          status: "bound_other",
          hwid,
          keyCode,
          command: "none",
          expiresAt: lic.expires_at || 0,
          nonce,
          serverTime: now,
          message: "This key was just bound to another device",
        });
        return json(signed, 403);
      }
    }
  }

  // Upsert device record
  if (existingDev) {
    await env.DB.prepare(
      `UPDATE devices
       SET key_code = ?, model = ?, manufacturer = ?, android_version = ?, app_version = ?, ksu_version = ?, ip_hint = ?, last_seen = ?, status = 'active'
       WHERE hwid = ?`
    )
      .bind(keyCode, model, manufacturer, androidVersion, appVersion, ksuVersion, ip, now, hwid)
      .run();
  } else {
    await env.DB.prepare(
      `INSERT INTO devices (hwid, key_code, model, manufacturer, android_version, app_version, ksu_version, ip_hint, status, pending_command, first_seen, last_seen)
       VALUES (?, ?, ?, ?, ?, ?, ?, ?, 'active', 'none', ?, ?)`
    )
      .bind(hwid, keyCode, model, manufacturer, androidVersion, appVersion, ksuVersion, ip, now, now)
      .run();
  }

  await logEvent(env.DB, "activate_ok", hwid, keyCode, `${manufacturer} ${model}`.trim());

  const signed = await signPayload(env, {
    status: "active",
    hwid,
    keyCode,
    command: "none",
    expiresAt: lic.expires_at || 0,
    nonce,
    serverTime: now,
    message: "Activated successfully",
  });
  return json(signed);
}

async function handleHeartbeat(request, env) {
  const body = await request.json().catch(() => null);
  if (!body) return json({ error: "Invalid JSON body" }, 400);

  const keyCode = normKey(body.keyCode);
  const hwid = normHwid(body.hwid);
  const nonce = String(body.nonce || "").slice(0, 128);
  if (!keyCode || !hwid || !nonce) {
    return json({ error: "Missing keyCode, hwid, or nonce" }, 400);
  }

  const now = Date.now();
  const ip = request.headers.get("cf-connecting-ip") || "";
  const model = String(body.model || "").slice(0, 100);
  const manufacturer = String(body.manufacturer || "").slice(0, 60);
  const androidVersion = String(body.androidVersion || "").slice(0, 32);
  const appVersion = String(body.appVersion || "").slice(0, 48);
  const ksuVersion = String(body.ksuVersion || "").slice(0, 32);

  const lic = await env.DB.prepare("SELECT * FROM licenses WHERE key_code = ?").bind(keyCode).first();
  const dev = await env.DB.prepare("SELECT * FROM devices WHERE hwid = ?").bind(hwid).first();

  if (!lic || lic.hwid !== hwid) {
    const signed = await signPayload(env, {
      status: "revoked",
      hwid,
      keyCode,
      command: "none",
      expiresAt: 0,
      nonce,
      serverTime: now,
      message: "Key binding removed or invalid",
    });
    return json(signed, 403);
  }

  if (lic.expires_at && lic.expires_at > 0 && now > lic.expires_at) {
    const signed = await signPayload(env, {
      status: "expired",
      hwid,
      keyCode,
      command: "none",
      expiresAt: lic.expires_at,
      nonce,
      serverTime: now,
      message: "License key expired",
    });
    return json(signed, 403);
  }

  const isRevoked = lic.status === "revoked" || (dev && dev.status === "revoked");
  const command = dev && dev.pending_command && dev.pending_command !== "none" ? dev.pending_command : "none";

  await env.DB.prepare(
    `UPDATE devices
     SET model = ?, manufacturer = ?, android_version = ?, app_version = ?, ksu_version = ?, ip_hint = ?, last_seen = ?, pending_command = 'none'
     WHERE hwid = ?`
  )
    .bind(model, manufacturer, androidVersion, appVersion, ksuVersion, ip, now, hwid)
    .run();

  if (command !== "none") {
    await logEvent(env.DB, "cmd_delivered", hwid, keyCode, command);
  }

  const status = isRevoked ? "revoked" : "active";
  const signed = await signPayload(env, {
    status,
    hwid,
    keyCode,
    command,
    expiresAt: lic.expires_at || 0,
    nonce,
    serverTime: now,
    message: isRevoked ? "Revoked by admin" : "OK",
  });
  return json(signed, isRevoked ? 403 : 200);
}

async function handleAdminApi(request, env, path) {
  if (!isAdmin(request, env)) {
    return json({ error: "Unauthorized" }, 401);
  }
  const now = Date.now();

  if (path === "/api/admin/overview" && request.method === "GET") {
    const [devicesRes, keysRes, eventsRes] = await Promise.all([
      env.DB.prepare("SELECT * FROM devices ORDER BY last_seen DESC LIMIT 500").all(),
      env.DB.prepare("SELECT * FROM licenses ORDER BY created_at DESC LIMIT 500").all(),
      env.DB.prepare("SELECT * FROM events ORDER BY ts DESC LIMIT 100").all(),
    ]);
    return json({
      serverTime: now,
      devices: devicesRes.results || [],
      keys: keysRes.results || [],
      events: eventsRes.results || [],
    });
  }

  if (path === "/api/admin/keys/generate" && request.method === "POST") {
    const body = await request.json().catch(() => ({}));
    const rawCustom = String(body.customKey || "").trim().toUpperCase().replace(/[^A-Z0-9._-]/g, "");
    const label = String(body.label || "").trim().slice(0, 80);
    const days = Number(body.days) || 0;
    const expiresAt = days > 0 ? now + Math.floor(days * 86400 * 1000) : 0;

    if (rawCustom) {
      if (rawCustom.length < 3 || rawCustom.length > 48) {
        return json({ error: "Custom key must be 3–48 chars (A-Z, 0-9, -, _, .)" }, 400);
      }
      const exists = await env.DB.prepare("SELECT key_code FROM licenses WHERE key_code = ?").bind(rawCustom).first();
      if (exists) {
        return json({ error: `Key "${rawCustom}" already exists` }, 409);
      }
      await env.DB.prepare(
        "INSERT INTO licenses (key_code, label, hwid, status, expires_at, created_at) VALUES (?, ?, NULL, 'active', ?, ?)"
      )
        .bind(rawCustom, label, expiresAt, now)
        .run();
      await logEvent(env.DB, "keys_generated", "", rawCustom, `custom label=${label}`);
      return json({ created: [rawCustom], expiresAt });
    }

    const count = Math.max(1, Math.min(100, Number(body.count) || 1));
    const created = [];
    for (let i = 0; i < count; i++) {
      const k = generateKey();
      await env.DB.prepare(
        "INSERT INTO licenses (key_code, label, hwid, status, expires_at, created_at) VALUES (?, ?, NULL, 'active', ?, ?)"
      )
        .bind(k, label, expiresAt, now)
        .run();
      created.push(k);
    }
    await logEvent(env.DB, "keys_generated", "", created[0] || "", `count=${created.length} label=${label}`);
    return json({ created, expiresAt });
  }

  if (path === "/api/admin/device/revoke" && request.method === "POST") {
    const body = await request.json().catch(() => ({}));
    const hwid = normHwid(body.hwid);
    const action = body.status === "active" ? "active" : "revoked";
    if (!hwid) return json({ error: "Missing hwid" }, 400);

    const dev = await env.DB.prepare("SELECT * FROM devices WHERE hwid = ?").bind(hwid).first();
    await env.DB.prepare("UPDATE devices SET status = ? WHERE hwid = ?").bind(action, hwid).run();
    if (dev && dev.key_code) {
      await env.DB.prepare("UPDATE licenses SET status = ? WHERE key_code = ?").bind(action, dev.key_code).run();
    }
    await logEvent(env.DB, `device_${action}`, hwid, dev ? dev.key_code : "", action);
    return json({ ok: true, hwid, status: action });
  }

  if (path === "/api/admin/device/reboot" && request.method === "POST") {
    const body = await request.json().catch(() => ({}));
    const hwid = normHwid(body.hwid);
    const mode = body.mode === "soft_reboot" ? "soft_reboot" : "reboot";
    if (!hwid) return json({ error: "Missing hwid" }, 400);

    await env.DB.prepare("UPDATE devices SET pending_command = ? WHERE hwid = ?").bind(mode, hwid).run();
    await logEvent(env.DB, "cmd_queued", hwid, "", mode);
    return json({ ok: true, hwid, command: mode });
  }

  if (path === "/api/admin/key/reset" && request.method === "POST") {
    const body = await request.json().catch(() => ({}));
    const keyCode = normKey(body.keyCode);
    if (!keyCode) return json({ error: "Missing keyCode" }, 400);

    const lic = await env.DB.prepare("SELECT * FROM licenses WHERE key_code = ?").bind(keyCode).first();
    if (lic && lic.hwid) {
      await env.DB.prepare("DELETE FROM devices WHERE hwid = ?").bind(lic.hwid).run();
    }
    await env.DB.prepare("UPDATE licenses SET hwid = NULL, activated_at = NULL, status = 'active' WHERE key_code = ?")
      .bind(keyCode)
      .run();
    await logEvent(env.DB, "key_reset", lic ? lic.hwid || "" : "", keyCode, "hwid_unbound");
    return json({ ok: true, keyCode });
  }

  if (path === "/api/admin/key/delete" && request.method === "POST") {
    const body = await request.json().catch(() => ({}));
    const keyCode = normKey(body.keyCode);
    if (!keyCode) return json({ error: "Missing keyCode" }, 400);

    const lic = await env.DB.prepare("SELECT * FROM licenses WHERE key_code = ?").bind(keyCode).first();
    if (lic && lic.hwid) {
      await env.DB.prepare("DELETE FROM devices WHERE hwid = ?").bind(lic.hwid).run();
    }
    await env.DB.prepare("DELETE FROM licenses WHERE key_code = ?").bind(keyCode).run();
    await logEvent(env.DB, "key_deleted", lic ? lic.hwid || "" : "", keyCode, "deleted");
    return json({ ok: true, keyCode });
  }

  return json({ error: "Not found" }, 404);
}

const ADMIN_HTML = `<!doctype html>
<html lang="en">
<head>
<meta charset="utf-8"/>
<meta name="viewport" content="width=device-width,initial-scale=1"/>
<title>TycoOn SU — Control Panel</title>
<style>
  :root{--bg:#06060d;--card:#0e0e1b;--border:#2b3054;--fg:#f2f4ff;--muted:#9aa3c7;--accent:#9fb4ff;--rose:#ff6eb4;--green:#53fc18;--amber:#ffb74d;--red:#ff5f6d}
  *{box-sizing:border-box}
  body{margin:0;background:radial-gradient(circle at top,#14142b 0%,#06060d 60%);color:var(--fg);font-family:system-ui,-apple-system,sans-serif;min-height:100vh;padding:16px}
  .wrap{max-width:980px;margin:0 auto}
  h1{margin:0 0 4px;font-size:24px;letter-spacing:.3px}
  .sub{color:var(--muted);font-size:13px;margin-bottom:16px}
  .card{background:var(--card);border:1px solid var(--border);border-radius:16px;padding:14px;margin-bottom:14px}
  .grid{display:grid;grid-template-columns:repeat(auto-fit,minmax(130px,1fr));gap:10px;margin-bottom:14px}
  .stat{background:var(--card);border:1px solid var(--border);border-radius:14px;padding:12px}
  .stat .v{font-size:24px;font-weight:700;color:var(--accent)}
  .stat .l{font-size:11px;color:var(--muted);text-transform:uppercase}
  input,button{font:inherit;border-radius:10px;border:1px solid var(--border);padding:9px 12px}
  input{background:#090913;color:var(--fg)}
  button{background:#1d2240;color:var(--fg);cursor:pointer;font-weight:600;font-size:13px}
  button.pri{background:linear-gradient(135deg,#d93f87,#7b5cff);border:none;color:#fff}
  button.danger{background:#3a141c;border-color:#7d293a;color:#ff9aa6}
  button.warn{background:#382911;border-color:#8a6220;color:#ffd280}
  button.ok{background:#103018;border-color:#2c7a3d;color:#93ff9f}
  .row{display:flex;gap:8px;flex-wrap:wrap;align-items:center}
  .item{border-top:1px solid #1e223d;padding:11px 0;display:flex;flex-wrap:wrap;gap:10px;justify-content:space-between;align-items:center}
  .item:first-child{border-top:none}
  .mono{font-family:ui-monospace,monospace;font-size:12px}
  .badge{display:inline-block;padding:2px 8px;border-radius:99px;font-size:11px;font-weight:700}
  .b-on{background:#14361d;color:#7dff9a}
  .b-off{background:#23263d;color:#9aa3c7}
  .b-rev{background:#3d1520;color:#ff8ea0}
  .hide{display:none}
  textarea{width:100%;background:#090913;color:#8fffa8;border:1px solid var(--border);border-radius:10px;padding:10px;font-family:ui-monospace,monospace;font-size:12px}
</style>
</head>
<body>
<div class="wrap">
  <h1>TycoOn SU ⚡ Control Panel</h1>
  <div class="sub">1 HWID = 1 Key · Cloudflare D1 Registry · Remote Revoke &amp; Reboot</div>

  <div id="loginCard" class="card">
    <div class="row">
      <input id="tok" type="password" placeholder="Admin Token" style="flex:1;min-width:180px"/>
      <button class="pri" onclick="login()">Unlock Panel</button>
    </div>
    <div id="loginErr" style="color:var(--red);font-size:12px;margin-top:8px"></div>
  </div>

  <div id="app" class="hide">
    <div class="grid">
      <div class="stat"><div class="l">Devices</div><div class="v" id="sDev">0</div></div>
      <div class="stat"><div class="l">Online (2m)</div><div class="v" id="sOn" style="color:var(--green)">0</div></div>
      <div class="stat"><div class="l">Keys</div><div class="v" id="sKey">0</div></div>
      <div class="stat"><div class="l">Revoked</div><div class="v" id="sRev" style="color:var(--red)">0</div></div>
    </div>

    <div class="card">
      <div class="row" style="margin-bottom:8px">
        <input id="gCustom" placeholder="Custom key name (optional, e.g. TYCOON-VIP)" style="flex:1.4;min-width:190px"/>
        <input id="gLabel" placeholder="Label (optional)" style="flex:1;min-width:130px"/>
        <input id="gCount" type="number" min="1" max="50" value="1" style="width:76px" title="Count"/>
        <input id="gDays" type="number" min="0" value="0" style="width:95px" placeholder="Days (0=life)" title="Expiry days (0=lifetime)"/>
        <button class="pri" onclick="genKeys()">Generate Key</button>
        <button onclick="loadAll()">Refresh</button>
        <button onclick="logout()">Logout</button>
      </div>
      <div id="genErr" style="color:var(--red);font-size:12px;margin-bottom:6px"></div>
      <textarea id="newKeys" rows="3" class="hide" readonly></textarea>
    </div>

    <div class="card">
      <h3 style="margin:0 0 8px">Installed Devices</h3>
      <div id="devList" class="sub">Loading…</div>
    </div>

    <div class="card">
      <h3 style="margin:0 0 8px">License Keys</h3>
      <div id="keyList" class="sub">Loading…</div>
    </div>

    <div class="card">
      <h3 style="margin:0 0 8px">Recent Activity</h3>
      <div id="evtList" class="mono" style="font-size:11px;color:var(--muted);max-height:240px;overflow:auto"></div>
    </div>
  </div>
</div>
<script>
const storeKey = 'tycoon_admin_tok';
let token = sessionStorage.getItem(storeKey) || '';
async function api(path, body){
  const r = await fetch(path, {
    method: body ? 'POST' : 'GET',
    headers: { 'content-type':'application/json', 'x-admin-token': token },
    body: body ? JSON.stringify(body) : undefined,
  });
  if (r.status === 401) throw new Error('Invalid Admin Token');
  return r.json();
}
function ago(ms){
  const s = Math.max(0, Math.floor((Date.now() - ms)/1000));
  if (s < 60) return s + 's ago';
  if (s < 3600) return Math.floor(s/60) + 'm ago';
  if (s < 86400) return Math.floor(s/3600) + 'h ago';
  return Math.floor(s/86400) + 'd ago';
}
async function login(){
  token = document.getElementById('tok').value.trim();
  try {
    await api('/api/admin/overview');
    sessionStorage.setItem(storeKey, token);
    document.getElementById('loginCard').classList.add('hide');
    document.getElementById('app').classList.remove('hide');
    loadAll();
  } catch(e){
    document.getElementById('loginErr').textContent = e.message;
  }
}
function logout(){
  sessionStorage.removeItem(storeKey);
  location.reload();
}
async function loadAll(){
  const d = await api('/api/admin/overview');
  const now = d.serverTime || Date.now();
  const devs = d.devices || [], keys = d.keys || [], evts = d.events || [];
  document.getElementById('sDev').textContent = devs.length;
  document.getElementById('sOn').textContent = devs.filter(x => x.status==='active' && (now - x.last_seen) < 120000).length;
  document.getElementById('sKey').textContent = keys.length;
  document.getElementById('sRev').textContent = devs.filter(x => x.status==='revoked').length;

  document.getElementById('devList').innerHTML = devs.length ? devs.map(x => {
    const online = x.status==='active' && (now - x.last_seen) < 120000;
    const badge = x.status==='revoked' ? '<span class="badge b-rev">REVOKED</span>' : (online ? '<span class="badge b-on">ONLINE</span>' : '<span class="badge b-off">'+ago(x.last_seen)+'</span>');
    const cmd = x.pending_command && x.pending_command!=='none' ? ' <span class="badge b-off">PENDING: '+x.pending_command+'</span>' : '';
    return '<div class="item"><div><div><b>'+(x.manufacturer+' '+x.model).trim()+'</b> '+badge+cmd+'</div>'
      +'<div class="mono" style="color:var(--muted)">HWID: '+x.hwid+' · Key: '+x.key_code+'</div>'
      +'<div class="mono" style="color:var(--muted)">Android '+x.android_version+' · App '+x.app_version+' · IP '+x.ip_hint+'</div></div>'
      +'<div class="row">'
      +(x.status==='revoked'
        ? '<button class="ok" data-h="'+esc(x.hwid)+'" onclick="revoke(this.dataset.h,\\'active\\')">Restore</button>'
        : '<button class="danger" data-h="'+esc(x.hwid)+'" onclick="revoke(this.dataset.h,\\'revoked\\')">Revoke</button>')
      +'<button class="warn" data-h="'+esc(x.hwid)+'" onclick="rebootDev(this.dataset.h,\\'reboot\\')">Reboot</button>'
      +'<button data-h="'+esc(x.hwid)+'" onclick="rebootDev(this.dataset.h,\\'soft_reboot\\')">Soft</button>'
      +'</div></div>';
  }).join('') : 'No devices yet.';

  document.getElementById('keyList').innerHTML = keys.length ? keys.map(k => {
    const b = k.status==='revoked' ? '<span class="badge b-rev">REVOKED</span>' : (k.hwid ? '<span class="badge b-on">BOUND</span>' : '<span class="badge b-off">UNUSED</span>');
    const exp = k.expires_at ? new Date(k.expires_at).toLocaleDateString() : 'Lifetime';
    return '<div class="item"><div><div class="mono"><b>'+esc(k.key_code)+'</b> '+b+'</div>'
      +'<div style="font-size:12px;color:var(--muted)">'+esc(k.label||'No label')+' · '+exp+(k.hwid?' · HWID: '+esc(k.hwid):'')+'</div></div>'
      +'<div class="row">'
      +'<button data-k="'+esc(k.key_code)+'" onclick="navigator.clipboard.writeText(this.dataset.k)">Copy</button>'
      +'<button class="warn" data-k="'+esc(k.key_code)+'" onclick="resetKey(this.dataset.k)">Reset HWID</button>'
      +'<button class="danger" data-k="'+esc(k.key_code)+'" onclick="delKey(this.dataset.k)">Delete</button>'
      +'</div></div>';
  }).join('') : 'No keys generated.';

  document.getElementById('evtList').innerHTML = evts.map(e =>
    new Date(e.ts).toLocaleTimeString()+' · '+esc(e.event_type)+' · '+esc(e.key_code||'-')+' · '+esc(e.hwid||'-')+' · '+esc(e.detail)
  ).join('<br/>');
}
function esc(v){return String(v||'').replace(/&/g,'&amp;').replace(/</g,'&lt;').replace(/>/g,'&gt;').replace(/"/g,'&quot;');}
async function genKeys(){
  const errEl = document.getElementById('genErr');
  errEl.textContent = '';
  const customInput = document.getElementById('gCustom').value.trim().toUpperCase();
  const ta = document.getElementById('newKeys');
  try {
    const res = await api('/api/admin/keys/generate', {
      customKey: customInput,
      label: document.getElementById('gLabel').value.trim(),
      count: customInput ? 1 : (Number(document.getElementById('gCount').value)||1),
      days: Number(document.getElementById('gDays').value)||0,
    });
    if (res && res.error) {
      errEl.textContent = 'Error: ' + res.error;
      return;
    }
    const created = (res && res.created) || [];
    if (!created.length) {
      errEl.textContent = 'No keys returned by server.';
      return;
    }
    ta.value = created.join('\\n');
    ta.classList.remove('hide');
    document.getElementById('gCustom').value = '';
    errEl.style.color = '#53fc18';
    errEl.textContent = 'Created: ' + created.join(', ');
    setTimeout(() => { errEl.style.color = ''; }, 5000);
    await loadAll();
  } catch (e) {
    errEl.style.color = '';
    errEl.textContent = 'Request failed: ' + (e && e.message ? e.message : String(e));
  }
}
async function revoke(hwid, status){ await api('/api/admin/device/revoke', {hwid, status}); loadAll(); }
async function rebootDev(hwid, mode){ await api('/api/admin/device/reboot', {hwid, mode}); loadAll(); }
async function resetKey(keyCode){ if(confirm('Unbind HWID for '+keyCode+'?')){ await api('/api/admin/key/reset', {keyCode}); loadAll(); } }
async function delKey(keyCode){ if(confirm('Delete key '+keyCode+'?')){ await api('/api/admin/key/delete', {keyCode}); loadAll(); } }
if (token) {
  document.getElementById('loginCard').classList.add('hide');
  document.getElementById('app').classList.remove('hide');
  loadAll().catch(()=>logout());
}
</script>
</body>
</html>`;

export default {
  async fetch(request, env) {
    if (request.method === "OPTIONS") {
      return new Response(null, { status: 204, headers: JSON_HEADERS });
    }
    const url = new URL(request.url);
    const path = url.pathname;

    try {
      if (path === "/" || path === "/admin") {
        return new Response(ADMIN_HTML, {
          status: 200,
          headers: { "content-type": "text/html; charset=utf-8", "cache-control": "no-store" },
        });
      }
      if (path === "/api/activate" && request.method === "POST") {
        return await handleActivate(request, env);
      }
      if (path === "/api/heartbeat" && request.method === "POST") {
        return await handleHeartbeat(request, env);
      }
      if (path.startsWith("/api/admin/")) {
        return await handleAdminApi(request, env, path);
      }
      return json({ error: "Not found" }, 404);
    } catch (err) {
      return json({ error: String(err && err.message ? err.message : err) }, 500);
    }
  },
};
