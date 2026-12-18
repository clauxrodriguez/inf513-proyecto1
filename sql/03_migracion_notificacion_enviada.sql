-- CU7 / RF-19: marca las notificaciones ya enviadas por correo.
-- Para una base creada antes de este cambio. Las notificaciones existentes quedan como enviadas
-- para que el sistema no reenvíe el historial completo al ponerse en marcha.
ALTER TABLE notificacion ADD COLUMN IF NOT EXISTS enviada BOOLEAN NOT NULL DEFAULT TRUE;
ALTER TABLE notificacion ALTER COLUMN enviada SET DEFAULT FALSE;
CREATE INDEX IF NOT EXISTS ix_notif_por_enviar ON notificacion(usuario_id) WHERE NOT enviada;
