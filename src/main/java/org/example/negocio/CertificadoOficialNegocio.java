package org.example.negocio;

import org.example.dato.CarreraDato;
import org.example.dato.CatalogoDocumentoDato;
import org.example.dato.CertificadoOficialDato;
import org.example.dato.ExpedienteDato;
import org.example.dato.FirmaDigitalDato;
import org.example.dato.SolicitudDescuentoDato;
import org.example.dato.TramiteDato;
import org.example.dato.TramiteDocumentoDato;
import org.example.dato.UsuarioDato;
import org.example.dato.entity.Carrera;
import org.example.dato.entity.CatalogoDocumento;
import org.example.dato.entity.CertificadoOficial;
import org.example.dato.enums.DestinoTramite;
import org.example.dato.enums.EstadoCertificado;
import org.example.dato.enums.EstadoTramite;
import org.example.dato.enums.EstadoDocumento;
import org.example.dato.enums.EstadoFinanciamiento;
import org.example.dato.entity.FirmaDigital;
import org.example.dato.enums.RolUsuario;
import org.example.dato.entity.Seguimiento;
import org.example.dato.entity.SolicitudDescuento;
import org.example.dato.enums.TipoCertificado;
import org.example.dato.enums.TipoTramite;
import org.example.dato.entity.Tramite;
import org.example.dato.entity.TramiteDocumento;
import org.example.dato.entity.Usuario;
import org.example.dato.entity.VerificacionCertificado;
import org.example.services.Adjunto;
import org.example.services.Almacen;
import org.example.services.CertificadoPdfService;
import org.example.services.ConexionDB;
import org.example.services.FirmaService;
import org.example.services.PdfService;
import org.example.services.Sesion;
import org.example.utils.Html;
import org.example.utils.Parametros;

import java.io.IOException;
import java.io.InputStream;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.UUID;
import java.util.stream.Collectors;

/*
 * CU6 - RF-15: Certificado Oficial de Legalización / Constancia de Descuento en PDF/A, firmado y con QR.
 * Se emite dentro de FIRMARLOTE (DespachoNegocio): la autoridad firma el certificado y el expediente con la misma
 * confirmación, como en el flujo físico. RF-16: portal de seguimiento por Registro y C.I.
 */
public class CertificadoOficialNegocio {

    private static final int MAX_ADJUNTOS = 15 * 1024 * 1024;
    private static final int MAX_MOTIVO = 300;
    private static final DateTimeFormatter FECHA_LARGA =
            DateTimeFormatter.ofPattern("d 'de' MMMM 'de' yyyy", Locale.forLanguageTag("es-BO"));

    private final CertificadoOficialDato certificadoDato;
    private final TramiteDato tramiteDato;
    private final TramiteDocumentoDato documentoDato;
    private final CatalogoDocumentoDato catalogoDato;
    private final SolicitudDescuentoDato descuentoDato;
    private final UsuarioDato usuarioDato;
    private final CarreraDato carreraDato;
    private final FirmaDigitalDato firmaDato;
    private final ExpedienteDato expedienteDato;
    private final Almacen almacen;
    private final String correoVerificacion;
    private final PdfService pdfService;
    private final CertificadoPdfService certificadoPdf;
    private final FirmaService firmaService;

    public CertificadoOficialNegocio() {
        ConexionDB conexion = new ConexionDB();
        this.certificadoDato = new CertificadoOficialDato(conexion);
        this.tramiteDato = new TramiteDato(conexion);
        this.documentoDato = new TramiteDocumentoDato(conexion);
        this.catalogoDato = new CatalogoDocumentoDato(conexion);
        this.descuentoDato = new SolicitudDescuentoDato(conexion);
        this.usuarioDato = new UsuarioDato(conexion);
        this.carreraDato = new CarreraDato(conexion);
        this.firmaDato = new FirmaDigitalDato(conexion);
        this.expedienteDato = new ExpedienteDato(conexion);
        this.almacen = new Almacen();
        this.correoVerificacion = correoDelSistema();
        this.pdfService = new PdfService();
        this.certificadoPdf = new CertificadoPdfService();
        this.firmaService = new FirmaService();
    }

    /** Certificado listo para registrar junto con la firma, y su PDF ya firmado. */
    public record Preparado(CertificadoOficial certificado, byte[] pdf) {
    }

    // ===================== EMISIÓN (la usa FIRMARLOTE) =====================

    /**
     * Genera y firma el certificado del trámite. hashExpediente es el SHA-256 del expediente ya firmado, el archivo
     * que recibe el interesado: con él se verifica la integridad desde el QR.
     */
    public Preparado preparar(Tramite tramite, String hashExpediente, int fojas, String leyenda,
                              FirmaService.Credencial credencial, FirmaService.DatosFirma datosFirma) throws SQLException {
        TipoCertificado tipo = tramite.getTipo() == TipoTramite.LEGALIZACION
                ? TipoCertificado.LEGALIZACION : TipoCertificado.CONSTANCIA_DESCUENTO;
        String numero = certificadoDato.reservarNumero(tipo);
        UUID codigo = UUID.randomUUID();
        String qr = contenidoQr(correoVerificacion, codigo, hashExpediente);

        CertificadoPdfService.Contenido contenido = tipo == TipoCertificado.LEGALIZACION
                ? contenidoLegalizacion(tramite, numero, fojas, hashExpediente, leyenda, qr, codigo)
                : contenidoDescuento(tramite, numero, hashExpediente, leyenda, qr, codigo);
        byte[] pdf;
        try {
            pdf = firmaService.firmar(certificadoPdf.generar(contenido), credencial, datosFirma).pdf();
        } catch (IOException e) {
            throw new IllegalStateException("No se pudo generar el certificado de " + tramite.getCodigo() + ": "
                    + e.getMessage());
        }

        CertificadoOficial certificado = new CertificadoOficial();
        certificado.setTramiteId(tramite.getId());
        certificado.setNumero(numero);
        certificado.setTipo(tipo);
        certificado.setRutaPdfa("tramites/" + tramite.getCodigo() + "/certificado-" + numero + ".pdf");
        certificado.setHashSha256(hashExpediente);
        certificado.setCodigoVerificacion(codigo);
        certificado.setLeyendaFirma(leyenda);
        certificado.setQrContenido(qr);
        return new Preparado(certificado, pdf);
    }

    // ===================== COMANDOS (respuesta HTML) =====================

    // VERCERT[tramite_id|"codigo"|"numero_certificado"]: adjunta el certificado y el expediente legalizado
    public String ver(LinkedList<String> parametros) throws SQLException {
        Parametros.validarCantidad(parametros, 1, "VERCERT[tramite_id|\"codigo_tramite\"|\"numero_certificado\"]");
        String referencia = parametros.getFirst().trim().toUpperCase(Locale.ROOT);
        CertificadoOficial certificado;
        Tramite tramite;
        if (referencia.startsWith("CL-") || referencia.startsWith("CD-")) {
            certificado = certificadoDato.buscarPorNumero(referencia);
            if (certificado == null) {
                throw new IllegalArgumentException("No existe el certificado N° " + referencia + ".");
            }
            tramite = TramiteNegocio.obtener(tramiteDato, certificado.getTramiteId());
        } else {
            tramite = TramiteNegocio.obtener(tramiteDato, referencia);
            certificado = certificadoDato.buscarVigentePorTramite(tramite.getId());
            CertificadoOficial anulado = certificado == null ? certificadoDato.buscarUltimoPorTramite(tramite.getId()) : null;
            if (anulado != null) {
                throw new IllegalStateException("El trámite " + tramite.getCodigo() + " no tiene certificado vigente: el "
                        + anulado.getNumero() + " fue ANULADO el " + TramiteNegocio.formatear(anulado.getFechaAnulacion())
                        + " (" + anulado.getMotivoAnulacion() + "). Para verlo use VERCERT[\"" + anulado.getNumero() + "\"].");
            }
            if (certificado == null) {
                throw new IllegalStateException("El trámite " + tramite.getCodigo() + " aún no tiene certificado oficial: "
                        + "se emite al firmarlo digitalmente (estado actual: " + tramite.getEstado() + ").");
            }
        }
        Usuario usuario = Sesion.usuario();
        if (usuario.getRol() == RolUsuario.ESTUDIANTE && !tramite.getSolicitanteId().equals(usuario.getId())) {
            throw new IllegalStateException("Solo puede descargar los certificados de sus propios trámites.");
        }

        List<Adjunto> archivos = new ArrayList<>();
        archivos.add(new Adjunto(certificado.getNumero() + ".pdf", "application/pdf", leer(certificado.getRutaPdfa())));
        String expediente = rutaExpedienteFirmado(tramite, certificado);
        String nota;
        if (expediente == null) {
            nota = "No se encontró el expediente firmado en el servidor.";
        } else {
            byte[] pdf = leer(expediente);
            if (archivos.getFirst().contenido().length + pdf.length > MAX_ADJUNTOS) {
                nota = "El expediente legalizado pesa demasiado para el correo: pídalo por partes con VERLEGAJO.";
            } else {
                archivos.add(new Adjunto(tramite.getCodigo() + "-legalizado.pdf", "application/pdf", pdf));
                nota = "Se adjuntan el certificado y el expediente legalizado.";
            }
        }
        archivos.forEach(Sesion::adjuntarRespuesta);
        if (certificado.getEstado() == EstadoCertificado.ANULADO) {
            return Html.error("Este certificado fue ANULADO y no tiene validez: se adjunta solo como constancia.")
                    + Html.exito(nota, campos(certificado, tramite));
        }
        return Html.exito(nota, campos(certificado, tramite));
    }

    /*
     * VERIFICARCERT["codigo"]  o  VERIFICARCERT["codigo", "sha256"]  o  VERIFICARCERT["codigo"] con el PDF adjunto.
     * Público (RF-15): el código puede ser el UUID o la dirección completa leída del QR (trae también el hash).
     */
    public String verificar(LinkedList<String> parametros) throws SQLException {
        if (parametros.isEmpty() || parametros.size() > 2) {
            throw new IllegalArgumentException("Formato: VERIFICARCERT[\"codigo\"] (opcional: adjunte el PDF) o "
                    + "VERIFICARCERT[\"codigo\", \"sha256\"]");
        }
        String entrada = parametros.getFirst().trim();
        String codigo = valorDeUrl(entrada, "c");
        String hash = parametros.size() == 2 ? Parametros.textoOpcional(parametros.get(1), "hash", 64) : valorDeUrl(entrada, "h");
        try {
            codigo = UUID.fromString(codigo).toString();
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("El código de verificación no es válido: '" + entrada + "'.");
        }

        List<Adjunto> pdfs = Sesion.pdfs();
        String origen = hash == null ? null : "el hash indicado";
        boolean esElCertificado = false;
        if (!pdfs.isEmpty()) {
            hash = pdfService.sha256(pdfs.getFirst().contenido());
            origen = "el PDF adjunto (" + pdfs.getFirst().nombre() + ")";
            // Si adjuntaron el propio certificado (no el expediente), se compara con el archivo emitido
            CertificadoOficial c = certificadoDato.buscarPorCodigo(UUID.fromString(codigo));
            if (c != null && almacen.existe(c.getRutaPdfa()) && hash.equalsIgnoreCase(pdfService.sha256(leer(c.getRutaPdfa())))) {
                esElCertificado = true;
            }
        }
        VerificacionCertificado v = certificadoDato.verificar(codigo, esElCertificado ? null : hash);

        Map<String, Object> campos = new LinkedHashMap<>();
        if (v.numero() != null) {
            campos.put("Certificado", v.numero() + " (" + v.tipo() + ")");
            campos.put("Trámite", v.tramite());
            campos.put("Titular", v.titular());
            campos.put("Emitido", TramiteNegocio.formatear(v.fechaEmision()));
            campos.put("Firma", v.leyendaFirma());
        }
        return switch (v.resultado()) {
            case "NO_ENCONTRADO" -> Html.error("No existe ningún certificado con el código " + codigo + ".");
            case "ANULADO" -> Html.error("El certificado " + v.numero() + " fue ANULADO"
                    + fechaAnulacion(codigo) + " y no tiene validez.");
            case "HASH_ALTERADO" -> Html.error("El certificado " + v.numero() + " existe, pero " + origen
                    + " NO coincide con el expediente legalizado: el documento fue modificado o no es el original.");
            default -> Html.exito(esElCertificado
                    ? "VÁLIDO: el PDF adjunto es el certificado original, íntegro y vigente."
                    : hash == null
                    ? "VÁLIDO: el certificado existe y está vigente. Para comprobar la integridad, adjunte el expediente "
                    + "legalizado o indique su SHA-256."
                    : "VÁLIDO: el certificado está vigente y " + origen + " es íntegro (SHA-256 coincide).", campos);
        };
    }

    // SEGUIMIENTO["registro", "ci"]: público (RF-16)
    public String seguimiento(LinkedList<String> parametros) throws SQLException {
        Parametros.validarCantidad(parametros, 2, "SEGUIMIENTO[\"registro\", \"ci\"]");
        String registro = Parametros.texto(parametros.get(0), "registro", 20);
        String ci = Parametros.texto(parametros.get(1), "C.I.", 20);
        List<Seguimiento> tramites = certificadoDato.seguimiento(registro, ci);
        if (tramites.isEmpty()) {
            return Html.error("No se encontraron trámites para el Registro " + registro + " y C.I. " + ci
                    + ". Verifique los datos.");
        }
        List<List<Object>> filas = tramites.stream()
                .map(s -> Arrays.<Object>asList(s.getCodigo(), s.getTipo(),
                        s.getDestino() == DestinoTramite.EXTERIOR ? "EXTERIOR (" + s.getPaisDestino() + ")" : "NACIONAL",
                        s.getEstado(), TramiteNegocio.formatear(s.getFechaIngreso()),
                        TramiteNegocio.formatear(s.getUltimaActualizacion()),
                        s.getObservacionesPendientes() == 0 ? "Ninguna" : s.getObservacionesPendientes() + " (acuda a Recepción)",
                        s.getFinanciamiento() == null ? "" : s.getFinanciamiento(),
                        s.getNroCertificado() == null ? "" : s.getNroCertificado() + " / " + s.getCodigoVerificacion()))
                .toList();
        return Html.tabla("Seguimiento de trámites - Registro " + registro, List.of("Trámite", "Tipo", "Destino",
                "Estado", "Ingreso", "Última actualización", "Observaciones", "Financiamiento",
                "Certificado / código de verificación"), filas);
    }

    /*
     * ANULCERT[id|"numero_certificado", "motivo"]  (Administrador o Vicerrector/a). Definitiva: VERIFICARCERT responde
     * ANULADO y trg_certificado_anular registra quién y cuándo, y avisa al interesado. No se puede deshacer.
     */
    public String anular(LinkedList<String> parametros) throws SQLException {
        Parametros.validarCantidad(parametros, 2, "ANULCERT[id|\"numero_certificado\", \"motivo\"]");
        String referencia = parametros.get(0).trim().toUpperCase(Locale.ROOT);
        CertificadoOficial certificado = Parametros.esNumero(referencia)
                ? certificadoDato.buscarPorId(Integer.parseInt(referencia)) : certificadoDato.buscarPorNumero(referencia);
        if (certificado == null) {
            throw new IllegalArgumentException("No existe el certificado " + referencia + ".");
        }
        if (certificado.getEstado() == EstadoCertificado.ANULADO) {
            throw new IllegalStateException("El certificado " + certificado.getNumero() + " ya fue ANULADO el "
                    + TramiteNegocio.formatear(certificado.getFechaAnulacion()) + ".");
        }
        String motivo = Parametros.texto(parametros.get(1), "motivo de la anulación", MAX_MOTIVO);
        if (motivo.length() < 10) {
            throw new IllegalArgumentException("Describa el motivo de la anulación (al menos 10 caracteres).");
        }
        CertificadoOficial anulado = certificadoDato.anular(certificado.getId(), motivo);
        Tramite tramite = TramiteNegocio.obtener(tramiteDato, anulado.getTramiteId());
        String aviso = tramite.getEstado() == EstadoTramite.FIRMADO_DIGITALMENTE
                || tramite.getEstado() == EstadoTramite.DERIVADO_RECTORADO
                ? " El trámite " + tramite.getCodigo() + " queda sin certificado vigente y no podrá concluirse."
                : "";
        return Html.exito("Certificado " + anulado.getNumero() + " ANULADO. Desde ahora VERIFICARCERT responde que no "
                + "tiene validez y se notificó al interesado." + aviso, campos(anulado, tramite));
    }

    // LISCERT[]: últimos 50 certificados emitidos
    public String listar(LinkedList<String> parametros) throws SQLException {
        Parametros.validarCantidad(parametros, 0, "LISCERT[]");
        List<CertificadoOficial> certificados = certificadoDato.listar(50);
        if (certificados.isEmpty()) {
            return Html.exito("Todavía no se emitió ningún certificado oficial.");
        }
        Map<Integer, String> codigos = tramiteDato.listar().stream()
                .collect(Collectors.toMap(Tramite::getId, Tramite::getCodigo));
        List<List<Object>> filas = certificados.stream()
                .map(c -> Arrays.<Object>asList(c.getNumero(), c.getTipo(), codigos.get(c.getTramiteId()),
                        TramiteNegocio.formatear(c.getFechaEmision()), c.getEstado(), c.getCodigoVerificacion()))
                .toList();
        return Html.tabla("Certificados oficiales emitidos", List.of("Número", "Tipo", "Trámite", "Emisión", "Estado",
                "Código de verificación"), filas);
    }

    // ===================== CONTENIDO DEL CERTIFICADO =====================

    private CertificadoPdfService.Contenido contenidoLegalizacion(Tramite t, String numero, int fojas, String hash,
                                                                  String leyenda, String qr, UUID codigo) throws SQLException {
        Usuario estudiante = usuarioDato.buscarPorId(t.getSolicitanteId());
        Map<Integer, String> catalogo = catalogoDato.listar().stream()
                .collect(Collectors.toMap(CatalogoDocumento::getId, CatalogoDocumento::getNombre));
        List<TramiteDocumento> documentos = documentoDato.listarPorTramite(t.getId()).stream()
                .filter(d -> d.getEstado() != EstadoDocumento.RECHAZADO).toList();

        List<List<String>> filas = new ArrayList<>();
        int n = 1;
        for (TramiteDocumento d : documentos) {
            filas.add(List.of(String.valueOf(n++), catalogo.getOrDefault(d.getCatalogoDocumentoId(), "Documento"),
                    String.valueOf(d.getCantidadPaginas()),
                    d.getFolioInicio() == null ? "" : d.getFolioInicio() + " a " + d.getFolioFin()));
        }
        List<String> parrafos = List.of("El Vicerrectorado de la Universidad Autónoma Gabriel René Moreno CERTIFICA que "
                + "los documentos académicos detallados a continuación, correspondientes a " + interesado(estudiante, t)
                + ", fueron emitidos por esta Casa Superior de Estudios y que las firmas y sellos que contienen son "
                + "auténticos, habiéndose verificado su cadena de firmas precedentes y los valorados de legalización.");
        List<String> notas = new ArrayList<>();
        notas.add("Expediente " + t.getCodigo() + ": " + fojas + " fojas con foliación continua correlativa, "
                + "firmado digitalmente junto con el presente certificado.");
        if (t.getDestino() == DestinoTramite.EXTERIOR) {
            String institucion = t.getInstitucionDestino() == null ? "" : t.getInstitucionDestino() + ", ";
            notas.add("Se extiende para su presentación en " + institucion + titulo(t.getPaisDestino())
                    + ". Debe continuar con la firma y sello final de Rectorado y la Apostilla de La Haya en Cancillería.");
            if ("ARGENTINA".equalsIgnoreCase(t.getPaisDestino())) {
                notas.add("Conforme a los requisitos para la República Argentina, cada certificado se legaliza en fojas "
                        + "independientes y separadas.");
            }
        } else {
            notas.add("Se extiende a solicitud del interesado para "
                    + (t.getFinalidad() == null ? "uso en el territorio nacional." : t.getFinalidad() + "."));
        }
        return new CertificadoPdfService.Contenido("CERTIFICADO OFICIAL DE LEGALIZACIÓN", numero, parrafos,
                List.of("N°", "Documento", "Fojas", "Folios"), List.of(0.6f, 6f, 1f, 1.6f), filas, notas, lugarFecha(),
                leyenda, qr, codigo.toString(), hash, instruccion(codigo));
    }

    private CertificadoPdfService.Contenido contenidoDescuento(Tramite t, String numero, String hash, String leyenda,
                                                               String qr, UUID codigo) throws SQLException {
        Usuario estudiante = usuarioDato.buscarPorId(t.getSolicitanteId());
        SolicitudDescuento s = descuentoDato.buscarPorTramite(t.getId());
        if (s == null || s.getFinanciamiento() != EstadoFinanciamiento.CON_FINANCIAMIENTO) {
            throw new IllegalStateException("El trámite " + t.getCodigo() + " no tiene un descuento CON_FINANCIAMIENTO: "
                    + "no corresponde emitir la constancia.");
        }
        List<String> parrafos = List.of("El Vicerrectorado de la Universidad Autónoma Gabriel René Moreno, en aplicación "
                + "de la Resolución Vicerrectoral 01-28/2013 y la Resolución 2013/88-01, HACE CONSTAR que "
                + interesado(estudiante, t) + ", egresado/a de licenciatura, se encuentra habilitado/a para el DESCUENTO "
                + "DEL 50% en el arancel del diplomado detallado, por haber postulado dentro del plazo reglamentario "
                + "computado desde su última materia vencida.");
        String ultimaNota = s.getAnioUltimaNota() + (s.getPeriodoUltimaNota() == null ? "" : " - periodo " + s.getPeriodoUltimaNota());
        List<List<String>> filas = List.of(
                List.of("Diplomado", s.getNombreDiplomado()),
                List.of("Unidad de Postgrado", s.getUnidadPostgrado()),
                List.of("Gestión", s.getGestionDiplomado()),
                List.of("Avance Académico N°", s.getNroAvanceAcademico()),
                List.of("Régimen / última nota", s.getRegimen() + " / " + ultimaNota));
        List<String> notas = List.of(
                "El beneficio se pierde si el estudiante reprueba un módulo del diplomado, debiendo cancelar el costo "
                        + "íntegro de los módulos restantes.",
                "Presente esta constancia en la Unidad de Postgrado para su matriculación (Sección III del formulario).");
        return new CertificadoPdfService.Contenido("CONSTANCIA DE DESCUENTO DEL 50% - MODALIDAD DIPLOMADO", numero,
                parrafos, List.of("Dato", "Detalle"), List.of(2.2f, 5f), filas, notas, lugarFecha(), leyenda, qr,
                codigo.toString(), hash, instruccion(codigo));
    }

    private String interesado(Usuario estudiante, Tramite t) throws SQLException {
        Carrera carrera = carreraDato.buscarPorId(t.getCarreraId());
        return "Univ. " + estudiante.getNombres() + " " + estudiante.getApellidos() + ", con Registro Universitario N° "
                + estudiante.getRegistro() + " y C.I. " + estudiante.getCi()
                + (carrera == null ? "" : ", de la carrera de " + carrera.getNombre());
    }

    private String instruccion(UUID codigo) {
        return "Verificación pública: escanee el código QR (abre un correo a " + correoVerificacion + " con el asunto "
                + "listo; solo envíelo) o envíe un correo con asunto VERIFICARCERT[\"" + codigo
                + "\"] adjuntando el expediente legalizado.";
    }

    /*
     * RF-15: el sistema se usa por correo, así que el QR abre un correo al sistema con el asunto
     * VERIFICARCERT["codigo","sha256"] ya escrito; la respuesta indica si es VÁLIDO, ANULADO o fue alterado.
     * trg_certificado comprueba que incluya el código y el hash del certificado.
     */
    static String contenidoQr(String correo, UUID codigo, String hashExpediente) {
        String asunto = "VERIFICARCERT[\"" + codigo + "\",\"" + hashExpediente + "\"]";
        return "mailto:" + correo + "?subject=" + URLEncoder.encode(asunto, StandardCharsets.UTF_8);
    }

    // Dirección que recibe los comandos (smtp.email en config.properties)
    private static String correoDelSistema() {
        Properties props = new Properties();
        try (InputStream input = CertificadoOficialNegocio.class.getClassLoader().getResourceAsStream("config.properties")) {
            if (input != null) {
                props.load(input);
            }
        } catch (IOException e) {
            // se valida abajo
        }
        String correo = props.getProperty("smtp.email", "").trim();
        if (correo.isEmpty()) {
            throw new IllegalStateException("Falta smtp.email en config.properties: es la dirección del QR de verificación.");
        }
        return correo;
    }

    private static String lugarFecha() {
        return "Santa Cruz de la Sierra, " + LocalDate.now().format(FECHA_LARGA);
    }

    // ARGENTINA -> Argentina, COSTA RICA -> Costa Rica
    private static String titulo(String pais) {
        if (pais == null || pais.isBlank()) {
            return "";
        }
        return Arrays.stream(pais.trim().toLowerCase(Locale.ROOT).split("\\s+"))
                .map(p -> Character.toUpperCase(p.charAt(0)) + p.substring(1))
                .collect(Collectors.joining(" "));
    }

    // ===================== PRIVADOS =====================

    // El expediente firmado junto con el certificado: el de la versión que respalda su firma
    private String rutaExpedienteFirmado(Tramite tramite, CertificadoOficial certificado) throws SQLException {
        FirmaDigital firma = certificado.getFirmaId() == null ? null : firmaDato.buscarPorId(certificado.getFirmaId());
        if (firma == null || firma.getExpedienteId() == null) {
            return null;
        }
        return expedienteDato.listarPorTramite(tramite.getId()).stream()
                .filter(e -> e.getId().equals(firma.getExpedienteId()))
                .map(e -> DespachoNegocio.rutaFirmada(tramite, e))
                .filter(almacen::existe)
                .findFirst().orElse(null);
    }

    private Map<String, Object> campos(CertificadoOficial c, Tramite t) {
        Map<String, Object> campos = new LinkedHashMap<>();
        campos.put("Certificado", c.getNumero() + " (" + c.getTipo() + ")");
        campos.put("Trámite", t.getCodigo() + " - " + t.getEstado());
        campos.put("Emitido", TramiteNegocio.formatear(c.getFechaEmision()));
        campos.put("Estado", c.getEstado() == EstadoCertificado.VIGENTE ? "VIGENTE" : "ANULADO");
        if (c.getEstado() == EstadoCertificado.ANULADO) {
            campos.put("Anulado", TramiteNegocio.formatear(c.getFechaAnulacion()) + " - " + c.getMotivoAnulacion());
        }
        campos.put("Firma", c.getLeyendaFirma());
        campos.put("Código de verificación", c.getCodigoVerificacion());
        campos.put("SHA-256 del expediente", c.getHashSha256());
        return campos;
    }

    // Fecha pública de la anulación (el motivo solo se muestra al personal)
    private String fechaAnulacion(String codigo) throws SQLException {
        CertificadoOficial c = certificadoDato.buscarPorCodigo(UUID.fromString(codigo));
        return c == null || c.getFechaAnulacion() == null ? "" : " el " + TramiteNegocio.formatear(c.getFechaAnulacion());
    }

    private static String valorDeUrl(String texto, String clave) {
        int i = texto.indexOf("?" + clave + "=");
        if (i < 0) {
            i = texto.indexOf("&" + clave + "=");
        }
        if (i < 0) {
            return "c".equals(clave) ? texto : null;
        }
        int inicio = i + clave.length() + 2;
        int fin = texto.indexOf('&', inicio);
        return fin < 0 ? texto.substring(inicio) : texto.substring(inicio, fin);
    }

    private byte[] leer(String ruta) {
        try {
            return almacen.leer(ruta);
        } catch (IOException e) {
            throw new IllegalStateException("No se pudo leer " + ruta + ": " + e.getMessage());
        }
    }
}
