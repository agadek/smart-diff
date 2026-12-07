CREATE TABLE customers (
    id INTEGER PRIMARY KEY,
    name VARCHAR(100) NOT NULL,
    email VARCHAR(200),
    created_at TIMESTAMP NOT NULL
);

CREATE VIEW reachable AS SELECT id, name FROM customers WHERE email IS NOT NULL;
