package org.example.negocio;

import org.example.dato.DelegacionAutoridadDato;
import org.example.dato.UsuarioDato;
import org.example.dato.enums.CargoInstitucional;
import org.example.dato.entity.DelegacionAutoridad;
import org.example.dato.enums.EstadoDelegacion;
import org.example.dato.enums.MotivoDelegacion;
import org.example.dato.enums.RolUsuario;
import org.example.dato.entity.Usuario;
import org.example.services.ConexionDB;
import org.example.services.Sesion;
import org.example.utils.Html;
import org.example.utils.Parametros;

import java.sql.SQLException;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

public class DelegacionAutoridadNegocio {

    private static final int MAX_NRO_RESOLUCION = 50;
    private static final int MAX_DETALLE_MOTIVO = 255;
    private static final int MAX_JUSTIFICACION = 255;

    private static final String FORMATO_REGISTRAR = "REGDELEGACION[titular_id,suplente_id,\"nro_resolucion\","
            + "\"fecha_resolucion\",\"motivo\",\"detalle_motivo\",\"justificacion_prelacion\",\"fecha_inicio\","
            + "\"fecha_fin\"]";
    private static final String FORMATO_MODIFICAR = "MODDELEGACION[id,titular_id,suplente_id,\"nro_resolucion\","
            + "\"fecha_resolucion\",\"motivo\",\"detalle_motivo\",\"justificacion_prelacion\",\"fecha_inicio\","
            + "\"fecha_fin\"]";

    private final DelegacionAutoridadDato delegacionDato;
    private final UsuarioDato usuarioDato;

    public DelegacionAutoridadNegocio() {
        this(new DelegacionAutoridadDato(new ConexionDB()), new UsuarioDato(new ConexionDB()));
    }

    public DelegacionAutoridadNegocio(DelegacionAutoridadDato delegacionDato, UsuarioDato usuarioDato) {
        this.delegacionDato = delegacionDato;
        this.usuarioDato = usuarioDato;
    }

    // ===================== COMANDOS (respuesta HTML) =====================

    // LISDELEGACION[] o LISDELEGACION["estado"]
    public String listar(LinkedList<String> parametros) throws SQLException {
        if (parametros.isEmpty()) {
            return tabla("Listado de delegaciones de autoridad", listar());
        }
        Parametros.validarCantidad(parametros, 1, "LISDELEGACION[] o LISDELEGACION[\"estado\"]");
        String estado = parametros.getFirst();
        return tabla("Delegaciones en estado " + estado.toUpperCase(), listarPorEstado(estado));
    }

    // BUSDELEGACION[id]
    public String buscar(LinkedList<String> parametros) throws SQLException {
        Parametros.validarCantidad(parametros, 1, "BUSDELEGACION[id]");
        DelegacionAutoridad delegacion = obtener(Parametros.parsearId(parametros.getFirst()));
        return tabla("Delegación encontrada", List.of(delegacion));
    }

    // REGDELEGACION[titular_id,suplente_id,"nro_resolucion","fecha_resolucion","motivo","detalle_motivo",
    //               "justificacion_prelacion","fecha_inicio","fecha_fin"]
    // registrado_por = el usuario que envía el comando (Sesion)
    public String registrar(LinkedList<String> parametros) throws SQLException {
        Parametros.validarCantidad(parametros, 9, FORMATO_REGISTRAR);
        DelegacionAutoridad delegacion = registrar(
                Parametros.parsearId(parametros.get(0)), Parametros.parsearId(parametros.get(1)),
                parametros.get(2), parametros.get(3), parametros.get(4), parametros.get(5),
                parametros.get(6), parametros.get(7), parametros.get(8), Sesion.usuarioId());
        return resumen("registrada", delegacion);
    }

    // MODDELEGACION[id,titular_id,suplente_id,"nro_resolucion","fecha_resolucion","motivo","detalle_motivo",
    //               "justificacion_prelacion","fecha_inicio","fecha_fin"]
    public String modificar(LinkedList<String> parametros) throws SQLException {
        Parametros.validarCantidad(parametros, 10, FORMATO_MODIFICAR);
        DelegacionAutoridad delegacion = modificar(Parametros.parsearId(parametros.get(0)),
                Parametros.parsearId(parametros.get(1)), Parametros.parsearId(parametros.get(2)),
                parametros.get(3), parametros.get(4), parametros.get(5), parametros.get(6),
                parametros.get(7), parametros.get(8), parametros.get(9));
        return resumen("modificada", delegacion);
    }

    // REVDELEGACION[id]
    public String revocar(LinkedList<String> parametros) throws SQLException {
        Parametros.validarCantidad(parametros, 1, "REVDELEGACION[id]");
        DelegacionAutoridad delegacion = cambiarEstado(Parametros.parsearId(parametros.getFirst()), EstadoDelegacion.REVOCADA);
        return tabla("Delegación revocada correctamente", List.of(delegacion));
    }

    // FINDELEGACION[id]
    public String finalizar(LinkedList<String> parametros) throws SQLException {
        Parametros.validarCantidad(parametros, 1, "FINDELEGACION[id]");
        DelegacionAutoridad delegacion = cambiarEstado(Parametros.parsearId(parametros.getFirst()), EstadoDelegacion.FINALIZADA);
        return tabla("Delegación finalizada correctamente", List.of(delegacion));
    }

    // AUTVIGENTE[]
    public String autoridadVigente(LinkedList<String> parametros) throws SQLException {
        Parametros.validarCantidad(parametros, 0, "AUTVIGENTE[]");
        Usuario autoridad = autoridadVigente();
        String tipo = autoridad.getRol() == RolUsuario.VICERRECTOR ? "Titular" : "Suplente (por delegación)";
        return Html.tabla("Autoridad vigente al " + LocalDate.now(),
                List.of("ID", "Nombre", "CI", "Email", "Cargo", "Tipo"),
                List.of(Arrays.asList(autoridad.getId(), nombreCompleto(autoridad), autoridad.getCi(),
                        autoridad.getEmail(), autoridad.getCargo(), tipo)));
    }

    private String resumen(String accion, DelegacionAutoridad d) throws SQLException {
        Map<String, Object> campos = new LinkedHashMap<>();
        campos.put("ID", d.getId());
        campos.put("Titular", nombreCompleto(usuarioDato.buscarPorId(d.getTitularId())));
        campos.put("Suplente", nombreCompleto(usuarioDato.buscarPorId(d.getSuplenteId())));
        campos.put("Resolución", d.getNroResolucion());
        campos.put("Periodo", d.getFechaInicio() + " a " + d.getFechaFin());
        return Html.exito("Delegación " + accion + " correctamente.", campos);
    }

    private String tabla(String titulo, List<DelegacionAutoridad> delegaciones) throws SQLException {
        if (delegaciones.isEmpty()) {
            return Html.exito("No hay delegaciones registradas.");
        }
        Map<Integer, String> nombres = usuarioDato.listar().stream()
                .collect(Collectors.toMap(Usuario::getId, this::nombreCompleto));
        List<List<Object>> filas = delegaciones.stream()
                .map(d -> Arrays.<Object>asList(
                        d.getId(),
                        nombres.get(d.getTitularId()),
                        nombres.get(d.getSuplenteId()),
                        d.getNroResolucion(),
                        d.getFechaResolucion(),
                        d.getMotivo(),
                        d.getDetalleMotivo(),
                        d.getJustificacionPrelacion(),
                        d.getFechaInicio(),
                        d.getFechaFin(),
                        d.getEstado(),
                        d.getRegistradoPor() == null ? null : nombres.get(d.getRegistradoPor())))
                .toList();
        return Html.tabla(titulo, List.of("ID", "Titular", "Suplente", "Nro. Resolución", "Fecha Resolución",
                "Motivo", "Detalle", "Justificación prelación", "Inicio", "Fin", "Estado", "Registrado por"), filas);
    }

    // ===================== OPERACIONES =====================

    public DelegacionAutoridad registrar(Integer titularId, Integer suplenteId, String nroResolucion, String fechaResolucion,
                                         String motivo, String detalleMotivo, String justificacionPrelacion,
                                         String fechaInicio, String fechaFin, Integer registradoPor) throws SQLException {
        delegacionDato.finalizarVencidas();
        DelegacionAutoridad delegacion = construir(titularId, suplenteId, nroResolucion, fechaResolucion, motivo,
                detalleMotivo, justificacionPrelacion, fechaInicio, fechaFin);
        if (delegacion.getFechaFin().isBefore(LocalDate.now())) {
            throw new IllegalArgumentException("La fecha de fin no puede ser anterior a la fecha actual.");
        }
        validarParticipantes(delegacion);
        validarRegistrador(registradoPor);
        validarSinSolapamiento(delegacion, null);

        delegacion.setEstado(EstadoDelegacion.ACTIVA);
        delegacion.setRegistradoPor(registradoPor);
        return delegacionDato.guardar(delegacion);
    }

    public DelegacionAutoridad modificar(Integer id, Integer titularId, Integer suplenteId, String nroResolucion,
                                         String fechaResolucion, String motivo, String detalleMotivo,
                                         String justificacionPrelacion, String fechaInicio, String fechaFin)
            throws SQLException {
        DelegacionAutoridad actual = obtener(id);
        validarActiva(actual);
        if (delegacionDato.tieneFirmas(id)) {
            throw new IllegalStateException("No se puede modificar la delegación: el suplente ya firmó trámites con ella. "
                    + "Revóquela y registre una nueva.");
        }
        DelegacionAutoridad delegacion = construir(titularId, suplenteId, nroResolucion, fechaResolucion, motivo,
                detalleMotivo, justificacionPrelacion, fechaInicio, fechaFin);
        delegacion.setId(id);
        delegacion.setEstado(actual.getEstado());
        delegacion.setRegistradoPor(actual.getRegistradoPor());

        validarParticipantes(delegacion);
        validarSinSolapamiento(delegacion, id);
        delegacionDato.actualizar(delegacion);
        return delegacion;
    }

    // Solo una delegación ACTIVA puede pasar a REVOCADA o FINALIZADA
    public DelegacionAutoridad cambiarEstado(Integer id, EstadoDelegacion estado) throws SQLException {
        DelegacionAutoridad delegacion = obtener(id);
        validarActiva(delegacion);
        delegacionDato.actualizarEstado(id, estado);
        delegacion.setEstado(estado);
        return delegacion;
    }

    public DelegacionAutoridad obtener(Integer id) throws SQLException {
        if (id == null || id <= 0) {
            throw new IllegalArgumentException("El id de la delegación debe ser un número positivo.");
        }
        delegacionDato.finalizarVencidas();
        DelegacionAutoridad delegacion = delegacionDato.buscarPorId(id);
        if (delegacion == null) {
            throw new IllegalArgumentException("No existe una delegación con id " + id + ".");
        }
        return delegacion;
    }

    public List<DelegacionAutoridad> listar() throws SQLException {
        delegacionDato.finalizarVencidas();
        return delegacionDato.listar();
    }

    public List<DelegacionAutoridad> listarPorEstado(String estado) throws SQLException {
        EstadoDelegacion estadoDelegacion = parsearEnum(EstadoDelegacion.class, estado, "estado");
        delegacionDato.finalizarVencidas();
        return delegacionDato.listarPorEstado(estadoDelegacion);
    }

    public Usuario autoridadVigente() throws SQLException {
        delegacionDato.finalizarVencidas();
        Integer id = delegacionDato.autoridadVigente();
        if (id == null) {
            throw new IllegalStateException("No hay autoridad vigente: no existe un Vicerrector activo ni una delegación vigente.");
        }
        return usuarioDato.buscarPorId(id);
    }

    // ===================== VALIDACIONES =====================

    private DelegacionAutoridad construir(Integer titularId, Integer suplenteId, String nroResolucion, String fechaResolucion,
                                          String motivo, String detalleMotivo, String justificacionPrelacion,
                                          String fechaInicio, String fechaFin) {
        DelegacionAutoridad delegacion = new DelegacionAutoridad();
        delegacion.setTitularId(titularId);
        delegacion.setSuplenteId(suplenteId);
        delegacion.setNroResolucion(requerido(nroResolucion, "nro. de resolución", MAX_NRO_RESOLUCION));
        delegacion.setFechaResolucion(parsearFecha(fechaResolucion, "fecha de resolución"));
        delegacion.setMotivo(parsearEnum(MotivoDelegacion.class, motivo, "motivo"));
        delegacion.setDetalleMotivo(opcional(detalleMotivo, "detalle del motivo", MAX_DETALLE_MOTIVO));
        delegacion.setJustificacionPrelacion(opcional(justificacionPrelacion, "justificación de prelación",
                MAX_JUSTIFICACION));
        delegacion.setFechaInicio(parsearFecha(fechaInicio, "fecha de inicio"));
        delegacion.setFechaFin(parsearFecha(fechaFin, "fecha de fin"));

        if (titularId.equals(suplenteId)) {
            throw new IllegalArgumentException("El titular y el suplente deben ser personas distintas.");
        }
        if (delegacion.getMotivo() == MotivoDelegacion.OTRO && delegacion.getDetalleMotivo() == null) {
            throw new IllegalArgumentException("El detalle del motivo es obligatorio cuando el motivo es OTRO.");
        }
        if (delegacion.getFechaFin().isBefore(delegacion.getFechaInicio())) {
            throw new IllegalArgumentException("La fecha de fin no puede ser anterior a la fecha de inicio.");
        }
        if (delegacion.getFechaResolucion().isAfter(delegacion.getFechaInicio())) {
            throw new IllegalArgumentException("La fecha de resolución no puede ser posterior a la fecha de inicio.");
        }
        return delegacion;
    }

    private void validarParticipantes(DelegacionAutoridad delegacion) throws SQLException {
        Usuario titular = buscarUsuario(delegacion.getTitularId(), "titular");
        if (titular.getRol() != RolUsuario.VICERRECTOR) {
            throw new IllegalArgumentException("El titular debe tener el rol VICERRECTOR.");
        }
        Usuario suplente = buscarUsuario(delegacion.getSuplenteId(), "suplente");
        // Estatuto Orgánico: la suplencia del Vicerrector recae en un Decano
        if (suplente.getCargo() != CargoInstitucional.DECANO || !suplente.isActivo()) {
            throw new IllegalArgumentException("El suplente debe ser un usuario activo con cargo DECANO.");
        }
        // Art. 46: asume el Decano de la facultad más antigua; si está impedido, el siguiente en la cadena,
        // registrando por qué se saltan los de mayor prelación
        Integer esperado = usuarioDato.buscarIdSuplenteEstatutario();
        if (!suplente.getId().equals(esperado) && delegacion.getJustificacionPrelacion() == null) {
            Usuario decano = usuarioDato.buscarPorId(esperado);
            throw new IllegalArgumentException("Por orden de prelación de facultades corresponde como suplente "
                    + nombreCompleto(decano) + " (id " + esperado + "). Si está impedido, ausente o renunció, "
                    + "indique la justificación de prelación.");
        }
    }

    private void validarRegistrador(Integer registradoPor) throws SQLException {
        if (registradoPor == null) {
            return;
        }
        Usuario registrador = buscarUsuario(registradoPor, "que registra");
        // La suplencia la designa el Rectorado o el ICU; el Vicerrector no puede auto-delegarse
        if (registrador.getRol() != RolUsuario.ADMINISTRADOR) {
            throw new IllegalArgumentException("Solo el Administrador puede registrar delegaciones.");
        }
    }

    // Debe existir y estar activo
    private Usuario buscarUsuario(Integer id, String descripcion) throws SQLException {
        Usuario usuario = usuarioDato.buscarPorId(id);
        if (usuario == null) {
            throw new IllegalArgumentException("No existe el usuario " + descripcion + " con id " + id + ".");
        }
        if (!usuario.isActivo()) {
            throw new IllegalArgumentException("El usuario " + descripcion + " (id " + id + ") está inactivo.");
        }
        return usuario;
    }

    // fn_autoridad_vigente toma una sola delegación por fecha, por eso no se permiten rangos cruzados
    private void validarSinSolapamiento(DelegacionAutoridad delegacion, Integer idActual) throws SQLException {
        if (delegacionDato.existeSolapamiento(delegacion.getFechaInicio(), delegacion.getFechaFin(), idActual)) {
            throw new IllegalStateException("Ya existe una delegación ACTIVA que se cruza con el periodo "
                    + delegacion.getFechaInicio() + " a " + delegacion.getFechaFin() + ".");
        }
    }

    private void validarActiva(DelegacionAutoridad delegacion) {
        if (delegacion.getEstado() != EstadoDelegacion.ACTIVA) {
            throw new IllegalStateException("La delegación " + delegacion.getId() + " ya se encuentra "
                    + delegacion.getEstado() + ".");
        }
    }

    private LocalDate parsearFecha(String valor, String campo) {
        String limpio = requerido(valor, campo, 10);
        try {
            return LocalDate.parse(limpio);
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException("La " + campo + " debe tener el formato AAAA-MM-DD: '" + limpio + "'.");
        }
    }

    private <E extends Enum<E>> E parsearEnum(Class<E> tipo, String valor, String campo) {
        String limpio = requerido(valor, campo, 30).toUpperCase();
        try {
            return Enum.valueOf(tipo, limpio);
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Valor de " + campo + " inválido: '" + limpio + "'. Valores permitidos: "
                    + Arrays.toString(tipo.getEnumConstants()) + ".");
        }
    }

    private String nombreCompleto(Usuario usuario) {
        return usuario.getNombres() + " " + usuario.getApellidos();
    }

    private String requerido(String valor, String campo, int maxLongitud) {
        if (valor == null || valor.trim().isEmpty()) {
            throw new IllegalArgumentException("El campo " + campo + " es obligatorio.");
        }
        String limpio = valor.trim();
        if (limpio.length() > maxLongitud) {
            throw new IllegalArgumentException("El campo " + campo + " no puede superar " + maxLongitud + " caracteres.");
        }
        return limpio;
    }

    private String opcional(String valor, String campo, int maxLongitud) {
        if (valor == null || valor.trim().isEmpty()) {
            return null;
        }
        return requerido(valor, campo, maxLongitud);
    }
}
