-- CU6 / RF-15: el QR del certificado ya no apunta a una página web (no existe): abre un correo al sistema con el
-- asunto VERIFICARCERT["codigo","sha256"]. Lo arma la aplicación con smtp.email y el trigger valida su contenido.
-- Para una base creada antes de este cambio. Los certificados ya emitidos conservan su QR anterior;
-- VERIFICARCERT sigue aceptando esa dirección (lee c= y h=).
BEGIN;
CREATE OR REPLACE FUNCTION fn_trg_certificado() RETURNS TRIGGER LANGUAGE plpgsql AS $$
DECLARE v_tipo tipo_tramite;
BEGIN
    SELECT tipo INTO v_tipo FROM tramite WHERE id = NEW.tramite_id;
    NEW.tipo := CASE v_tipo WHEN 'LEGALIZACION' THEN 'LEGALIZACION' ELSE 'CONSTANCIA_DESCUENTO' END::tipo_certificado;
    IF NEW.numero IS NULL THEN
        NEW.numero := CASE NEW.tipo WHEN 'LEGALIZACION' THEN 'CL-' ELSE 'CD-' END ||
                      to_char(LOCALTIMESTAMP, 'YYYY') || '-' || lpad(nextval('seq_certificado')::TEXT, 6, '0');
    END IF;
    IF NEW.firma_id IS NULL THEN
        SELECT id INTO NEW.firma_id FROM firma_digital WHERE tramite_id = NEW.tramite_id AND valida
         ORDER BY fecha_firma DESC LIMIT 1;
    END IF;
    IF NEW.firma_id IS NULL THEN
        RAISE EXCEPTION 'El trámite no tiene firma digital válida para emitir el certificado';
    END IF;
    NEW.leyenda_firma := fn_leyenda_firma(NEW.firma_id);
    -- RF-15: el QR lo arma la aplicación (correo al sistema con VERIFICARCERT); debe llevar el código y el hash
    IF NEW.qr_contenido IS NULL
       OR strpos(NEW.qr_contenido, NEW.codigo_verificacion::TEXT) = 0
       OR strpos(lower(NEW.qr_contenido), lower(NEW.hash_sha256)) = 0 THEN
        RAISE EXCEPTION 'El QR del certificado debe incluir su código de verificación y el hash del expediente';
    END IF;
    RETURN NEW;
END $$;

ALTER TABLE certificado_oficial ALTER COLUMN qr_contenido SET NOT NULL;

COMMIT;
