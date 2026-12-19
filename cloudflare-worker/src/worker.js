/**
 * RifaPro Cloudflare Worker API & Interactive Shareable Raffle Page
 * - Backed by Cloudflare D1 (binding: DB)
 * - Public interactive selection page: GET /r/:code
 * - Raffle cover image: GET /r/:code/image
 * - Public raffle JSON: GET /api/public/raffles/:code
 * - Submit buyer request: POST /api/public/raffles/:code/requests
 * - Owner sync raffle (Bearer token): PUT /api/raffles/:code
 * - Owner fetch requests (Bearer token): GET /api/raffles/:code/requests
 * - Owner resolve request (Bearer token): POST /api/raffles/:code/requests/:reqId/resolve
 * - Owner delete raffle (Bearer token): DELETE /api/raffles/:code
 * - Latest app release metadata: GET /api/version
 */

const VALID_CURRENCIES = new Set(["CRC", "USD", "EUR"]);
const SHARE_CODE_RE = /^[A-Za-z0-9_-]{6,24}$/;
const NUMBER_RE = /^(?:[0-9]{2})$/;
const MAX_JSON_BYTES = 1_500_000; // ~1.5 MB max payload (allows compressed JPEG base64)
const MAX_IMAGE_BYTES = 700_000; // ~700 KB binary image limit

const CORS_HEADERS = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Methods": "GET, POST, PUT, DELETE, OPTIONS",
  "Access-Control-Allow-Headers": "Content-Type, Authorization",
};

function jsonResponse(data, status = 200, extraHeaders = {}) {
  return new Response(JSON.stringify(data), {
    status,
    headers: {
      "Content-Type": "application/json; charset=utf-8",
      ...CORS_HEADERS,
      ...extraHeaders,
    },
  });
}

function errorResponse(message, status = 400, code = "BAD_REQUEST") {
  return jsonResponse({ ok: false, error: message, code }, status);
}

function escapeHtml(str) {
  return String(str ?? "")
    .replaceAll("&", "&amp;")
    .replaceAll("<", "&lt;")
    .replaceAll(">", "&gt;")
    .replaceAll('"', "&quot;")
    .replaceAll("'", "&#39;");
}

function currencySymbol(currency) {
  switch (currency) {
    case "USD":
      return "$";
    case "EUR":
      return "€";
    default:
      return "₡";
  }
}

function formatMoney(amount, currency) {
  const num = Number(amount || 0);
  const sym = currencySymbol(currency);
  if (currency === "CRC") {
    const rounded = Math.round(num);
    const formatted = rounded.toString().replace(/\B(?=(\d{3})+(?!\d))/g, ".");
    return `${sym}${formatted}`;
  }
  const fixed = num.toFixed(2);
  const [intPart, decPart] = fixed.split(".");
  const grouped = intPart.replace(/\B(?=(\d{3})+(?!\d))/g, ",");
  return `${sym}${grouped}.${decPart}`;
}

async function sha256Bytes(input) {
  const data = new TextEncoder().encode(input);
  return new Uint8Array(await crypto.subtle.digest("SHA-256", data));
}

function bytesToHex(bytes) {
  return Array.from(bytes, (b) => b.toString(16).padStart(2, "0")).join("");
}

function hexToBytes(hex) {
  if (!hex || hex.length % 2 !== 0) return new Uint8Array(0);
  const out = new Uint8Array(hex.length / 2);
  for (let i = 0; i < out.length; i++) {
    out[i] = parseInt(hex.slice(i * 2, i * 2 + 2), 16);
  }
  return out;
}

async function hashToken(token) {
  return bytesToHex(await sha256Bytes(token));
}

async function verifyBearerToken(request, expectedHashHex) {
  const auth = request.headers.get("Authorization") || "";
  if (!auth.startsWith("Bearer ")) return false;
  const token = auth.slice(7).trim();
  if (token.length < 16 || token.length > 256) return false;
  const provided = await sha256Bytes(token);
  const expected = hexToBytes(expectedHashHex);
  if (provided.byteLength !== expected.byteLength || expected.byteLength === 0) {
    return false;
  }
  if (typeof crypto.subtle.timingSafeEqual === "function") {
    return crypto.subtle.timingSafeEqual(provided, expected);
  }
  let diff = 0;
  for (let i = 0; i < provided.length; i++) {
    diff |= provided[i] ^ expected[i];
  }
  return diff === 0;
}

function getBearerToken(request) {
  const auth = request.headers.get("Authorization") || "";
  if (!auth.startsWith("Bearer ")) return "";
  return auth.slice(7).trim();
}

async function readJsonLimited(request, maxBytes = MAX_JSON_BYTES) {
  const contentLength = request.headers.get("Content-Length");
  if (contentLength && Number(contentLength) > maxBytes) {
    throw new Error("PAYLOAD_TOO_LARGE");
  }
  const text = await request.text();
  if (text.length > maxBytes) {
    throw new Error("PAYLOAD_TOO_LARGE");
  }
  if (!text) return {};
  return JSON.parse(text);
}

function normalizeNumbersMap(rawNumbers) {
  const map = {};
  for (let i = 0; i < 100; i++) {
    const key = String(i).padStart(2, "0");
    map[key] = "FREE";
  }
  if (rawNumbers && typeof rawNumbers === "object") {
    for (let i = 0; i < 100; i++) {
      const key = String(i).padStart(2, "0");
      const val = String(rawNumbers[key] || "FREE").toUpperCase();
      if (val === "RESERVED" || val === "PAID") {
        map[key] = val;
      }
    }
  }
  return map;
}

function sanitizePublicRaffle(shareCode, row, pendingNumbersSet) {
  const data = JSON.parse(row.data_json);
  const statuses = normalizeNumbersMap(data.numbers);
  const counts = { free: 0, reserved: 0, paid: 0, requested: 0 };
  const numberStates = {};

  for (let i = 0; i < 100; i++) {
    const key = String(i).padStart(2, "0");
    const st = statuses[key];
    if (st === "PAID") {
      numberStates[key] = "PAID";
      counts.paid++;
    } else if (st === "RESERVED") {
      numberStates[key] = "RESERVED";
      counts.reserved++;
    } else if (pendingNumbersSet.has(key)) {
      numberStates[key] = "REQUESTED";
      counts.requested++;
    } else {
      numberStates[key] = "FREE";
      counts.free++;
    }
  }

  return {
    shareCode,
    title: String(data.title || "Rifa"),
    description: String(data.description || ""),
    prize: String(data.prize || ""),
    drawDate: String(data.drawDate || ""),
    currency: VALID_CURRENCIES.has(data.currency) ? data.currency : "CRC",
    ticketPrice: Number(data.ticketPrice || 0),
    organizerName: String(data.organizerName || ""),
    organizerPhone: String(data.organizerPhone || ""),
    paymentInfo: String(data.paymentInfo || ""),
    winnerNumber: data.winnerNumber ? String(data.winnerNumber) : null,
    hasImage: Boolean(row.has_image),
    updatedAt: row.updated_at,
    numbers: numberStates,
    counts,
  };
}

function base64ToBytes(b64) {
  const binary = atob(b64);
  const bytes = new Uint8Array(binary.length);
  for (let i = 0; i < binary.length; i++) {
    bytes[i] = binary.charCodeAt(i);
  }
  return bytes;
}

async function getPendingNumbersSet(env, shareCode) {
  const res = await env.DB.prepare(
    "SELECT numbers_json FROM requests WHERE share_code = ? AND status = 'PENDING'"
  )
    .bind(shareCode)
    .all();
  const set = new Set();
  for (const r of res.results || []) {
    try {
      const arr = JSON.parse(r.numbers_json);
      if (Array.isArray(arr)) {
        for (const n of arr) {
          if (NUMBER_RE.test(String(n))) set.add(String(n));
        }
      }
    } catch {
      // ignore malformed historical row
    }
  }
  return set;
}

async function handlePublicGetRaffle(env, shareCode) {
  if (!SHARE_CODE_RE.test(shareCode)) {
    return errorResponse("Código de rifa inválido.", 400, "INVALID_CODE");
  }
  const row = await env.DB.prepare(
    "SELECT share_code, data_json, (image_blob IS NOT NULL AND length(image_blob) > 0) AS has_image, updated_at FROM raffles WHERE share_code = ?"
  )
    .bind(shareCode)
    .first();

  if (!row) {
    return errorResponse("Rifa no encontrada.", 404, "NOT_FOUND");
  }
  const pendingSet = await getPendingNumbersSet(env, shareCode);
  return jsonResponse({
    ok: true,
    raffle: sanitizePublicRaffle(shareCode, row, pendingSet),
  });
}

async function handleGetRaffleImage(env, shareCode) {
  if (!SHARE_CODE_RE.test(shareCode)) {
    return new Response("Invalid code", { status: 400 });
  }
  const row = await env.DB.prepare(
    "SELECT image_blob, image_mime, updated_at FROM raffles WHERE share_code = ?"
  )
    .bind(shareCode)
    .first();
  if (!row || !row.image_blob) {
    return new Response("Not found", { status: 404 });
  }
  const bytes = base64ToBytes(row.image_blob);
  const mime =
    row.image_mime === "image/png" || row.image_mime === "image/webp"
      ? row.image_mime
      : "image/jpeg";
  return new Response(bytes, {
    status: 200,
    headers: {
      "Content-Type": mime,
      "Cache-Control": "public, max-age=300",
      "ETag": `"${row.updated_at}"`,
      ...CORS_HEADERS,
    },
  });
}

async function handleSubmitRequest(request, env, shareCode) {
  if (!SHARE_CODE_RE.test(shareCode)) {
    return errorResponse("Código de rifa inválido.", 400, "INVALID_CODE");
  }
  let body;
  try {
    body = await readJsonLimited(request, 32_000);
  } catch (e) {
    if (e.message === "PAYLOAD_TOO_LARGE") {
      return errorResponse("Solicitud demasiado grande.", 413, "PAYLOAD_TOO_LARGE");
    }
    return errorResponse("JSON inválido.", 400, "INVALID_JSON");
  }

  const row = await env.DB.prepare(
    "SELECT share_code, data_json FROM raffles WHERE share_code = ?"
  )
    .bind(shareCode)
    .first();
  if (!row) {
    return errorResponse("Rifa no encontrada.", 404, "NOT_FOUND");
  }

  const data = JSON.parse(row.data_json);
  const statuses = normalizeNumbersMap(data.numbers);

  if (!Array.isArray(body.numbers) || body.numbers.length === 0) {
    return errorResponse("Debes seleccionar al menos un número.", 400, "NO_NUMBERS");
  }
  if (body.numbers.length > 100) {
    return errorResponse("Demasiados números seleccionados.", 400, "TOO_MANY_NUMBERS");
  }

  const uniqueNums = Array.from(
    new Set(body.numbers.map((n) => String(n).trim().padStart(2, "0")))
  ).sort();

  for (const n of uniqueNums) {
    if (!NUMBER_RE.test(n)) {
      return errorResponse(`Número inválido: ${n}`, 400, "INVALID_NUMBER");
    }
  }

  const buyerName = String(body.buyerName || "").trim().slice(0, 80);
  if (buyerName.length < 2) {
    return errorResponse("Escribe tu nombre para enviar la solicitud.", 400, "INVALID_NAME");
  }
  const buyerPhone = String(body.buyerPhone || "").trim().slice(0, 30);
  const note = String(body.note || "").trim().slice(0, 240);

  const unavailable = uniqueNums.filter((n) => statuses[n] !== "FREE");
  if (unavailable.length > 0) {
    return jsonResponse(
      {
        ok: false,
        code: "NUMBERS_UNAVAILABLE",
        error: `Los números ${unavailable.join(", ")} ya no están disponibles.`,
        unavailable,
      },
      409
    );
  }

  const pendingSet = await getPendingNumbersSet(env, shareCode);
  const alreadyRequested = uniqueNums.filter((n) => pendingSet.has(n));
  if (alreadyRequested.length > 0) {
    return jsonResponse(
      {
        ok: false,
        code: "NUMBERS_ALREADY_REQUESTED",
        error: `Los números ${alreadyRequested.join(", ")} ya tienen una solicitud pendiente.`,
        unavailable: alreadyRequested,
      },
      409
    );
  }

  const ticketPrice = Number(data.ticketPrice || 0);
  const currency = VALID_CURRENCIES.has(data.currency) ? data.currency : "CRC";
  const totalAmount = Number((ticketPrice * uniqueNums.length).toFixed(2));
  const reqId = crypto.randomUUID();
  const now = Date.now();

  await env.DB.prepare(
    `INSERT INTO requests
      (id, share_code, numbers_json, buyer_name, buyer_phone, note, total_amount, currency, status, created_at)
     VALUES (?, ?, ?, ?, ?, ?, ?, ?, 'PENDING', ?)`
  )
    .bind(
      reqId,
      shareCode,
      JSON.stringify(uniqueNums),
      buyerName,
      buyerPhone || null,
      note || null,
      totalAmount,
      currency,
      now
    )
    .run();

  return jsonResponse(
    {
      ok: true,
      request: {
        id: reqId,
        shareCode,
        numbers: uniqueNums,
        buyerName,
        buyerPhone,
        note,
        totalAmount,
        currency,
        status: "PENDING",
        createdAt: now,
      },
    },
    201
  );
}

async function handleUpsertRaffle(request, env, shareCode) {
  if (!SHARE_CODE_RE.test(shareCode)) {
    return errorResponse("Código de rifa inválido.", 400, "INVALID_CODE");
  }
  const token = getBearerToken(request);
  if (token.length < 16 || token.length > 256) {
    return errorResponse("Token de administrador inválido.", 401, "UNAUTHORIZED");
  }

  let body;
  try {
    body = await readJsonLimited(request, MAX_JSON_BYTES);
  } catch (e) {
    if (e.message === "PAYLOAD_TOO_LARGE") {
      return errorResponse("La rifa o imagen excede el tamaño máximo.", 413, "PAYLOAD_TOO_LARGE");
    }
    return errorResponse("JSON inválido.", 400, "INVALID_JSON");
  }

  const existing = await env.DB.prepare(
    "SELECT share_code, admin_token_hash, created_at FROM raffles WHERE share_code = ?"
  )
    .bind(shareCode)
    .first();

  if (existing) {
    const ok = await verifyBearerToken(request, existing.admin_token_hash);
    if (!ok) {
      return errorResponse("No autorizado para modificar esta rifa.", 403, "FORBIDDEN");
    }
  }

  const title = String(body.title || "Mi Rifa").trim().slice(0, 120);
  const description = String(body.description || "").trim().slice(0, 500);
  const prize = String(body.prize || "").trim().slice(0, 160);
  const drawDate = String(body.drawDate || "").trim().slice(0, 80);
  const currency = VALID_CURRENCIES.has(body.currency) ? body.currency : "CRC";
  const ticketPrice = Math.max(0, Number(body.ticketPrice || 0));
  const organizerName = String(body.organizerName || "").trim().slice(0, 80);
  const organizerPhone = String(body.organizerPhone || "").trim().slice(0, 30);
  const paymentInfo = String(body.paymentInfo || "").trim().slice(0, 280);
  const winnerNumber =
    body.winnerNumber && NUMBER_RE.test(String(body.winnerNumber))
      ? String(body.winnerNumber)
      : null;
  const numbers = normalizeNumbersMap(body.numbers);

  const dataJson = JSON.stringify({
    title,
    description,
    prize,
    drawDate,
    currency,
    ticketPrice,
    organizerName,
    organizerPhone,
    paymentInfo,
    winnerNumber,
    numbers,
  });

  const now = Date.now();
  const tokenHash = existing ? existing.admin_token_hash : await hashToken(token);

  // imageBase64: undefined => keep existing; "" or null => clear; non-empty => store
  const hasImageField = Object.prototype.hasOwnProperty.call(body, "imageBase64");
  let imageBlob = null;
  let imageMime = null;
  if (hasImageField && typeof body.imageBase64 === "string" && body.imageBase64.length > 0) {
    const cleanB64 = body.imageBase64.replace(/^data:image\/[a-zA-Z0-9+.-]+;base64,/, "").trim();
    if (cleanB64.length > Math.ceil((MAX_IMAGE_BYTES * 4) / 3) + 16) {
      return errorResponse("Imagen demasiado grande (máx 700 KB).", 413, "IMAGE_TOO_LARGE");
    }
    imageBlob = cleanB64;
    imageMime =
      body.imageMime === "image/png" || body.imageMime === "image/webp"
        ? body.imageMime
        : "image/jpeg";
  }

  if (!existing) {
    await env.DB.prepare(
      `INSERT INTO raffles
        (share_code, admin_token_hash, data_json, image_blob, image_mime, updated_at, created_at)
       VALUES (?, ?, ?, ?, ?, ?, ?)`
    )
      .bind(shareCode, tokenHash, dataJson, imageBlob, imageMime, now, now)
      .run();
  } else if (hasImageField) {
    await env.DB.prepare(
      `UPDATE raffles
       SET data_json = ?, image_blob = ?, image_mime = ?, updated_at = ?
       WHERE share_code = ?`
    )
      .bind(dataJson, imageBlob, imageMime, now, shareCode)
      .run();
  } else {
    await env.DB.prepare(
      `UPDATE raffles
       SET data_json = ?, updated_at = ?
       WHERE share_code = ?`
    )
      .bind(dataJson, now, shareCode)
      .run();
  }

  return jsonResponse({
    ok: true,
    shareCode,
    shareUrl: `${new URL(request.url).origin}/r/${shareCode}`,
    updatedAt: now,
  });
}

async function handleListRequests(request, env, shareCode) {
  if (!SHARE_CODE_RE.test(shareCode)) {
    return errorResponse("Código de rifa inválido.", 400, "INVALID_CODE");
  }
  const raffle = await env.DB.prepare(
    "SELECT admin_token_hash FROM raffles WHERE share_code = ?"
  )
    .bind(shareCode)
    .first();
  if (!raffle) {
    return errorResponse("Rifa no encontrada.", 404, "NOT_FOUND");
  }
  if (!(await verifyBearerToken(request, raffle.admin_token_hash))) {
    return errorResponse("No autorizado.", 403, "FORBIDDEN");
  }

  const url = new URL(request.url);
  const statusFilter = (url.searchParams.get("status") || "").toUpperCase();
  let query;
  if (
    statusFilter === "PENDING" ||
    statusFilter === "APPROVED_RESERVED" ||
    statusFilter === "APPROVED_PAID" ||
    statusFilter === "REJECTED"
  ) {
    query = env.DB.prepare(
      `SELECT id, share_code, numbers_json, buyer_name, buyer_phone, note, total_amount, currency, status, created_at, resolved_at
       FROM requests WHERE share_code = ? AND status = ?
       ORDER BY created_at DESC LIMIT 200`
    ).bind(shareCode, statusFilter);
  } else {
    query = env.DB.prepare(
      `SELECT id, share_code, numbers_json, buyer_name, buyer_phone, note, total_amount, currency, status, created_at, resolved_at
       FROM requests WHERE share_code = ?
       ORDER BY CASE WHEN status = 'PENDING' THEN 0 ELSE 1 END, created_at DESC LIMIT 200`
    ).bind(shareCode);
  }

  const res = await query.all();
  const requests = (res.results || []).map((r) => ({
    id: r.id,
    shareCode: r.share_code,
    numbers: JSON.parse(r.numbers_json || "[]"),
    buyerName: r.buyer_name,
    buyerPhone: r.buyer_phone || "",
    note: r.note || "",
    totalAmount: Number(r.total_amount || 0),
    currency: r.currency || "CRC",
    status: r.status,
    createdAt: r.created_at,
    resolvedAt: r.resolved_at || null,
  }));

  return jsonResponse({ ok: true, requests });
}

async function handleResolveRequest(request, env, shareCode, reqId) {
  if (!SHARE_CODE_RE.test(shareCode) || !reqId || reqId.length > 64) {
    return errorResponse("Parámetros inválidos.", 400, "INVALID_PARAMS");
  }
  const raffle = await env.DB.prepare(
    "SELECT admin_token_hash, data_json FROM raffles WHERE share_code = ?"
  )
    .bind(shareCode)
    .first();
  if (!raffle) {
    return errorResponse("Rifa no encontrada.", 404, "NOT_FOUND");
  }
  if (!(await verifyBearerToken(request, raffle.admin_token_hash))) {
    return errorResponse("No autorizado.", 403, "FORBIDDEN");
  }

  let body;
  try {
    body = await readJsonLimited(request, 8192);
  } catch {
    return errorResponse("JSON inválido.", 400, "INVALID_JSON");
  }

  const action = String(body.action || "").toUpperCase();
  if (
    action !== "APPROVED_RESERVED" &&
    action !== "APPROVED_PAID" &&
    action !== "REJECTED"
  ) {
    return errorResponse("Acción inválida.", 400, "INVALID_ACTION");
  }

  const reqRow = await env.DB.prepare(
    "SELECT id, numbers_json, status FROM requests WHERE id = ? AND share_code = ?"
  )
    .bind(reqId, shareCode)
    .first();
  if (!reqRow) {
    return errorResponse("Solicitud no encontrada.", 404, "REQUEST_NOT_FOUND");
  }

  const now = Date.now();
  await env.DB.prepare(
    "UPDATE requests SET status = ?, resolved_at = ? WHERE id = ? AND share_code = ?"
  )
    .bind(action, now, reqId, shareCode)
    .run();

  if (action === "APPROVED_RESERVED" || action === "APPROVED_PAID") {
    const data = JSON.parse(raffle.data_json);
    const statuses = normalizeNumbersMap(data.numbers);
    const nums = JSON.parse(reqRow.numbers_json || "[]");
    const newStatus = action === "APPROVED_PAID" ? "PAID" : "RESERVED";
    for (const n of nums) {
      if (NUMBER_RE.test(String(n))) {
        statuses[String(n)] = newStatus;
      }
    }
    data.numbers = statuses;
    await env.DB.prepare(
      "UPDATE raffles SET data_json = ?, updated_at = ? WHERE share_code = ?"
    )
      .bind(JSON.stringify(data), now, shareCode)
      .run();
  }

  return jsonResponse({ ok: true, id: reqId, status: action, resolvedAt: now });
}

async function handleDeleteRaffle(request, env, shareCode) {
  if (!SHARE_CODE_RE.test(shareCode)) {
    return errorResponse("Código de rifa inválido.", 400, "INVALID_CODE");
  }
  const raffle = await env.DB.prepare(
    "SELECT admin_token_hash FROM raffles WHERE share_code = ?"
  )
    .bind(shareCode)
    .first();
  if (!raffle) {
    return errorResponse("Rifa no encontrada.", 404, "NOT_FOUND");
  }
  if (!(await verifyBearerToken(request, raffle.admin_token_hash))) {
    return errorResponse("No autorizado.", 403, "FORBIDDEN");
  }
  await env.DB.prepare("DELETE FROM requests WHERE share_code = ?").bind(shareCode).run();
  await env.DB.prepare("DELETE FROM raffles WHERE share_code = ?").bind(shareCode).run();
  return jsonResponse({ ok: true, deleted: true });
}

async function handleVersion(env) {
  const repo = env.GITHUB_REPO || "farrietap202/rifa-pro";
  try {
    const res = await fetch(`https://api.github.com/repos/${repo}/releases/latest`, {
      headers: {
        "User-Agent": "RifaPro-Worker/1.0",
        "Accept": "application/vnd.github+json",
      },
    });
    if (!res.ok) {
      return jsonResponse({ ok: false, error: "No releases found", status: res.status }, 502);
    }
    const release = await res.json();
    const apk = (release.assets || []).find((a) =>
      String(a.name || "").toLowerCase().endsWith(".apk")
    );
    return jsonResponse(
      {
        ok: true,
        tagName: release.tag_name || "",
        version: String(release.tag_name || "").replace(/^v/i, ""),
        name: release.name || "",
        notes: release.body || "",
        publishedAt: release.published_at || "",
        htmlUrl: release.html_url || "",
        apkName: apk ? apk.name : "",
        apkSize: apk ? apk.size : 0,
        downloadUrl: apk ? apk.browser_download_url : "",
      },
      200,
      { "Cache-Control": "public, max-age=180" }
    );
  } catch (err) {
    console.error(JSON.stringify({ event: "version_fetch_error", error: String(err) }));
    return errorResponse("Error al consultar la última versión.", 502, "UPSTREAM_ERROR");
  }
}

function renderLandingPage(repo) {
  const html = `<!DOCTYPE html>
<html lang="es">
<head>
<meta charset="UTF-8" />
<meta name="viewport" content="width=device-width, initial-scale=1.0" />
<title>RifaPro — Organizador de Rifas y Sorteos</title>
<style>
  :root { color-scheme: light dark; --bg: #0d1311; --card: #16201d; --text: #eef5f2; --muted: #98aca5; --accent: #34d399; --border: #24352f; }
  @media (prefers-color-scheme: light) {
    :root { --bg: #f4f7f5; --card: #ffffff; --text: #10201a; --muted: #587067; --accent: #0b7a5c; --border: #dce5e1; }
  }
  * { box-sizing: border-box; }
  body { margin: 0; font-family: system-ui, -apple-system, Segoe UI, Roboto, sans-serif; background: var(--bg); color: var(--text); min-height: 100vh; display: flex; align-items: center; justify-content: center; padding: 24px; }
  .card { max-width: 480px; width: 100%; background: var(--card); border: 1px solid var(--border); border-radius: 24px; padding: 32px 26px; text-align: center; box-shadow: 0 20px 50px rgba(0,0,0,.18); }
  .badge { display: inline-block; padding: 6px 14px; border-radius: 999px; background: color-mix(in srgb, var(--accent) 16%, transparent); color: var(--accent); font-weight: 700; font-size: 13px; margin-bottom: 14px; }
  h1 { margin: 0 0 10px; font-size: 30px; letter-spacing: -.02em; }
  p { color: var(--muted); line-height: 1.55; margin: 0 0 22px; }
  .btn { display: inline-flex; align-items: center; justify-content: center; gap: 8px; padding: 13px 22px; border-radius: 14px; background: var(--accent); color: #052319; text-decoration: none; font-weight: 700; }
  @media (prefers-color-scheme: light) { .btn { color: #fff; } }
</style>
</head>
<body>
  <div class="card">
    <div class="badge">Android · En vivo</div>
    <h1>RifaPro</h1>
    <p>Gestiona rifas del 00 al 99, comparte imágenes listas para WhatsApp y envía enlaces interactivos para que cada persona elija sus números desde el celular.</p>
    <a class="btn" href="https://github.com/${escapeHtml(repo)}/releases/latest">Descargar APK en GitHub</a>
  </div>
</body>
</html>`;
  return new Response(html, {
    status: 200,
    headers: { "Content-Type": "text/html; charset=utf-8" },
  });
}

function renderNotFoundPage() {
  return new Response(
    `<!DOCTYPE html><html lang="es"><head><meta charset="UTF-8"><meta name="viewport" content="width=device-width,initial-scale=1.0"><title>Rifa no encontrada — RifaPro</title><style>body{margin:0;min-height:100vh;display:flex;align-items:center;justify-content:center;font-family:system-ui,sans-serif;background:#0d1311;color:#eef5f2;padding:24px;text-align:center}.box{max-width:380px;background:#16201d;border:1px solid #24352f;border-radius:20px;padding:28px}h1{margin:0 0 8px;font-size:22px}p{color:#98aca5;margin:0;line-height:1.5}</style></head><body><div class="box"><h1>Rifa no encontrada</h1><p>Este enlace no existe o la rifa fue eliminada por el organizador.</p></div></body></html>`,
    { status: 404, headers: { "Content-Type": "text/html; charset=utf-8" } }
  );
}

function renderRafflePage(raffle) {
  const safeJson = JSON.stringify(raffle).replaceAll("<", "\\u003c");
  const titleEsc = escapeHtml(raffle.title);
  const priceText = escapeHtml(formatMoney(raffle.ticketPrice, raffle.currency));
  const prizeEsc = escapeHtml(raffle.prize);
  const ogDesc = escapeHtml(
    `${raffle.counts.free} números disponibles · ${formatMoney(raffle.ticketPrice, raffle.currency)} c/u${raffle.prize ? " · Premio: " + raffle.prize : ""}`
  );
  const ogImage = raffle.hasImage
    ? `<meta property="og:image" content="/r/${escapeHtml(raffle.shareCode)}/image" />`
    : "";

  const html = `<!DOCTYPE html>
<html lang="es">
<head>
<meta charset="UTF-8" />
<meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0" />
<title>${titleEsc} — RifaPro</title>
<meta name="description" content="${ogDesc}" />
<meta property="og:title" content="${titleEsc} (${priceText})" />
<meta property="og:description" content="${ogDesc}" />
${ogImage}
<style>
  :root {
    --bg: #f4f7f5;
    --surface: #ffffff;
    --surface-2: #edf2ef;
    --text: #0f201a;
    --muted: #567066;
    --border: #d8e2dd;
    --accent: #0b7a5c;
    --accent-soft: #e0f4ee;
    --accent-text: #ffffff;
    --selected: #08634a;
    --reserved-bg: #fef3c7;
    --reserved-fg: #92400e;
    --reserved-border: #fcd34d;
    --paid-bg: #fee2e2;
    --paid-fg: #991b1b;
    --paid-border: #fca5a5;
    --req-bg: #e0e7ff;
    --req-fg: #3730a3;
    --req-border: #a5b4fc;
    --shadow: 0 8px 28px rgba(10, 30, 22, 0.08);
  }
  [data-theme="dark"] {
    --bg: #0c1210;
    --surface: #151f1c;
    --surface-2: #1c2925;
    --text: #eef6f3;
    --muted: #93aba2;
    --border: #253630;
    --accent: #34d399;
    --accent-soft: rgba(52, 211, 153, 0.14);
    --accent-text: #052218;
    --selected: #10b981;
    --reserved-bg: rgba(251, 191, 36, 0.16);
    --reserved-fg: #fcd34d;
    --reserved-border: rgba(251, 191, 36, 0.35);
    --paid-bg: rgba(248, 113, 113, 0.14);
    --paid-fg: #fca5a5;
    --paid-border: rgba(248, 113, 113, 0.28);
    --req-bg: rgba(129, 140, 248, 0.18);
    --req-fg: #c7d2fe;
    --req-border: rgba(129, 140, 248, 0.42);
    --shadow: 0 12px 34px rgba(0, 0, 0, 0.42);
  }
  * { box-sizing: border-box; -webkit-tap-highlight-color: transparent; }
  html, body { margin: 0; padding: 0; background: var(--bg); color: var(--text); font-family: system-ui, -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, sans-serif; }
  body { padding-bottom: 120px; }
  .wrap { max-width: 560px; margin: 0 auto; padding: 14px 14px 28px; }
  .topbar { display: flex; align-items: center; justify-content: space-between; margin-bottom: 12px; gap: 10px; }
  .brand { font-weight: 800; font-size: 14px; color: var(--accent); letter-spacing: .02em; display: inline-flex; align-items: center; gap: 6px; }
  .brand-dot { width: 9px; height: 9px; border-radius: 50%; background: var(--accent); }
  .icon-btn { border: 1px solid var(--border); background: var(--surface); color: var(--text); border-radius: 999px; height: 36px; padding: 0 12px; font-weight: 600; font-size: 13px; cursor: pointer; display: inline-flex; align-items: center; gap: 6px; }
  .hero { background: var(--surface); border: 1px solid var(--border); border-radius: 22px; overflow: hidden; box-shadow: var(--shadow); margin-bottom: 14px; }
  .hero-img-wrap { position: relative; width: 100%; max-height: 270px; overflow: hidden; background: var(--surface-2); }
  .hero-img { width: 100%; height: 100%; max-height: 270px; object-fit: cover; display: block; }
  .hero-body { padding: 18px 18px 16px; }
  .title { margin: 0 0 8px; font-size: 24px; line-height: 1.18; letter-spacing: -.02em; }
  .desc { margin: 0 0 12px; color: var(--muted); font-size: 14px; line-height: 1.48; white-space: pre-wrap; }
  .meta-row { display: flex; flex-wrap: wrap; gap: 8px; margin-bottom: 10px; }
  .pill { display: inline-flex; align-items: center; gap: 5px; padding: 6px 11px; border-radius: 999px; font-size: 12.5px; font-weight: 700; background: var(--surface-2); color: var(--text); border: 1px solid var(--border); }
  .pill-price { background: var(--accent-soft); color: var(--accent); border-color: color-mix(in srgb, var(--accent) 30%, transparent); font-size: 14px; }
  .winner-banner { margin-top: 10px; padding: 12px 14px; border-radius: 14px; background: linear-gradient(135deg, #f59e0b, #d97706); color: #1b1100; font-weight: 800; display: flex; align-items: center; justify-content: space-between; font-size: 15px; }
  .pay-box { margin-top: 10px; padding: 11px 13px; border-radius: 14px; background: var(--surface-2); border: 1px solid var(--border); font-size: 13px; display: flex; align-items: flex-start; justify-content: space-between; gap: 10px; }
  .pay-box small { display: block; color: var(--muted); font-weight: 700; font-size: 11px; text-transform: uppercase; letter-spacing: .04em; margin-bottom: 2px; }
  .pay-box span { white-space: pre-wrap; word-break: break-word; line-height: 1.38; }
  .copy-btn { border: none; background: var(--accent-soft); color: var(--accent); border-radius: 10px; padding: 7px 11px; font-weight: 700; font-size: 12px; cursor: pointer; flex-shrink: 0; }
  .stats { display: grid; grid-template-columns: repeat(4, 1fr); gap: 8px; margin-bottom: 12px; }
  .stat { background: var(--surface); border: 1px solid var(--border); border-radius: 14px; padding: 10px 6px; text-align: center; }
  .stat b { display: block; font-size: 18px; line-height: 1.1; }
  .stat span { font-size: 11px; color: var(--muted); font-weight: 600; }
  .toolbar { display: flex; gap: 8px; margin-bottom: 10px; flex-wrap: wrap; align-items: center; justify-content: space-between; }
  .toolbar-left { display: flex; gap: 6px; flex-wrap: wrap; }
  .chip-filter { border: 1px solid var(--border); background: var(--surface); color: var(--muted); border-radius: 999px; padding: 6px 11px; font-size: 12px; font-weight: 700; cursor: pointer; }
  .chip-filter.active { background: var(--accent); color: var(--accent-text); border-color: var(--accent); }
  .grid-card { background: var(--surface); border: 1px solid var(--border); border-radius: 20px; padding: 12px; box-shadow: var(--shadow); }
  .grid { display: grid; grid-template-columns: repeat(5, 1fr); gap: 7px; }
  @media (min-width: 460px) { .grid { grid-template-columns: repeat(10, 1fr); gap: 6px; } }
  .num { aspect-ratio: 1 / 1; border-radius: 12px; border: 1.5px solid var(--border); background: var(--accent-soft); color: var(--text); font-weight: 800; font-size: 15px; display: flex; flex-direction: column; align-items: center; justify-content: center; cursor: pointer; user-select: none; transition: transform .1s ease, background .15s ease, border-color .15s ease; position: relative; padding: 0; }
  @media (min-width: 460px) { .num { font-size: 13.5px; border-radius: 10px; } }
  .num.free:active { transform: scale(.92); }
  .num.selected { background: var(--selected); color: #fff; border-color: var(--selected); transform: scale(1.03); box-shadow: 0 4px 12px color-mix(in srgb, var(--accent) 45%, transparent); }
  .num.reserved { background: var(--reserved-bg); color: var(--reserved-fg); border-color: var(--reserved-border); cursor: not-allowed; opacity: .88; }
  .num.paid { background: var(--paid-bg); color: var(--paid-fg); border-color: var(--paid-border); cursor: not-allowed; opacity: .72; text-decoration: line-through; }
  .num.requested { background: var(--req-bg); color: var(--req-fg); border: 1.5px dashed var(--req-border); cursor: not-allowed; opacity: .9; }
  .num.dimmed { opacity: .2; }
  .num .sub { font-size: 8.5px; font-weight: 700; text-transform: uppercase; letter-spacing: .02em; margin-top: 1px; line-height: 1; }
  .legend { display: flex; flex-wrap: wrap; gap: 10px; justify-content: center; margin-top: 12px; font-size: 12px; color: var(--muted); font-weight: 600; }
  .legend i { display: inline-block; width: 11px; height: 11px; border-radius: 4px; margin-right: 4px; vertical-align: -1px; }
  .sticky-bar { position: fixed; left: 0; right: 0; bottom: 0; padding: 12px 14px calc(12px + env(safe-area-inset-bottom)); background: color-mix(in srgb, var(--surface) 94%, transparent); backdrop-filter: blur(12px); border-top: 1px solid var(--border); box-shadow: 0 -8px 28px rgba(0,0,0,.14); z-index: 20; transform: translateY(120%); transition: transform .2s ease; }
  .sticky-bar.visible { transform: translateY(0); }
  .sticky-inner { max-width: 560px; margin: 0 auto; display: flex; align-items: center; justify-content: space-between; gap: 12px; }
  .sel-info { min-width: 0; }
  .sel-info strong { display: block; font-size: 16px; }
  .sel-info small { display: block; color: var(--muted); font-size: 12px; white-space: nowrap; overflow: hidden; text-overflow: ellipsis; max-width: 250px; }
  .cta { border: none; border-radius: 14px; background: var(--accent); color: var(--accent-text); font-weight: 800; font-size: 15px; padding: 13px 20px; cursor: pointer; flex-shrink: 0; }
  .cta:disabled { opacity: .6; cursor: wait; }
  .modal-backdrop { position: fixed; inset: 0; background: rgba(0,0,0,.55); display: none; align-items: flex-end; justify-content: center; z-index: 40; padding: 0; }
  @media (min-width: 520px) { .modal-backdrop { align-items: center; padding: 16px; } }
  .modal-backdrop.open { display: flex; }
  .modal { width: 100%; max-width: 480px; background: var(--surface); border-radius: 24px 24px 0 0; border: 1px solid var(--border); padding: 20px 18px calc(22px + env(safe-area-inset-bottom)); box-shadow: 0 -10px 40px rgba(0,0,0,.3); max-height: 92vh; overflow-y: auto; }
  @media (min-width: 520px) { .modal { border-radius: 24px; padding: 22px; } }
  .modal h2 { margin: 0 0 6px; font-size: 20px; }
  .modal p.sub { margin: 0 0 14px; color: var(--muted); font-size: 13.5px; }
  .chips { display: flex; flex-wrap: wrap; gap: 6px; margin-bottom: 14px; }
  .chip-num { padding: 5px 10px; border-radius: 10px; background: var(--accent-soft); color: var(--accent); font-weight: 800; font-size: 13.5px; }
  label { display: block; font-size: 12.5px; font-weight: 700; margin: 10px 0 5px; color: var(--text); }
  input, textarea { width: 100%; border: 1.5px solid var(--border); border-radius: 12px; padding: 11px 12px; font-size: 15px; background: var(--surface-2); color: var(--text); outline: none; font-family: inherit; }
  input:focus, textarea:focus { border-color: var(--accent); }
  .row-actions { display: flex; gap: 10px; margin-top: 16px; }
  .btn-ghost { flex: 1; border: 1px solid var(--border); background: var(--surface-2); color: var(--text); border-radius: 14px; font-weight: 700; font-size: 14px; padding: 13px; cursor: pointer; }
  .btn-primary { flex: 2; border: none; background: var(--accent); color: var(--accent-text); border-radius: 14px; font-weight: 800; font-size: 15px; padding: 13px; cursor: pointer; }
  .btn-wa { display: inline-flex; align-items: center; justify-content: center; gap: 8px; width: 100%; text-decoration: none; margin-top: 10px; border-radius: 14px; background: #25d366; color: #062812; font-weight: 800; padding: 13px; font-size: 14.5px; }
  .alert { padding: 11px 13px; border-radius: 12px; font-size: 13.5px; font-weight: 600; margin-top: 10px; display: none; }
  .alert.error { display: block; background: var(--paid-bg); color: var(--paid-fg); border: 1px solid var(--paid-border); }
  .alert.success { display: block; background: var(--accent-soft); color: var(--accent); }
  .toast { position: fixed; top: 14px; left: 50%; transform: translateX(-50%); background: #10201a; color: #fff; padding: 10px 16px; border-radius: 999px; font-size: 13px; font-weight: 700; z-index: 60; opacity: 0; pointer-events: none; transition: opacity .2s ease; box-shadow: 0 8px 20px rgba(0,0,0,.3); }
  .toast.show { opacity: 1; }
  .footer-note { text-align: center; color: var(--muted); font-size: 12px; margin-top: 16px; }
</style>
</head>
<body>
<div class="toast" id="toast"></div>
<div class="wrap">
  <div class="topbar">
    <div class="brand"><span class="brand-dot"></span>RifaPro · En vivo</div>
    <div style="display:flex;gap:8px">
      <button class="icon-btn" id="refreshBtn" type="button" title="Actualizar">↻ Actualizar</button>
      <button class="icon-btn" id="themeBtn" type="button" title="Cambiar tema">🌙</button>
    </div>
  </div>

  <div class="hero">
    <div class="hero-img-wrap" id="imgWrap" style="display:none">
      <img class="hero-img" id="heroImg" alt="Imagen de la rifa" />
    </div>
    <div class="hero-body">
      <h1 class="title" id="rTitle">${titleEsc}</h1>
      <p class="desc" id="rDesc" style="display:none"></p>
      <div class="meta-row" id="metaRow">
        <span class="pill pill-price" id="rPrice">${priceText} c/u</span>
        ${prizeEsc ? `<span class="pill" id="rPrize">🎁 ${prizeEsc}</span>` : ""}
      </div>
      <div id="winnerWrap"></div>
      <div id="payWrap"></div>
    </div>
  </div>

  <div class="stats">
    <div class="stat"><b id="cntFree" style="color:var(--accent)">0</b><span>Libres</span></div>
    <div class="stat"><b id="cntReq" style="color:var(--req-fg)">0</b><span>Solicit.</span></div>
    <div class="stat"><b id="cntRes" style="color:var(--reserved-fg)">0</b><span>Reserv.</span></div>
    <div class="stat"><b id="cntPaid" style="color:var(--paid-fg)">0</b><span>Pagados</span></div>
  </div>

  <div class="toolbar">
    <div class="toolbar-left">
      <button class="chip-filter active" data-filter="ALL" type="button">Todos</button>
      <button class="chip-filter" data-filter="FREE" type="button">Solo libres</button>
    </div>
    <div style="display:flex;gap:6px">
      <button class="icon-btn" id="randomBtn" type="button">🎲 Al azar</button>
      <button class="icon-btn" id="clearBtn" type="button" style="display:none">Limpiar</button>
    </div>
  </div>

  <div class="grid-card">
    <div class="grid" id="grid"></div>
    <div class="legend">
      <span><i style="background:var(--accent-soft);border:1px solid var(--border)"></i>Libre</span>
      <span><i style="background:var(--selected)"></i>Elegido</span>
      <span><i style="background:var(--req-bg);border:1px dashed var(--req-border)"></i>Solicitado</span>
      <span><i style="background:var(--reserved-bg);border:1px solid var(--reserved-border)"></i>Reservado</span>
      <span><i style="background:var(--paid-bg);border:1px solid var(--paid-border)"></i>Pagado</span>
    </div>
  </div>

  <p class="footer-note" id="footerInfo">Selecciona los números disponibles que quieras y envía tu solicitud al organizador.</p>
</div>

<div class="sticky-bar" id="stickyBar">
  <div class="sticky-inner">
    <div class="sel-info">
      <strong id="selTotal">₡0</strong>
      <small id="selList">0 números seleccionados</small>
    </div>
    <button class="cta" id="openModalBtn" type="button">Enviar solicitud</button>
  </div>
</div>

<div class="modal-backdrop" id="modalBackdrop">
  <div class="modal" id="modalForm">
    <h2>Confirmar solicitud</h2>
    <p class="sub">El organizador recibirá una notificación en RifaPro para apartar tus números.</p>
    <div class="chips" id="modalChips"></div>
    <div class="pill pill-price" id="modalTotal" style="margin-bottom:8px"></div>
    <label for="buyerName">Tu nombre *</label>
    <input id="buyerName" type="text" maxlength="80" placeholder="Ej: María Rodríguez" autocomplete="name" />
    <label for="buyerPhone">Teléfono / WhatsApp (opcional)</label>
    <input id="buyerPhone" type="tel" maxlength="30" placeholder="Ej: 8888-8888" autocomplete="tel" />
    <label for="buyerNote">Nota o comprobante (opcional)</label>
    <textarea id="buyerNote" rows="2" maxlength="240" placeholder="Ej: Te envío SINPE apenas me confirmes"></textarea>
    <div class="alert error" id="formError"></div>
    <div class="row-actions">
      <button class="btn-ghost" id="closeModalBtn" type="button">Cancelar</button>
      <button class="btn-primary" id="submitBtn" type="button">Enviar solicitud</button>
    </div>
  </div>
  <div class="modal" id="modalDone" style="display:none;text-align:center">
    <div style="font-size:44px;margin-bottom:6px">✅</div>
    <h2>¡Solicitud enviada!</h2>
    <p class="sub" id="doneSummary"></p>
    <div class="chips" id="doneChips" style="justify-content:center"></div>
    <div id="waWrap"></div>
    <div class="row-actions">
      <button class="btn-primary" id="doneCloseBtn" type="button">Listo</button>
    </div>
  </div>
</div>

<script>
(() => {
  let raffle = ${safeJson};
  const selected = new Set();
  let filterMode = "ALL";

  const prefersDark = window.matchMedia && window.matchMedia("(prefers-color-scheme: dark)").matches;
  const savedTheme = localStorage.getItem("rifapro_theme");
  function applyTheme(t) {
    document.documentElement.setAttribute("data-theme", t);
    document.getElementById("themeBtn").textContent = t === "dark" ? "☀️" : "🌙";
  }
  applyTheme(savedTheme || (prefersDark ? "dark" : "light"));
  document.getElementById("themeBtn").onclick = () => {
    const next = document.documentElement.getAttribute("data-theme") === "dark" ? "light" : "dark";
    localStorage.setItem("rifapro_theme", next);
    applyTheme(next);
  };

  function showToast(msg) {
    const el = document.getElementById("toast");
    el.textContent = msg;
    el.classList.add("show");
    clearTimeout(showToast._t);
    showToast._t = setTimeout(() => el.classList.remove("show"), 2600);
  }

  function formatMoney(amount, currency) {
    const n = Number(amount || 0);
    if (currency === "USD") return "$" + n.toFixed(2).replace(/\\B(?=(\\d{3})+(?!\\d))/g, ",");
    if (currency === "EUR") return "€" + n.toFixed(2).replace(/\\B(?=(\\d{3})+(?!\\d))/g, ",");
    return "₡" + Math.round(n).toString().replace(/\\B(?=(\\d{3})+(?!\\d))/g, ".");
  }

  function renderHeader() {
    document.title = raffle.title + " — RifaPro";
    document.getElementById("rTitle").textContent = raffle.title;
    const descEl = document.getElementById("rDesc");
    if (raffle.description) { descEl.textContent = raffle.description; descEl.style.display = "block"; }
    else descEl.style.display = "none";

    const imgWrap = document.getElementById("imgWrap");
    if (raffle.hasImage) {
      const heroImg = document.getElementById("heroImg");
      heroImg.src = "/r/" + encodeURIComponent(raffle.shareCode) + "/image?v=" + raffle.updatedAt;
      imgWrap.style.display = "block";
    } else {
      imgWrap.style.display = "none";
    }

    const metaRow = document.getElementById("metaRow");
    metaRow.innerHTML = "";
    const addPill = (text, cls) => {
      const s = document.createElement("span");
      s.className = "pill" + (cls ? " " + cls : "");
      s.textContent = text;
      metaRow.appendChild(s);
    };
    addPill(formatMoney(raffle.ticketPrice, raffle.currency) + " c/u", "pill-price");
    if (raffle.prize) addPill("🎁 " + raffle.prize);
    if (raffle.drawDate) addPill("📅 " + raffle.drawDate);
    if (raffle.organizerName) addPill("👤 " + raffle.organizerName);

    const wWrap = document.getElementById("winnerWrap");
    wWrap.innerHTML = "";
    if (raffle.winnerNumber) {
      const wb = document.createElement("div");
      wb.className = "winner-banner";
      wb.innerHTML = "<span>🏆 Número ganador</span><span style='font-size:20px'>#" + raffle.winnerNumber + "</span>";
      wWrap.appendChild(wb);
    }

    const pWrap = document.getElementById("payWrap");
    pWrap.innerHTML = "";
    if (raffle.paymentInfo) {
      const pb = document.createElement("div");
      pb.className = "pay-box";
      const left = document.createElement("div");
      const sm = document.createElement("small");
      sm.textContent = "Información de pago";
      const sp = document.createElement("span");
      sp.textContent = raffle.paymentInfo;
      left.appendChild(sm); left.appendChild(sp);
      const cb = document.createElement("button");
      cb.className = "copy-btn";
      cb.type = "button";
      cb.textContent = "Copiar";
      cb.onclick = async () => {
        try { await navigator.clipboard.writeText(raffle.paymentInfo); showToast("Datos de pago copiados"); }
        catch { showToast("No se pudo copiar"); }
      };
      pb.appendChild(left); pb.appendChild(cb);
      pWrap.appendChild(pb);
    }

    document.getElementById("cntFree").textContent = raffle.counts.free;
    document.getElementById("cntReq").textContent = raffle.counts.requested;
    document.getElementById("cntRes").textContent = raffle.counts.reserved;
    document.getElementById("cntPaid").textContent = raffle.counts.paid;
  }

  function renderGrid() {
    const grid = document.getElementById("grid");
    grid.innerHTML = "";
    for (let i = 0; i < 100; i++) {
      const num = String(i).padStart(2, "0");
      const st = raffle.numbers[num] || "FREE";
      if (st !== "FREE" && selected.has(num)) selected.delete(num);

      const btn = document.createElement("button");
      btn.type = "button";
      btn.className = "num";
      const isSelected = selected.has(num);

      if (isSelected) btn.classList.add("selected");
      else if (st === "PAID") btn.classList.add("paid");
      else if (st === "RESERVED") btn.classList.add("reserved");
      else if (st === "REQUESTED") btn.classList.add("requested");
      else btn.classList.add("free");

      if (filterMode === "FREE" && st !== "FREE") btn.classList.add("dimmed");

      const top = document.createElement("span");
      top.textContent = num;
      btn.appendChild(top);

      if (!isSelected && st !== "FREE") {
        const sub = document.createElement("span");
        sub.className = "sub";
        sub.textContent = st === "PAID" ? "PAG" : st === "RESERVED" ? "RES" : "SOL";
        btn.appendChild(sub);
      }

      if (st === "FREE") {
        btn.onclick = () => {
          if (selected.has(num)) selected.delete(num);
          else selected.add(num);
          renderGrid();
          updateBar();
        };
      } else {
        btn.disabled = true;
      }
      grid.appendChild(btn);
    }
    updateBar();
  }

  function updateBar() {
    const arr = Array.from(selected).sort();
    const bar = document.getElementById("stickyBar");
    const clearBtn = document.getElementById("clearBtn");
    if (arr.length === 0) {
      bar.classList.remove("visible");
      clearBtn.style.display = "none";
      return;
    }
    bar.classList.add("visible");
    clearBtn.style.display = "inline-flex";
    const total = arr.length * Number(raffle.ticketPrice || 0);
    document.getElementById("selTotal").textContent = formatMoney(total, raffle.currency);
    document.getElementById("selList").textContent = arr.length + (arr.length === 1 ? " número: " : " números: ") + arr.join(", ");
  }

  async function refreshRaffle(silent) {
    try {
      const res = await fetch("/api/public/raffles/" + encodeURIComponent(raffle.shareCode), { cache: "no-store" });
      if (!res.ok) return;
      const data = await res.json();
      if (data.ok && data.raffle) {
        raffle = data.raffle;
        renderHeader();
        renderGrid();
        if (!silent) showToast("Números actualizados");
      }
    } catch {
      if (!silent) showToast("Sin conexión para actualizar");
    }
  }

  document.getElementById("refreshBtn").onclick = () => refreshRaffle(false);
  document.getElementById("clearBtn").onclick = () => { selected.clear(); renderGrid(); };
  document.getElementById("randomBtn").onclick = () => {
    const avail = [];
    for (let i = 0; i < 100; i++) {
      const n = String(i).padStart(2, "0");
      if ((raffle.numbers[n] || "FREE") === "FREE" && !selected.has(n)) avail.push(n);
    }
    if (avail.length === 0) return showToast("No quedan números libres");
    const pick = avail[Math.floor(Math.random() * avail.length)];
    selected.add(pick);
    renderGrid();
    showToast("Número al azar: " + pick);
  };

  document.querySelectorAll(".chip-filter").forEach(btn => {
    btn.onclick = () => {
      document.querySelectorAll(".chip-filter").forEach(b => b.classList.remove("active"));
      btn.classList.add("active");
      filterMode = btn.dataset.filter;
      renderGrid();
    };
  });

  const backdrop = document.getElementById("modalBackdrop");
  const modalForm = document.getElementById("modalForm");
  const modalDone = document.getElementById("modalDone");
  const formError = document.getElementById("formError");

  function openModal() {
    const arr = Array.from(selected).sort();
    if (arr.length === 0) return;
    formError.style.display = "none";
    modalForm.style.display = "block";
    modalDone.style.display = "none";
    const chips = document.getElementById("modalChips");
    chips.innerHTML = "";
    arr.forEach(n => {
      const s = document.createElement("span"); s.className = "chip-num"; s.textContent = "#" + n; chips.appendChild(s);
    });
    const total = arr.length * Number(raffle.ticketPrice || 0);
    document.getElementById("modalTotal").textContent = "Total: " + formatMoney(total, raffle.currency) + " (" + arr.length + " × " + formatMoney(raffle.ticketPrice, raffle.currency) + ")";
    backdrop.classList.add("open");
  }
  function closeModal() { backdrop.classList.remove("open"); }

  document.getElementById("openModalBtn").onclick = openModal;
  document.getElementById("closeModalBtn").onclick = closeModal;
  document.getElementById("doneCloseBtn").onclick = closeModal;
  backdrop.onclick = (e) => { if (e.target === backdrop) closeModal(); };

  document.getElementById("submitBtn").onclick = async () => {
    const arr = Array.from(selected).sort();
    const buyerName = document.getElementById("buyerName").value.trim();
    const buyerPhone = document.getElementById("buyerPhone").value.trim();
    const note = document.getElementById("buyerNote").value.trim();
    formError.style.display = "none";

    if (buyerName.length < 2) {
      formError.textContent = "Por favor escribe tu nombre.";
      formError.style.display = "block";
      return;
    }

    const btn = document.getElementById("submitBtn");
    btn.disabled = true;
    btn.textContent = "Enviando...";

    try {
      const res = await fetch("/api/public/raffles/" + encodeURIComponent(raffle.shareCode) + "/requests", {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ numbers: arr, buyerName, buyerPhone, note })
      });
      const data = await res.json();
      if (!res.ok || !data.ok) {
        formError.textContent = data.error || "No se pudo enviar la solicitud.";
        formError.style.display = "block";
        if (res.status === 409) refreshRaffle(true);
        return;
      }

      // Success!
      const total = data.request.totalAmount;
      selected.clear();
      await refreshRaffle(true);

      modalForm.style.display = "none";
      modalDone.style.display = "block";
      document.getElementById("doneSummary").textContent =
        "Hola " + buyerName + ", tu solicitud por " + formatMoney(total, data.request.currency) + " fue enviada al organizador. Te avisará cuando quede confirmada.";
      const dChips = document.getElementById("doneChips");
      dChips.innerHTML = "";
      data.request.numbers.forEach(n => {
        const s = document.createElement("span"); s.className = "chip-num"; s.textContent = "#" + n; dChips.appendChild(s);
      });

      const waWrap = document.getElementById("waWrap");
      waWrap.innerHTML = "";
      const phoneDigits = String(raffle.organizerPhone || "").replace(/[^0-9]/g, "");
      if (phoneDigits.length >= 7) {
        const waMsg = "Hola! Acabo de solicitar en RifaPro los números *" + data.request.numbers.join(", ") +
          "* para la rifa *" + raffle.title + "* (" + formatMoney(total, data.request.currency) + "). Mi nombre es " + buyerName + ".";
        const a = document.createElement("a");
        a.className = "btn-wa";
        a.href = "https://wa.me/" + phoneDigits + "?text=" + encodeURIComponent(waMsg);
        a.target = "_blank";
        a.rel = "noopener";
        a.textContent = "💬 Confirmar también por WhatsApp";
        waWrap.appendChild(a);
      }
    } catch {
      formError.textContent = "Error de conexión. Intenta de nuevo.";
      formError.style.display = "block";
    } finally {
      btn.disabled = false;
      btn.textContent = "Enviar solicitud";
    }
  };

  renderHeader();
  renderGrid();
  setInterval(() => { if (!document.hidden) refreshRaffle(true); }, 15000);
})();
</script>
</body>
</html>`;

  return new Response(html, {
    status: 200,
    headers: {
      "Content-Type": "text/html; charset=utf-8",
      "Cache-Control": "no-store",
    },
  });
}

export default {
  async fetch(request, env) {
    if (request.method === "OPTIONS") {
      return new Response(null, { status: 204, headers: CORS_HEADERS });
    }

    const url = new URL(request.url);
    const path = url.pathname.replace(/\/+$/, "") || "/";

    try {
      if (path === "/" && request.method === "GET") {
        return renderLandingPage(env.GITHUB_REPO || "farrietap202/rifa-pro");
      }
      if (path === "/health" && request.method === "GET") {
        return jsonResponse({ ok: true, service: "rifapro-api", ts: Date.now() });
      }
      if (path === "/api/version" && request.method === "GET") {
        return await handleVersion(env);
      }

      // Public interactive page: GET /r/:code
      const pageMatch = path.match(/^\/r\/([A-Za-z0-9_-]{6,24})$/);
      if (pageMatch && request.method === "GET") {
        const shareCode = pageMatch[1];
        const row = await env.DB.prepare(
          "SELECT share_code, data_json, (image_blob IS NOT NULL AND length(image_blob) > 0) AS has_image, updated_at FROM raffles WHERE share_code = ?"
        )
          .bind(shareCode)
          .first();
        if (!row) return renderNotFoundPage();
        const pendingSet = await getPendingNumbersSet(env, shareCode);
        return renderRafflePage(sanitizePublicRaffle(shareCode, row, pendingSet));
      }

      // Public image: GET /r/:code/image
      const imgMatch = path.match(/^\/r\/([A-Za-z0-9_-]{6,24})\/image$/);
      if (imgMatch && request.method === "GET") {
        return await handleGetRaffleImage(env, imgMatch[1]);
      }

      // Public API: GET /api/public/raffles/:code
      const pubGetMatch = path.match(/^\/api\/public\/raffles\/([A-Za-z0-9_-]{6,24})$/);
      if (pubGetMatch && request.method === "GET") {
        return await handlePublicGetRaffle(env, pubGetMatch[1]);
      }

      // Public API: POST /api/public/raffles/:code/requests
      const pubReqMatch = path.match(/^\/api\/public\/raffles\/([A-Za-z0-9_-]{6,24})\/requests$/);
      if (pubReqMatch && request.method === "POST") {
        return await handleSubmitRequest(request, env, pubReqMatch[1]);
      }

      // Owner API: PUT/DELETE /api/raffles/:code
      const adminRaffleMatch = path.match(/^\/api\/raffles\/([A-Za-z0-9_-]{6,24})$/);
      if (adminRaffleMatch) {
        if (request.method === "PUT") {
          return await handleUpsertRaffle(request, env, adminRaffleMatch[1]);
        }
        if (request.method === "DELETE") {
          return await handleDeleteRaffle(request, env, adminRaffleMatch[1]);
        }
      }

      // Owner API: GET /api/raffles/:code/requests
      const adminReqsMatch = path.match(/^\/api\/raffles\/([A-Za-z0-9_-]{6,24})\/requests$/);
      if (adminReqsMatch && request.method === "GET") {
        return await handleListRequests(request, env, adminReqsMatch[1]);
      }

      // Owner API: POST /api/raffles/:code/requests/:reqId/resolve
      const resolveMatch = path.match(
        /^\/api\/raffles\/([A-Za-z0-9_-]{6,24})\/requests\/([A-Za-z0-9_-]{8,64})\/resolve$/
      );
      if (resolveMatch && request.method === "POST") {
        return await handleResolveRequest(request, env, resolveMatch[1], resolveMatch[2]);
      }

      return errorResponse("Ruta no encontrada.", 404, "NOT_FOUND");
    } catch (err) {
      console.error(JSON.stringify({ event: "unhandled_error", path, method: request.method, error: String(err) }));
      return errorResponse("Error interno del servidor.", 500, "INTERNAL_ERROR");
    }
  },
};
