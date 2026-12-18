package org.example.dato;

import org.example.utils.Sql;
import org.example.dato.entity.Notificacion;
import org.example.dato.enums.TipoNotificacion;
import org.example.services.ConexionDB;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

// CU7 - RF-19: bandeja de notificaciones de cada usuario y su envío por correo
public class NotificacionDato {

    private static final String COLUMNAS = "n.id, n.usuario_id, n.tramite_id, t.codigo, n.tipo, n.mensaje, n.fecha, "
            + "n.leida, n.enviada";
    private static final String DESDE = " FROM notificacion n LEFT JOIN tramite t ON t.id = n.tramite_id ";

    private final ConexionDB conexionDB;

    public NotificacionDato(ConexionDB conexionDB) {
        this.conexionDB = conexionDB;
    }

    public List<Notificacion> listarPorUsuario(Integer usuarioId, boolean soloNoLeidas) throws SQLException {
        String sql = "SELECT " + COLUMNAS + DESDE + "WHERE n.usuario_id = ? " + (soloNoLeidas ? "AND NOT n.leida " : "")
                + "ORDER BY n.fecha DESC, n.id DESC LIMIT 100";
        try (Connection conn = conexionDB.connect();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, usuarioId);
            return listar(ps);
        }
    }

    public Notificacion buscarPorId(Integer id) throws SQLException {
        String sql = "SELECT " + COLUMNAS + DESDE + "WHERE n.id = ?";
        try (Connection conn = conexionDB.connect();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, id);
            List<Notificacion> lista = listar(ps);
            return lista.isEmpty() ? null : lista.getFirst();
        }
    }

    public int marcarLeida(Integer id) throws SQLException {
        return actualizar("UPDATE notificacion SET leida = TRUE WHERE id = ? AND NOT leida", id);
    }

    public int marcarTodasLeidas(Integer usuarioId) throws SQLException {
        return actualizar("UPDATE notificacion SET leida = TRUE WHERE usuario_id = ? AND NOT leida", usuarioId);
    }

    /** Pendientes de enviar por correo a usuarios activos, agrupables por usuario (orden usuario, id). */
    public List<Notificacion> pendientesDeEnvio(int limite) throws SQLException {
        String sql = "SELECT " + COLUMNAS + DESDE + "JOIN usuario u ON u.id = n.usuario_id "
                + "WHERE NOT n.enviada AND u.activo ORDER BY n.usuario_id, n.id LIMIT ?";
        try (Connection conn = conexionDB.connect();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, limite);
            return listar(ps);
        }
    }

    public void marcarEnviadas(List<Integer> ids) throws SQLException {
        if (ids.isEmpty()) {
            return;
        }
        try (Connection conn = conexionDB.connect();
             PreparedStatement ps = conn.prepareStatement("UPDATE notificacion SET enviada = TRUE WHERE id = ANY (?)")) {
            ps.setArray(1, conn.createArrayOf("integer", ids.toArray()));
            ps.executeUpdate();
        }
    }

    private int actualizar(String sql, Integer id) throws SQLException {
        try (Connection conn = conexionDB.connect();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, id);
            return ps.executeUpdate();
        }
    }

    private List<Notificacion> listar(PreparedStatement ps) throws SQLException {
        List<Notificacion> lista = new ArrayList<>();
        try (ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                Notificacion n = new Notificacion();
                n.setId(rs.getInt("id"));
                n.setUsuarioId(rs.getInt("usuario_id"));
                n.setTramiteId(Sql.id(rs, "tramite_id"));
                n.setCodigoTramite(rs.getString("codigo"));
                n.setTipo(Sql.enumeracion(rs, "tipo", TipoNotificacion.class));
                n.setMensaje(rs.getString("mensaje"));
                n.setFecha(Sql.fechaHora(rs, "fecha"));
                n.setLeida(rs.getBoolean("leida"));
                n.setEnviada(rs.getBoolean("enviada"));
                lista.add(n);
            }
        }
        return lista;
    }
}
