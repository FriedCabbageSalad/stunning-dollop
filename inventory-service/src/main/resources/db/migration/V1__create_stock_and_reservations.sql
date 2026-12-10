CREATE TABLE stock_items (
    product_id          VARCHAR(100) PRIMARY KEY,
    available_quantity  INT NOT NULL CHECK (available_quantity >= 0),
    version             BIGINT NOT NULL
);

CREATE TABLE reservations (
    id          UUID PRIMARY KEY,
    order_id    UUID NOT NULL,
    product_id  VARCHAR(100) NOT NULL REFERENCES stock_items (product_id),
    quantity    INT NOT NULL CHECK (quantity > 0),
    status      VARCHAR(20) NOT NULL,
    created_at  TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT uq_reservation_order_product UNIQUE (order_id, product_id),
    CONSTRAINT reservations_status_check CHECK (status IN ('RESERVED', 'RELEASED'))
);