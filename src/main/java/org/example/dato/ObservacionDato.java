package org.example.dato;

import org.example.utils.Sql;
import org.example.dato.enums.EstadoObservacion;
import org.example.dato.entity.Observacion;
import org.example.dato.enums.TipoObservacion;
import org.example.services.ConexionDB;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

// trg_observacion completa registrado_por (usuario de la sesion) y fecha_subsanacion; trg_aud_observacion audita
public class ObservacionDato {

    private static final String COLUMNAS = "id, tramite_id, tramite_documento_id, tipo, descripcion, estado, "
            + "registrado_por, fecha_registro, fecha_subsanacion";

    private final ConexionDB conexionDB;

    public ObservacionDato(ConexionDB conexionDB) {
        this.conexionDB = conexionDB;
    }

    public Observacion guardar(Observacion observacion) throws SQLException {
        String sql = "INSERT INTO observacion (tramite_id, tramite_documento_id, tipo, descripcion) "
                + "VALUES (?, ?, ?::tipo_observacion, ?) RETURNING " + COLUMNAS;
        try (Connection conn = conexionDB.connect();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, observacion.getTramiteId());
            Sql.id(ps, 2, observacion.getTramiteDocumentoId());
            ps.setString(3, observacion.getTipo().name());
            ps.setString(4, observacion.getDescripcion());
            return buscarUno(ps);
        }
    }

    public Observacion cambiarEstado(Integer id, EstadoObservacion estado) throws SQLException {
        String sql = "UPDATE observacion SET estado = ?::estado_observacion WHERE id = ? RETURNING " + COLUMNAS;
        try (Connection conn = conexionDB.connect();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, estado.name());
            ps.setInt(2, id);
            return buscarUno(ps);
        }
    }

    public Observacion buscarPorId(Integer id) throws SQLException {
        String sql = "SELECT " + COLUMNAS + " FROM observacion WHERE id = ?";
        try (Connection conn = conexionDB.connect();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, id);
            return buscarUno(ps);
        }
    }

    // estado null = todas; las pendientes primero
    public List<Observacion> listarPorTramite(Integer tramiteId, EstadoObservacion estado) throws SQLException {
        String sql = "SELECT " + COLUMNAS + " FROM observacion WHERE tramite_id = ? "
                + (estado == null ? "" : "AND estado = ?::estado_observacion ")
                + "ORDER BY (estado = 'PENDIENTE') DESC, id";
        try (Connection conn = conexionDB.connect();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, tramiteId);
            if (estado != null) {
                ps.setString(2, estado.name());
            }
            List<Observacion> observaciones = new ArrayList<>();
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    observaciones.add(mapear(rs));
                }
            }
            return observaciones;
        }
    }

    private Observacion buscarUno(PreparedStatement ps) throws SQLException {
        try (ResultSet rs = ps.executeQuery()) {
            return rs.next() ? mapear(rs) : null;
        }
    }

    private Observacion mapear(ResultSet rs) throws SQLException {
        Observacion o = new Observacion();
        o.setId(rs.getInt("id"));
        o.setTramiteId(rs.getInt("tramite_id"));
        o.setTramiteDocumentoId(Sql.id(rs, "tramite_documento_id"));
        o.setTipo(TipoObservacion.valueOf(rs.getString("tipo")));
        o.setDescripcion(rs.getString("descripcion"));
        o.setEstado(EstadoObservacion.valueOf(rs.getString("estado")));
        o.setRegistradoPor(Sql.id(rs, "registrado_por"));
        o.setFechaRegistro(Sql.fechaHora(rs, "fecha_registro"));
        o.setFechaSubsanacion(Sql.fechaHora(rs, "fecha_subsanacion"));
        return o;
    }
}
