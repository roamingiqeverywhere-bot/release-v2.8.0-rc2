#!/usr/bin/env node
/**
 * Local Firebase Storage Security Rules Verification Suite (Phase 2 STR-02).
 * Runs strictly against the LOCAL Firebase Storage Emulator (127.0.0.1:9199) —
 * NEVER touches or deploys to production Firebase!
 */
import assert from 'node:assert/strict';

const HOST = 'http://127.0.0.1:9199';
const BUCKET = 'gen-lang-client-0216358619.firebasestorage.app';

// Minimal unsigned emulator JWT helper supported by Firebase Storage Emulator
function makeEmulatorJwt(claims) {
  const b64url = (obj) =>
    Buffer.from(JSON.stringify(obj))
      .toString('base64')
      .replace(/=/g, '')
      .replace(/\+/g, '-')
      .replace(/\//g, '_');
  const header = { alg: 'none', typ: 'JWT' };
  const now = Math.floor(Date.now() / 1000);
  const payload = {
    iss: 'https://securetoken.google.com/gen-lang-client-0216358619',
    aud: 'gen-lang-client-0216358619',
    iat: now,
    exp: now + 3600,
    auth_time: now,
    ...claims,
  };
  return `${b64url(header)}.${b64url(payload)}.`;
}

async function uploadObject(objectPath, body, contentType, authHeader = null) {
  const url = `${HOST}/v0/b/${BUCKET}/o?uploadType=media&name=${encodeURIComponent(objectPath)}`;
  const headers = { 'Content-Type': contentType };
  if (authHeader) headers['Authorization'] = authHeader;
  const res = await fetch(url, { method: 'POST', headers, body });
  return res.status;
}

async function readObject(objectPath, authHeader = null) {
  const url = `${HOST}/v0/b/${BUCKET}/o/${encodeURIComponent(objectPath)}?alt=media`;
  const headers = {};
  if (authHeader) headers['Authorization'] = authHeader;
  const res = await fetch(url, { method: 'GET', headers });
  return res.status;
}

const PNG_BYTES = Buffer.from([0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a, 0x00]);
const PDF_BYTES = Buffer.from('%PDF-1.7\n1 0 obj\n<<>>\nendobj\n%%EOF');

const OWNER_AUTH = 'Bearer owner'; // Emulator Admin SDK bypass (seeds fixtures only)
const ADMIN_JWT = `Bearer ${makeEmulatorJwt({ sub: 'admin_uid', user_id: 'admin_uid', admin: true, role: 'ADMIN' })}`;
const CUSTOMER_JWT = `Bearer ${makeEmulatorJwt({ sub: 'cust_alice', user_id: 'cust_alice', role: 'CUSTOMER' })}`;
const OP1_JWT = `Bearer ${makeEmulatorJwt({ sub: 'op_1', user_id: 'op_1', role: 'OPERATOR' })}`;
const OP2_JWT = `Bearer ${makeEmulatorJwt({ sub: 'op_2', user_id: 'op_2', role: 'OPERATOR' })}`;

let passed = 0;
async function check(name, fn) {
  await fn();
  console.log(`PASS: ${name}`);
  passed += 1;
}

async function main() {
  // Seed one public branding object & one private invoice object via Admin bypass
  assert.equal(await uploadObject('branding_assets/logo.png', PNG_BYTES, 'image/png', OWNER_AUTH), 200);
  assert.equal(await uploadObject('private/invoices/cust_alice/bk1/inv.pdf', PDF_BYTES, 'application/pdf', OWNER_AUTH), 200);
  assert.equal(await uploadObject('operators/op_1/doc.pdf', PDF_BYTES, 'application/pdf', OWNER_AUTH), 200);

  // 1. Unauthenticated writes to branding_assets & cms/branding MUST BE DENIED (critical hole closed!)
  await check('Unauthenticated write to /branding_assets/** is DENIED (403)', async () => {
    const status = await uploadObject('branding_assets/hacked.png', PNG_BYTES, 'image/png', null);
    assert.equal(status, 403);
  });
  await check('Unauthenticated write to /cms/branding/** is DENIED (403)', async () => {
    const status = await uploadObject('cms/branding/hero/hacked.png', PNG_BYTES, 'image/png', null);
    assert.equal(status, 403);
  });
  await check('Non-admin authenticated write to /branding_assets/** is DENIED (403)', async () => {
    const status = await uploadObject('branding_assets/cust.png', PNG_BYTES, 'image/png', CUSTOMER_JWT);
    assert.equal(status, 403);
  });

  // 2. Public read-only branding works; Admin valid image write succeeds; Admin invalid content-type denied
  await check('Public read of /branding_assets/logo.png is ALLOWED (200)', async () => {
    assert.equal(await readObject('branding_assets/logo.png', null), 200);
  });
  await check('Admin image write to /cms/branding/hero/banner.png is ALLOWED (200)', async () => {
    assert.equal(await uploadObject('cms/branding/hero/banner.png', PNG_BYTES, 'image/png', ADMIN_JWT), 200);
  });
  await check('Admin non-image write (HTML) to /branding_assets/** is DENIED (403)', async () => {
    assert.equal(await uploadObject('branding_assets/xss.html', Buffer.from('<script/>'), 'text/html', ADMIN_JWT), 403);
  });

  // 3. Private operational paths are UNCONDITIONALLY DENIED to unauthenticated & client SDK users (even admin JWT!)
  for (const path of [
    'private/invoices/cust_alice/bk1/inv.pdf',
    'invoices/inv1.pdf',
    'kyc/op_1/gst.pdf',
    'support_attachments/cust_alice/att.png',
    'operational_docs/op_1/ops.pdf',
  ]) {
    await check(`Unauthenticated read/write to /${path} is DENIED (403)`, async () => {
      assert.equal(await uploadObject(path, PDF_BYTES, 'application/pdf', null), 403);
      assert.equal(await readObject(path, null), 403);
    });
    await check(`Client authenticated read/write to /${path} is DENIED (403)`, async () => {
      assert.equal(await uploadObject(path, PDF_BYTES, 'application/pdf', CUSTOMER_JWT), 403);
      assert.equal(await readObject(path, CUSTOMER_JWT), 403);
    });
  }

  // 4. Legacy /operators/{operatorId}/** enforces strict ownership
  await check('Operator 1 can read own /operators/op_1/doc.pdf (200), Operator 2 DENIED (403)', async () => {
    assert.equal(await readObject('operators/op_1/doc.pdf', OP1_JWT), 200);
    assert.equal(await readObject('operators/op_1/doc.pdf', OP2_JWT), 403);
    assert.equal(await readObject('operators/op_1/doc.pdf', null), 403);
  });

  // 5. Catch-all default deny
  await check('Unmatched path /random/unscoped.txt is DENIED (403)', async () => {
    assert.equal(await uploadObject('random/unscoped.txt', Buffer.from('hi'), 'text/plain', CUSTOMER_JWT), 403);
    assert.equal(await readObject('random/unscoped.txt', CUSTOMER_JWT), 403);
  });

  console.log(`\nALL_STORAGE_RULES_EMULATOR_TESTS_PASSED: ${passed}/${passed}`);
}

main().catch((err) => {
  console.error('STORAGE_RULES_TEST_FAILED:', err);
  process.exit(1);
});
