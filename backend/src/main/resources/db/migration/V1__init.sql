-- 備品貸出管理の初回マイグレーション
-- 貸出状況は rental_log の未返却行から判定する。
-- 期限切れは、未返却かつ現在日時 >= due_at。期限切れでも返却まで貸出中とする。

CREATE TABLE category (
    category_id integer GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    category_name text NOT NULL,
    CONSTRAINT uq_category_name UNIQUE (category_name),
    CONSTRAINT ck_category_name_not_blank
        CHECK (category_name ~ '[^[:space:]　]')
);

CREATE TABLE supply (
    supply_id integer GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    supply_name text NOT NULL,
    category_id integer NOT NULL,
    CONSTRAINT fk_supply_category
        FOREIGN KEY (category_id) REFERENCES category (category_id) ON DELETE RESTRICT,
    CONSTRAINT ck_supply_name_not_blank
        CHECK (supply_name ~ '[^[:space:]　]')
);

CREATE TABLE rental_log (
    loan_id integer GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    supply_id integer NOT NULL,
    borrower_name text NOT NULL,
    borrow_at timestamptz NOT NULL,
    due_at timestamptz NOT NULL,
    return_at timestamptz,
    CONSTRAINT fk_rental_log_supply
        FOREIGN KEY (supply_id) REFERENCES supply (supply_id) ON DELETE RESTRICT,
    CONSTRAINT ck_rental_log_borrower_name_not_blank
        CHECK (borrower_name ~ '[^[:space:]　]'),
    CONSTRAINT ck_rental_log_due_at
        CHECK (due_at = borrow_at + INTERVAL '336 hours'),
    CONSTRAINT ck_rental_log_return_at
        CHECK (return_at IS NULL OR return_at >= borrow_at)
);

-- 未返却の貸出は備品ごとに最大1件。返却済みの履歴は複数件保持できる。
CREATE UNIQUE INDEX ux_rental_log_one_open_loan_per_supply
    ON rental_log (supply_id)
    WHERE return_at IS NULL;

CREATE INDEX ix_supply_category_id
    ON supply (category_id);

CREATE INDEX ix_rental_log_supply_borrow_at
    ON rental_log (supply_id, borrow_at, loan_id);

INSERT INTO category (category_name)
VALUES ('機器（小型）'), ('機器（大型）'), ('本'), ('その他');
