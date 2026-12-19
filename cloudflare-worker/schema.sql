-- RifaPro Cloudflare D1 Schema
CREATE TABLE IF NOT EXISTS raffles (
    share_code TEXT PRIMARY KEY,
    admin_token_hash TEXT NOT NULL,
    data_json TEXT NOT NULL,
    image_blob TEXT,
    image_mime TEXT,
    updated_at INTEGER NOT NULL,
    created_at INTEGER NOT NULL
);

CREATE TABLE IF NOT EXISTS requests (
    id TEXT PRIMARY KEY,
    share_code TEXT NOT NULL,
    numbers_json TEXT NOT NULL,
    buyer_name TEXT NOT NULL,
    buyer_phone TEXT,
    note TEXT,
    total_amount REAL NOT NULL DEFAULT 0,
    currency TEXT NOT NULL DEFAULT 'CRC',
    status TEXT NOT NULL DEFAULT 'PENDING',
    created_at INTEGER NOT NULL,
    resolved_at INTEGER,
    FOREIGN KEY (share_code) REFERENCES raffles(share_code) ON DELETE CASCADE
);

CREATE INDEX IF NOT EXISTS idx_requests_share_status
    ON requests(share_code, status, created_at DESC);
