-- =====================================================================
--  DATOS DE PRUEBA - casos practicos del documento (UAGRM)
--  Ejecutar despues de 01_esquema_legalizaciones.sql
--  Contraseña de todos los usuarios: 123456
-- =====================================================================
SET search_path TO public;

-- ---------------- CU1: usuarios ----------------
INSERT INTO usuario(nombres, apellidos, ci, registro, email, password, rol, carrera_id, cargo) VALUES
 ('Admin',          'Sistema',         '1000001',  NULL,        'admin@uagrm.edu.bo',           '123456', 'ADMINISTRADOR', NULL, NULL),
 ('Juana',          'Borja Saavedra',  '1000002',  NULL,        'vicerrectorado@uagrm.edu.bo',  '123456', 'VICERRECTOR', NULL, 'VICERRECTOR'),
 ('Roberto',        'Mendez Vaca',     '1000003',  NULL,        'rmendez@uagrm.edu.bo',         '123456', 'SUPLENTE',    (SELECT id FROM carrera WHERE codigo='DER'), 'DECANO'),
 ('Lucia',          'Paz Rojas',       '1000004',  NULL,        'legalizaciones@uagrm.edu.bo',  '123456', 'RECEPCION',   NULL, 'ENCARGADO_LEGALIZACIONES'),
 ('Sofia',          'Rivero Antelo',   '1000005',  NULL,        'ventanilla@uagrm.edu.bo',      '123456', 'RECEPCION',   NULL, 'FUNCIONARIO_VENTANILLA'),
 ('Miguel',         'Suarez Justiniano','1000006', NULL,        'rectorado@uagrm.edu.bo',       '123456', 'RECTORADO',   NULL, 'SECRETARIO_RECTORADO'),
 ('Valeria',        'Gomez Terrazas',  '9100001',  '218032941', 'valeria.gomez@example.com',    '123456', 'ESTUDIANTE',  (SELECT id FROM carrera WHERE codigo='187-3'), NULL),
 ('Mariana',        'Soliz Calle',     '9100002',  '221045112', 'mariana.soliz@example.com',    '123456', 'ESTUDIANTE',  (SELECT id FROM carrera WHERE codigo='CPA'),   NULL),
 ('Carlos Alberto', 'Gutierrez Duran', '12760906', '219023591', 'carlos.gutierrez@example.com', '123456', 'ESTUDIANTE',  (SELECT id FROM carrera WHERE codigo='ICOM'),  NULL),
 ('Pedro',          'Vargas Ortiz',    '9100004',  '215000111', 'pedro.vargas@example.com',     '123456', 'ESTUDIANTE',  (SELECT id FROM carrera WHERE codigo='ICOM'),  NULL);

INSERT INTO certificado_digital(usuario_id, numero_serie, emisor, fecha_emision, fecha_expiracion)
SELECT u.id, x.serie, 'ADSIB', DATE '2026-01-01', DATE '2027-12-31'
  FROM (VALUES ('1000002','ADSIB-0001'), ('1000003','ADSIB-0002')) AS x(ci, serie) JOIN usuario u ON u.ci = x.ci;

-- ---------------- CU2: suplencia por comision oficial (Resolucion Rectoral, registrada por el Administrador) ----------------
SELECT set_config('app.usuario_id', (SELECT id FROM usuario WHERE ci='1000001')::TEXT, false);
INSERT INTO delegacion_autoridad(titular_id, suplente_id, tipo_resolucion, nro_resolucion, fecha_resolucion,
                                 motivo, detalle_motivo, fecha_inicio, fecha_fin)
SELECT t.id, s.id, 'RECTORAL', 'RR-145/2026', CURRENT_DATE - 1, 'COMISION_OFICIAL', 'Reunion del CEUB',
       CURRENT_DATE - 1, CURRENT_DATE + 3
  FROM usuario t, usuario s WHERE t.ci='1000002' AND s.ci='1000003';

-- ---------------- CU3: registro de tramites (Recepcion) ----------------
SELECT set_config('app.usuario_id', (SELECT id FROM usuario WHERE ci='1000005')::TEXT, false);

-- Ejemplo 1 (exterior, Argentina) y Ejemplo 2 (beca comedor DUBS)
INSERT INTO tramite(tipo, solicitante_id, carrera_id, destino, pais_destino, institucion_destino, finalidad, prioridad)
SELECT 'LEGALIZACION', u.id, u.carrera_id, x.dest::destino_tramite, x.pais, x.inst, x.fin, x.prio::prioridad_tramite
  FROM (VALUES ('221045112','NACIONAL', NULL,        'DUBS', 'Beca Comedor', 'NORMAL'),
               ('218032941','EXTERIOR', 'Argentina', 'Universidad de Buenos Aires', 'Convalidacion academica', 'ALTA'))
       AS x(reg, dest, pais, inst, fin, prio)
  JOIN usuario u ON u.registro = x.reg;

-- Ejemplo 3 (descuento en plazo) y un caso fuera de plazo
INSERT INTO tramite(tipo, solicitante_id, carrera_id, finalidad)
SELECT 'DESCUENTO_DIPLOMADO', u.id, u.carrera_id, 'Descuento del 50% en diplomado como modalidad de graduacion'
  FROM usuario u WHERE u.registro IN ('219023591', '215000111');

-- Documentos con su cantidad de paginas y el valorado que adjunta cada uno (Recepcion solo lo registra).
-- Mariana: Bs 15 + 15 + 45 = 75. Valeria no adjunto el valorado de la malla curricular:
-- el sistema crea automaticamente la observacion VALORADO_FALTANTE.
INSERT INTO tramite_documento(tramite_id, catalogo_documento_id, cantidad_paginas, cantidad_materias,
                              firmas_verificadas, nro_valorado, importe_valorado)
SELECT t.id, c.id, x.pag, x.mat, TRUE, x.valorado, x.importe
  FROM (VALUES ('221045112','CERT_NOTAS',     1, NULL::INT, 'TES-90011', 15::NUMERIC),
               ('221045112','ALUMNO_REGULAR', 1, NULL,      'TES-90012', 15),
               ('221045112','HISTORICO',      2, NULL,      'TES-90013', 45),
               ('218032941','PROG_ANALITICO', 70, 45,       'TES-90021', 450),
               ('218032941','PLAN_ESTUDIOS',  3, NULL,      'TES-90022', 45),
               ('218032941','MALLA',          1, NULL,      NULL,        NULL),
               ('218032941','CERT_NOTAS',     3, NULL,      'TES-90024', 45),
               ('218032941','HISTORICO',      5, NULL,      'TES-90025', 45)) AS x(reg, doc, pag, mat, valorado, importe)
  JOIN usuario u ON u.registro = x.reg
  JOIN tramite t ON t.solicitante_id = u.id
  JOIN catalogo_documento c ON c.codigo = x.doc;

-- Datos del diplomado y del Avance Academico (RN-02 se evalua automaticamente)
INSERT INTO solicitud_descuento(tramite_id, unidad_postgrado, nombre_diplomado, gestion_diplomado, nro_avance_academico,
                                regimen, anio_ultima_nota, periodo_ultima_nota)
SELECT t.id, 'UAGRM Business School', 'Diplomado en Comercio Internacional', 'I-2026', x.avance,
       'SEMESTRAL', x.anio, x.periodo
  FROM (VALUES ('219023591', '0110619', EXTRACT(YEAR FROM CURRENT_DATE)::INT - 1, 2),   -- en plazo
               ('215000111', '0098812', EXTRACT(YEAR FROM CURRENT_DATE)::INT - 3, 1))   -- fuera de plazo
       AS x(reg, avance, anio, periodo)
  JOIN usuario u ON u.registro = x.reg
  JOIN tramite t ON t.solicitante_id = u.id;

-- Validar requisitos
UPDATE tramite_requisito SET cumplido = TRUE, verificado_por = fn_usuario_actual(), fecha_verificacion = LOCALTIMESTAMP;
UPDATE tramite SET estado = 'EN_REVISION';

-- ---------------- CU4: Valeria queda observada (valorado faltante) y subsana ----------------
UPDATE tramite SET estado = 'OBSERVADO' WHERE solicitante_id = (SELECT id FROM usuario WHERE registro='218032941');

-- Valeria presenta el valorado faltante: la observacion pasa sola a SUBSANADA
UPDATE tramite_documento SET nro_valorado = 'TES-90107', importe_valorado = 15
 WHERE nro_valorado IS NULL
   AND tramite_id = (SELECT id FROM tramite WHERE solicitante_id = (SELECT id FROM usuario WHERE registro='218032941'));
UPDATE tramite SET estado = 'EN_REVISION' WHERE solicitante_id = (SELECT id FROM usuario WHERE registro='218032941');

-- Pedro quedo Sin Financiamiento (RN-02): se rechaza
UPDATE tramite SET estado = 'RECHAZADO' WHERE solicitante_id = (SELECT id FROM usuario WHERE registro='215000111');

-- ---------------- CU3: compilar expedientes y enviar a bandeja (Recepcion) ----------------
SELECT set_config('app.usuario_id', (SELECT id FROM usuario WHERE ci='1000004')::TEXT, false);
SELECT fn_asignar_folios(id) FROM tramite WHERE tipo = 'LEGALIZACION';
INSERT INTO expediente(tramite_id, ruta_pdf, total_fojas, hash_sha256, compilado_por)
SELECT id, '/expedientes/' || codigo || '.pdf', GREATEST(total_fojas, 4),
       encode(sha256(convert_to(codigo, 'UTF8')), 'hex'), fn_usuario_actual()
  FROM tramite WHERE estado = 'EN_REVISION';
UPDATE tramite SET estado = 'EN_BANDEJA_DESPACHO' WHERE estado = 'EN_REVISION';

-- ---------------- CU5: firma consolidada REMOTA del suplente (3 expedientes, 1 confirmacion) ----------------
SELECT set_config('app.usuario_id', (SELECT id FROM usuario WHERE ci='1000003')::TEXT, false);
INSERT INTO lote_firma(firmante_id, certificado_id, es_remota, ubicacion)
SELECT u.id, c.id, TRUE, 'La Paz (comision oficial)' FROM usuario u JOIN certificado_digital c ON c.usuario_id = u.id WHERE u.ci='1000003';
SELECT fn_firmar_lote((SELECT MAX(id) FROM lote_firma), (SELECT array_agg(tramite_id) FROM v_bandeja_despacho), 'MIIB...BASE64...');

-- ---------------- CU6: certificados / constancias con QR y conclusion ----------------
SELECT set_config('app.usuario_id', (SELECT id FROM usuario WHERE ci='1000004')::TEXT, false);
-- QR: correo al sistema con el asunto VERIFICARCERT["codigo","sha256"] (mismo formato que arma la aplicacion)
INSERT INTO certificado_oficial(tramite_id, tipo, ruta_pdfa, hash_sha256, codigo_verificacion, qr_contenido)
SELECT id, tipo, ruta, hash, codigo,
       'mailto:grupo20sa@tecnoweb.org.bo?subject=VERIFICARCERT%5B%22' || codigo || '%22%2C%22' || hash || '%22%5D'
  FROM (SELECT id, CASE tipo WHEN 'LEGALIZACION' THEN 'LEGALIZACION' ELSE 'CONSTANCIA_DESCUENTO' END::tipo_certificado AS tipo,
               '/certificados/' || codigo || '.pdf' AS ruta,
               encode(sha256(convert_to(codigo || 'cert', 'UTF8')), 'hex') AS hash, gen_random_uuid() AS codigo
          FROM tramite WHERE estado = 'FIRMADO_DIGITALMENTE') t;

UPDATE tramite SET estado = 'DERIVADO_RECTORADO' WHERE destino = 'EXTERIOR';
SELECT set_config('app.usuario_id', (SELECT id FROM usuario WHERE ci='1000006')::TEXT, false);
UPDATE tramite SET estado = 'CONCLUIDO' WHERE estado = 'DERIVADO_RECTORADO';
SELECT set_config('app.usuario_id', (SELECT id FROM usuario WHERE ci='1000004')::TEXT, false);
UPDATE tramite SET estado = 'CONCLUIDO' WHERE estado = 'FIRMADO_DIGITALMENTE';

-- Constancia de entrega del descuento (Seccion III)
UPDATE solicitud_descuento SET nro_formulario_emitido = 'FD-2026-0001', fecha_entrega = CURRENT_DATE
 WHERE financiamiento = 'CON_FINANCIAMIENTO';

-- ---------------- CU2 / CU7 ----------------
SELECT * FROM fn_indicadores_gestion(date_trunc('month', CURRENT_DATE)::DATE, CURRENT_DATE);
SELECT fn_generar_alertas_sla();

-- Las notificaciones de los datos de prueba no se envian por correo (direcciones ficticias)
UPDATE notificacion SET enviada = TRUE;
