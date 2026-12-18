package org.example.dato;

import org.example.dato.entity.CatalogoFirmaPrecedente;
import org.example.services.ConexionDB;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

public class CatalogoFirmaPrecedenteDato {

    private static final String COLUMNAS =
            "id, catalogo_documento_id, orden, unidad_id, cargo_firmante, requiere_sello";

    private final ConexionDB conexionDB;

    public CatalogoFirmaPrecedenteDato(ConexionDB conexionDB) {
        this.conexionDB = conexionDB;
    }

    public CatalogoFirmaPrecedente guardar(CatalogoFirmaPrecedente firma) throws SQLException {
        String sql = "INSERT INTO catalogo_firma_precedente "
                + "(catalogo_documento_id, orden, unidad_id, cargo_firmante, requiere_sello) VALUES (?, ?, ?, ?, ?)";
        try (Connection conn = conexionDB.connect();
             PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            asignar(ps, firma);
            ps.executeUpdate();

            try (ResultSet rs = ps.getGeneratedKeys()) {
                if (rs.next()) {
                    firma.setId(rs.getInt(1));
                }
            }
            return firma;
        }
    }

    public void actualizar(CatalogoFirmaPrecedente firma) throws SQLException {
        String sql = "UPDATE catalogo_firma_precedente SET catalogo_documento_id = ?, orden = ?, unidad_id = ?, "
                + "cargo_firmante = ?, requiere_sello = ? WHERE id = ?";
        try (Connection conn = conexionDB.connect();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            asignar(ps, firma);
            ps.setInt(6, firma.getId());
            ps.executeUpdate();
        }
    }

    public void eliminar(Integer id) throws SQLException {
        String sql = "DELETE FROM catalogo_firma_precedente WHERE id = ?";
        try (Connection conn = conexionDB.connect();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, id);
            ps.executeUpdate();
        }
    }

    public CatalogoFirmaPrecedente buscarPorId(Integer id) throws SQLException {
        String sql = "SELECT " + COLUMNAS + " FROM catalogo_firma_precedente WHERE id = ?";
        try (Connection conn = conexionDB.connect();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? mapear(rs) : null;
            }
        }
    }

    public CatalogoFirmaPrecedente buscarPorDocumentoYOrden(Integer catalogoDocumentoId, int orden) throws SQLException {
        String sql = "SELECT " + COLUMNAS + " FROM catalogo_firma_precedente "
                + "WHERE catalogo_documento_id = ? AND orden = ?";
        try (Connection conn = conexionDB.connect();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, catalogoDocumentoId);
            ps.setInt(2, orden);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? mapear(rs) : null;
            }
        }
    }

    public List<CatalogoFirmaPrecedente> listar() throws SQLException {
        String sql = "SELECT " + COLUMNAS + " FROM catalogo_firma_precedente ORDER BY catalogo_documento_id, orden";
        try (Connection conn = conexionDB.connect();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            return buscarVarios(ps);
        }
    }

    // Cadena de firmas de un documento, en el orden en que deben obtenerse
    public List<CatalogoFirmaPrecedente> listarPorDocumento(Integer catalogoDocumentoId) throws SQLException {
        String sql = "SELECT " + COLUMNAS + " FROM catalogo_firma_precedente "
                + "WHERE catalogo_documento_id = ? ORDER BY orden";
        try (Connection conn = conexionDB.connect();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, catalogoDocumentoId);
            return buscarVarios(ps);
        }
    }

    private void asignar(PreparedStatement ps, CatalogoFirmaPrecedente firma) throws SQLException {
        ps.setInt(1, firma.getCatalogoDocumentoId());
        ps.setInt(2, firma.getOrden());
        ps.setInt(3, firma.getUnidadId());
        ps.setString(4, firma.getCargoFirmante());
        ps.setBoolean(5, firma.isRequiereSello());
    }

    private List<CatalogoFirmaPrecedente> buscarVarios(PreparedStatement ps) throws SQLException {
        List<CatalogoFirmaPrecedente> firmas = new ArrayList<>();
        try (ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                firmas.add(mapear(rs));
            }
        }
        return firmas;
    }

    private CatalogoFirmaPrecedente mapear(ResultSet rs) throws SQLException {
        CatalogoFirmaPrecedente firma = new CatalogoFirmaPrecedente();
        firma.setId(rs.getInt("id"));
        firma.setCatalogoDocumentoId(rs.getInt("catalogo_documento_id"));
        firma.setOrden(rs.getInt("orden"));
        firma.setUnidadId(rs.getInt("unidad_id"));
        firma.setCargoFirmante(rs.getString("cargo_firmante"));
        firma.setRequiereSello(rs.getBoolean("requiere_sello"));
        return firma;
    }
}
