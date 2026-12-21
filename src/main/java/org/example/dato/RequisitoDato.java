package org.example.dato;

import org.example.dato.entity.Requisito;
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

public class RequisitoDato {

    private static final String COLUMNAS = "id, tipo, codigo, descripcion, obligatorio, pais_aplica";

    private final ConexionDB conexionDB;

    public RequisitoDato(ConexionDB conexionDB) {
        this.conexionDB = conexionDB;
    }

    public Requisito guardar(Requisito requisito) throws SQLException {
        String sql = "INSERT INTO requisito (tipo, codigo, descripcion, obligatorio, pais_aplica) "
                + "VALUES (?::tipo_tramite, ?, ?, ?, ?)";
        try (Connection conn = conexionDB.connect();
             PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            asignar(ps, requisito);
            ps.executeUpdate();

            try (ResultSet rs = ps.getGeneratedKeys()) {
                if (rs.next()) {
                    requisito.setId(rs.getInt(1));
                }
            }
            return requisito;
        }
    }

    public void actualizar(Requisito requisito) throws SQLException {
        String sql = "UPDATE requisito SET tipo = ?::tipo_tramite, codigo = ?, descripcion = ?, obligatorio = ?, "
                + "pais_aplica = ? WHERE id = ?";
        try (Connection conn = conexionDB.connect();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            asignar(ps, requisito);
            ps.setInt(6, requisito.getId());
            ps.executeUpdate();
        }
    }

    public void eliminar(Integer id) throws SQLException {
        String sql = "DELETE FROM requisito WHERE id = ?";
        try (Connection conn = conexionDB.connect();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, id);
            ps.executeUpdate();
        }
    }

    public Requisito buscarPorId(Integer id) throws SQLException {
        String sql = "SELECT " + COLUMNAS + " FROM requisito WHERE id = ?";
        try (Connection conn = conexionDB.connect();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? mapear(rs) : null;
            }
        }
    }

    public Requisito buscarPorTipoYCodigo(TipoTramite tipo, String codigo) throws SQLException {
        String sql = "SELECT " + COLUMNAS + " FROM requisito WHERE tipo = ?::tipo_tramite AND codigo = ?";
        try (Connection conn = conexionDB.connect();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, tipo.name());
            ps.setString(2, codigo);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? mapear(rs) : null;
            }
        }
    }

    public List<Requisito> listar() throws SQLException {
        String sql = "SELECT " + COLUMNAS + " FROM requisito ORDER BY tipo, id";
        try (Connection conn = conexionDB.connect();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            return buscarVarios(ps);
        }
    }

    public List<Requisito> listarPorTipo(TipoTramite tipo) throws SQLException {
        String sql = "SELECT " + COLUMNAS + " FROM requisito WHERE tipo = ?::tipo_tramite ORDER BY id";
        try (Connection conn = conexionDB.connect();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, tipo.name());
            return buscarVarios(ps);
        }
    }

    // Ya asignado a algun tramite: no se puede eliminar sin romper su historial de verificacion
    public boolean tieneReferencias(Integer id) throws SQLException {
        String sql = "SELECT EXISTS (SELECT 1 FROM tramite_requisito WHERE requisito_id = ?)";
        try (Connection conn = conexionDB.connect();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() && rs.getBoolean(1);
            }
        }
    }

    private void asignar(PreparedStatement ps, Requisito requisito) throws SQLException {
        ps.setString(1, requisito.getTipo().name());
        ps.setString(2, requisito.getCodigo());
        ps.setString(3, requisito.getDescripcion());
        ps.setBoolean(4, requisito.isObligatorio());
        if (requisito.getPaisAplica() == null) {
            ps.setNull(5, Types.VARCHAR);
        } else {
            ps.setString(5, requisito.getPaisAplica());
        }
    }

    private List<Requisito> buscarVarios(PreparedStatement ps) throws SQLException {
        List<Requisito> requisitos = new ArrayList<>();
        try (ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                requisitos.add(mapear(rs));
            }
        }
        return requisitos;
    }

    private Requisito mapear(ResultSet rs) throws SQLException {
        Requisito requisito = new Requisito();
        requisito.setId(rs.getInt("id"));
        requisito.setTipo(TipoTramite.valueOf(rs.getString("tipo")));
        requisito.setCodigo(rs.getString("codigo"));
        requisito.setDescripcion(rs.getString("descripcion"));
        requisito.setObligatorio(rs.getBoolean("obligatorio"));
        requisito.setPaisAplica(rs.getString("pais_aplica"));
        return requisito;
    }
}
