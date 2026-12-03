erDiagram
    CATEGORY {
        int category_id PK
        string category_name UK
    }

    SUPPLY {
        int supply_id PK
        string supply_name
        int category_id FK
    }

    RENTAL_LOG {
	int loan_id PK
        int supply_id FK
        string borrower_name
        timestamptz borrow_at
        timestamptz due_at
        timestamptz return_at
    }
    return_atは未返却の場合にNULL。return_at IS NULLの行に限り、supply_idを一意とする

    CATEGORY ||--o{ SUPPLY : "places"
    SUPPLY ||--o{ RENTAL_LOG : "places"