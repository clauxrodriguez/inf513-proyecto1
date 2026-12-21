package org.example.dato;

import org.example.dato.entity.CatalogoDocumento;
import org.example.dato.enums.UnidadCobro;
import org.example.services.ConexionDB;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

public class CatalogoDocumentoDato {

    private static final String COLUMNAS =
            "id, codigo, nombre, unidad_emisora_id, unidad_cobro, arancel_referencial, activo";

    private final ConexionDB conexionDB;

    public CatalogoDocumentoDato(ConexionDB conexionDB) {
        this.conexionDB = conexionDB;
    }

    public CatalogoDocumento guardar(CatalogoDocumento documento) throws SQLException {
        String sql = "INSERT INTO catalogo_documento "
                + "(codigo, nombre, unidad_emisora_id, unidad_cobro, arancel_referencial, activo) "
                + "VALUES (?, ?, ?, ?::unidad_cobro, ?, ?)";
        try (Connection conn = conexionDB.connect();
             PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            asignar(ps, documento);
            ps.executeUpdate();

            try (ResultSet rs = ps.getGeneratedKeys()) {
                if (rs.next()) {
                    documento.setId(rs.getInt(1));
                }
            }
            return documento;
        }
    }

    public void actualizar(CatalogoDocumento documento) throws SQLException {
        String sql = "UPDATE catalogo_documento SET codigo = ?, nombre = ?, unidad_emisora_id = ?, "
                + "unidad_cobro = ?::unidad_cobro, arancel_referencial = ?, activo = ? WHERE id = ?";
        try (Connection conn = conexionDB.connect();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            asignar(ps, documento);
            ps.setInt(7, documento.getId());
            ps.executeUpdate();
        }
    }

    // Baja logica: el documento deja de ofrecerse pero se conserva para los tramites historicos
    public void cambiarEstado(Integer id, boolean activo) throws SQLException {
        String sql = "UPDATE catalogo_documento SET activo = ? WHERE id = ?";
        try (Connection conn = conexionDB.connect();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setBoolean(1, activo);
            ps.setInt(2, id);
            ps.executeUpdate();
        }
    }

    public void eliminar(Integer id) throws SQLException {
        String sql = "DELETE FROM catalogo_documento WHERE id = ?";
        try (Connection conn = conexionDB.connect();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, id);
            ps.executeUpdate();
        }
    }

    public CatalogoDocumento buscarPorId(Integer id) throws SQLException {
        String sql = "SELECT " + COLUMNAS + " FROM catalogo_documento WHERE id = ?";
        try (Connection conn = conexionDB.connect();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, id);
            return buscarUno(ps);
        }
    }

    public CatalogoDocumento buscarPorCodigo(String codigo) throws SQLException {
        String sql = "SELECT " + COLUMNAS + " FROM catalogo_documento WHERE codigo = ?";
        try (Connection conn = conexionDB.connect();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, codigo);
            return buscarUno(ps);
        }
    }

    public List<CatalogoDocumento> listar() throws SQLException {
        String sql = "SELECT " + COLUMNAS + " FROM catalogo_documento ORDER BY id";
        try (Connection conn = conexionDB.connect();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            return buscarVarios(ps);
        }
    }

    // RF-04: solo los documentos vigentes se ofrecen al registrar un tramite
    public List<CatalogoDocumento> listarActivos() throws SQLException {
        String sql = "SELECT " + COLUMNAS + " FROM catalogo_documento WHERE activo ORDER BY nombre";
        try (Connection conn = conexionDB.connect();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            return buscarVarios(ps);
        }
    }

    public List<CatalogoDocumento> listarPorUnidadEmisora(Integer unidadEmisoraId) throws SQLException {
        String sql = "SELECT " + COLUMNAS + " FROM catalogo_documento WHERE unidad_emisora_id = ? ORDER BY nombre";
        try (Connection conn = conexionDB.connect();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, unidadEmisoraId);
            return buscarVarios(ps);
        }
    }

    // Usado en tramites: si existe, solo se permite la baja logica
    public boolean tieneReferencias(Integer id) throws SQLException {
        String sql = "SELECT EXISTS (SELECT 1 FROM tramite_documento WHERE catalogo_documento_id = ?)";
        try (Connection conn = conexionDB.connect();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() && rs.getBoolean(1);
            }
        }
    }

    private void asignar(PreparedStatement ps, CatalogoDocumento documento) throws SQLException {
        UnidadCobro unidadCobro = documento.getUnidadCobro() == null
                ? UnidadCobro.DOCUMENTO : documento.getUnidadCobro();
        BigDecimal arancel = documento.getArancelReferencial() == null
                ? BigDecimal.ZERO : documento.getArancelReferencial();

        ps.setString(1, documento.getCodigo());
        ps.setString(2, documento.getNombre());
        ps.setInt(3, documento.getUnidadEmisoraId());
        ps.setString(4, unidadCobro.name());
        ps.setBigDecimal(5, arancel);
        ps.setBoolean(6, documento.isActivo());
    }

    private CatalogoDocumento buscarUno(PreparedStatement ps) throws SQLException {
        try (ResultSet rs = ps.executeQuery()) {
            return rs.next() ? mapear(rs) : null;
        }
    }

    private List<CatalogoDocumento> buscarVarios(PreparedStatement ps) throws SQLException {
        List<CatalogoDocumento> documentos = new ArrayList<>();
        try (ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                documentos.add(mapear(rs));
            }
        }
        return documentos;
    }

    private CatalogoDocumento mapear(ResultSet rs) throws SQLException {
        CatalogoDocumento documento = new CatalogoDocumento();
        documento.setId(rs.getInt("id"));
        documento.setCodigo(rs.getString("codigo"));
        documento.setNombre(rs.getString("nombre"));
        documento.setUnidadEmisoraId(rs.getInt("unidad_emisora_id"));
        documento.setUnidadCobro(UnidadCobro.valueOf(rs.getString("unidad_cobro")));
        documento.setArancelReferencial(rs.getBigDecimal("arancel_referencial"));
        documento.setActivo(rs.getBoolean("activo"));
        return documento;
    }
}
