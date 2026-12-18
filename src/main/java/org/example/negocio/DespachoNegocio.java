package org.example.negocio;

import org.example.dato.BandejaDespachoDato;
import org.example.dato.CertificadoOficialDato;
import org.example.dato.DelegacionAutoridadDato;
import org.example.dato.ExpedienteDato;
import org.example.dato.FirmaDigitalDato;
import org.example.dato.TramiteDato;
import org.example.dato.TramiteDocumentoDato;
import org.example.dato.UsuarioDato;
import org.example.dato.enums.CalidadFirmante;
import org.example.dato.entity.CertificadoDigital;
import org.example.dato.entity.DelegacionAutoridad;
import org.example.dato.enums.DestinoTramite;
import org.example.dato.enums.EstadoDelegacion;
import org.example.dato.enums.EstadoTramite;
import org.example.dato.entity.Expediente;
import org.example.dato.entity.FirmaDigital;
import org.example.dato.entity.ItemBandeja;
import org.example.dato.entity.LoteFirma;
import org.example.dato.enums.PrioridadTramite;
import org.example.dato.enums.RolUsuario;
import org.example.dato.enums.TipoTramite;
import org.example.dato.entity.Tramite;
import org.example.dato.entity.Usuario;
import org.example.services.Adjunto;
import org.example.services.Almacen;
import org.example.services.ConexionDB;
import org.example.services.FirmaService;
import org.example.services.PdfService;
import org.example.services.Sesion;
import org.example.utils.Html;
import org.example.utils.Parametros;

import java.io.IOException;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

// CU5 - RF-11 a RF-14: bandeja de despacho, previsualización del legajo y firma digital consolidada o remota
public class DespachoNegocio {

    private static final int MAX_PIN = 100;
    private static final int MAX_UBICACION = 150;
    private static final int MAX_LOTE = 50;
    // Límite práctico de un adjunto de correo; para legajos mayores se pide un rango de fojas
    private static final int MAX_ADJUNTO = 15 * 1024 * 1024;
    private static final String FORMATO_FIRMA = "FIRMARLOTE[\"pin\", \"ubicacion\", tramite1, tramite2, ...]  "
            + "o  FIRMARLOTE[\"pin\", \"ubicacion\", \"TODOS\"]";
    private static final String FORMATO_LEGAJO = "VERLEGAJO[tramite_id|\"codigo\"]  o  "
            + "VERLEGAJO[tramite_id|\"codigo\", desde, hasta]";

    private final BandejaDespachoDato bandejaDato;
    private final TramiteDato tramiteDato;
    private final ExpedienteDato expedienteDato;
    private final FirmaDigitalDato firmaDato;
    private final DelegacionAutoridadDato delegacionDato;
    private final TramiteDocumentoDato documentoDato;
    private final UsuarioDato usuarioDato;
    private final CertificadoDigitalNegocio certificadoNegocio;
    private final CertificadoOficialNegocio certificadoOficialNegocio;
    private final CertificadoOficialDato certificadoOficialDato;
    private final TramiteDocumentoNegocio documentoNegocio;
    private final Almacen almacen;
    private final PdfService pdfService;
    private final FirmaService firmaService;

    public DespachoNegocio() {
        ConexionDB conexion = new ConexionDB();
        this.bandejaDato = new BandejaDespachoDato(conexion);
        this.tramiteDato = new TramiteDato(conexion);
        this.expedienteDato = new ExpedienteDato(conexion);
        this.firmaDato = new FirmaDigitalDato(conexion);
        this.delegacionDato = new DelegacionAutoridadDato(conexion);
        this.documentoDato = new TramiteDocumentoDato(conexion);
        this.usuarioDato = new UsuarioDato(conexion);
        this.certificadoNegocio = new CertificadoDigitalNegocio();
        this.certificadoOficialNegocio = new CertificadoOficialNegocio();
        this.certificadoOficialDato = new CertificadoOficialDato(conexion);
        this.documentoNegocio = new TramiteDocumentoNegocio();
        this.almacen = new Almacen();
        this.pdfService = new PdfService();
        this.firmaService = new FirmaService();
    }

    /** Ruta del expediente firmado en el almacén (la usará CU6 para emitir el certificado). */
    public static String rutaFirmada(Tramite tramite, Expediente expediente) {
        return "tramites/" + tramite.getCodigo() + "/expediente-v" + expediente.getVersion() + "-firmado.pdf";
    }

    // ===================== COMANDOS (respuesta HTML) =====================

    // BANDEJA[]  o  BANDEJA["tipo", "destino", "prioridad"]  (vacío = todos)
    public String bandeja(LinkedList<String> parametros) throws SQLException {
        validarAccesoDespacho();
        TipoTramite tipo = null;
        DestinoTramite destino = null;
        PrioridadTramite prioridad = null;
        if (!parametros.isEmpty()) {
            Parametros.validarCantidad(parametros, 3, "BANDEJA[]  o  BANDEJA[\"tipo\", \"destino\", \"prioridad\"]");
            tipo = Parametros.parsearEnumOpcional(TipoTramite.class, parametros.get(0), "tipo de trámite");
            destino = Parametros.parsearEnumOpcional(DestinoTramite.class, parametros.get(1), "destino");
            prioridad = Parametros.parsearEnumOpcional(PrioridadTramite.class, parametros.get(2), "prioridad");
        }
        TipoTramite t = tipo;
        DestinoTramite d = destino;
        PrioridadTramite p = prioridad;
        List<ItemBandeja> items = bandejaDato.listar().stream()
                .filter(i -> t == null || i.getTipo() == t)
                .filter(i -> d == null || i.getDestino() == d)
                .filter(i -> p == null || i.getPrioridad() == p)
                .toList();
        if (items.isEmpty()) {
            return Html.exito("La bandeja de despacho está vacía" + (parametros.isEmpty() ? "." : " para ese filtro."));
        }
        int fojas = items.stream().mapToInt(ItemBandeja::getTotalFojas).sum();
        List<List<Object>> filas = items.stream()
                .map(i -> Arrays.<Object>asList(i.getTramiteId(), i.getCodigo(), i.getPrioridad(), i.getSemaforo(),
                        i.getHorasConsumidas(), i.getTipo(), destino(i.getDestino(), i.getPaisDestino()),
                        i.getSolicitante() + " (Reg. " + i.getRegistro() + ")", i.getCarrera(), i.getTotalFojas(),
                        i.getExpedienteId() == null ? "Sin compilar" : "Sí", TramiteNegocio.formatear(i.getFechaIngreso())))
                .toList();
        return Html.tabla("Bandeja de despacho: " + items.size() + " trámite(s), " + fojas + " fojas",
                List.of("ID", "Código", "Prioridad", "SLA", "Horas hábiles", "Tipo", "Destino", "Solicitante",
                        "Carrera", "Fojas", "Expediente", "Ingreso"), filas)
                + "<p>Revise un legajo con VERLEGAJO[codigo] (o VERLEGAJO[codigo, desde, hasta] para un rango de fojas) "
                + "y firme uno o varios con FIRMARLOTE[\"pin\", \"ubicacion\", codigo1, codigo2, ...].</p>";
    }

    // VERLEGAJO[tramite_id|"codigo"]  o  VERLEGAJO[tramite_id|"codigo", desde, hasta]: adjunta el PDF del expediente
    public String verLegajo(LinkedList<String> parametros) throws SQLException {
        validarAccesoDespacho();
        if (parametros.size() != 1 && parametros.size() != 3) {
            throw new IllegalArgumentException("Se esperaban 1 o 3 parámetros. Formato: " + FORMATO_LEGAJO);
        }
        Tramite tramite = TramiteNegocio.obtener(tramiteDato, parametros.getFirst());
        Expediente expediente = expedienteDato.buscarVigente(tramite.getId());
        if (expediente == null) {
            throw new IllegalStateException("El trámite " + tramite.getCodigo() + " no tiene expediente compilado.");
        }
        String firmado = rutaFirmada(tramite, expediente);
        boolean usarFirmado = firmaDato.buscarVigente(tramite.getId()) != null && almacen.existe(firmado);
        byte[] pdf = leer(usarFirmado ? firmado : expediente.getRutaPdf());
        String nombre = tramite.getCodigo() + (usarFirmado ? "-firmado" : "");

        String rango = "";
        if (parametros.size() == 3) {
            int desde = Parametros.parsearEnteroPositivo(parametros.get(1), "desde");
            int hasta = Parametros.parsearEnteroPositivo(parametros.get(2), "hasta");
            try {
                pdf = pdfService.extraerPaginas(pdf, desde, hasta);
            } catch (IOException e) {
                throw new IllegalStateException("No se pudo extraer las fojas del expediente: " + e.getMessage());
            }
            nombre += "-fojas-" + desde + "-" + hasta;
            rango = " (fojas " + desde + " a " + hasta + ", copia de lectura sin la firma)";
        } else if (pdf.length > MAX_ADJUNTO) {
            throw new IllegalStateException("El expediente pesa " + (pdf.length / (1024 * 1024)) + " MB y no cabe en un "
                    + "correo. Pídalo por partes: VERLEGAJO[\"" + tramite.getCodigo() + "\", 1, 40].");
        }
        Sesion.adjuntarRespuesta(new Adjunto(nombre + ".pdf", "application/pdf", pdf));

        Map<String, Object> campos = new LinkedHashMap<>();
        campos.put("Estado", tramite.getEstado());
        campos.put("Tipo", tramite.getTipo());
        campos.put("Destino", destino(tramite.getDestino(), tramite.getPaisDestino()));
        campos.put("Expediente", "versión " + expediente.getVersion() + ", " + expediente.getTotalFojas() + " fojas");
        campos.put("SHA-256", expediente.getHashSha256());
        campos.put("Archivo adjunto", nombre + ".pdf" + rango);
        String html = Html.exito("Legajo del trámite " + tramite.getCodigo() + (usarFirmado ? " (firmado)" : ""), campos);
        if (tramite.getTipo() == TipoTramite.LEGALIZACION) {
            html += documentoNegocio.tabla("Índice de documentos y foliación", documentoDato.listarPorTramite(tramite.getId()));
        }
        return html;
    }

    /*
     * FIRMARLOTE["pin", "ubicacion", tramite1, tramite2, ...]  o  FIRMARLOTE["pin", "ubicacion", "TODOS"]
     * RF-13: firma varios expedientes con una sola confirmación. RF-14: con ubicación es una firma remota
     * (viaje o comisión oficial); vacía ("") = firma en el despacho.
     * RF-15: con la misma confirmación se emite y firma el certificado oficial con QR de cada trámite.
     */
    public String firmarLote(LinkedList<String> parametros) throws SQLException {
        if (parametros.size() < 3) {
            throw new IllegalArgumentException("Faltan parámetros. Formato: " + FORMATO_FIRMA);
        }
        Usuario firmante = Sesion.usuario();
        validarAutoridadVigente(firmante);
        String pin = Parametros.texto(parametros.get(0), "PIN", MAX_PIN);
        String ubicacion = Parametros.textoOpcional(parametros.get(1), "ubicación", MAX_UBICACION);
        List<Tramite> tramites = tramitesAFirmar(parametros.subList(2, parametros.size()));

        CertificadoDigital certificado = certificadoNegocio.certificadoParaFirmar(firmante.getId());
        FirmaService.Credencial credencial = firmaService.abrir(leer(CertificadoDigitalNegocio.rutaP12(certificado)), pin);
        if (!credencial.certificado().getSerialNumber().toString(16).equalsIgnoreCase(certificado.getNumeroSerie())) {
            throw new IllegalStateException("El archivo .p12 no corresponde al certificado " + certificado.getId() + ".");
        }

        DelegacionAutoridad delegacion = firmante.getRol() == RolUsuario.VICERRECTOR ? null : delegacionVigente(firmante);
        CalidadFirmante calidad = delegacion == null ? CalidadFirmante.TITULAR : CalidadFirmante.INTERINO;
        String leyenda = certificadoOficialDato.leyendaPrevia(firmante.getId(),
                delegacion == null ? null : delegacion.getId(), ubicacion != null);
        FirmaService.DatosFirma datos = new FirmaService.DatosFirma(
                firmante.getNombres() + " " + firmante.getApellidos(),
                razon(delegacion),
                ubicacion == null ? "Vicerrectorado UAGRM, Santa Cruz de la Sierra" : ubicacion,
                firmante.getEmail());

        // Primero se firman y guardan los PDF; si luego falla la base de datos se borran
        List<FirmaDigitalDato.Emision> emisiones = new ArrayList<>();
        List<String> guardados = new ArrayList<>();
        Map<Integer, Expediente> expedientes = new LinkedHashMap<>();
        Map<Integer, String> certificados = new LinkedHashMap<>();
        LoteFirma lote;
        try {
            for (Tramite tramite : tramites) {
                Expediente expediente = expedienteDato.buscarVigente(tramite.getId());
                byte[] original = leerExpediente(tramite, expediente);
                FirmaService.PdfFirmado firmado;
                try {
                    firmado = firmaService.firmar(original, credencial, datos);
                } catch (IOException e) {
                    throw new IllegalStateException("No se pudo firmar el expediente de " + tramite.getCodigo() + ": "
                            + e.getMessage());
                }
                String ruta = rutaFirmada(tramite, expediente);
                guardar(ruta, firmado.pdf());
                guardados.add(ruta);
                expedientes.put(tramite.getId(), expediente);

                FirmaDigital firma = new FirmaDigital();
                firma.setTramiteId(tramite.getId());
                firma.setExpedienteId(expediente.getId());
                firma.setHashDocumento(expediente.getHashSha256());
                firma.setFirmaValor(Base64.getEncoder().encodeToString(firmado.cms()));

                // El QR lleva el hash del expediente firmado: el archivo que recibe el interesado
                CertificadoOficialNegocio.Preparado oficial = certificadoOficialNegocio.preparar(tramite,
                        pdfService.sha256(firmado.pdf()), expediente.getTotalFojas(), leyenda, credencial, datos);
                guardar(oficial.certificado().getRutaPdfa(), oficial.pdf());
                guardados.add(oficial.certificado().getRutaPdfa());
                certificados.put(tramite.getId(), oficial.certificado().getNumero());
                emisiones.add(new FirmaDigitalDato.Emision(firma, oficial.certificado()));
            }

            LoteFirma nuevo = new LoteFirma();
            nuevo.setFirmanteId(firmante.getId());
            nuevo.setCertificadoId(certificado.getId());
            nuevo.setEsRemota(ubicacion != null);
            nuevo.setUbicacion(ubicacion);
            nuevo.setCalidad(calidad);
            lote = firmaDato.registrarLote(nuevo, emisiones);
        } catch (SQLException | RuntimeException e) {
            guardados.forEach(almacen::eliminar);
            throw e;
        }

        Map<String, Object> campos = new LinkedHashMap<>();
        campos.put("Lote", lote.getId());
        campos.put("Firmante", datos.nombre());
        campos.put("Calidad", lote.getCalidad() + (delegacion == null ? "" : " (Res. " + delegacion.getNroResolucion() + ")"));
        campos.put("Modalidad", lote.isEsRemota() ? "Remota desde " + lote.getUbicacion() : "En despacho");
        campos.put("Certificado", certificado.getNumeroSerie() + " (" + certificado.getEmisor() + ")");
        campos.put("Fecha", TramiteNegocio.formatear(lote.getFecha()));
        List<List<Object>> filas = tramites.stream()
                .map(t -> Arrays.<Object>asList(t.getCodigo(), destino(t.getDestino(), t.getPaisDestino()),
                        expedientes.get(t.getId()).getTotalFojas(), certificados.get(t.getId()), siguientePaso(t)))
                .toList();
        campos.put("Leyenda", leyenda);
        return Html.exito("Se firmaron digitalmente " + tramites.size() + " expediente(s) y se emitieron sus certificados "
                + "oficiales con QR, con una sola confirmación.", campos)
                + Html.tabla("Expedientes firmados", List.of("Trámite", "Destino", "Fojas", "Certificado", "Siguiente paso"), filas)
                + "<p>El certificado y el expediente legalizado se descargan con VERCERT[codigo].</p>";
    }

    // LISFIRMA[tramite_id|"codigo"]: firmas del trámite con los datos de su lote
    public String listarFirmas(LinkedList<String> parametros) throws SQLException {
        Parametros.validarCantidad(parametros, 1, "LISFIRMA[tramite_id|\"codigo\"]");
        Tramite tramite = TramiteNegocio.obtener(tramiteDato, parametros.getFirst());
        List<FirmaDigital> firmas = firmaDato.listarPorTramite(tramite.getId());
        if (firmas.isEmpty()) {
            return Html.exito("El trámite " + tramite.getCodigo() + " aún no fue firmado.");
        }
        Map<Integer, String> usuarios = nombresDeUsuarios();
        List<List<Object>> filas = new ArrayList<>();
        for (FirmaDigital f : firmas) {
            LoteFirma lote = firmaDato.buscarLote(f.getLoteId());
            filas.add(Arrays.asList(f.getId(), lote.getId(), usuarios.get(lote.getFirmanteId()), lote.getCalidad(),
                    lote.isEsRemota() ? "Remota: " + lote.getUbicacion() : "En despacho",
                    TramiteNegocio.formatear(f.getFechaFirma()), f.getHashDocumento(), f.isValida() ? "Sí" : "No"));
        }
        return Html.tabla("Firmas digitales del trámite " + tramite.getCodigo(),
                List.of("ID", "Lote", "Firmante", "Calidad", "Modalidad", "Fecha", "SHA-256 del expediente", "Válida"), filas);
    }

    // LISLOTE[]  (últimos 20)  o  LISLOTE[id]  (detalle con sus trámites)
    public String listarLotes(LinkedList<String> parametros) throws SQLException {
        Map<Integer, String> usuarios = nombresDeUsuarios();
        if (parametros.isEmpty()) {
            List<LoteFirma> lotes = firmaDato.listarLotes(20);
            if (lotes.isEmpty()) {
                return Html.exito("Todavía no se registró ningún lote de firma.");
            }
            List<List<Object>> filas = new ArrayList<>();
            for (LoteFirma l : lotes) {
                filas.add(Arrays.asList(l.getId(), usuarios.get(l.getFirmanteId()), l.getCalidad(),
                        l.isEsRemota() ? "Remota: " + l.getUbicacion() : "En despacho",
                        firmaDato.listarPorLote(l.getId()).size(), TramiteNegocio.formatear(l.getFecha())));
            }
            return Html.tabla("Últimos lotes de firma", List.of("Lote", "Firmante", "Calidad", "Modalidad",
                    "Expedientes", "Fecha"), filas);
        }
        Parametros.validarCantidad(parametros, 1, "LISLOTE[]  o  LISLOTE[id]");
        LoteFirma lote = firmaDato.buscarLote(Parametros.parsearId(parametros.getFirst()));
        if (lote == null) {
            throw new IllegalArgumentException("No existe el lote de firma " + parametros.getFirst() + ".");
        }
        Map<String, Object> campos = new LinkedHashMap<>();
        campos.put("Firmante", usuarios.get(lote.getFirmanteId()));
        campos.put("Calidad", lote.getCalidad());
        if (lote.getDelegacionId() != null) {
            DelegacionAutoridad d = delegacionDato.buscarPorId(lote.getDelegacionId());
            campos.put("Resolución de suplencia", d == null ? null : d.getNroResolucion());
        }
        campos.put("Modalidad", lote.isEsRemota() ? "Remota desde " + lote.getUbicacion() : "En despacho");
        campos.put("Fecha", TramiteNegocio.formatear(lote.getFecha()));
        List<List<Object>> filas = new ArrayList<>();
        for (FirmaDigital f : firmaDato.listarPorLote(lote.getId())) {
            Tramite t = tramiteDato.buscarPorId(f.getTramiteId());
            filas.add(Arrays.asList(t.getCodigo(), t.getEstado(), f.getHashDocumento(), f.isValida() ? "Sí" : "No"));
        }
        return Html.exito("Lote de firma " + lote.getId(), campos)
                + Html.tabla("Expedientes del lote", List.of("Trámite", "Estado actual", "SHA-256", "Válida"), filas);
    }

    // ===================== PRIVADOS =====================

    // El personal del área consulta la bandeja; el Decano suplente (rol SUPLENTE) solo mientras es la autoridad vigente
    private void validarAccesoDespacho() throws SQLException {
        Usuario usuario = Sesion.usuario();
        if (usuario.getRol() == RolUsuario.SUPLENTE) {
            validarAutoridadVigente(usuario);
        }
    }

    // Firma quien hoy ejerce el Vicerrectorado: el titular o, con delegación activa, el suplente
    private void validarAutoridadVigente(Usuario usuario) throws SQLException {
        delegacionDato.finalizarVencidas();
        Integer autoridad = delegacionDato.autoridadVigente();
        if (!Objects.equals(autoridad, usuario.getId())) {
            throw new IllegalStateException(usuario.getRol() == RolUsuario.VICERRECTOR
                    ? "Hay una delegación de autoridad vigente: firma el suplente hasta que termine (AUTVIGENTE)."
                    : "Usted no es la autoridad vigente del Vicerrectorado (AUTVIGENTE).");
        }
    }

    // La misma que elegirá trg_lote_validar
    private DelegacionAutoridad delegacionVigente(Usuario suplente) throws SQLException {
        LocalDate hoy = LocalDate.now();
        return delegacionDato.listarPorEstado(EstadoDelegacion.ACTIVA).stream()
                .filter(d -> d.getSuplenteId().equals(suplente.getId()))
                .filter(d -> !hoy.isBefore(d.getFechaInicio()) && !hoy.isAfter(d.getFechaFin()))
                .reduce((a, b) -> b)
                .orElseThrow(() -> new IllegalStateException("No tiene una delegación de autoridad vigente."));
    }

    // Anexo punto 4: el PDF deja constancia de la calidad de Vicerrector/a Interino/a y de la resolución
    private static String razon(DelegacionAutoridad delegacion) {
        return delegacion == null
                ? "Legalización - Vicerrector/a de la UAGRM"
                : "Legalización - Vicerrector/a Interino/a de la UAGRM según Resolución " + delegacion.getNroResolucion()
                + " del " + delegacion.getFechaResolucion();
    }

    private List<Tramite> tramitesAFirmar(List<String> referencias) throws SQLException {
        List<Tramite> tramites = new ArrayList<>();
        if (referencias.size() == 1 && "TODOS".equalsIgnoreCase(referencias.getFirst().trim())) {
            for (ItemBandeja item : bandejaDato.listar()) {
                tramites.add(TramiteNegocio.obtener(tramiteDato, item.getTramiteId()));
            }
            if (tramites.isEmpty()) {
                throw new IllegalStateException("La bandeja de despacho está vacía.");
            }
        } else {
            for (String referencia : referencias) {
                Tramite tramite = TramiteNegocio.obtener(tramiteDato, referencia);
                if (tramites.stream().noneMatch(t -> t.getId().equals(tramite.getId()))) {
                    tramites.add(tramite);
                }
            }
        }
        if (tramites.size() > MAX_LOTE) {
            throw new IllegalArgumentException("Un lote admite hasta " + MAX_LOTE + " expedientes; se pidieron "
                    + tramites.size() + ".");
        }
        List<String> fuera = tramites.stream().filter(t -> t.getEstado() != EstadoTramite.EN_BANDEJA_DESPACHO)
                .map(t -> t.getCodigo() + " (" + t.getEstado() + ")").toList();
        if (!fuera.isEmpty()) {
            throw new IllegalStateException("Solo se firman trámites de la bandeja de despacho. No están en ella: "
                    + String.join(", ", fuera) + ". No se firmó ninguno.");
        }
        return tramites;
    }

    // RF-15: se firma exactamente el PDF compilado; si el archivo cambió desde la compilación no se firma
    private byte[] leerExpediente(Tramite tramite, Expediente expediente) {
        if (expediente == null || !almacen.existe(expediente.getRutaPdf())) {
            throw new IllegalStateException("No se encontró el PDF del expediente de " + tramite.getCodigo()
                    + ". No se firmó ninguno.");
        }
        byte[] pdf = leer(expediente.getRutaPdf());
        if (!pdfService.sha256(pdf).equalsIgnoreCase(expediente.getHashSha256())) {
            throw new IllegalStateException("El PDF del expediente de " + tramite.getCodigo() + " no coincide con su "
                    + "hash SHA-256: fue alterado después de compilarse. No se firmó ninguno.");
        }
        return pdf;
    }

    private static String siguientePaso(Tramite tramite) {
        return tramite.getDestino() == DestinoTramite.EXTERIOR
                ? "Derivar a Rectorado para el sello final (ESTTRAMITE[" + tramite.getCodigo() + ", DERIVADO_RECTORADO, \"\"])"
                : "Entregar al interesado (ESTTRAMITE[" + tramite.getCodigo() + ", CONCLUIDO, \"\"])";
    }

    private byte[] leer(String ruta) {
        try {
            return almacen.leer(ruta);
        } catch (IOException e) {
            throw new IllegalStateException("No se pudo leer " + ruta + ": " + e.getMessage());
        }
    }

    private void guardar(String ruta, byte[] contenido) {
        try {
            almacen.guardar(ruta, contenido);
        } catch (IOException e) {
            throw new IllegalStateException("No se pudo guardar " + ruta + ": " + e.getMessage());
        }
    }

    private Map<Integer, String> nombresDeUsuarios() throws SQLException {
        return usuarioDato.listar().stream()
                .collect(Collectors.toMap(Usuario::getId, u -> u.getNombres() + " " + u.getApellidos()));
    }

    private static String destino(DestinoTramite destino, String pais) {
        return destino == DestinoTramite.EXTERIOR ? "EXTERIOR (" + pais + ")" : "NACIONAL";
    }
}
