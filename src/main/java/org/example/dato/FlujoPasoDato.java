package org.example.dato;

import org.example.dato.enums.DestinoTramite;
import org.example.dato.enums.EstadoTramite;
import org.example.dato.entity.FlujoPaso;
import org.example.dato.enums.TipoTramite;
import org.example.services.ConexionDB;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Types;
import java.util.ArrayList;
import java.util.List;

public class FlujoPasoDato {

    private static final String COLUMNAS = "id, tipo, destino, orden, unidad_id, nombre, descripcion, "
            + "firma_requerida, sello_requerido, estado_asociado";

    private final ConexionDB conexionDB;

    public FlujoPasoDato(ConexionDB conexionDB) {
        this.conexionDB = conexionDB;
    }

    public FlujoPaso guardar(FlujoPaso paso) throws SQLException {
        String sql = "INSERT INTO flujo_paso (tipo, destino, orden, unidad_id, nombre, descripcion, "
                + "firma_requerida, sello_requerido, estado_asociado) "
                + "VALUES (?::tipo_tramite, ?::destino_tramite, ?, ?, ?, ?, ?, ?, ?::estado_tramite)";
        try (Connection conn = conexionDB.connect();
             PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            asignar(ps, paso);
            ps.executeUpdate();

            try (ResultSet rs = ps.getGeneratedKeys()) {
                if (rs.next()) {
                    paso.setId(rs.getInt(1));
                }
            }
            return paso;
        }
    }

    public void actualizar(FlujoPaso paso) throws SQLException {
        String sql = "UPDATE flujo_paso SET tipo = ?::tipo_tramite, destino = ?::destino_tramite, orden = ?, "
                + "unidad_id = ?, nombre = ?, descripcion = ?, firma_requerida = ?, sello_requerido = ?, "
                + "estado_asociado = ?::estado_tramite WHERE id = ?";
        try (Connection conn = conexionDB.connect();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            asignar(ps, paso);
            ps.setInt(10, paso.getId());
            ps.executeUpdate();
        }
    }

    public void eliminar(Integer id) throws SQLException {
        String sql = "DELETE FROM flujo_paso WHERE id = ?";
        try (Connection conn = conexionDB.connect();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, id);
            ps.executeUpdate();
        }
    }

    public FlujoPaso buscarPorId(Integer id) throws SQLException {
        String sql = "SELECT " + COLUMNAS + " FROM flujo_paso WHERE id = ?";
        try (Connection conn = conexionDB.connect();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? mapear(rs) : null;
            }
        }
    }

    public FlujoPaso buscarPorTipoYOrden(TipoTramite tipo, int orden) throws SQLException {
        String sql = "SELECT " + COLUMNAS + " FROM flujo_paso WHERE tipo = ?::tipo_tramite AND orden = ?";
        try (Connection conn = conexionDB.connect();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, tipo.name());
            ps.setInt(2, orden);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? mapear(rs) : null;
            }
        }
    }

    public List<FlujoPaso> listar() throws SQLException {
        String sql = "SELECT " + COLUMNAS + " FROM flujo_paso ORDER BY tipo, orden";
        try (Connection conn = conexionDB.connect();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            return buscarVarios(ps);
        }
    }

    public List<FlujoPaso> listarPorTipo(TipoTramite tipo) throws SQLException {
        String sql = "SELECT " + COLUMNAS + " FROM flujo_paso WHERE tipo = ?::tipo_tramite ORDER BY orden";
        try (Connection conn = conexionDB.connect();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, tipo.name());
            return buscarVarios(ps);
        }
    }

    private void asignar(PreparedStatement ps, FlujoPaso paso) throws SQLException {
        ps.setString(1, paso.getTipo().name());
        setTexto(ps, 2, paso.getDestino() == null ? null : paso.getDestino().name());
        ps.setInt(3, paso.getOrden());
        ps.setInt(4, paso.getUnidadId());
        ps.setString(5, paso.getNombre());
        setTexto(ps, 6, paso.getDescripcion());
        setTexto(ps, 7, paso.getFirmaRequerida());
        setTexto(ps, 8, paso.getSelloRequerido());
        setTexto(ps, 9, paso.getEstadoAsociado() == null ? null : paso.getEstadoAsociado().name());
    }

    private void setTexto(PreparedStatement ps, int indice, String valor) throws SQLException {
        if (valor == null) {
            ps.setNull(indice, Types.VARCHAR);
        } else {
            ps.setString(indice, valor);
        }
    }

    private List<FlujoPaso> buscarVarios(PreparedStatement ps) throws SQLException {
        List<FlujoPaso> pasos = new ArrayList<>();
        try (ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                pasos.add(mapear(rs));
            }
        }
        return pasos;
    }

    private FlujoPaso mapear(ResultSet rs) throws SQLException {
        FlujoPaso paso = new FlujoPaso();
        paso.setId(rs.getInt("id"));
        paso.setTipo(TipoTramite.valueOf(rs.getString("tipo")));
        String destino = rs.getString("destino");
        paso.setDestino(destino == null ? null : DestinoTramite.valueOf(destino));
        paso.setOrden(rs.getInt("orden"));
        paso.setUnidadId(rs.getInt("unidad_id"));
        paso.setNombre(rs.getString("nombre"));
        paso.setDescripcion(rs.getString("descripcion"));
        paso.setFirmaRequerida(rs.getString("firma_requerida"));
        paso.setSelloRequerido(rs.getString("sello_requerido"));
        String estado = rs.getString("estado_asociado");
        paso.setEstadoAsociado(estado == null ? null : EstadoTramite.valueOf(estado));
        return paso;
    }
}
