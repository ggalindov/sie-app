-- Gasto mensual del asistente de ayuda del panel (independiente del chatbot publico).
CREATE TABLE ayuda_uso_mensual (
    mes              DATE PRIMARY KEY,
    mensajes         BIGINT NOT NULL DEFAULT 0,
    tokens_entrada   BIGINT NOT NULL DEFAULT 0,
    tokens_salida    BIGINT NOT NULL DEFAULT 0,
    costo_micro_usd  BIGINT NOT NULL DEFAULT 0
);
