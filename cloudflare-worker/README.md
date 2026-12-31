# TycoOn SU — Cloudflare Worker License & Device Control Backend

Features:
- Strict **1 Hardware ID ↔ 1 License Key** binding (atomic Cloudflare D1 check)
- **ECDSA P-256** signed API responses (private key stays only in Cloudflare secret; public key embedded in APK)
- Full device registry (`devices`, `licenses`, `events` tables in Cloudflare D1)
- Built-in dark mobile-friendly **Admin Panel** at `/` and `/admin`
- One-tap **Revoke / Restore**, **Reboot**, **Soft Reboot**, **Reset HWID**, and **Delete Key**

## Required Secrets
- `ADMIN_TOKEN`: Strong random password for the `/admin` web dashboard and `/api/admin/*` routes.
- `SIGNING_PRIVATE_KEY_JWK`: ECDSA P-256 private key JSON (`jwk` format). The matching SPKI DER Base64 public key is passed to the Android build via `TYCOON_LICENSE_PUBKEY`.

## Manual Deploy (if not deploying via API)
```bash
wrangler d1 create tycoon-su-db
# Put returned database_id into wrangler.toml
wrangler d1 execute tycoon-su-db --remote --file=schema.sql
wrangler secret put ADMIN_TOKEN
wrangler secret put SIGNING_PRIVATE_KEY_JWK
wrangler deploy
```
