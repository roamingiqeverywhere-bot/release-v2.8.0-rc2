CREATE INDEX IF NOT EXISTS idx_support_thread_time ON support_messages(thread_id, created_at);
CREATE INDEX IF NOT EXISTS idx_bookings_admin_time ON bookings(created_at DESC, id DESC);
CREATE INDEX IF NOT EXISTS idx_orders_admin_time ON payment_orders(created_at DESC, order_id DESC);
CREATE INDEX IF NOT EXISTS idx_orders_mirror ON payment_orders(paypur_order_id);
