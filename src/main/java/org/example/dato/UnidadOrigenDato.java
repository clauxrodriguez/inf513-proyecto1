package org.example.dato;

import org.example.dato.entity.UnidadOrigen;
import org.example.services.ConexionDB;

import java.sql.*;
import java.util.ArrayList;
import java.util.List;

public class UnidadOrigenDato {

    private final ConexionDB conexionDB;

    public UnidadOrigenDato(ConexionDB conexionDB) {
        this.conexionDB = conexionDB;
    }

    public UnidadOrigen guardar(UnidadOrigen origen) throws SQLException {
        String sql = "INSERT INTO unidad_origen (codigo, nombre) VALUES (?, ?)";
        try (Connection conn = conexionDB.connect();
             PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)){
            ps.setString(1, origen.getCodigo());
            ps.setString(2, origen.getNombre());
            ps.executeUpdate();

            try (ResultSet rs = ps.getGeneratedKeys()) {
                if (rs.next()) {
                    origen.setId(rs.getInt(1));
                }
            }
            return origen;
        }
    }

    public UnidadOrigen buscarPorCodigo(String codigo) throws SQLException {
        String sql = "SELECT id, codigo, nombre FROM unidad_origen WHERE codigo = ?";
        try (Connection conn = conexionDB.connect();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, codigo);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? mapear(rs) : null;
            }
        }
    }

    public UnidadOrigen buscarPorId(Integer id) throws SQLException {
        String sql = "SELECT id, codigo, nombre FROM unidad_origen WHERE id = ?";
        try (Connection conn = conexionDB.connect();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? mapear(rs) : null;
            }
        }
    }

    public List<UnidadOrigen> listar() throws SQLException {
        String sql = "SELECT id, codigo, nombre FROM unidad_origen ORDER BY id";
        List<UnidadOrigen> origenes = new ArrayList<>();
        try (Connection conn = conexionDB.connect();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                origenes.add(mapear(rs));
            }
        }
        return origenes;
    }

    private UnidadOrigen mapear(ResultSet rs) throws SQLException{
        UnidadOrigen origen = new UnidadOrigen();
        origen.setId(rs.getInt("id"));
        origen.setCodigo(rs.getString("codigo"));
        origen.setNombre(rs.getString("nombre"));
        return origen;
    }
}
