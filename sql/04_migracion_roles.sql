-- CU1 / RF-01: reorganizacion de roles, para una base creada antes de este cambio.
--   DOCENTE    -> SUPLENTE   (Decano que suple al Vicerrector/a, Art. 46)
--   VENTANILLA -> RECEPCION
--   ENCARGADO  -> eliminado: sus usuarios y funciones pasan a RECEPCION
-- PostgreSQL no permite quitar un valor de un ENUM, asi que el tipo se vuelve a crear.
-- La bitacora guarda el rol como texto ANTES del cambio: los registros antiguos conservan el rol que
-- tenian (ENCARGADO, VENTANILLA, DOCENTE) y la cadena de hash sigue integra (fn_verificar_bitacora).
BEGIN;

-- 0. SUPLENTE exigira cargo DECANO (Art. 46): se detiene si hay un DOCENTE que no lo cumple
DO $$
DECLARE v_lista TEXT;
BEGIN
    SELECT string_agg(id || ' ' || nombres || ' ' || apellidos || ' (cargo ' || COALESCE(cargo::TEXT, 'ninguno') || ')', ', ')
      INTO v_lista FROM usuario WHERE rol::TEXT = 'DOCENTE' AND cargo IS DISTINCT FROM 'DECANO';
    IF v_lista IS NOT NULL THEN
        RAISE EXCEPTION 'El rol SUPLENTE exige cargo DECANO. Corrija primero el rol o el cargo de: %', v_lista;
    END IF;
END $$;

-- 1. Bitacora: el rol pasa a texto (mismo texto => mismos hashes)
ALTER TABLE bitacora ALTER COLUMN rol TYPE VARCHAR(30) USING rol::TEXT;

-- 2. Nuevo tipo rol_usuario
ALTER TYPE rol_usuario RENAME TO rol_usuario_anterior;
CREATE TYPE rol_usuario         AS ENUM ('ADMINISTRADOR', 'VICERRECTOR', 'RECTORADO', 'RECEPCION',
                                         'SUPLENTE', 'ESTUDIANTE');

-- 3. Lo que depende del tipo anterior: funciones con rol_usuario en su firma y los CHECK de usuario sobre rol
DROP FUNCTION fn_notificar_rol(rol_usuario_anterior, INT, tipo_notificacion, TEXT);
DROP FUNCTION fn_rol_usuario(INT);
DO $$
DECLARE c RECORD;
BEGIN
    FOR c IN SELECT conname FROM pg_constraint
              WHERE conrelid = 'usuario'::regclass AND contype = 'c'
                AND pg_get_constraintdef(oid) ~ '\mrol\M'
    LOOP
        EXECUTE format('ALTER TABLE usuario DROP CONSTRAINT %I', c.conname);
    END LOOP;
END $$;

-- 4. Usuarios: ENCARGADO y VENTANILLA pasan a RECEPCION; DOCENTE a SUPLENTE
ALTER TABLE usuario ALTER COLUMN rol TYPE rol_usuario USING (
    CASE rol::TEXT
        WHEN 'ENCARGADO'  THEN 'RECEPCION'
        WHEN 'VENTANILLA' THEN 'RECEPCION'
        WHEN 'DOCENTE'    THEN 'SUPLENTE'
        ELSE rol::TEXT
    END)::rol_usuario;
ALTER TABLE usuario ADD CHECK (rol <> 'ESTUDIANTE' OR cargo IS NULL);
ALTER TABLE usuario ADD CHECK ((cargo IS NOT DISTINCT FROM 'VICERRECTOR') = (rol = 'VICERRECTOR'));
ALTER TABLE usuario ADD CHECK (rol <> 'SUPLENTE' OR cargo IS NOT DISTINCT FROM 'DECANO');
DROP TYPE rol_usuario_anterior;

-- 5. Funciones con el tipo nuevo o con los roles nuevos en su cuerpo
CREATE OR REPLACE FUNCTION fn_rol_usuario(p_id INT) RETURNS rol_usuario LANGUAGE sql STABLE AS $$
    SELECT rol FROM usuario WHERE id = p_id;
$$;

CREATE OR REPLACE FUNCTION fn_notificar_rol(p_rol rol_usuario, p_tramite INT, p_tipo tipo_notificacion, p_mensaje TEXT)
RETURNS VOID LANGUAGE sql AS $$
    INSERT INTO notificacion(usuario_id, tramite_id, tipo, mensaje)
    SELECT id, p_tramite, p_tipo, p_mensaje FROM usuario WHERE rol = p_rol AND activo;
$$;

CREATE OR REPLACE FUNCTION fn_registrar_bitacora(p_tramite INT, p_accion TEXT, p_entidad TEXT,
                                                 p_entidad_id TEXT, p_detalle JSONB)
RETURNS VOID LANGUAGE sql AS $$
    INSERT INTO bitacora(tramite_id, usuario_id, rol, accion, entidad, entidad_id, detalle, hash_anterior, hash_actual)
    VALUES (p_tramite, fn_usuario_actual(), fn_rol_usuario(fn_usuario_actual())::TEXT, p_accion, p_entidad, p_entidad_id,
            p_detalle, '', '');
$$;

CREATE OR REPLACE FUNCTION fn_bitacora_hash() RETURNS TRIGGER LANGUAGE plpgsql AS $$
DECLARE v_prev CHAR(64);
BEGIN
    PERFORM pg_advisory_xact_lock(20260001);
    SELECT hash_actual INTO v_prev FROM bitacora ORDER BY id DESC LIMIT 1;
    NEW.fecha         := clock_timestamp()::TIMESTAMP;
    NEW.rol           := COALESCE(NEW.rol, fn_rol_usuario(NEW.usuario_id)::TEXT);
    NEW.hash_anterior := COALESCE(v_prev, repeat('0', 64));
    NEW.hash_actual   := fn_bitacora_calcular_hash(NEW.hash_anterior, NEW);
    RETURN NEW;
END $$;

CREATE OR REPLACE FUNCTION fn_trg_tramite_despues_insert() RETURNS TRIGGER LANGUAGE plpgsql AS $$
BEGIN
    INSERT INTO tramite_requisito(tramite_id, requisito_id)
    SELECT NEW.id, id FROM requisito
     WHERE tipo = NEW.tipo AND (pais_aplica IS NULL OR pais_aplica = NEW.pais_destino)
    ON CONFLICT DO NOTHING;
    IF TG_OP = 'INSERT' THEN
        PERFORM fn_notificar_rol('RECEPCION', NEW.id, 'PENDIENTE_REVISION',
                                 'Nuevo tramite ' || NEW.codigo || ' pendiente de revision de requisitos');
    END IF;
    RETURN NULL;
END $$;

CREATE OR REPLACE FUNCTION fn_trg_tramite_post_estado() RETURNS TRIGGER LANGUAGE plpgsql AS $$
DECLARE v_final BOOLEAN := fn_estado_es_final(NEW.estado); v_autoridad INT;
BEGIN
    IF TG_OP = 'UPDATE' AND NEW.estado = OLD.estado THEN RETURN NULL; END IF;

    UPDATE tramite_tiempo_fase
       SET fecha_fin = LOCALTIMESTAMP, horas_habiles = fn_horas_habiles(fecha_inicio, LOCALTIMESTAMP)
     WHERE tramite_id = NEW.id AND fecha_fin IS NULL;

    INSERT INTO tramite_tiempo_fase(tramite_id, estado, fecha_inicio, fecha_fin, horas_habiles, responsable_id)
    VALUES (NEW.id, NEW.estado, LOCALTIMESTAMP, CASE WHEN v_final THEN LOCALTIMESTAMP END,
            CASE WHEN v_final THEN 0 END, fn_usuario_actual());

    PERFORM fn_registrar_bitacora(NEW.id, 'CAMBIO_ESTADO', 'tramite', NEW.id::TEXT,
                                  jsonb_build_object('codigo', NEW.codigo, 'estado', NEW.estado));

    IF TG_OP = 'UPDATE' THEN
        IF NEW.estado = 'EN_BANDEJA_DESPACHO' THEN
            v_autoridad := fn_autoridad_vigente();
            IF v_autoridad IS NOT NULL THEN
                INSERT INTO notificacion(usuario_id, tramite_id, tipo, mensaje)
                VALUES (v_autoridad, NEW.id, 'PENDIENTE_FIRMA', 'Tramite ' || NEW.codigo || ' pendiente de firma digital');
            END IF;
        ELSIF NEW.estado = 'DERIVADO_RECTORADO' THEN
            PERFORM fn_notificar_rol('RECTORADO', NEW.id, 'PENDIENTE_RECTORADO',
                                     'Tramite ' || NEW.codigo || ' pendiente de sello institucional final');
        ELSIF NEW.estado = 'EN_REVISION' AND OLD.estado = 'OBSERVADO' THEN
            PERFORM fn_notificar_rol('RECEPCION', NEW.id, 'PENDIENTE_REVISION',
                                     'Tramite ' || NEW.codigo || ' subsanado: pendiente de nueva revision');
        END IF;
        INSERT INTO notificacion(usuario_id, tramite_id, tipo, mensaje)
        VALUES (NEW.solicitante_id, NEW.id, 'CAMBIO_ESTADO',
                'Su tramite ' || NEW.codigo || ' cambio a: ' || fn_estado_nombre(NEW.estado));
    END IF;
    RETURN NULL;
END $$;

CREATE OR REPLACE FUNCTION fn_generar_alertas_sla() RETURNS INT LANGUAGE plpgsql AS $$
DECLARE n INT;
BEGIN
    WITH nuevas AS (
        INSERT INTO alerta_sla(tramite_id, tipo, horas_transcurridas, plazo_horas)
        SELECT tramite_id, (CASE semaforo WHEN 'ROJO' THEN 'VENCIDA' ELSE 'PREVENTIVA' END)::tipo_alerta,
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

-- 6. Constancia en la bitacora (ALTER TABLE no dispara la auditoria de usuario)
SELECT fn_registrar_bitacora(NULL, 'MIGRACION_ROLES', 'usuario', NULL,
       jsonb_build_object('DOCENTE', 'SUPLENTE', 'VENTANILLA', 'RECEPCION', 'ENCARGADO', 'RECEPCION'));

COMMIT;
