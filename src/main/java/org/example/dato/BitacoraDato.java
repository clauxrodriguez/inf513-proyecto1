package org.example.dato;

import org.example.utils.Sql;
import org.example.dato.entity.RegistroBitacora;
import org.example.services.ConexionDB;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

// RF-10: solo lectura; la bitacora la escriben los triggers y no admite UPDATE, DELETE ni TRUNCATE
public class BitacoraDato {

    private static final String COLUMNAS = "id, tramite_id, usuario_id, rol, accion, entidad, entidad_id, "
            + "detalle::TEXT AS detalle, fecha, hash_actual";

    private final ConexionDB conexionDB;

    public BitacoraDato(ConexionDB conexionDB) {
        this.conexionDB = conexionDB;
    }

    public List<RegistroBitacora> listarPorTramite(Integer tramiteId) throws SQLException {
        String sql = "SELECT " + COLUMNAS + " FROM bitacora WHERE tramite_id = ? ORDER BY id";
        try (Connection conn = conexionDB.connect();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, tramiteId);
            return buscarVarios(ps);
        }
    }

    // Los mas recientes primero
    public List<RegistroBitacora> listarRecientes(int limite) throws SQLException {
        String sql = "SELECT " + COLUMNAS + " FROM bitacora ORDER BY id DESC LIMIT ?";
        try (Connection conn = conexionDB.connect();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, limite);
            return buscarVarios(ps);
        }
    }

    public long contar() throws SQLException {
        try (Connection conn = conexionDB.connect();
             PreparedStatement ps = conn.prepareStatement("SELECT COUNT(*) FROM bitacora");
             ResultSet rs = ps.executeQuery()) {
            rs.next();
            return rs.getLong(1);
        }
    }

    // fn_verificar_bitacora: id del primer registro alterado, o null si la cadena de hash esta integra
    public Integer verificarIntegridad() throws SQLException {
        try (Connection conn = conexionDB.connect();
             PreparedStatement ps = conn.prepareStatement("SELECT fn_verificar_bitacora()");
             ResultSet rs = ps.executeQuery()) {
            rs.next();
            return Sql.id(rs, 1);
        }
    }

    private List<RegistroBitacora> buscarVarios(PreparedStatement ps) throws SQLException {
        List<RegistroBitacora> registros = new ArrayList<>();
        try (ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                RegistroBitacora r = new RegistroBitacora();
                r.setId(rs.getInt("id"));
                r.setTramiteId(Sql.id(rs, "tramite_id"));
                r.setUsuarioId(Sql.id(rs, "usuario_id"));
                r.setRol(rs.getString("rol"));
                r.setAccion(rs.getString("accion"));
                r.setEntidad(rs.getString("entidad"));
                r.setEntidadId(rs.getString("entidad_id"));
                r.setDetalle(rs.getString("detalle"));
                r.setFecha(Sql.fechaHora(rs, "fecha"));
                r.setHashActual(rs.getString("hash_actual"));
                registros.add(r);
            }
        }
        return registros;
    }
}
