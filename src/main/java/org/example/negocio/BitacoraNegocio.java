package org.example.negocio;

import org.example.dato.BitacoraDato;
import org.example.dato.TramiteDato;
import org.example.dato.UsuarioDato;
import org.example.dato.entity.RegistroBitacora;
import org.example.dato.enums.RolUsuario;
import org.example.dato.entity.Tramite;
import org.example.dato.entity.Usuario;
import org.example.services.ConexionDB;
import org.example.services.Sesion;
import org.example.utils.Html;
import org.example.utils.Parametros;

import java.sql.SQLException;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

// CU4 - RF-10: historial cronológico inalterable (usuario, rol, acción, fecha y hora de cada evento)
public class BitacoraNegocio {

    private static final int RECIENTES = 50;
    private static final java.time.format.DateTimeFormatter EXACTA =
            java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final int MAX_DETALLE = 200;
    // La bitácora general y su verificación muestran la actividad de todo el sistema
    private static final Set<RolUsuario> AUDITORES = EnumSet.of(RolUsuario.ADMINISTRADOR, RolUsuario.VICERRECTOR);

    private final BitacoraDato bitacoraDato;
    private final TramiteDato tramiteDato;
    private final UsuarioDato usuarioDato;

    public BitacoraNegocio() {
        ConexionDB conexion = new ConexionDB();
        this.bitacoraDato = new BitacoraDato(conexion);
        this.tramiteDato = new TramiteDato(conexion);
        this.usuarioDato = new UsuarioDato(conexion);
    }

    // BITACORA[id|"codigo"]: eventos de un trámite  /  BITACORA[]: últimos 50 eventos del sistema (auditores)
    public String listar(LinkedList<String> parametros) throws SQLException {
        if (parametros.isEmpty()) {
            validarAuditor();
            return tabla("Últimos " + RECIENTES + " eventos del sistema", bitacoraDato.listarRecientes(RECIENTES));
        }
        Parametros.validarCantidad(parametros, 1, "BITACORA[]  o  BITACORA[id|\"codigo\"]");
        Tramite tramite = TramiteNegocio.obtener(tramiteDato, parametros.getFirst());
        return tabla("Bitácora del trámite " + tramite.getCodigo(), bitacoraDato.listarPorTramite(tramite.getId()));
    }

    // VERBITACORA[]: recalcula la cadena de hash completa (fn_verificar_bitacora)
    public String verificar(LinkedList<String> parametros) throws SQLException {
        Parametros.validarCantidad(parametros, 0, "VERBITACORA[]");
        validarAuditor();
        long total = bitacoraDato.contar();
        Integer alterado = bitacoraDato.verificarIntegridad();
        if (alterado == null) {
            return Html.exito("Bitácora íntegra: se verificó la cadena de hash de los " + total + " registros.");
        }
        return Html.error("La bitácora fue ALTERADA: el registro " + alterado + " no coincide con su hash. "
                + "Los registros desde ese id no son confiables.");
    }

    private void validarAuditor() {
        if (!AUDITORES.contains(Sesion.usuario().getRol())) {
            throw new IllegalStateException("La bitácora general solo la consultan el Administrador y el Vicerrector/a. "
                    + "Consulte la de un trámite con BITACORA[id|\"codigo\"].");
        }
    }

    private String tabla(String titulo, List<RegistroBitacora> registros) throws SQLException {
        if (registros.isEmpty()) {
            return Html.exito(titulo + ": sin eventos registrados.");
        }
        Map<Integer, String> usuarios = usuarioDato.listar().stream()
                .collect(Collectors.toMap(Usuario::getId, u -> u.getNombres() + " " + u.getApellidos()));
        List<List<Object>> filas = registros.stream()
                .map(r -> Arrays.<Object>asList(r.getId(), r.getFecha().format(EXACTA),
                        r.getUsuarioId() == null ? "Sistema" : usuarios.get(r.getUsuarioId()), r.getRol(), r.getAccion(),
                        r.getEntidad() == null ? null : r.getEntidad() + " " + r.getEntidadId(),
                        recortar(r.getDetalle()), r.getHashActual().substring(0, 12) + "…"))
                .toList();
        return Html.tabla(titulo, List.of("ID", "Fecha y hora", "Usuario", "Rol", "Acción", "Entidad", "Detalle",
                "Hash"), filas);
    }

    private String recortar(String detalle) {
        if (detalle == null || detalle.length() <= MAX_DETALLE) {
            return detalle;
        }
        return detalle.substring(0, MAX_DETALLE) + "…";
    }
}
