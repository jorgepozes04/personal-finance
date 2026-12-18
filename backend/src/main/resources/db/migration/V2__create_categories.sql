CREATE TABLE categories (
    id         uuid PRIMARY KEY     DEFAULT gen_random_uuid(),
    user_id    uuid        NOT NULL REFERENCES users (id),
    name       varchar(60) NOT NULL,
    type       varchar(7)  NOT NULL CHECK (type IN ('INCOME', 'EXPENSE')),
    color      char(7)     NOT NULL,
    archived   boolean     NOT NULL DEFAULT false,
    created_at timestamptz NOT NULL DEFAULT now(),
    UNIQUE (id, user_id, type)
);

CREATE UNIQUE INDEX categories_user_type_name_key ON categories (user_id, type, lower(name));

-- Keep in sync with InitialCategories.java (InitialCategoriesMigrationIT checks it).
INSERT INTO categories (user_id, name, type, color)
SELECT u.id, c.name, c.type, c.color
FROM users u
CROSS JOIN (VALUES
    ('Salário', 'INCOME', '#16a34a'),
    ('Outras entradas', 'INCOME', '#0d9488'),
    ('Moradia', 'EXPENSE', '#2563eb'),
    ('Alimentação', 'EXPENSE', '#ea580c'),
    ('Transporte', 'EXPENSE', '#7c3aed'),
    ('Saúde', 'EXPENSE', '#dc2626'),
    ('Lazer', 'EXPENSE', '#db2777'),
    ('Educação', 'EXPENSE', '#0891b2'),
    ('Outras despesas', 'EXPENSE', '#57534e')
) AS c (name, type, color);
