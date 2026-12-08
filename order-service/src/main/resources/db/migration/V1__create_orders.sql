CREATE TABLE orders (
    id            UUID PRIMARY KEY,
    customer_id   VARCHAR(100) NOT NULL,
    status        VARCHAR(20)  NOT NULL,
    total_amount  NUMERIC(19, 2) NOT NULL,
    created_at    TIMESTAMP WITH TIME ZONE NOT NULL,
    version       BIGINT NOT NULL,
    CONSTRAINT orders_status_check CHECK (status IN ('PENDING', 'CONFIRMED', 'CANCELLED'))
);

CREATE TABLE order_items (
    order_id    UUID NOT NULL REFERENCES orders (id),
    product_id  VARCHAR(100) NOT NULL,
    quantity    INT NOT NULL CHECK (quantity > 0),
    unit_price  NUMERIC(19, 2) NOT NULL
);

CREATE INDEX idx_order_items_order_id ON order_items (order_id);