package org.example.dato;

import org.example.utils.Sql;
import org.example.dato.entity.CertificadoDigital;
import org.example.services.ConexionDB;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

// CU5: certificados de firma de la autoridad y de los suplentes
public class CertificadoDigitalDato {

    private static final String COLUMNAS = "id, usuario_id, numero_serie, emisor, fecha_emision, fecha_expiracion, activo";

    private final ConexionDB conexionDB;

    public CertificadoDigitalDato(ConexionDB conexionDB) {
        this.conexionDB = conexionDB;
    }

    public CertificadoDigital guardar(CertificadoDigital c) throws SQLException {
        String sql = "INSERT INTO certificado_digital (usuario_id, numero_serie, emisor, fecha_emision, fecha_expiracion) "
                + "VALUES (?, ?, ?, ?, ?) RETURNING " + COLUMNAS;
        try (Connection conn = conexionDB.connect();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, c.getUsuarioId());
            ps.setString(2, c.getNumeroSerie());
            ps.setString(3, c.getEmisor());
            Sql.fecha(ps, 4, c.getFechaEmision());
            Sql.fecha(ps, 5, c.getFechaExpiracion());
            return buscarUno(ps);
        }
    }

    public CertificadoDigital actualizarEstado(Integer id, boolean activo) throws SQLException {
        String sql = "UPDATE certificado_digital SET activo = ? WHERE id = ? RETURNING " + COLUMNAS;
        try (Connection conn = conexionDB.connect();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setBoolean(1, activo);
            ps.setInt(2, id);
            return buscarUno(ps);
        }
    }

    public CertificadoDigital buscarPorId(Integer id) throws SQLException {
        String sql = "SELECT " + COLUMNAS + " FROM certificado_digital WHERE id = ?";
        try (Connection conn = conexionDB.connect();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, id);
            return buscarUno(ps);
        }
    }

    public CertificadoDigital buscarPorSerie(String numeroSerie) throws SQLException {
        String sql = "SELECT " + COLUMNAS + " FROM certificado_digital WHERE numero_serie = ?";
        try (Connection conn = conexionDB.connect();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, numeroSerie);
            return buscarUno(ps);
        }
    }

    public List<CertificadoDigital> listar() throws SQLException {
        String sql = "SELECT " + COLUMNAS + " FROM certificado_digital ORDER BY usuario_id, id DESC";
        try (Connection conn = conexionDB.connect();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            return buscarVarios(ps);
        }
    }

    // Mas reciente primero: el primero vigente con su .p12 en el almacen es el que se usa para firmar
    public List<CertificadoDigital> listarPorUsuario(Integer usuarioId) throws SQLException {
        String sql = "SELECT " + COLUMNAS + " FROM certificado_digital WHERE usuario_id = ? ORDER BY id DESC";
        try (Connection conn = conexionDB.connect();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, usuarioId);
            return buscarVarios(ps);
        }
    }

    public boolean tieneLotes(Integer id) throws SQLException {
        String sql = "SELECT EXISTS (SELECT 1 FROM lote_firma WHERE certificado_id = ?)";
        try (Connection conn = conexionDB.connect();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return rs.getBoolean(1);
            }
        }
    }

    private CertificadoDigital buscarUno(PreparedStatement ps) throws SQLException {
        try (ResultSet rs = ps.executeQuery()) {
            return rs.next() ? mapear(rs) : null;
        }
    }

    private List<CertificadoDigital> buscarVarios(PreparedStatement ps) throws SQLException {
        List<CertificadoDigital> lista = new ArrayList<>();
        try (ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                lista.add(mapear(rs));
            }
        }
        return lista;
    }

    private CertificadoDigital mapear(ResultSet rs) throws SQLException {
        CertificadoDigital c = new CertificadoDigital();
        c.setId(rs.getInt("id"));
        c.setUsuarioId(rs.getInt("usuario_id"));
        c.setNumeroSerie(rs.getString("numero_serie"));
        c.setEmisor(rs.getString("emisor"));
        c.setFechaEmision(Sql.fecha(rs, "fecha_emision"));
        c.setFechaExpiracion(Sql.fecha(rs, "fecha_expiracion"));
        c.setActivo(rs.getBoolean("activo"));
        return c;
    }
}
