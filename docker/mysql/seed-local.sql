-- Apply only after the application has created the local schema.
INSERT IGNORE INTO users (id, nickname, point, created_at, updated_at)
VALUES (1, 'local-user', 100000, CURRENT_TIMESTAMP(6), CURRENT_TIMESTAMP(6));

INSERT IGNORE INTO menus (id, name, price, available, created_at, updated_at)
VALUES
    (1, 'Americano', 4000, TRUE, CURRENT_TIMESTAMP(6), CURRENT_TIMESTAMP(6)),
    (2, 'Cafe Latte', 4500, TRUE, CURRENT_TIMESTAMP(6), CURRENT_TIMESTAMP(6)),
    (3, 'Sold Out Menu', 5000, FALSE, CURRENT_TIMESTAMP(6), CURRENT_TIMESTAMP(6));
