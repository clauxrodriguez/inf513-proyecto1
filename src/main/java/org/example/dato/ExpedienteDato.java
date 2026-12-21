package org.example.dato;

import org.example.utils.Sql;
import org.example.dato.entity.Expediente;
import org.example.services.ConexionDB;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

// trg_expediente_version asigna la version y deja como no vigentes las anteriores
public class ExpedienteDato {

    private static final String COLUMNAS = "id, tramite_id, version, ruta_pdf, total_fojas, hash_sha256, "
            + "compilado_por, vigente";

    private final ConexionDB conexionDB;

    public ExpedienteDato(ConexionDB conexionDB) {
        this.conexionDB = conexionDB;
    }

    public int siguienteVersion(Integer tramiteId) throws SQLException {
        String sql = "SELECT COALESCE(MAX(version), 0) + 1 FROM expediente WHERE tramite_id = ?";
        try (Connection conn = conexionDB.connect();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, tramiteId);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return rs.getInt(1);
            }
        }
    }

    /*
     * En una transaccion: asigna los folios de los documentos (si se pide) y registra la nueva version.
     * Si fn_asignar_folios no da el total esperado (los documentos cambiaron mientras se compilaba) se revierte.
     */
    public Expediente registrar(Expediente expediente, boolean asignarFolios) throws SQLException {
        try (Connection conn = conexionDB.connect()) {
            conn.setAutoCommit(false);
            try {
                if (asignarFolios) {
                    try (PreparedStatement ps = conn.prepareStatement("SELECT fn_asignar_folios(?)")) {
                        ps.setInt(1, expediente.getTramiteId());
                        try (ResultSet rs = ps.executeQuery()) {
                            rs.next();
                            if (rs.getInt(1) != expediente.getTotalFojas()) {
                                throw new IllegalStateException("Los documentos del tramite cambiaron durante la "
                                        + "compilacion. Vuelva a compilar el expediente.");
                            }
                        }
                    }
                }
                Expediente guardado;
                try (PreparedStatement ps = conn.prepareStatement("INSERT INTO expediente (tramite_id, ruta_pdf, "
                        + "total_fojas, hash_sha256, compilado_por) VALUES (?, ?, ?, ?, ?) RETURNING " + COLUMNAS)) {
                    ps.setInt(1, expediente.getTramiteId());
                    ps.setString(2, expediente.getRutaPdf());
                    ps.setInt(3, expediente.getTotalFojas());
                    ps.setString(4, expediente.getHashSha256());
                    Sql.id(ps, 5, expediente.getCompiladoPor());
                    try (ResultSet rs = ps.executeQuery()) {
                        rs.next();
                        guardado = mapear(rs);
                    }
                }
                conn.commit();
                return guardado;
            } catch (SQLException | RuntimeException e) {
                conn.rollback();
                throw e;
            }
        }
    }

    // Un cambio en los documentos deja obsoleto el PDF compilado: hay que recompilar antes del despacho
    public int invalidarVigente(Integer tramiteId) throws SQLException {
        String sql = "UPDATE expediente SET vigente = FALSE WHERE tramite_id = ? AND vigente";
        try (Connection conn = conexionDB.connect();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, tramiteId);
            return ps.executeUpdate();
        }
    }

    public Expediente buscarVigente(Integer tramiteId) throws SQLException {
        String sql = "SELECT " + COLUMNAS + " FROM expediente WHERE tramite_id = ? AND vigente";
        try (Connection conn = conexionDB.connect();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, tramiteId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? mapear(rs) : null;
            }
        }
    }

    public List<Expediente> listarPorTramite(Integer tramiteId) throws SQLException {
        String sql = "SELECT " + COLUMNAS + " FROM expediente WHERE tramite_id = ? ORDER BY version DESC";
        try (Connection conn = conexionDB.connect();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, tramiteId);
            List<Expediente> expedientes = new ArrayList<>();
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    expedientes.add(mapear(rs));
                }
            }
            return expedientes;
        }
    }

    private Expediente mapear(ResultSet rs) throws SQLException {
        Expediente e = new Expediente();
        e.setId(rs.getInt("id"));
        e.setTramiteId(rs.getInt("tramite_id"));
        e.setVersion(rs.getInt("version"));
        e.setRutaPdf(rs.getString("ruta_pdf"));
        e.setTotalFojas(rs.getInt("total_fojas"));
        e.setHashSha256(rs.getString("hash_sha256"));
        e.setCompiladoPor(Sql.id(rs, "compilado_por"));
        e.setVigente(rs.getBoolean("vigente"));
        return e;
    }
}
