CREATE TABLE processed_events (
    event_id      UUID PRIMARY KEY,
    processed_at  TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE TABLE cancelled_orders (
    order_id      UUID PRIMARY KEY,
    cancelled_at  TIMESTAMP WITH TIME ZONE NOT NULL
);