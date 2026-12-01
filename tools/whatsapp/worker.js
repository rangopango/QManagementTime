// QNow WhatsApp sender: a free Cloudflare Worker.
//
// How it stays free: the customer sends QNow one WhatsApp message (the app types it for them,
// with a one-time code). That opens WhatsApp's free 24-hour customer-service window, in which
// plain text replies cost nothing. Every minute this worker checks the linked tokens and sends:
//   booked  ->  your turn is close (2 or fewer ahead)  ->  it's your turn  ->  thanks / skipped / cancelled
// Reply STOP to turn updates off.
//
// Secrets (set with `npx wrangler secret put NAME`, never committed):
//   WA_TOKEN         Meta WhatsApp access token
//   WA_PHONE_ID      Meta "Phone number ID" of the QNow WhatsApp number
//   WA_APP_SECRET    Meta app secret (checks that webhook calls really come from Meta)
//   WA_VERIFY_TOKEN  any password you choose; typed into Meta's webhook setup too
//   FIREBASE_SA      the Firebase service-account JSON (whole file contents)

const GRAPH = 'https://graph.facebook.com/v23.0';
const MAX_PER_RUN = 20; // Cloudflare free plan: at most 50 outgoing calls per run.
const WINDOW_MS = 23 * 60 * 60 * 1000; // stay inside WhatsApp's free 24 h window

export default {
  async fetch(request, env) {
    const url = new URL(request.url);
    if (url.pathname !== '/webhook') return new Response('QNow WhatsApp sender is running.');

    // Meta checks the webhook once when you set it up.
    if (request.method === 'GET') {
      const ok = url.searchParams.get('hub.mode') === 'subscribe' && url.searchParams.get('hub.verify_token') === env.WA_VERIFY_TOKEN;
      return ok ? new Response(url.searchParams.get('hub.challenge')) : new Response('Forbidden', { status: 403 });
    }
    if (request.method !== 'POST') return new Response('Not allowed', { status: 405 });

    const raw = await request.text();
    if (!(await validSignature(raw, request.headers.get('x-hub-signature-256'), env.WA_APP_SECRET))) {
      return new Response('Bad signature', { status: 401 });
    }
    const body = JSON.parse(raw);
    for (const entry of body.entry ?? []) {
      for (const change of entry.changes ?? []) {
        for (const msg of change.value?.messages ?? []) {
          try { await onMessage(env, msg); } catch (e) { console.log('message failed', e.stack || e); }
        }
      }
    }
    return new Response('OK');
  },

  // Every minute (see wrangler.toml).
  async scheduled(_event, env, ctx) {
    ctx.waitUntil(checkAll(env));
  },
};

// ------------------------------------------------------------------ incoming messages

async function onMessage(env, msg) {
  const from = msg.from; // the customer's WhatsApp number
  const text = (msg.text?.body ?? msg.button?.text ?? '').trim();
  const db = await firestore(env);

  if (/^stop$/i.test(text)) {
    const links = await db.query('waLinks', [['phone', 'EQUAL', { stringValue: from }], ['active', 'EQUAL', { booleanValue: true }]]);
    for (const l of links) await db.patch(`waLinks/${l.id}`, { active: { booleanValue: false } });
    return send(env, from, 'Okay, QNow WhatsApp updates are turned off. You will still get alerts in the app.');
  }

  const code = text.match(/code[:\s]*([A-Z2-9]{8})/i)?.[1]?.toUpperCase();
  if (!code) {
    return send(env, from, 'Hi! To get queue updates here, open your token in the QNow app and tap "Send on WhatsApp".');
  }
  const link = await db.get(`waLinks/${code}`);
  const createdAt = link && Date.parse(val(link, 'createdAt'));
  if (!link || (val(link, 'phone') && val(link, 'phone') !== from) || Date.now() - createdAt > 3 * 60 * 60 * 1000) {
    return send(env, from, 'Sorry, this code is not valid any more. Please open your token in the QNow app and tap "Send on WhatsApp" again.');
  }
  if (val(link, 'active')) return; // already linked: ignore repeats

  const businessId = val(link, 'businessId');
  const tokenId = val(link, 'tokenId');
  const [biz, token] = await Promise.all([db.get(`businesses/${businessId}`), db.get(`businesses/${businessId}/tokens/${tokenId}`)]);
  if (!biz || !token) return send(env, from, 'Sorry, we could not find that token. Please try again from the QNow app.');

  const fields = {
    phone: { stringValue: from },
    active: { booleanValue: true },
    stage: { integerValue: '0' },
    linkedAt: { timestampValue: new Date().toISOString() },
    shopName: { stringValue: String(val(biz, 'name') ?? 'the shop').replace(/^\[Bot\]\s*/, '') },
    number: { integerValue: String(val(token, 'number')) },
    dayKey: { integerValue: String(val(token, 'dayKey')) },
  };
  await db.patch(`waLinks/${code}`, fields);
  await update(env, db, { id: code, fields: { ...link.fields, ...fields } }, token);
}

// ------------------------------------------------------------------ queue updates

async function checkAll(env) {
  const db = await firestore(env);
  const links = await db.query('waLinks', [['active', 'EQUAL', { booleanValue: true }]], MAX_PER_RUN);
  for (const link of links) {
    try { await update(env, db, link); } catch (e) { console.log('update failed', link.id, e.stack || e); }
  }
}

/** Sends the next message this token has reached, if any, and records it. */
async function update(env, db, link, tokenDoc) {
  const phone = val(link, 'phone');
  const shop = val(link, 'shopName');
  const n = Number(val(link, 'number'));
  const stage = Number(val(link, 'stage') ?? 0);
  const businessId = val(link, 'businessId');

  if (Date.now() - Date.parse(val(link, 'linkedAt')) > WINDOW_MS) {
    return db.patch(`waLinks/${link.id}`, { active: { booleanValue: false } });
  }
  const token = tokenDoc ?? (await db.get(`businesses/${businessId}/tokens/${val(link, 'tokenId')}`));
  if (!token) return db.patch(`waLinks/${link.id}`, { active: { booleanValue: false } });
  const status = val(token, 'status');

  let message = null;
  let next = stage;
  let done = false;

  if (status === 'WAITING') {
    const ahead = await db.count(`businesses/${businessId}`, 'tokens', [
      ['dayKey', 'EQUAL', { integerValue: String(val(link, 'dayKey')) }],
      ['status', 'EQUAL', { stringValue: 'WAITING' }],
      ['number', 'LESS_THAN', { integerValue: String(n) }],
    ]);
    const aheadText = ahead === 0 ? 'You are next in line.' : `${ahead} ${ahead === 1 ? 'person is' : 'people are'} ahead of you.`;
    if (stage < 1) {
      message = `✅ Booked! Token #${n} at ${shop}.\n${aheadText}\n` +
        (ahead <= 2 ? 'Your turn is close, please start heading to the shop.' : 'We will message you when your turn is close.') +
        '\n\nReply STOP to turn off these updates.';
      next = ahead <= 2 ? 2 : 1;
    } else if (stage < 2 && ahead <= 2) {
      message = `⏰ Your turn is close at ${shop}.\n${aheadText}\nPlease start heading to the shop now.`;
      next = 2;
    }
  } else if (status === 'SERVING' || status === 'GRACE') {
    if (stage < 3) {
      message = `💈 It's your turn! Token #${n} at ${shop}.\nPlease go to the counter now.`;
      next = 3;
    }
  } else if (status === 'DONE') {
    message = `🙏 Thank you for visiting ${shop}! You can rate your visit in the QNow app.`;
    done = true;
  } else if (status === 'NO_SHOW') {
    message = `Token #${n} at ${shop} was skipped because you were not there in time. You can book again in the QNow app.`;
    done = true;
  } else if (status === 'CANCELLED') {
    message = `Token #${n} at ${shop} is cancelled. WhatsApp updates for it are now off.`;
    done = true;
  }

  if (message) await send(env, phone, message);
  if (done) return db.patch(`waLinks/${link.id}`, { active: { booleanValue: false }, stage: { integerValue: '9' } });
  if (next !== stage) return db.patch(`waLinks/${link.id}`, { stage: { integerValue: String(next) } });
}

// ------------------------------------------------------------------ WhatsApp

async function send(env, to, text) {
  const r = await fetch(`${GRAPH}/${env.WA_PHONE_ID}/messages`, {
    method: 'POST',
    headers: { Authorization: `Bearer ${env.WA_TOKEN}`, 'Content-Type': 'application/json' },
    body: JSON.stringify({ messaging_product: 'whatsapp', to, type: 'text', text: { body: text } }),
  });
  if (!r.ok) console.log('WhatsApp send failed', r.status, await r.text());
}

async function validSignature(raw, header, secret) {
  if (!header || !secret) return false;
  const key = await crypto.subtle.importKey('raw', new TextEncoder().encode(secret), { name: 'HMAC', hash: 'SHA-256' }, false, ['sign']);
  const sig = new Uint8Array(await crypto.subtle.sign('HMAC', key, new TextEncoder().encode(raw)));
  const hex = [...sig].map((b) => b.toString(16).padStart(2, '0')).join('');
  const given = header.replace(/^sha256=/, '');
  if (given.length !== hex.length) return false;
  let diff = 0;
  for (let i = 0; i < hex.length; i++) diff |= hex.charCodeAt(i) ^ given.charCodeAt(i);
  return diff === 0;
}

// ------------------------------------------------------------------ Firestore (REST, service account)

/** Plain value of a Firestore REST field. */
function val(doc, name) {
  const f = doc?.fields?.[name];
  if (!f) return undefined;
  if ('stringValue' in f) return f.stringValue;
  if ('integerValue' in f) return Number(f.integerValue);
  if ('booleanValue' in f) return f.booleanValue;
  if ('timestampValue' in f) return f.timestampValue;
  if ('doubleValue' in f) return f.doubleValue;
  if ('nullValue' in f) return null;
  return undefined;
}

let cachedToken = null;

async function firestore(env) {
  const sa = JSON.parse(env.FIREBASE_SA);
  const base = `https://firestore.googleapis.com/v1/projects/${sa.project_id}/databases/(default)/documents`;
  const token = await accessToken(sa);
  const call = async (path, init = {}) => {
    const r = await fetch(path.startsWith('http') ? path : `${base}/${path}`, {
      ...init, headers: { Authorization: `Bearer ${token}`, 'Content-Type': 'application/json' },
    });
    if (r.status === 404) return null;
    if (!r.ok) throw new Error(`Firestore ${r.status}: ${await r.text()}`);
    return r.json();
  };
  const where = (filters) => ({
    compositeFilter: { op: 'AND', filters: filters.map(([field, op, value]) => ({ fieldFilter: { field: { fieldPath: field }, op, value } })) },
  });
  const idOf = (doc) => doc.name.split('/').pop();
  return {
    get: async (path) => call(path),
    patch: (path, fields) => {
      const mask = Object.keys(fields).map((k) => `updateMask.fieldPaths=${encodeURIComponent(k)}`).join('&');
      return call(`${path}?${mask}&currentDocument.exists=true`, { method: 'PATCH', body: JSON.stringify({ fields }) });
    },
    query: async (collection, filters, limit = 50) => {
      const rows = await call(`${base}:runQuery`, {
        method: 'POST',
        body: JSON.stringify({ structuredQuery: { from: [{ collectionId: collection }], where: where(filters), limit } }),
      });
      return (rows ?? []).filter((r) => r.document).map((r) => ({ id: idOf(r.document), ...r.document }));
    },
    count: async (parent, collection, filters) => {
      const rows = await call(`${base}/${parent}:runAggregationQuery`, {
        method: 'POST',
        body: JSON.stringify({
          structuredAggregationQuery: {
            structuredQuery: { from: [{ collectionId: collection }], where: where(filters) },
            aggregations: [{ alias: 'n', count: {} }],
          },
        }),
      });
      return Number(rows?.[0]?.result?.aggregateFields?.n?.integerValue ?? 0);
    },
  };
}

async function accessToken(sa) {
  if (cachedToken && cachedToken.expires > Date.now() + 60_000) return cachedToken.value;
  const now = Math.floor(Date.now() / 1000);
  const b64 = (obj) => btoa(JSON.stringify(obj)).replace(/=+$/, '').replace(/\+/g, '-').replace(/\//g, '_');
  const unsigned = `${b64({ alg: 'RS256', typ: 'JWT' })}.${b64({
    iss: sa.client_email, scope: 'https://www.googleapis.com/auth/datastore',
    aud: 'https://oauth2.googleapis.com/token', iat: now, exp: now + 3600,
  })}`;
  const der = Uint8Array.from(atob(sa.private_key.replace(/-----[^-]+-----/g, '').replace(/\s/g, '')), (c) => c.charCodeAt(0));
  const key = await crypto.subtle.importKey('pkcs8', der, { name: 'RSASSA-PKCS1-v1_5', hash: 'SHA-256' }, false, ['sign']);
  const sig = new Uint8Array(await crypto.subtle.sign('RSASSA-PKCS1-v1_5', key, new TextEncoder().encode(unsigned)));
  const jwt = `${unsigned}.${btoa(String.fromCharCode(...sig)).replace(/=+$/, '').replace(/\+/g, '-').replace(/\//g, '_')}`;
  const r = await fetch('https://oauth2.googleapis.com/token', {
    method: 'POST',
    headers: { 'Content-Type': 'application/x-www-form-urlencoded' },
    body: `grant_type=urn%3Aietf%3Aparams%3Aoauth%3Agrant-type%3Ajwt-bearer&assertion=${jwt}`,
  });
  const j = await r.json();
  if (!j.access_token) throw new Error('Google sign-in for Firestore failed: ' + JSON.stringify(j));
  cachedToken = { value: j.access_token, expires: Date.now() + j.expires_in * 1000 };
  return j.access_token;
}
