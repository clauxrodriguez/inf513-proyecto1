package org.example.negocio;

import org.example.dato.CarreraDato;
import org.example.dato.DelegacionAutoridadDato;
import org.example.dato.ExpedienteDato;
import org.example.dato.SolicitudDescuentoDato;
import org.example.dato.TramiteDato;
import org.example.dato.TramiteDocumentoDato;
import org.example.dato.TramiteRequisitoDato;
import org.example.dato.UsuarioDato;
import org.example.dato.entity.Carrera;
import org.example.dato.enums.DestinoTramite;
import org.example.dato.enums.EstadoDocumento;
import org.example.dato.enums.EstadoFinanciamiento;
import org.example.dato.enums.EstadoTramite;
import org.example.dato.entity.Expediente;
import org.example.dato.enums.PrioridadTramite;
import org.example.dato.enums.RolUsuario;
import org.example.dato.entity.SolicitudDescuento;
import org.example.dato.enums.TipoTramite;
import org.example.dato.entity.Tramite;
import org.example.dato.entity.TramiteDocumento;
import org.example.dato.entity.TramiteRequisito;
import org.example.dato.entity.Usuario;
import org.example.services.ConexionDB;
import org.example.services.Sesion;
import org.example.utils.Html;
import org.example.utils.Parametros;

import java.sql.SQLException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

// CU3 - RF-02 / RF-03: registro y tipificación del trámite, y su ficha consolidada
public class TramiteNegocio {

    private static final int MAX_PAIS = 80;
    private static final int MAX_INSTITUCION = 200;
    private static final int MAX_FINALIDAD = 255;
    private static final int MAX_MOTIVO = 255;
    private static final DateTimeFormatter FECHA_HORA = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    // Recepción puede corregir el trámite mientras no llegue a la bandeja de despacho
    private static final Set<EstadoTramite> EDITABLES =
            EnumSet.of(EstadoTramite.INGRESADO, EstadoTramite.EN_REVISION, EstadoTramite.OBSERVADO);

    private static final String FORMATO_REG = "REGTRAMITE[\"tipo\",solicitante_id,carrera_id,\"destino\","
            + "\"pais_destino\",\"institucion_destino\",\"finalidad\",\"prioridad\"]";
    private static final String FORMATO_MOD = "MODTRAMITE[id|\"codigo\",\"destino\",\"pais_destino\","
            + "\"institucion_destino\",\"finalidad\",\"prioridad\"]";

    private final TramiteDato tramiteDato;
    private final UsuarioDato usuarioDato;
    private final CarreraDato carreraDato;
    private final TramiteRequisitoDato tramiteRequisitoDato;
    private final TramiteDocumentoDato tramiteDocumentoDato;
    private final SolicitudDescuentoDato solicitudDescuentoDato;
    private final ExpedienteDato expedienteDato;
    private final TramiteDocumentoNegocio documentoNegocio;
    private final TramiteRequisitoNegocio requisitoNegocio;
    private final SolicitudDescuentoNegocio descuentoNegocio;
    private final DelegacionAutoridadDato delegacionDato;
    private final GuiaProcesalNegocio guiaNegocio;

    public TramiteNegocio() {
        ConexionDB conexion = new ConexionDB();
        this.tramiteDato = new TramiteDato(conexion);
        this.usuarioDato = new UsuarioDato(conexion);
        this.carreraDato = new CarreraDato(conexion);
        this.tramiteRequisitoDato = new TramiteRequisitoDato(conexion);
        this.tramiteDocumentoDato = new TramiteDocumentoDato(conexion);
        this.solicitudDescuentoDato = new SolicitudDescuentoDato(conexion);
        this.expedienteDato = new ExpedienteDato(conexion);
        this.documentoNegocio = new TramiteDocumentoNegocio();
        this.requisitoNegocio = new TramiteRequisitoNegocio();
        this.descuentoNegocio = new SolicitudDescuentoNegocio();
        this.delegacionDato = new DelegacionAutoridadDato(conexion);
        this.guiaNegocio = new GuiaProcesalNegocio();
    }

    // ===================== COMANDOS (respuesta HTML) =====================

    // LISTRAMITE[]  o  LISTRAMITE["estado"]
    public String listar(LinkedList<String> parametros) throws SQLException {
        if (parametros.isEmpty()) {
            return tabla("Trámites registrados", tramiteDato.listar());
        }
        Parametros.validarCantidad(parametros, 1, "LISTRAMITE[]  o  LISTRAMITE[\"estado\"]");
        EstadoTramite estado = Parametros.parsearEnum(EstadoTramite.class, parametros.getFirst(), "estado");
        return tabla("Trámites en estado " + estado, tramiteDato.listarPorEstado(estado));
    }

    // BUSTRAMITE[id|"codigo"]: ficha completa con documentos, requisitos, descuento, expediente y pendientes
    public String buscar(LinkedList<String> parametros) throws SQLException {
        Parametros.validarCantidad(parametros, 1, "BUSTRAMITE[id|\"codigo\"]");
        return ficha("Trámite " , obtener(tramiteDato, parametros.getFirst()));
    }

    // REGTRAMITE["tipo",solicitante_id,carrera_id,"destino","pais_destino","institucion_destino","finalidad","prioridad"]
    public String registrar(LinkedList<String> parametros) throws SQLException {
        Parametros.validarCantidad(parametros, 8, FORMATO_REG);
        Tramite tramite = new Tramite();
        tramite.setTipo(Parametros.parsearEnum(TipoTramite.class, parametros.get(0), "tipo de trámite"));
        tramite.setSolicitanteId(Parametros.parsearId(parametros.get(1)));
        String carrera = parametros.get(2);
        tramite.setCarreraId(carrera == null || carrera.isBlank() ? null : Parametros.parsearId(carrera));
        asignarDestino(tramite, parametros, 3);
        Tramite registrado = registrar(tramite);
        return ficha("Trámite registrado correctamente: ", registrado);
    }

    // MODTRAMITE[id|"codigo","destino","pais_destino","institucion_destino","finalidad","prioridad"]
    public String modificar(LinkedList<String> parametros) throws SQLException {
        Parametros.validarCantidad(parametros, 6, FORMATO_MOD);
        Tramite actual = obtener(tramiteDato, parametros.get(0));
        Tramite cambios = new Tramite();
        cambios.setId(actual.getId());
        cambios.setTipo(actual.getTipo());
        asignarDestino(cambios, parametros, 1);
        return ficha("Trámite modificado correctamente: ", modificar(actual, cambios));
    }

    /*
     * ESTTRAMITE[id|"codigo","estado","motivo"]  (RF-08)
     * trg_tramite_validar_estado decide si la transición es válida y si se cumplen sus condiciones;
     * aquí se controla quién puede llevar el trámite a cada estado.
     */
    public String cambiarEstado(LinkedList<String> parametros) throws SQLException {
        Parametros.validarCantidad(parametros, 3, "ESTTRAMITE[id|\"codigo\",\"estado\",\"motivo\"]");
        Tramite tramite = obtener(tramiteDato, parametros.get(0));
        EstadoTramite nuevo = Parametros.parsearEnum(EstadoTramite.class, parametros.get(1), "estado");
        String motivo = Parametros.textoOpcional(parametros.get(2), "motivo", MAX_MOTIVO);

        if (nuevo == tramite.getEstado()) {
            throw new IllegalStateException("El trámite " + tramite.getCodigo() + " ya está " + nuevo + ".");
        }
        if (nuevo == EstadoTramite.FIRMADO_DIGITALMENTE) {
            throw new IllegalArgumentException("El estado FIRMADO_DIGITALMENTE se asigna al ejecutar la firma digital.");
        }
        if (nuevo == EstadoTramite.RECHAZADO && motivo == null) {
            throw new IllegalArgumentException("Indique el motivo del rechazo: queda en la bitácora del trámite.");
        }
        validarResponsable(tramite, nuevo);

        EstadoTramite anterior = tramite.getEstado();
        Tramite actualizado = tramiteDato.cambiarEstado(tramite.getId(), nuevo, motivo);
        return Html.exito("Trámite " + actualizado.getCodigo() + ": " + anterior + " → " + actualizado.getEstado()
                + (motivo == null ? "." : ". Motivo: " + motivo))
                + guiaNegocio.flujo(actualizado);
    }

    // ===================== OPERACIONES =====================

    public Tramite registrar(Tramite tramite) throws SQLException {
        Usuario solicitante = usuarioDato.buscarPorId(tramite.getSolicitanteId());
        if (solicitante == null) {
            throw new IllegalArgumentException("No existe el usuario solicitante con id " + tramite.getSolicitanteId() + ".");
        }
        if (solicitante.getRol() != RolUsuario.ESTUDIANTE) {
            throw new IllegalArgumentException("El solicitante debe ser un ESTUDIANTE (el usuario "
                    + tramite.getSolicitanteId() + " es " + solicitante.getRol() + ").");
        }
        if (!solicitante.isActivo()) {
            throw new IllegalArgumentException("El estudiante con id " + tramite.getSolicitanteId() + " está inactivo.");
        }
        // Sin carrera explícita se usa la del estudiante
        if (tramite.getCarreraId() == null) {
            if (solicitante.getCarreraId() == null) {
                throw new IllegalArgumentException("El estudiante no tiene carrera registrada: indique carrera_id.");
            }
            tramite.setCarreraId(solicitante.getCarreraId());
        }
        if (carreraDato.buscarPorId(tramite.getCarreraId()) == null) {
            throw new IllegalArgumentException("No existe una carrera con id " + tramite.getCarreraId() + ".");
        }
        validarDestino(tramite);
        return tramiteDato.guardar(tramite);
    }

    // Un cambio de país quita los requisitos que dejan de aplicar y agrega los nuevos (trg_tramite_pais, RN-05)
    public Tramite modificar(Tramite actual, Tramite cambios) throws SQLException {
        validarEditable(actual);
        validarDestino(cambios);
        return tramiteDato.actualizar(cambios);
    }

    // ===================== AYUDAS COMPARTIDAS POR LOS NEGOCIOS DEL TRÁMITE =====================

    /** Busca por id numérico o por código (LEG-2026-000001). */
    public static Tramite obtener(TramiteDato tramiteDato, String referencia) throws SQLException {
        if (referencia == null || referencia.isBlank()) {
            throw new IllegalArgumentException("Indique el id o el código del trámite.");
        }
        String limpio = referencia.trim().toUpperCase();
        Tramite tramite = Parametros.esNumero(limpio)
                ? tramiteDato.buscarPorId(Integer.parseInt(limpio)) : tramiteDato.buscarPorCodigo(limpio);
        if (tramite == null) {
            throw new IllegalArgumentException("No existe el trámite '" + limpio + "'.");
        }
        return tramite;
    }

    public static Tramite obtener(TramiteDato tramiteDato, Integer id) throws SQLException {
        Tramite tramite = tramiteDato.buscarPorId(id);
        if (tramite == null) {
            throw new IllegalArgumentException("No existe el trámite con id " + id + ".");
        }
        return tramite;
    }

    public static void validarEditable(Tramite tramite) {
        if (!EDITABLES.contains(tramite.getEstado())) {
            throw new IllegalStateException("El trámite " + tramite.getCodigo() + " está " + tramite.getEstado()
                    + ": solo se modifica en INGRESADO, EN_REVISION u OBSERVADO.");
        }
    }

    public static void validarTipo(Tramite tramite, TipoTramite tipo) {
        if (tramite.getTipo() != tipo) {
            throw new IllegalArgumentException("El trámite " + tramite.getCodigo() + " es de " + tramite.getTipo()
                    + "; esta operación es solo para " + tipo + ".");
        }
    }

    static String formatear(LocalDateTime fecha) {
        return fecha == null ? null : fecha.format(FECHA_HORA);
    }

    // ===================== PRIVADOS =====================

    /*
     * Recepción conduce la revisión, el despacho a bandeja, la derivación y la entrega;
     * la autoridad vigente (Vicerrector/a o suplente) devuelve con observaciones desde la bandeja;
     * Rectorado concluye los trámites EXTERIOR que recibió para el sello final.
     */
    private void validarResponsable(Tramite tramite, EstadoTramite nuevo) throws SQLException {
        Usuario usuario = Sesion.usuario();
        boolean operador = usuario.getRol() == RolUsuario.RECEPCION;
        boolean permitido = switch (nuevo) {
            case OBSERVADO -> operador || (tramite.getEstado() == EstadoTramite.EN_BANDEJA_DESPACHO && esAutoridadVigente(usuario));
            case CONCLUIDO -> operador || (usuario.getRol() == RolUsuario.RECTORADO
                    && tramite.getEstado() == EstadoTramite.DERIVADO_RECTORADO);
            default -> operador;
        };
        if (!permitido) {
            throw new IllegalStateException("Su rol (" + usuario.getRol() + ") no puede pasar el trámite de "
                    + tramite.getEstado() + " a " + nuevo + ".");
        }
    }

    private boolean esAutoridadVigente(Usuario usuario) throws SQLException {
        delegacionDato.finalizarVencidas();
        Integer autoridad = delegacionDato.autoridadVigente();
        return autoridad != null && autoridad.equals(usuario.getId());
    }

    // Lee destino, país, institución, finalidad y prioridad desde la posición indicada
    private void asignarDestino(Tramite tramite, LinkedList<String> p, int i) {
        String destino = p.get(i);
        tramite.setDestino(destino == null || destino.isBlank() ? DestinoTramite.NACIONAL
                : Parametros.parsearEnum(DestinoTramite.class, destino, "destino"));
        String pais = Parametros.textoOpcional(p.get(i + 1), "país de destino", MAX_PAIS);
        tramite.setPaisDestino(pais == null ? null : pais.toUpperCase());
        tramite.setInstitucionDestino(Parametros.textoOpcional(p.get(i + 2), "institución de destino", MAX_INSTITUCION));
        tramite.setFinalidad(Parametros.textoOpcional(p.get(i + 3), "finalidad", MAX_FINALIDAD));
        String prioridad = p.get(i + 4);
        tramite.setPrioridad(prioridad == null || prioridad.isBlank() ? PrioridadTramite.NORMAL
                : Parametros.parsearEnum(PrioridadTramite.class, prioridad, "prioridad"));
    }

    // RF-03 y CHECKs de tramite: EXTERIOR exige país (Apostilla); el descuento siempre es NACIONAL
    private void validarDestino(Tramite tramite) {
        if (tramite.getTipo() == TipoTramite.DESCUENTO_DIPLOMADO && tramite.getDestino() != DestinoTramite.NACIONAL) {
            throw new IllegalArgumentException("El trámite DESCUENTO_DIPLOMADO siempre es NACIONAL.");
        }
        if (tramite.getDestino() == DestinoTramite.EXTERIOR && tramite.getPaisDestino() == null) {
            throw new IllegalArgumentException("Un trámite EXTERIOR exige el país de destino (ej. ARGENTINA).");
        }
        if (tramite.getDestino() == DestinoTramite.NACIONAL && tramite.getPaisDestino() != null) {
            throw new IllegalArgumentException("Un trámite NACIONAL no lleva país de destino: deje el país vacío (\"\").");
        }
    }

    private String tabla(String titulo, List<Tramite> tramites) throws SQLException {
        if (tramites.isEmpty()) {
            return Html.exito("No hay trámites registrados.");
        }
        Map<Integer, String> estudiantes = usuarioDato.listar().stream()
                .collect(Collectors.toMap(Usuario::getId, u -> u.getNombres() + " " + u.getApellidos()));
        Map<Integer, String> carreras = carreraDato.listar().stream()
                .collect(Collectors.toMap(Carrera::getId, Carrera::getNombre));
        List<List<Object>> filas = tramites.stream()
                .map(t -> Arrays.<Object>asList(t.getId(), t.getCodigo(), t.getTipo(), estudiantes.get(t.getSolicitanteId()),
                        carreras.get(t.getCarreraId()), destino(t), t.getPrioridad(), t.getEstado(), t.getTotalFojas(),
                        formatear(t.getFechaIngreso())))
                .toList();
        return Html.tabla(titulo, List.of("ID", "Código", "Tipo", "Solicitante", "Carrera", "Destino", "Prioridad",
                "Estado", "Fojas", "Ingreso"), filas);
    }

    private String ficha(String titulo, Tramite t) throws SQLException {
        Usuario solicitante = usuarioDato.buscarPorId(t.getSolicitanteId());
        Usuario registrador = t.getRegistradoPor() == null ? null : usuarioDato.buscarPorId(t.getRegistradoPor());
        Carrera carrera = carreraDato.buscarPorId(t.getCarreraId());

        Map<String, Object> campos = new LinkedHashMap<>();
        campos.put("ID", t.getId());
        campos.put("Tipo", t.getTipo());
        campos.put("Estado", t.getEstado());
        campos.put("Solicitante", solicitante.getNombres() + " " + solicitante.getApellidos()
                + " (Reg. " + solicitante.getRegistro() + ", C.I. " + solicitante.getCi() + ")");
        campos.put("Carrera", carrera == null ? null : carrera.getNombre());
        campos.put("Destino", destino(t));
        campos.put("Institución de destino", t.getInstitucionDestino());
        campos.put("Finalidad", t.getFinalidad());
        campos.put("Prioridad", t.getPrioridad());
        campos.put("Total de fojas", t.getTotalFojas());
        campos.put("Fecha de ingreso", formatear(t.getFechaIngreso()));
        campos.put("Registrado por", registrador == null ? null : registrador.getNombres() + " " + registrador.getApellidos());
        if (t.getFechaConclusion() != null) {
            campos.put("Fecha de conclusión", formatear(t.getFechaConclusion()));
        }

        List<TramiteDocumento> documentos = t.getTipo() == TipoTramite.LEGALIZACION
                ? tramiteDocumentoDato.listarPorTramite(t.getId()) : List.of();
        List<TramiteRequisito> requisitos = tramiteRequisitoDato.listarPorTramite(t.getId());
        SolicitudDescuento descuento = t.getTipo() == TipoTramite.DESCUENTO_DIPLOMADO
                ? solicitudDescuentoDato.buscarPorTramite(t.getId()) : null;
        Expediente expediente = expedienteDato.buscarVigente(t.getId());

        StringBuilder html = new StringBuilder(Html.exito(titulo + t.getCodigo(), campos));
        if (t.getTipo() == TipoTramite.LEGALIZACION) {
            html.append(documentoNegocio.tabla("Documentos", documentos));
        } else {
            html.append(descuentoNegocio.resumen(descuento));
        }
        html.append(requisitoNegocio.tabla("Requisitos", requisitos));
        html.append(expediente == null ? Html.exito("Expediente: sin compilar.")
                : Html.exito("Expediente vigente: versión " + expediente.getVersion() + ", " + expediente.getTotalFojas()
                + " fojas, SHA-256 " + expediente.getHashSha256() + "."));
        html.append(pendientes(t, documentos, requisitos, descuento, expediente));
        return html.toString();
    }

    // Lo que trg_tramite_validar_estado exigirá para pasar a EN_BANDEJA_DESPACHO
    private String pendientes(Tramite t, List<TramiteDocumento> documentos, List<TramiteRequisito> requisitos,
                              SolicitudDescuento descuento, Expediente expediente) throws SQLException {
        if (!EDITABLES.contains(t.getEstado())) {
            return "";
        }
        List<String> faltan = new ArrayList<>();
        requisitos.stream().filter(r -> r.isObligatorio() && !r.isCumplido())
                .forEach(r -> faltan.add("Verificar el requisito " + r.getCodigo() + " (VERREQTRAMITE)."));

        if (t.getTipo() == TipoTramite.LEGALIZACION) {
            List<TramiteDocumento> vigentes = documentos.stream()
                    .filter(d -> d.getEstado() != EstadoDocumento.RECHAZADO).toList();
            if (vigentes.isEmpty()) {
                faltan.add("Registrar al menos un documento (REGDOCTRAMITE).");
            }
            for (TramiteDocumento d : vigentes) {
                if (!d.isFirmasVerificadas()) {
                    faltan.add("Documento " + d.getId() + ": verificar firmas precedentes (FIRDOCTRAMITE).");
                }
                if (d.getNroValorado() == null) {
                    faltan.add("Documento " + d.getId() + ": registrar el valorado (VALDOCTRAMITE).");
                } else if (d.getImporteValorado().compareTo(d.getArancelEsperado()) < 0) {
                    faltan.add("Documento " + d.getId() + ": el valorado no cubre Bs " + d.getArancelEsperado() + ".");
                }
                if (d.getArchivoRuta() == null) {
                    faltan.add("Documento " + d.getId() + ": adjuntar el PDF escaneado (PDFDOCTRAMITE).");
                }
            }
        } else if (descuento == null) {
            faltan.add("Registrar los datos del diplomado y del Avance Académico (REGDESCUENTO).");
        } else if (descuento.getFinanciamiento() != EstadoFinanciamiento.CON_FINANCIAMIENTO) {
            faltan.add("La solicitud está " + descuento.getFinanciamiento() + ": corresponde rechazar el descuento.");
        }
        if (expediente == null) {
            faltan.add("Compilar el expediente (COMPEXPEDIENTE).");
        }
        int observaciones = tramiteDato.contarObservacionesPendientes(t.getId());
        if (observaciones > 0) {
            faltan.add("Subsanar " + observaciones + " observación(es) pendiente(s).");
        }

        if (faltan.isEmpty()) {
            return Html.exito("Listo para enviar a la bandeja de despacho.");
        }
        return "<p><b>Pendiente para el despacho:</b></p><ul>"
                + faltan.stream().map(f -> "<li>" + Html.escapar(f) + "</li>").collect(Collectors.joining())
                + "</ul>";
    }

    private String destino(Tramite t) {
        return t.getDestino() == DestinoTramite.EXTERIOR ? "EXTERIOR (" + t.getPaisDestino() + ")" : "NACIONAL";
    }
}
