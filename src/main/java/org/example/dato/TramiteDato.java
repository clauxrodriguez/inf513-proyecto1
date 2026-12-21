package org.example.dato;

import org.example.utils.Sql;
import org.example.dato.enums.DestinoTramite;
import org.example.dato.enums.EstadoTramite;
import org.example.dato.enums.PrioridadTramite;
import org.example.dato.enums.TipoTramite;
import org.example.dato.entity.Tramite;
import org.example.services.ConexionDB;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

public class TramiteDato {

    private static final String COLUMNAS = "id, codigo, tipo, solicitante_id, carrera_id, sla_config_id, destino, pais_destino, "
            + "institucion_destino, finalidad, prioridad, estado, total_fojas, registrado_por, fecha_ingreso, "
            + "fecha_conclusion";

    private final ConexionDB conexionDB;

    public TramiteDato(ConexionDB conexionDB) {
        this.conexionDB = conexionDB;
    }

    /*
     * Los triggers completan codigo, estado (INGRESADO), registrado_por (usuario de la sesion),
     * los requisitos del tipo / pais y la notificacion a Recepcion; se devuelve la fila resultante.
     */
    public Tramite guardar(Tramite tramite) throws SQLException {
        String sql = "INSERT INTO tramite (tipo, solicitante_id, carrera_id, destino, pais_destino, "
                + "institucion_destino, finalidad, prioridad) "
                + "VALUES (?::tipo_tramite, ?, ?, ?::destino_tramite, ?, ?, ?, ?::prioridad_tramite) "
                + "RETURNING " + COLUMNAS;
        try (Connection conn = conexionDB.connect();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, tramite.getTipo().name());
            ps.setInt(2, tramite.getSolicitanteId());
            ps.setInt(3, tramite.getCarreraId());
            ps.setString(4, tramite.getDestino().name());
            Sql.texto(ps, 5, tramite.getPaisDestino());
            Sql.texto(ps, 6, tramite.getInstitucionDestino());
            Sql.texto(ps, 7, tramite.getFinalidad());
            ps.setString(8, tramite.getPrioridad().name());
            return buscarUno(ps);
        }
    }

    // Solo los datos de destino y atencion; tipo, solicitante y estado no se editan aqui
    public Tramite actualizar(Tramite tramite) throws SQLException {
        String sql = "UPDATE tramite SET destino = ?::destino_tramite, pais_destino = ?, institucion_destino = ?, "
                + "finalidad = ?, prioridad = ?::prioridad_tramite WHERE id = ? RETURNING " + COLUMNAS;
        try (Connection conn = conexionDB.connect();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, tramite.getDestino().name());
            Sql.texto(ps, 2, tramite.getPaisDestino());
            Sql.texto(ps, 3, tramite.getInstitucionDestino());
            Sql.texto(ps, 4, tramite.getFinalidad());
            ps.setString(5, tramite.getPrioridad().name());
            ps.setInt(6, tramite.getId());
            return buscarUno(ps);
        }
    }

    public Tramite buscarPorId(Integer id) throws SQLException {
        String sql = "SELECT " + COLUMNAS + " FROM tramite WHERE id = ?";
        try (Connection conn = conexionDB.connect();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, id);
            return buscarUno(ps);
        }
    }

    public Tramite buscarPorCodigo(String codigo) throws SQLException {
        String sql = "SELECT " + COLUMNAS + " FROM tramite WHERE codigo = ?";
        try (Connection conn = conexionDB.connect();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, codigo);
            return buscarUno(ps);
        }
    }

    public List<Tramite> listar() throws SQLException {
        String sql = "SELECT " + COLUMNAS + " FROM tramite ORDER BY id DESC";
        try (Connection conn = conexionDB.connect();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            return buscarVarios(ps);
        }
    }

    public List<Tramite> listarPorEstado(EstadoTramite estado) throws SQLException {
        String sql = "SELECT " + COLUMNAS + " FROM tramite WHERE estado = ?::estado_tramite ORDER BY id DESC";
        try (Connection conn = conexionDB.connect();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, estado.name());
            return buscarVarios(ps);
        }
    }

    /*
     * trg_tramite_validar_estado valida la transicion y sus requisitos (RAISE EXCEPTION con el motivo);
     * trg_tramite_post_estado registra el tiempo de la fase, la bitacora y las notificaciones.
     * El motivo, si se da, queda en la bitacora en la misma transaccion.
     */
    public Tramite cambiarEstado(Integer id, EstadoTramite estado, String motivo) throws SQLException {
        try (Connection conn = conexionDB.connect()) {
            conn.setAutoCommit(false);
            try {
                Tramite tramite;
                try (PreparedStatement ps = conn.prepareStatement("UPDATE tramite SET estado = ?::estado_tramite "
                        + "WHERE id = ? RETURNING " + COLUMNAS)) {
                    ps.setString(1, estado.name());
                    ps.setInt(2, id);
                    tramite = buscarUno(ps);
                }
                if (motivo != null) {
                    try (PreparedStatement ps = conn.prepareStatement("SELECT fn_registrar_bitacora(?, 'MOTIVO_ESTADO', "
                            + "'tramite', ?, jsonb_build_object('estado', ?, 'motivo', ?))")) {
                        ps.setInt(1, id);
                        ps.setString(2, String.valueOf(id));
                        ps.setString(3, estado.name());
                        ps.setString(4, motivo);
                        ps.execute();
                    }
                }
                conn.commit();
                return tramite;
            } catch (SQLException | RuntimeException e) {
                conn.rollback();
                throw e;
            }
        }
    }

    // Incluye las automaticas (VALORADO_FALTANTE, DOCUMENTO_EXTERNO, FUERA_DE_PLAZO)
    public int contarObservacionesPendientes(Integer tramiteId) throws SQLException {
        String sql = "SELECT COUNT(*) FROM observacion WHERE tramite_id = ? AND estado = 'PENDIENTE'";
        try (Connection conn = conexionDB.connect();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, tramiteId);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return rs.getInt(1);
            }
        }
    }

    private Tramite buscarUno(PreparedStatement ps) throws SQLException {
        try (ResultSet rs = ps.executeQuery()) {
            return rs.next() ? mapear(rs) : null;
        }
    }

    private List<Tramite> buscarVarios(PreparedStatement ps) throws SQLException {
        List<Tramite> tramites = new ArrayList<>();
        try (ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                tramites.add(mapear(rs));
            }
        }
        return tramites;
    }

    private Tramite mapear(ResultSet rs) throws SQLException {
        Tramite tramite = new Tramite();
        tramite.setId(rs.getInt("id"));
        tramite.setCodigo(rs.getString("codigo"));
        tramite.setTipo(TipoTramite.valueOf(rs.getString("tipo")));
        tramite.setSolicitanteId(rs.getInt("solicitante_id"));
        tramite.setCarreraId(rs.getInt("carrera_id"));
        tramite.setSlaConfigId(Sql.id(rs, "sla_config_id"));
        tramite.setDestino(DestinoTramite.valueOf(rs.getString("destino")));
        tramite.setPaisDestino(rs.getString("pais_destino"));
        tramite.setInstitucionDestino(rs.getString("institucion_destino"));
        tramite.setFinalidad(rs.getString("finalidad"));
        tramite.setPrioridad(PrioridadTramite.valueOf(rs.getString("prioridad")));
        tramite.setEstado(EstadoTramite.valueOf(rs.getString("estado")));
        tramite.setTotalFojas(rs.getInt("total_fojas"));
        tramite.setRegistradoPor(Sql.id(rs, "registrado_por"));
        tramite.setFechaIngreso(Sql.fechaHora(rs, "fecha_ingreso"));
        tramite.setFechaConclusion(Sql.fechaHora(rs, "fecha_conclusion"));
        return tramite;
    }
}
