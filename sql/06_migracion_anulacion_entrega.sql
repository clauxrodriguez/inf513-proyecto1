-- CU6 / RF-15: anulación de certificados oficiales (ANULCERT).
-- CU3 / Flujo B: constancia de entrega del descuento, Sección III (ENTDESCUENTO).
-- Para una base creada antes de este cambio.
BEGIN;

-- 1. Anulación: quién, cuándo y por qué; los ya anulados (si los hubiera) quedan con la fecha de hoy
ALTER TABLE certificado_oficial
    ADD COLUMN IF NOT EXISTS fecha_anulacion  TIMESTAMP,
    ADD COLUMN IF NOT EXISTS motivo_anulacion VARCHAR(300),
    ADD COLUMN IF NOT EXISTS anulado_por      INT REFERENCES usuario(id);
UPDATE certificado_oficial SET fecha_anulacion = LOCALTIMESTAMP, motivo_anulacion = 'Anulado antes del registro de motivos'
 WHERE estado = 'ANULADO' AND fecha_anulacion IS NULL;
ALTER TABLE certificado_oficial
    ADD CHECK ((estado = 'ANULADO') = (fecha_anulacion IS NOT NULL)),
    ADD CHECK (estado = 'VIGENTE' OR motivo_anulacion IS NOT NULL);

CREATE OR REPLACE FUNCTION fn_trg_certificado_anular() RETURNS TRIGGER LANGUAGE plpgsql AS $$
BEGIN
    IF OLD.estado = 'ANULADO' THEN
        RAISE EXCEPTION 'El certificado % ya está ANULADO: la anulación es definitiva', OLD.numero;
    END IF;
    IF NEW.estado <> 'ANULADO'
       OR (NEW.tramite_id, NEW.firma_id, NEW.numero, NEW.tipo, NEW.ruta_pdfa, NEW.hash_sha256, NEW.codigo_verificacion,
           NEW.leyenda_firma, NEW.qr_contenido, NEW.fecha_emision)
          IS DISTINCT FROM
          (OLD.tramite_id, OLD.firma_id, OLD.numero, OLD.tipo, OLD.ruta_pdfa, OLD.hash_sha256, OLD.codigo_verificacion,
           OLD.leyenda_firma, OLD.qr_contenido, OLD.fecha_emision) THEN
        RAISE EXCEPTION 'Un certificado emitido no se modifica: solo puede anularse';
    END IF;
    IF NULLIF(btrim(NEW.motivo_anulacion), '') IS NULL THEN
        RAISE EXCEPTION 'Indique el motivo de la anulación del certificado %', OLD.numero;
    END IF;
    NEW.fecha_anulacion := LOCALTIMESTAMP;
    NEW.anulado_por     := fn_usuario_actual();
    INSERT INTO notificacion(usuario_id, tramite_id, tipo, mensaje)
    SELECT t.solicitante_id, t.id, 'CAMBIO_ESTADO',
           'El certificado ' || OLD.numero || ' del trámite ' || t.codigo || ' fue ANULADO: ' || btrim(NEW.motivo_anulacion)
      FROM tramite t WHERE t.id = OLD.tramite_id;
    RETURN NEW;
END $$;

DROP TRIGGER IF EXISTS trg_certificado_anular ON certificado_oficial;
CREATE TRIGGER trg_certificado_anular BEFORE UPDATE ON certificado_oficial
    FOR EACH ROW EXECUTE FUNCTION fn_trg_certificado_anular();

-- 2. Entrega (Sección III): formulario único y ambos datos juntos
ALTER TABLE solicitud_descuento
    ADD CONSTRAINT solicitud_descuento_nro_formulario_emitido_key UNIQUE (nro_formulario_emitido),
    ADD CHECK ((nro_formulario_emitido IS NULL) = (fecha_entrega IS NULL));

CREATE OR REPLACE FUNCTION fn_trg_descuento() RETURNS TRIGGER LANGUAGE plpgsql AS $$
DECLARE t tramite;
BEGIN
    SELECT * INTO t FROM tramite WHERE id = NEW.tramite_id;
    IF t.tipo <> 'DESCUENTO_DIPLOMADO' THEN
        RAISE EXCEPTION 'El trámite % no es de DESCUENTO_DIPLOMADO', t.codigo;
    END IF;
    IF NEW.modulo_reprobado IS NOT NULL THEN                -- RN-03
        NEW.financiamiento := 'PERDIDO_POR_REPROBACION';
        NEW.fecha_perdida  := COALESCE(NEW.fecha_perdida, CURRENT_DATE);
    ELSIF fn_descuento_en_plazo(NEW.regimen, NEW.anio_ultima_nota, NEW.periodo_ultima_nota, t.fecha_ingreso) THEN
        NEW.financiamiento := 'CON_FINANCIAMIENTO';
    ELSE                                                    -- se cataloga de oficio
        NEW.financiamiento := 'SIN_FINANCIAMIENTO';
    END IF;

    -- Sección III: la constancia se entrega una sola vez, con el beneficio vigente y el trámite concluido
    IF TG_OP = 'UPDATE' AND OLD.fecha_entrega IS NOT NULL
       AND (NEW.fecha_entrega IS DISTINCT FROM OLD.fecha_entrega
            OR NEW.nro_formulario_emitido IS DISTINCT FROM OLD.nro_formulario_emitido) THEN
        RAISE EXCEPTION 'La constancia del trámite % ya se entregó el %: la entrega no se modifica',
                        t.codigo, OLD.fecha_entrega;
    END IF;
    IF NEW.fecha_entrega IS NOT NULL AND (TG_OP = 'INSERT' OR OLD.fecha_entrega IS NULL) THEN
        IF NEW.financiamiento <> 'CON_FINANCIAMIENTO' THEN
            RAISE EXCEPTION 'El trámite % está % : no se entrega constancia de descuento', t.codigo, NEW.financiamiento;
        END IF;
        IF t.estado <> 'CONCLUIDO' THEN
            RAISE EXCEPTION 'El trámite % debe estar CONCLUIDO para entregar la constancia (estado: %)', t.codigo, t.estado;
        END IF;
        IF NOT EXISTS (SELECT 1 FROM certificado_oficial WHERE tramite_id = t.id AND estado = 'VIGENTE') THEN
            RAISE EXCEPTION 'El trámite % no tiene una constancia vigente para entregar', t.codigo;
        END IF;
    END IF;
    RETURN NEW;
END $$;

COMMIT;
