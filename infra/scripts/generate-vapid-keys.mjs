#!/usr/bin/env node
// Makes the key pair for desktop pop-ups (Web Push / VAPID, TRD 6.6). Run once per server:
//   node infra/scripts/generate-vapid-keys.mjs >> /opt/bhairavi/.env
// The two lines go into the server's .env only – never into git or chat. A new pair means every desktop must
// switch pop-ups on again, so keep the pair for the life of the server.
import { generateKeyPairSync } from 'node:crypto';

const { publicKey, privateKey } = generateKeyPairSync('ec', { namedCurve: 'prime256v1' });
const pub = publicKey.export({ format: 'jwk' });
const priv = privateKey.export({ format: 'jwk' });
const b64url = (buf) => buf.toString('base64').replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, '');
// Public key: uncompressed point 0x04 || X || Y (65 bytes); private key: d (32 bytes).
const raw = Buffer.concat([Buffer.from([4]), Buffer.from(pub.x, 'base64url'), Buffer.from(pub.y, 'base64url')]);
process.stdout.write(`VAPID_PUBLIC_KEY=${b64url(raw)}\nVAPID_PRIVATE_KEY=${priv.d}\n`);
