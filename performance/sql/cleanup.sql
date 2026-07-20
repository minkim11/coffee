-- Run only against the dedicated performance database.
SET FOREIGN_KEY_CHECKS = 0;
TRUNCATE TABLE order_events;
TRUNCATE TABLE point_histories;
TRUNCATE TABLE orders;
TRUNCATE TABLE menus;
TRUNCATE TABLE users;
SET FOREIGN_KEY_CHECKS = 1;
