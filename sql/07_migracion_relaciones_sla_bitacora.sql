-- CU4 / CU7: agrega llaves foraneas fisicas a bitacora y relaciona sla_config con tramite y alerta_sla.
-- Para una base creada antes de este cambio (si usas un esquema distinto a public, ejecuta antes:
--   SET search_path TO legalizaciones;
-- ).
BEGIN;

-- 1. Relacionar sla_config con tramite y alerta_sla
ALTER TABLE tramite
    ADD COLUMN IF NOT EXISTS sla_config_id INT REFERENCES sla_config(id);

ALTER TABLE alerta_sla
    ADD COLUMN IF NOT EXISTS sla_config_id INT REFERENCES sla_config(id);

UPDATE tramite t
   SET sla_config_id = (
       SELECT sc.id FROM sla_config sc
        WHERE sc.tipo = t.tipo OR sc.tipo IS NULL
        ORDER BY sc.tipo NULLS LAST LIMIT 1
   )
 WHERE t.sla_config_id IS NULL;

UPDATE alerta_sla a
   SET sla_config_id = (
       SELECT sc.id FROM tramite t
         JOIN sla_config sc ON sc.tipo = t.tipo OR sc.tipo IS NULL
        WHERE t.id = a.tramite_id
        ORDER BY sc.tipo NULLS LAST LIMIT 1
   )
 WHERE a.sla_config_id IS NULL;

-- 2. Agregar llaves foraneas fisicas a bitacora (tramite_id y usuario_id)
DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'bitacora_tramite_id_fkey') THEN
        ALTER TABLE bitacora
            ADD CONSTRAINT bitacora_tramite_id_fkey FOREIGN KEY (tramite_id) REFERENCES tramite(id);
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'bitacora_usuario_id_fkey') THEN
        ALTER TABLE bitacora
            ADD CONSTRAINT bitacora_usuario_id_fkey FOREIGN KEY (usuario_id) REFERENCES usuario(id);
    END IF;
END $$;

CREATE INDEX IF NOT EXISTS ix_tramite_sla       ON tramite(sla_config_id);
CREATE INDEX IF NOT EXISTS ix_bitacora_usuario  ON bitacora(usuario_id);
CREATE INDEX IF NOT EXISTS ix_alerta_sla_config ON alerta_sla(sla_config_id);

-- 3. Actualizar triggers, vista v_semaforo_sla y funcion de alertas
CREATE OR REPLACE FUNCTION fn_trg_tramite_antes_insert() RETURNS TRIGGER LANGUAGE plpgsql AS $$
BEGIN
    IF NEW.codigo IS NULL THEN
        NEW.codigo := CASE NEW.tipo WHEN 'LEGALIZACION' THEN 'LEG-' ELSE 'DES-' END ||
                      to_char(LOCALTIMESTAMP, 'YYYY') || '-' || lpad(nextval('seq_tramite')::TEXT, 6, '0');
    END IF;
    NEW.estado         := 'INGRESADO';
    NEW.pais_destino   := NULLIF(upper(trim(NEW.pais_destino)), '');
    NEW.registrado_por := COALESCE(NEW.registrado_por, fn_usuario_actual());
    NEW.sla_config_id  := COALESCE(NEW.sla_config_id,
        (SELECT id FROM sla_config WHERE tipo = NEW.tipo OR tipo IS NULL ORDER BY tipo NULLS LAST LIMIT 1));
    RETURN NEW;
END $$;

CREATE OR REPLACE FUNCTION fn_trg_sla_config_sincronizar() RETURNS TRIGGER LANGUAGE plpgsql AS $$
BEGIN
    IF NEW.tipo IS NOT NULL THEN
        UPDATE tramite SET sla_config_id = NEW.id
         WHERE tipo = NEW.tipo AND NOT fn_estado_es_final(estado);
    ELSE
        UPDATE tramite SET sla_config_id = NEW.id
         WHERE sla_config_id IS NULL AND NOT fn_estado_es_final(estado);
    END IF;
    RETURN NULL;
END $$;

DROP TRIGGER IF EXISTS trg_sla_config_sincronizar ON sla_config;
CREATE TRIGGER trg_sla_config_sincronizar AFTER INSERT OR UPDATE ON sla_config
    FOR EACH ROW EXECUTE FUNCTION fn_trg_sla_config_sincronizar();

-- PostgreSQL no permite agregar una columna en medio de una vista con CREATE OR REPLACE, por eso se recrea al final
CREATE OR REPLACE VIEW v_semaforo_sla AS
WITH consumo AS (
    SELECT tramite_id,
           SUM(CASE WHEN fn_estado_cuenta_sla(estado)
                    THEN COALESCE(horas_habiles, fn_horas_habiles(fecha_inicio, LOCALTIMESTAMP)) ELSE 0 END) AS horas
      FROM tramite_tiempo_fase GROUP BY tramite_id
)
SELECT t.id AS tramite_id, t.codigo, t.tipo, t.estado, fn_estado_es_final(t.estado) AS es_final, t.prioridad,
       t.fecha_ingreso, COALESCE(c.horas, 0) AS horas_consumidas, s.plazo_horas,
       ROUND(100.0 * COALESCE(c.horas, 0) / s.plazo_horas, 1) AS porcentaje,
       CASE WHEN COALESCE(c.horas, 0) >= s.plazo_horas THEN 'ROJO'
            WHEN COALESCE(c.horas, 0) >= s.plazo_horas * s.porcentaje_alerta / 100 THEN 'AMARILLO'
            ELSE 'VERDE' END AS semaforo,
       s.id AS sla_config_id
  FROM tramite t
  LEFT JOIN consumo c ON c.tramite_id = t.id
  CROSS JOIN LATERAL (SELECT id, plazo_horas, porcentaje_alerta FROM sla_config sc
                       WHERE sc.tipo = t.tipo OR sc.tipo IS NULL
                       ORDER BY sc.tipo NULLS LAST LIMIT 1) s;

CREATE OR REPLACE FUNCTION fn_generar_alertas_sla() RETURNS INT LANGUAGE plpgsql AS $$
DECLARE n INT;
BEGIN
    WITH nuevas AS (
        INSERT INTO alerta_sla(tramite_id, sla_config_id, tipo, horas_transcurridas, plazo_horas)
        SELECT tramite_id, sla_config_id, (CASE semaforo WHEN 'ROJO' THEN 'VENCIDA' ELSE 'PREVENTIVA' END)::tipo_alerta,
               horas_consumidas, plazo_horas
          FROM v_semaforo_sla WHERE NOT es_final AND semaforo IN ('AMARILLO', 'ROJO')
        ON CONFLICT (tramite_id, tipo) DO NOTHING
        RETURNING tramite_id, tipo
    ), avisos AS (
        INSERT INTO notificacion(usuario_id, tramite_id, tipo, mensaje)
        SELECT u.id, a.tramite_id, 'ALERTA_SLA',
               'Alerta ' || a.tipo || ' de 72 h habiles en el tramite ' || t.codigo
          FROM nuevas a JOIN tramite t ON t.id = a.tramite_id
          JOIN usuario u ON u.rol = 'RECEPCION' AND u.activo
    )
    SELECT COUNT(*) INTO n FROM nuevas;
    RETURN n;
END $$;

COMMIT;
