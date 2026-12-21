package org.example.dato;

import org.example.utils.Sql;
import org.example.dato.entity.TramiteRequisito;
import org.example.services.ConexionDB;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

// Los requisitos de cada tramite los asigna trg_tramite_despues_insert; aqui solo se verifican
public class TramiteRequisitoDato {

    private static final String SELECT = "SELECT tr.tramite_id, tr.requisito_id, tr.cumplido, tr.verificado_por, "
            + "tr.fecha_verificacion, r.codigo, r.descripcion, r.obligatorio, r.pais_aplica "
            + "FROM tramite_requisito tr JOIN requisito r ON r.id = tr.requisito_id ";

    private final ConexionDB conexionDB;

    public TramiteRequisitoDato(ConexionDB conexionDB) {
        this.conexionDB = conexionDB;
    }

    public List<TramiteRequisito> listarPorTramite(Integer tramiteId) throws SQLException {
        String sql = SELECT + "WHERE tr.tramite_id = ? ORDER BY r.obligatorio DESC, r.id";
        try (Connection conn = conexionDB.connect();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, tramiteId);
            List<TramiteRequisito> requisitos = new ArrayList<>();
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    requisitos.add(mapear(rs));
                }
            }
            return requisitos;
        }
    }

    public TramiteRequisito buscar(Integer tramiteId, Integer requisitoId) throws SQLException {
        String sql = SELECT + "WHERE tr.tramite_id = ? AND tr.requisito_id = ?";
        try (Connection conn = conexionDB.connect();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, tramiteId);
            ps.setInt(2, requisitoId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? mapear(rs) : null;
            }
        }
    }

    // Queda constancia de quien y cuando verifico, tambien al desmarcar
    public void verificar(Integer tramiteId, Integer requisitoId, boolean cumplido) throws SQLException {
        String sql = "UPDATE tramite_requisito SET cumplido = ?, verificado_por = fn_usuario_actual(), "
                + "fecha_verificacion = LOCALTIMESTAMP WHERE tramite_id = ? AND requisito_id = ?";
        try (Connection conn = conexionDB.connect();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setBoolean(1, cumplido);
            ps.setInt(2, tramiteId);
            ps.setInt(3, requisitoId);
            ps.executeUpdate();
        }
    }

    private TramiteRequisito mapear(ResultSet rs) throws SQLException {
        TramiteRequisito tr = new TramiteRequisito();
        tr.setTramiteId(rs.getInt("tramite_id"));
        tr.setRequisitoId(rs.getInt("requisito_id"));
        tr.setCumplido(rs.getBoolean("cumplido"));
        tr.setVerificadoPor(Sql.id(rs, "verificado_por"));
        tr.setFechaVerificacion(Sql.fechaHora(rs, "fecha_verificacion"));
        tr.setCodigo(rs.getString("codigo"));
        tr.setDescripcion(rs.getString("descripcion"));
        tr.setObligatorio(rs.getBoolean("obligatorio"));
        tr.setPaisAplica(rs.getString("pais_aplica"));
        return tr;
    }
}
