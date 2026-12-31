-- TycoOn SU License & Device Management Database (Cloudflare D1)

CREATE TABLE IF NOT EXISTS licenses (
    key_code TEXT PRIMARY KEY,
    label TEXT NOT NULL DEFAULT '',
    hwid TEXT UNIQUE,
    status TEXT NOT NULL DEFAULT 'active', -- 'active' | 'revoked'
    expires_at INTEGER NOT NULL DEFAULT 0, -- 0 = lifetime, else unix ms
    created_at INTEGER NOT NULL,
    activated_at INTEGER
);

CREATE TABLE IF NOT EXISTS devices (
    hwid TEXT PRIMARY KEY,
    key_code TEXT NOT NULL,
    model TEXT NOT NULL DEFAULT '',
    manufacturer TEXT NOT NULL DEFAULT '',
    android_version TEXT NOT NULL DEFAULT '',
    app_version TEXT NOT NULL DEFAULT '',
    ksu_version TEXT NOT NULL DEFAULT '',
    ip_hint TEXT NOT NULL DEFAULT '',
    status TEXT NOT NULL DEFAULT 'active', -- 'active' | 'revoked'
    pending_command TEXT NOT NULL DEFAULT 'none', -- 'none' | 'reboot' | 'soft_reboot'
    first_seen INTEGER NOT NULL,
    last_seen INTEGER NOT NULL
);

CREATE TABLE IF NOT EXISTS events (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    ts INTEGER NOT NULL,
    event_type TEXT NOT NULL,
    hwid TEXT NOT NULL DEFAULT '',
    key_code TEXT NOT NULL DEFAULT '',
    detail TEXT NOT NULL DEFAULT ''
);

CREATE INDEX IF NOT EXISTS idx_devices_last_seen ON devices(last_seen DESC);
CREATE INDEX IF NOT EXISTS idx_devices_key_code ON devices(key_code);
CREATE INDEX IF NOT EXISTS idx_events_ts ON events(ts DESC);
