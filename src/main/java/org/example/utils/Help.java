package org.example.utils;

import org.example.dato.enums.RolUsuario;
import org.example.dato.entity.Usuario;
import org.example.presentation.Permisos;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * HELP: comandos organizados por rol. Los grupos se arman con los permisos de Permisos, asi la ayuda siempre
 * coincide con lo que cada rol puede ejecutar. Cada comando aparece una sola vez, en el grupo de roles que lo usan.
 */
public class Help {

    private record Comando(int cu, String nombre, String funcionalidad, String sintaxis) {
    }

    private static final String TD = "style=\"text-align:left;padding:8px;border:1px solid black;\"";
    private static final String SECCION = "style=\"background-color:#f2f2f2;font-weight:bold;padding:8px;"
            + "border:1px solid black;text-align:left;\"";
    private static final String SECCION_PROPIA = "style=\"background-color:#dbe7f6;font-weight:bold;padding:8px;"
            + "border:1px solid black;text-align:left;\"";

    private static final Map<RolUsuario, String> NOMBRES = Map.of(
            RolUsuario.ADMINISTRADOR, "Administrador",
            RolUsuario.VICERRECTOR, "Vicerrector/a",
            RolUsuario.RECTORADO, "Rectorado",
            RolUsuario.RECEPCION, "Recepcion",
            RolUsuario.SUPLENTE, "Suplente (Decano)",
            RolUsuario.ESTUDIANTE, "Estudiante");

    // Orden de los casos de uso dentro de cada grupo
    private static final Set<RolUsuario> PERSONAL = EnumSet.of(RolUsuario.ADMINISTRADOR, RolUsuario.VICERRECTOR,
            RolUsuario.RECTORADO, RolUsuario.RECEPCION);
    // Lo que el suplente solo puede hacer mientras suple al Vicerrector/a (lo verifica el negocio)
    private static final Set<String> SOLO_AUTORIDAD_VIGENTE = Set.of("BANDEJA", "VERLEGAJO", "FIRMARLOTE",
            "ESTTRAMITE", "REGOBSERVACION", "ANUOBSERVACION");

    private static final List<Comando> COMANDOS = List.of(
            c(0, "HELP", "Ayuda", "HELP[]  (esta lista; si su correo esta registrado, se resaltan sus comandos)"),
            c(1, "LISUSUARIO", "Listar Usuarios",
                    "LISUSUARIO[]  o  LISUSUARIO[\"rol\"]  (rol: ADMINISTRADOR/VICERRECTOR/RECTORADO/RECEPCION/SUPLENTE/ESTUDIANTE)"),
            c(1, "BUSUSUARIO", "Buscar Usuario",
                    "BUSUSUARIO[id]  o  BUSUSUARIO[\"email\"]"),
            c(1, "REGUSUARIO", "Registrar Usuario",
                    "REGUSUARIO[\"nombres\", \"apellidos\", \"ci\", \"registro\", \"email\", \"telefono\", \"password\", \"rol\", carrera_id, \"cargo\"]" + "<br>Deje vacios (\"\") los campos opcionales: registro, telefono, carrera_id y cargo. " + "Registro y carrera_id son obligatorios para ESTUDIANTE." + "<br>Cargo: RECTOR/VICERRECTOR/SECRETARIO_GENERAL/DECANO/VICEDECANO/DIRECTOR_CARRERA/JEFE_ADMISIONES/" + "JEFE_DAGA/ENCARGADO_LEGALIZACIONES/FUNCIONARIO_VENTANILLA/SECRETARIO_RECTORADO. " + "El rol VICERRECTOR exige cargo VICERRECTOR; el rol SUPLENTE exige cargo DECANO; DECANO, VICEDECANO y DIRECTOR_CARRERA exigen carrera_id."),
            c(1, "MODUSUARIO", "Modificar Usuario",
                    "MODUSUARIO[id, \"nombres\", \"apellidos\", \"ci\", \"registro\", \"email\", \"telefono\", \"rol\", carrera_id, \"cargo\"]"),
            c(1, "PASSUSUARIO", "Cambiar Contraseña",
                    "PASSUSUARIO[id, \"password_actual\", \"password_nueva\"]"),
            c(1, "ESTUSUARIO", "Activar / Desactivar Usuario",
                    "ESTUSUARIO[id, true/false]"),
            c(1, "DELUSUARIO", "Eliminar Usuario",
                    "DELUSUARIO[id]  (solo si no tiene tramites ni otros registros asociados)"),
            c(1, "LISFACULTAD", "Listar Facultades",
                    "LISFACULTAD[]  (ordenadas por prelacion)"),
            c(1, "BUSFACULTAD", "Buscar Facultad",
                    "BUSFACULTAD[id]  o  BUSFACULTAD[\"codigo\"]"),
            c(1, "REGFACULTAD", "Registrar Facultad",
                    "REGFACULTAD[\"codigo\", \"nombre\", orden_prelacion, anio_creacion]" + "<br>orden_prelacion: 1 = la mas antigua (su Decano suple al Vicerrector). anio_creacion es opcional (\"\")."),
            c(1, "MODFACULTAD", "Modificar Facultad",
                    "MODFACULTAD[id, \"codigo\", \"nombre\", orden_prelacion, anio_creacion]"),
            c(1, "DELFACULTAD", "Eliminar Facultad",
                    "DELFACULTAD[id]  (solo si no tiene carreras asociadas)"),
            c(1, "LISCARRERA", "Listar Carreras",
                    "LISCARRERA[]"),
            c(1, "BUSCARRERA", "Buscar Carrera",
                    "BUSCARRERA[id]  o  BUSCARRERA[\"codigo\"]"),
            c(1, "REGCARRERA", "Registrar Carrera",
                    "REGCARRERA[\"codigo\", \"nombre\", facultad_id]"),
            c(1, "MODCARRERA", "Modificar Carrera",
                    "MODCARRERA[id, \"codigo\", \"nombre\", facultad_id]"),
            c(1, "DELCARRERA", "Eliminar Carrera",
                    "DELCARRERA[id]  (solo si no tiene usuarios ni tramites asociados)"),
            c(2, "LISDELEGACION", "Listar Delegaciones",
                    "LISDELEGACION[]  o  LISDELEGACION[\"estado\"]  (estado: ACTIVA/FINALIZADA/REVOCADA)"),
            c(2, "BUSDELEGACION", "Buscar Delegacion",
                    "BUSDELEGACION[id]"),
            c(2, "REGDELEGACION", "Registrar Delegacion",
                    "REGDELEGACION[titular_id, suplente_id, \"nro_resolucion\", \"fecha_resolucion\", \"motivo\", \"detalle_motivo\", \"justificacion_prelacion\", \"fecha_inicio\", \"fecha_fin\"]" + "<br>Fechas en formato AAAA-MM-DD. Motivo: VIAJE/COMISION_OFICIAL/AUSENCIA/VACACION/LICENCIA/BAJA_MEDICA/ASUME_RECTORADO/OTRO " + "(detalle_motivo obligatorio si es OTRO). El suplente debe ser el Decano de la facultad con mejor " + "orden de prelacion (LISFACULTAD); si esta impedido, puede designarse al siguiente indicando " + "justificacion_prelacion (Art. 46). Deje vacios (\"\") detalle_motivo y justificacion_prelacion " + "si no aplican. Se registra a nombre del Administrador que envia el comando."),
            c(2, "MODDELEGACION", "Modificar Delegacion",
                    "MODDELEGACION[id, titular_id, suplente_id, \"nro_resolucion\", \"fecha_resolucion\", \"motivo\", \"detalle_motivo\", \"justificacion_prelacion\", \"fecha_inicio\", \"fecha_fin\"]" + "  (solo ACTIVAS y sin firmas realizadas)"),
            c(2, "REVDELEGACION", "Revocar Delegacion",
                    "REVDELEGACION[id]"),
            c(2, "FINDELEGACION", "Finalizar Delegacion",
                    "FINDELEGACION[id]"),
            c(2, "AUTVIGENTE", "Autoridad Vigente",
                    "AUTVIGENTE[]"),
            c(3, "LISUNIDADORIGEN", "Listar Unidades de Origen",
                    "LISUNIDADORIGEN[]"),
            c(3, "BUSUNIDADORIGEN", "Buscar Unidad de Origen",
                    "BUSUNIDADORIGEN[id]  o  BUSUNIDADORIGEN[\"codigo\"]"),
            c(3, "REGUNIDADORIGEN", "Registrar Unidad de Origen",
                    "REGUNIDADORIGEN[\"codigo\", \"nombre\"]"),
            c(3, "LISCATDOCUMENTO", "Listar Catalogo",
                    "LISCATDOCUMENTO[]  o  LISCATDOCUMENTO[\"activos\"]"),
            c(3, "BUSCATDOCUMENTO", "Buscar Documento",
                    "BUSCATDOCUMENTO[id]  o  BUSCATDOCUMENTO[\"codigo\"]"),
            c(3, "REGCATDOCUMENTO", "Registrar Documento",
                    "REGCATDOCUMENTO[\"codigo\", \"nombre\", unidad_emisora_id, \"unidad_cobro\", arancel_referencial]" + "<br>Unidad de cobro: FOJA/MATERIA/DOCUMENTO. Arancel en Bs. (ej. 15 o 45.50)"),
            c(3, "MODCATDOCUMENTO", "Modificar Documento",
                    "MODCATDOCUMENTO[id, \"codigo\", \"nombre\", unidad_emisora_id, \"unidad_cobro\", arancel_referencial]"),
            c(3, "ESTCATDOCUMENTO", "Activar/Desactivar Documento",
                    "ESTCATDOCUMENTO[id, true|false]"),
            c(3, "DELCATDOCUMENTO", "Eliminar Documento",
                    "DELCATDOCUMENTO[id]  (solo si no fue usado en tramites; si no, desactivelo)"),
            c(3, "LISFIRMAPREC", "Listar Firmas Precedentes",
                    "LISFIRMAPREC[]  o  LISFIRMAPREC[catalogo_documento_id]  o  LISFIRMAPREC[\"codigo_documento\"]"),
            c(3, "REGFIRMAPREC", "Registrar Firma Precedente",
                    "REGFIRMAPREC[catalogo_documento_id, orden, unidad_id, \"cargo_firmante\", true|false]" + "<br>El ultimo valor indica si requiere sello. El orden no puede repetirse en el mismo documento."),
            c(3, "MODFIRMAPREC", "Modificar Firma Precedente",
                    "MODFIRMAPREC[id, catalogo_documento_id, orden, unidad_id, \"cargo_firmante\", true|false]"),
            c(3, "DELFIRMAPREC", "Eliminar Firma Precedente",
                    "DELFIRMAPREC[id]"),
            c(3, "LISREQUISITO", "Listar Requisitos",
                    "LISREQUISITO[]  o  LISREQUISITO[\"LEGALIZACION|DESCUENTO_DIPLOMADO\"]"),
            c(3, "BUSREQUISITO", "Buscar Requisito",
                    "BUSREQUISITO[id]"),
            c(3, "REGREQUISITO", "Registrar Requisito",
                    "REGREQUISITO[\"tipo\", \"codigo\", \"descripcion\", true|false, \"pais_aplica\"]" + "<br>true|false = obligatorio. Pais vacio (\"\") = todos los destinos. Se aplica solo a los tramites que se registren despues."),
            c(3, "MODREQUISITO", "Modificar Requisito",
                    "MODREQUISITO[id, \"tipo\", \"codigo\", \"descripcion\", true|false, \"pais_aplica\"]"),
            c(3, "DELREQUISITO", "Eliminar Requisito",
                    "DELREQUISITO[id]  (solo si no fue asignado a tramites)"),
            c(4, "LISFLUJOPASO", "Listar Pasos",
                    "LISFLUJOPASO[]  o  LISFLUJOPASO[\"LEGALIZACION|DESCUENTO_DIPLOMADO\"]"),
            c(4, "BUSFLUJOPASO", "Buscar Paso",
                    "BUSFLUJOPASO[id]"),
            c(4, "REGFLUJOPASO", "Registrar Paso",
                    "REGFLUJOPASO[\"tipo\", \"destino\", orden, unidad_id, \"nombre\", \"descripcion\", \"firma_requerida\", \"sello_requerido\", \"estado_asociado\"]" + "<br>Destino: NACIONAL/EXTERIOR o \"\" para ambos. Descripcion, firma, sello y estado son opcionales (\"\")."),
            c(4, "MODFLUJOPASO", "Modificar Paso",
                    "MODFLUJOPASO[id, \"tipo\", \"destino\", orden, unidad_id, \"nombre\", \"descripcion\", \"firma_requerida\", \"sello_requerido\", \"estado_asociado\"]"),
            c(4, "DELFLUJOPASO", "Eliminar Paso",
                    "DELFLUJOPASO[id]"),
            c(3, "LISTRAMITE", "Listar Tramites",
                    "LISTRAMITE[]  o  LISTRAMITE[\"estado\"]  (INGRESADO, EN_REVISION, OBSERVADO...)"),
            c(3, "BUSTRAMITE", "Ver Tramite",
                    "BUSTRAMITE[id|\"codigo\"]  (ficha con documentos, requisitos, expediente y lo pendiente para el despacho)"),
            c(3, "REGTRAMITE", "Registrar Tramite",
                    "REGTRAMITE[\"tipo\", solicitante_id, carrera_id, \"destino\", \"pais_destino\", \"institucion_destino\", \"finalidad\", \"prioridad\"]" + "<br>Tipo: LEGALIZACION/DESCUENTO_DIPLOMADO. El solicitante es un ESTUDIANTE; carrera_id vacio (\"\") = la del estudiante. " + "Destino: NACIONAL (sin pais) o EXTERIOR (con pais, ej. ARGENTINA); el descuento siempre es NACIONAL. " + "Prioridad: NORMAL/ALTA/URGENTE (vacio = NORMAL). Los requisitos se asignan solos segun tipo y pais."),
            c(3, "MODTRAMITE", "Modificar Tramite",
                    "MODTRAMITE[id|\"codigo\", \"destino\", \"pais_destino\", \"institucion_destino\", \"finalidad\", \"prioridad\"]  (solo INGRESADO, EN_REVISION u OBSERVADO)"),
            c(3, "LISDOCTRAMITE", "Listar Documentos",
                    "LISDOCTRAMITE[tramite_id|\"codigo\"]"),
            c(3, "REGDOCTRAMITE", "Registrar Documento",
                    "REGDOCTRAMITE[tramite_id|\"codigo\", catalogo_documento_id, cantidad_paginas, cantidad_materias, true|false]" + "<br>Adjunte el PDF escaneado al correo (debe tener exactamente cantidad_paginas). " + "cantidad_materias solo si el arancel es por MATERIA (\"\" si no). true|false = emitido por la UAGRM (false lo rechaza)."),
            c(3, "MODDOCTRAMITE", "Modificar Documento",
                    "MODDOCTRAMITE[id, catalogo_documento_id, cantidad_paginas, cantidad_materias, true|false]"),
            c(3, "PDFDOCTRAMITE", "Adjuntar PDF",
                    "PDFDOCTRAMITE[id]  (adjunte un PDF; reemplaza el anterior)"),
            c(3, "VALDOCTRAMITE", "Registrar Valorado",
                    "VALDOCTRAMITE[id, \"nro_valorado\", importe]  (el area no cobra: se registra el comprobante de caja; ej. importe 45 o \"45,50\")"),
            c(3, "FIRDOCTRAMITE", "Verificar Firmas",
                    "FIRDOCTRAMITE[id, true|false]  (cadena de firmas y sellos precedentes completa, ver LISFIRMAPREC)"),
            c(3, "DELDOCTRAMITE", "Quitar Documento",
                    "DELDOCTRAMITE[id]"),
            c(3, "LISREQTRAMITE", "Listar Requisitos del Tramite",
                    "LISREQTRAMITE[tramite_id|\"codigo\"]"),
            c(3, "VERREQTRAMITE", "Verificar Requisito",
                    "VERREQTRAMITE[tramite_id|\"codigo\", requisito_id|\"codigo_requisito\", true|false]  (ej. VERREQTRAMITE[\"LEG-2026-000003\", \"CARTA\", true])"),
            c(3, "REGDESCUENTO", "Registrar Datos del Diplomado",
                    "REGDESCUENTO[tramite_id|\"codigo\", \"unidad_postgrado\", \"nombre_diplomado\", \"gestion\", \"fecha_inicio\", \"nro_avance_academico\", \"regimen\", anio_ultima_nota, periodo_ultima_nota]" + "<br>Gestion: I-2026, II-2026 o 2026. Regimen SEMESTRAL (periodo 1 o 2) o ANUAL (periodo \"\"). " + "El plazo RN-02 se evalua solo: fuera de plazo queda SIN FINANCIAMIENTO."),
            c(3, "MODDESCUENTO", "Modificar Datos del Diplomado",
                    "MODDESCUENTO[...]  (mismos parametros que REGDESCUENTO)"),
            c(3, "REPDESCUENTO", "Registrar Reprobacion",
                    "REPDESCUENTO[tramite_id|\"codigo\", \"modulo_reprobado\", \"fecha_perdida\"]  (RN-03; fecha vacia = hoy)"),
            c(3, "ENTDESCUENTO", "Registrar Entrega de Constancia (Seccion III)",
                    "ENTDESCUENTO[tramite_id|\"codigo\", \"nro_formulario\"]" + "<br>Con el tramite CONCLUIDO y el descuento CON_FINANCIAMIENTO. "
                    + "Se registra una sola vez, con la fecha de hoy; el N° de formulario no puede repetirse."),
            c(3, "COMPEXPEDIENTE", "Compilar Expediente",
                    "COMPEXPEDIENTE[tramite_id|\"codigo\"]" + "<br>Legalizacion: une los PDF de los documentos con foliacion continua. " + "Descuento: adjunte los PDF del legajo (carta, formulario, avance, GRL) en ese orden. " + "Cualquier cambio posterior en los documentos exige recompilar."),
            c(3, "LISEXPEDIENTE", "Versiones del Expediente",
                    "LISEXPEDIENTE[tramite_id|\"codigo\"]"),
            c(4, "ESTTRAMITE", "Cambiar Estado",
                    "ESTTRAMITE[id|\"codigo\", \"estado\", \"motivo\"]" + "<br>INGRESADO &rarr; EN_REVISION &rarr; EN_BANDEJA_DESPACHO &rarr; (firma) &rarr; DERIVADO_RECTORADO (solo EXTERIOR) &rarr; CONCLUIDO. " + "OBSERVADO exige una observacion pendiente; RECHAZADO exige motivo. " + "Desde la bandeja, la autoridad vigente puede devolverlo a OBSERVADO. Si falta algo, el mensaje indica que."),
            c(4, "LISOBSERVACION", "Listar Observaciones",
                    "LISOBSERVACION[tramite_id|\"codigo\"]  o  LISOBSERVACION[tramite_id|\"codigo\", \"PENDIENTE|SUBSANADA|ANULADA\"]"),
            c(4, "REGOBSERVACION", "Registrar Observacion",
                    "REGOBSERVACION[tramite_id|\"codigo\", \"tipo\", \"descripcion\", tramite_documento_id]" + "<br>Tipo: FOJA_ILEGIBLE/SELLO_FALTANTE/FIRMA_FALTANTE/FOLIACION_INCORRECTA/DOCUMENTO_EXTERNO/FUERA_DE_PLAZO/OTRO. " + "Documento vacio (\"\") = todo el tramite. Las de valorado las registra el sistema."),
            c(4, "SUBOBSERVACION", "Subsanar Observacion",
                    "SUBOBSERVACION[id]"),
            c(4, "ANUOBSERVACION", "Anular Observacion",
                    "ANUOBSERVACION[id]"),
            c(4, "GUIAPROCESAL", "Guia Procesal",
                    "GUIAPROCESAL[\"LEGALIZACION|DESCUENTO_DIPLOMADO\", \"NACIONAL|EXTERIOR\"]"),
            c(4, "FLUJOTRAMITE", "Ruta del Tramite",
                    "FLUJOTRAMITE[id|\"codigo\"]  (pasos cumplidos y pendientes, y origen y firmas de cada documento)"),
            c(4, "BITACORA", "Bitacora",
                    "BITACORA[id|\"codigo\"]  o  BITACORA[]  (ultimos 50 eventos: Administrador y Vicerrector/a)"),
            c(4, "VERBITACORA", "Verificar Bitacora",
                    "VERBITACORA[]  (comprueba que nadie altero el historial)"),
            c(5, "BANDEJA", "Bandeja de Despacho",
                    "BANDEJA[]  o  BANDEJA[\"tipo\", \"destino\", \"prioridad\"]  (vacio = todos)" + "<br>Ordenada por prioridad, semaforo SLA, tipo y destino. Personal del area y la autoridad vigente."),
            c(5, "VERLEGAJO", "Previsualizar Legajo",
                    "VERLEGAJO[tramite_id|\"codigo\"]  o  VERLEGAJO[tramite_id|\"codigo\", desde, hasta]" + "<br>Devuelve el expediente en PDF adjunto con su indice de foliacion; con desde/hasta, solo esas fojas."),
            c(5, "REGCERTDIGITAL", "Registrar Certificado de Firma",
                    "REGCERTDIGITAL[\"pin\"]  (adjunte su certificado .p12 o .pfx)" + "<br>Lo registra el propio Vicerrector/a o Decano. Serie, emisor y vigencia se leen del certificado; el PIN no se guarda."),
            c(5, "LISCERTDIGITAL", "Listar Certificados",
                    "LISCERTDIGITAL[]  o  LISCERTDIGITAL[usuario_id]  (fuera del Administrador, solo los propios)"),
            c(5, "ESTCERTDIGITAL", "Activar / Desactivar Certificado",
                    "ESTCERTDIGITAL[id, true/false]"),
            c(5, "FIRMARLOTE", "Firmar Expedientes",
                    "FIRMARLOTE[\"pin\", \"ubicacion\", tramite1, tramite2, ...]  o  FIRMARLOTE[\"pin\", \"ubicacion\", \"TODOS\"]" + "<br>Firma PAdES de uno o varios expedientes de la bandeja con una sola confirmacion (max. 50). " + "Con ubicacion (ej. \"La Paz - comision oficial\") queda como firma remota; \"\" = en el despacho. " + "Firma la autoridad vigente: el suplente lo hace como Vicerrector/a Interino/a citando la resolucion. " + "Si un tramite no puede firmarse, no se firma ninguno."),
            c(5, "LISFIRMA", "Firmas del Tramite",
                    "LISFIRMA[tramite_id|\"codigo\"]"),
            c(5, "LISLOTE", "Lotes de Firma",
                    "LISLOTE[]  (ultimos 20)  o  LISLOTE[id]"),
            c(6, "VERCERT", "Descargar Certificado",
                    "VERCERT[tramite_id|\"codigo\"|\"numero_certificado\"]  (adjunta el certificado y el expediente legalizado; el estudiante, solo los suyos)"),
            c(6, "LISCERT", "Listar Certificados Emitidos",
                    "LISCERT[]  (ultimos 50)"),
            c(6, "ANULCERT", "Anular Certificado",
                    "ANULCERT[id|\"numero_certificado\", \"motivo\"]" + "<br>Definitivo: VERIFICARCERT respondera que no tiene validez "
                    + "y se avisa al interesado. Si el tramite aun no concluyo, no podra concluirse sin un certificado vigente."),
            c(6, "VERIFICARCERT", "Verificar Certificado (publico)",
                    "VERIFICARCERT[\"codigo\"]  adjuntando el PDF, o  VERIFICARCERT[\"codigo\", \"sha256\"]" + "<br>El codigo es el UUID impreso. Al escanear el QR se abre este correo con el asunto ya escrito. Indica si es VALIDO, ANULADO o fue alterado."),
            c(6, "SEGUIMIENTO", "Seguimiento del Tramite (publico)",
                    "SEGUIMIENTO[\"registro\", \"ci\"]  (estado, observaciones pendientes y certificado de sus tramites)"),
            c(7, "SEMAFORO", "Semaforo SLA",
                    "SEMAFORO[]  o  SEMAFORO[\"ROJO|AMARILLO|VERDE\"]" + "<br>Tramites en curso segun las 72 horas habiles (lunes a viernes; el reloj se detiene en OBSERVADO). " + "AMARILLO = supero el porcentaje de alerta; ROJO = vencido."),
            c(7, "TIEMPOSTRAMITE", "Tiempos por Fase",
                    "TIEMPOSTRAMITE[tramite_id|\"codigo\"]"),
            c(7, "LISALERTA", "Alertas SLA",
                    "LISALERTA[]  (pendientes)  o  LISALERTA[\"TODAS\"]. El sistema las genera solo cada pocos minutos y avisa a Recepcion."),
            c(7, "ATENDERALERTA", "Atender Alerta",
                    "ATENDERALERTA[id]  (Recepcion / Administrador)"),
            c(7, "GENALERTAS", "Generar Alertas Ahora",
                    "GENALERTAS[]  (Recepcion / Administrador)"),
            c(7, "LISSLA", "Plazos SLA",
                    "LISSLA[]"),
            c(7, "MODSLA", "Modificar Plazo SLA",
                    "MODSLA[\"LEGALIZACION|DESCUENTO_DIPLOMADO|GENERAL\", plazo_horas, porcentaje_alerta]"),
            c(7, "LISNOTIFICACION", "Mis Notificaciones",
                    "LISNOTIFICACION[]  (sin leer)  o  LISNOTIFICACION[\"TODAS\"]" + "<br>Tambien le llegan por correo: un mensaje con todas sus novedades (pendientes de revision o de firma, " + "derivaciones a Rectorado, cambios de estado y alertas SLA)."),
            c(7, "LEERNOTIFICACION", "Marcar como Leida",
                    "LEERNOTIFICACION[id]  o  LEERNOTIFICACION[\"TODAS\"]"),
            c(8, "REPTRAMITES", "Tramites Atendidos",
                    "REPTRAMITES[]  o  REPTRAMITES[\"desde\", \"hasta\"]  (por estado, tipo, destino y pais)"),
            c(8, "REPCARRERA", "Distribucion por Carrera",
                    "REPCARRERA[]  o  REPCARRERA[\"desde\", \"hasta\"]"),
            c(8, "REPTIEMPOS", "Tiempos de Despacho",
                    "REPTIEMPOS[]  o  REPTIEMPOS[\"desde\", \"hasta\"]  (promedio, maximo y % dentro de 72 h habiles)"),
            c(8, "REPVALORADOS", "Recaudacion por Valorados",
                    "REPVALORADOS[]  o  REPVALORADOS[\"desde\", \"hasta\"]  (por documento, mes y carrera)"),
            c(8, "REPDESCUENTOS", "Descuentos de Diplomado",
                    "REPDESCUENTOS[]"),
            c(8, "REPOBSERVACIONES", "Observaciones",
                    "REPOBSERVACIONES[]"),
            c(8, "INDICADORES", "Indicadores de Gestion",
                    "INDICADORES[]  (mes actual)  o  INDICADORES[\"desde\", \"hasta\"]" + "<br>Cumplimiento de las 72 h, tiempo promedio, % con observaciones, firmas remotas e interinas, delegaciones.")
    );

    private static final List<String[]> NOTAS = List.of(
            new String[]{"Asunto del correo", "COMANDO[param1, param2, ...]. Los textos con comas deben ir entre comillas: "
                    + "\"Carta con items, paginas y pais\". La coma solo separa parametros fuera de comillas."},
            new String[]{"Certificado oficial", "Se emite solo al firmar con FIRMARLOTE: certificado de legalizacion (CL-) o "
                    + "constancia de descuento (CD-) en PDF/A, firmado digitalmente y con QR. Si firma el suplente, indica "
                    + "Vicerrector/a Interino/a y su resolucion."},
            new String[]{"Reportes", "REP... e INDICADORES: sin parametros abarcan todo el historial; con [\"desde\", \"hasta\"] "
                    + "(AAAA-MM-DD) el periodo indicado. Llegan con grafico de barras y un CSV adjunto para Excel."});

    private Help() {
    }

    private static Comando c(int cu, String nombre, String funcionalidad, String sintaxis) {
        return new Comando(cu, nombre, funcionalidad, sintaxis);
    }

    public static String getHelp() {
        return getHelp(null);
    }

    /** usuario NULL = remitente no registrado: ve todo, sin resaltar. */
    public static String getHelp(Usuario usuario) {
        RolUsuario rol = usuario == null ? null : usuario.getRol();
        StringBuilder html = new StringBuilder("<h1>SISTEMA DE LEGALIZACIONES - COMANDOS POR ROL</h1>")
                .append("<p>Envie un correo con el comando en el asunto: <b>COMANDO[param1,param2,...]</b>. ")
                .append("Se ejecuta a nombre del usuario registrado con el correo remitente y segun su rol.</p>");
        if (rol != null) {
            html.append("<p><b>Su rol es ").append(NOMBRES.get(rol))
                    .append(":</b> puede usar los comandos de las secciones resaltadas en azul.</p>");
        }

        Map<Set<RolUsuario>, List<Comando>> grupos = agrupar();
        html.append(indice(grupos, rol));
        html.append("<table style=\"border-collapse:collapse;width:100%;border:1px solid black;\">");
        for (Map.Entry<Set<RolUsuario>, List<Comando>> grupo : grupos.entrySet()) {
            Set<RolUsuario> roles = grupo.getKey();
            boolean propio = rol != null && (roles.isEmpty() || roles.contains(rol));
            html.append("<tr><td colspan=\"3\" ").append(propio ? SECCION_PROPIA : SECCION).append(">")
                    .append(propio ? "&#9733; " : "").append(Html.escapar(titulo(roles))).append(aclaracion(roles, grupo.getValue()))
                    .append("</td></tr>");
            for (Comando comando : grupo.getValue()) {
                html.append("<tr><td ").append(TD).append(">").append(comando.cu() == 0 ? "" : "CU" + comando.cu())
                        .append("</td><td ").append(TD).append(">").append(comando.funcionalidad())
                        .append("</td><td ").append(TD).append(">").append(comando.sintaxis()).append("</td></tr>");
            }
        }
        html.append("<tr><td colspan=\"3\" ").append(SECCION).append(">Notas generales</td></tr>");
        for (String[] nota : NOTAS) {
            html.append("<tr><td ").append(TD).append("></td><td ").append(TD).append(">").append(nota[0])
                    .append("</td><td ").append(TD).append(">").append(nota[1]).append("</td></tr>");
        }
        return html.append("</table>").toString();
    }

    /*
     * Un grupo por cada conjunto de roles distinto: primero los publicos, luego de los mas generales (mas roles)
     * a los mas restringidos; dentro de cada grupo, en el orden de los casos de uso.
     */
    private static Map<Set<RolUsuario>, List<Comando>> agrupar() {
        Map<Set<RolUsuario>, List<Comando>> grupos = new LinkedHashMap<>();
        for (Comando comando : COMANDOS) {
            Set<RolUsuario> roles = Permisos.esPublico(comando.nombre()) ? Set.of() : Permisos.roles(comando.nombre());
            grupos.computeIfAbsent(roles, k -> new ArrayList<>()).add(comando);
        }
        Comparator<Set<RolUsuario>> orden = Comparator.<Set<RolUsuario>>comparingInt(r -> r.isEmpty() ? 0 : 1)
                .thenComparing(Comparator.<Set<RolUsuario>>comparingInt(Set::size).reversed())
                .thenComparing(r -> r.stream().mapToInt(Enum::ordinal).min().orElse(0));
        Map<Set<RolUsuario>, List<Comando>> ordenados = new LinkedHashMap<>();
        grupos.keySet().stream().sorted(orden).forEach(r -> ordenados.put(r, grupos.get(r)));
        return ordenados;
    }

    // Indice rapido: que comandos tiene cada rol
    private static String indice(Map<Set<RolUsuario>, List<Comando>> grupos, RolUsuario propio) {
        StringBuilder html = new StringBuilder("<h3>Resumen por rol</h3>")
                .append("<table style=\"border-collapse:collapse;width:100%;border:1px solid black;\">");
        for (RolUsuario rol : RolUsuario.values()) {
            String comandos = grupos.entrySet().stream()
                    .filter(g -> !g.getKey().isEmpty() && g.getKey().contains(rol))
                    .flatMap(g -> g.getValue().stream())
                    .sorted(Comparator.comparingInt(COMANDOS::indexOf))
                    .map(Comando::nombre)
                    .collect(Collectors.joining(", "));
            html.append("<tr><td ").append(rol == propio ? SECCION_PROPIA : SECCION).append(">")
                    .append(NOMBRES.get(rol)).append("</td><td ").append(TD).append(">").append(comandos)
                    .append("</td></tr>");
        }
        String publicos = grupos.getOrDefault(Set.of(), List.of()).stream().map(Comando::nombre)
                .collect(Collectors.joining(", "));
        html.append("<tr><td ").append(SECCION).append(">Sin registro</td><td ").append(TD).append(">")
                .append(publicos).append("</td></tr></table><h3>Detalle de los comandos</h3>");
        return html.toString();
    }

    private static String titulo(Set<RolUsuario> roles) {
        if (roles.isEmpty()) {
            return "Publico (no requiere estar registrado)";
        }
        if (roles.equals(EnumSet.allOf(RolUsuario.class))) {
            return "Todos los usuarios registrados";
        }
        if (roles.equals(PERSONAL)) {
            return "Personal del area (Administrador, Vicerrector/a, Rectorado, Recepcion)";
        }
        if (roles.containsAll(PERSONAL)) {
            Set<RolUsuario> otros = EnumSet.copyOf(roles);
            otros.removeAll(PERSONAL);
            return "Personal del area y " + otros.stream().sorted().map(NOMBRES::get).collect(Collectors.joining(", "));
        }
        return roles.stream().sorted().map(NOMBRES::get).collect(Collectors.joining(", "));
    }

    // Restricciones que se comprueban en el negocio, no en el rol
    private static String aclaracion(Set<RolUsuario> roles, List<Comando> comandos) {
        List<String> notas = new ArrayList<>();
        if (roles.contains(RolUsuario.SUPLENTE) && roles.size() < RolUsuario.values().length) {
            String restringidos = comandos.stream().map(Comando::nombre).filter(SOLO_AUTORIDAD_VIGENTE::contains)
                    .collect(Collectors.joining(", "));
            notas.add(restringidos.isEmpty() ? "el suplente: los de su propio certificado de firma"
                    : "el suplente: " + restringidos + " solo mientras suple al Vicerrector/a por delegacion");
        }
        if (roles.contains(RolUsuario.ESTUDIANTE) && roles.size() < RolUsuario.values().length) {
            notas.add("el estudiante, solo sus propios tramites");
        }
        if (roles.size() == RolUsuario.values().length) {
            notas.add("cada usuario, solo lo suyo");
        }
        return notas.isEmpty() ? "" : "<br><span style=\"font-weight:normal;\">(" + String.join("; ", notas) + ")</span>";
    }
}
