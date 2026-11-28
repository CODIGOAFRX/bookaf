-- BookAF · esquema inicial (PostgreSQL 17)
-- Importes y precios: NUMERIC(19,2). Cantidades de títulos: BIGINT.
-- El reset de demo vacía las tablas con TRUNCATE ... RESTART IDENTITY (no dispara triggers de fila).

-- ---------------------------------------------------------------------------
-- Libros: un registro por ticker que cotiza, con su precio de apertura y el último casado.
-- ---------------------------------------------------------------------------
CREATE TABLE books (
    ticker        VARCHAR(6)    PRIMARY KEY,
    opening_price NUMERIC(19,2) NOT NULL CHECK (opening_price > 0),
    last_price    NUMERIC(19,2) NOT NULL CHECK (last_price > 0)
);

-- ---------------------------------------------------------------------------
-- Órdenes: las activas (en reposo) y las terminadas, para poder consultarlas después.
-- ---------------------------------------------------------------------------
CREATE TABLE orders (
    id            VARCHAR(64)   PRIMARY KEY,
    account_id    VARCHAR(32)   NOT NULL,
    ticker        VARCHAR(6)    NOT NULL REFERENCES books (ticker),
    side          VARCHAR(4)    NOT NULL CHECK (side IN ('BUY', 'SELL')),
    order_type    VARCHAR(6)    NOT NULL CHECK (order_type IN ('LIMIT', 'MARKET')),
    tif           VARCHAR(3)    NOT NULL CHECK (tif IN ('GTC', 'IOC', 'FOK')),
    limit_price   NUMERIC(19,2) CHECK (limit_price > 0),
    original_qty  BIGINT        NOT NULL CHECK (original_qty > 0),
    filled_qty    BIGINT        NOT NULL CHECK (filled_qty >= 0 AND filled_qty <= original_qty),
    status        VARCHAR(16)   NOT NULL
        CHECK (status IN ('NEW', 'PARTIALLY_FILLED', 'FILLED', 'CANCELLED', 'REJECTED')),
    cancel_reason VARCHAR(32),
    sequence      BIGINT        NOT NULL,
    accepted_at   TIMESTAMPTZ   NOT NULL,
    CONSTRAINT orders_limit_price_ck CHECK ((order_type = 'LIMIT') = (limit_price IS NOT NULL)),
    CONSTRAINT orders_cancel_reason_ck CHECK ((status = 'CANCELLED') = (cancel_reason IS NOT NULL))
);

-- Reconstrucción del libro: órdenes en reposo por ticker en orden de llegada.
CREATE INDEX orders_active_idx ON orders (ticker, sequence) WHERE status IN ('NEW', 'PARTIALLY_FILLED');
-- Archivo de terminadas recientes por ticker.
CREATE INDEX orders_closed_idx ON orders (ticker, sequence DESC) WHERE status NOT IN ('NEW', 'PARTIALLY_FILLED');

-- ---------------------------------------------------------------------------
-- Trades
-- ---------------------------------------------------------------------------
CREATE TABLE trades (
    id              VARCHAR(64)   PRIMARY KEY,
    sequence        BIGINT        NOT NULL UNIQUE,
    ticker          VARCHAR(6)    NOT NULL,
    price           NUMERIC(19,2) NOT NULL CHECK (price > 0),
    quantity        BIGINT        NOT NULL CHECK (quantity > 0),
    buy_order_id    VARCHAR(64)   NOT NULL,
    sell_order_id   VARCHAR(64)   NOT NULL,
    buy_account_id  VARCHAR(32)   NOT NULL,
    sell_account_id VARCHAR(32)   NOT NULL,
    aggressor       VARCHAR(4)    NOT NULL CHECK (aggressor IN ('BUY', 'SELL')),
    executed_at     TIMESTAMPTZ   NOT NULL
);

CREATE INDEX trades_ticker_sequence_idx ON trades (ticker, sequence DESC);

-- ---------------------------------------------------------------------------
-- Cuentas (proyección de saldos), posiciones y reservas
-- ---------------------------------------------------------------------------
CREATE TABLE accounts (
    id                   VARCHAR(32)   PRIMARY KEY,
    display_name         VARCHAR(200)  NOT NULL,
    cash                 NUMERIC(19,2) NOT NULL,
    max_exposure         NUMERIC(19,2) NOT NULL CHECK (max_exposure >= 0),
    fat_finger_threshold NUMERIC(9,6)  CHECK (fat_finger_threshold > 0),
    market_maker         BOOLEAN       NOT NULL
);

CREATE TABLE account_positions (
    account_id VARCHAR(32) NOT NULL REFERENCES accounts (id) ON DELETE CASCADE,
    ticker     VARCHAR(6)  NOT NULL,
    shares     BIGINT      NOT NULL CHECK (shares <> 0),
    PRIMARY KEY (account_id, ticker)
);

CREATE TABLE reservations (
    account_id VARCHAR(32)   NOT NULL REFERENCES accounts (id) ON DELETE CASCADE,
    order_id   VARCHAR(64)   NOT NULL,
    cash       NUMERIC(19,2) NOT NULL CHECK (cash >= 0),
    ticker     VARCHAR(6)    NOT NULL,
    shares     BIGINT        NOT NULL CHECK (shares >= 0),
    exposure   NUMERIC(19,2) NOT NULL CHECK (exposure >= 0),
    PRIMARY KEY (account_id, order_id)
);

-- ---------------------------------------------------------------------------
-- Libro diario de partida doble: append-only y encadenado por SHA-256 (ADR 0002)
-- ---------------------------------------------------------------------------
CREATE TABLE ledger_entries (
    sequence      BIGINT       PRIMARY KEY CHECK (sequence > 0),
    entry_id      VARCHAR(64)  NOT NULL UNIQUE,
    posted_at     TIMESTAMPTZ  NOT NULL,
    kind          VARCHAR(16)  NOT NULL CHECK (kind IN ('DEPOSIT', 'TRADE', 'FEE', 'ADJUSTMENT')),
    description   TEXT         NOT NULL,
    trade_id      VARCHAR(64),
    previous_hash VARCHAR(64)  NOT NULL,
    hash          VARCHAR(64)  NOT NULL UNIQUE
);

CREATE TABLE ledger_postings (
    entry_sequence BIGINT        NOT NULL REFERENCES ledger_entries (sequence),
    position       INTEGER       NOT NULL CHECK (position >= 0),
    owner          VARCHAR(32)   NOT NULL,
    account_kind   VARCHAR(16)   NOT NULL CHECK (account_kind IN ('CASH', 'SECURITIES', 'FEES', 'EQUITY')),
    asset          VARCHAR(8)    NOT NULL,
    direction      VARCHAR(6)    NOT NULL CHECK (direction IN ('DEBIT', 'CREDIT')),
    amount         NUMERIC(19,2) NOT NULL CHECK (amount > 0),
    PRIMARY KEY (entry_sequence, position)
);

-- El diario es inmutable: cualquier UPDATE o DELETE de fila se rechaza.
-- TRUNCATE no dispara triggers de fila, así que el reset de demo sigue funcionando.
CREATE FUNCTION ledger_forbid_mutation() RETURNS trigger
    LANGUAGE plpgsql AS
$$
BEGIN
    RAISE EXCEPTION 'El libro diario es inmutable: % sobre % no está permitido', TG_OP, TG_TABLE_NAME
        USING ERRCODE = 'restrict_violation';
END;
$$;

CREATE TRIGGER ledger_entries_immutable
    BEFORE UPDATE OR DELETE ON ledger_entries
    FOR EACH ROW EXECUTE FUNCTION ledger_forbid_mutation();

CREATE TRIGGER ledger_postings_immutable
    BEFORE UPDATE OR DELETE ON ledger_postings
    FOR EACH ROW EXECUTE FUNCTION ledger_forbid_mutation();

-- ---------------------------------------------------------------------------
-- Idempotencia de altas de órdenes
-- ---------------------------------------------------------------------------
CREATE TABLE idempotency_keys (
    idem_key    VARCHAR(255) PRIMARY KEY,
    fingerprint VARCHAR(128) NOT NULL,
    result      JSONB        NOT NULL,
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT now()
);

-- ---------------------------------------------------------------------------
-- Outbox transaccional (lo lee bookaf-adapter-out-outbox)
-- ---------------------------------------------------------------------------
CREATE TABLE outbox (
    id           BIGSERIAL    PRIMARY KEY,
    event_id     VARCHAR(100) NOT NULL,
    type         VARCHAR(64)  NOT NULL,
    occurred_at  TIMESTAMPTZ  NOT NULL,
    payload      JSONB        NOT NULL,
    published_at TIMESTAMPTZ
);

-- El relay solo recorre los pendientes.
CREATE INDEX outbox_pending_idx ON outbox (id) WHERE published_at IS NULL;

-- ---------------------------------------------------------------------------
-- Secuencias con nombre (transaccionales: un rollback no deja huecos)
-- ---------------------------------------------------------------------------
CREATE TABLE sequences (
    name  VARCHAR(64) PRIMARY KEY,
    value BIGINT      NOT NULL CHECK (value > 0)
);
