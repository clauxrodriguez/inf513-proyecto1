package org.example.dato;

import org.example.dato.entity.Carrera;
import org.example.services.ConexionDB;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

public class CarreraDato {

    private final ConexionDB conexionDB;

    public CarreraDato(ConexionDB conexionDB) {
        this.conexionDB = conexionDB;
    }

    public Carrera guardar(Carrera carrera) throws SQLException {
        String sql = "INSERT INTO carrera (codigo, nombre, facultad_id) VALUES (?, ?, ?)";
        try (Connection conn = conexionDB.connect();
             PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, carrera.getCodigo());
            ps.setString(2, carrera.getNombre());
            ps.setInt(3, carrera.getFacultadId());
            ps.executeUpdate();

            try (ResultSet rs = ps.getGeneratedKeys()) {
                if (rs.next()) {
                    carrera.setId(rs.getInt(1));
                }
            }
            return carrera;
        }
    }

    public void actualizar(Carrera carrera) throws SQLException {
        String sql = "UPDATE carrera SET codigo = ?, nombre = ?, facultad_id = ? WHERE id = ?";
        try (Connection conn = conexionDB.connect();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, carrera.getCodigo());
            ps.setString(2, carrera.getNombre());
            ps.setInt(3, carrera.getFacultadId());
            ps.setInt(4, carrera.getId());
            ps.executeUpdate();
        }
    }

    public void eliminar(Integer id) throws SQLException {
        String sql = "DELETE FROM carrera WHERE id = ?";
        try (Connection conn = conexionDB.connect();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, id);
            ps.executeUpdate();
        }
    }

    public Carrera buscarPorId(Integer id) throws SQLException {
        String sql = "SELECT id, codigo, nombre, facultad_id FROM carrera WHERE id = ?";
        try (Connection conn = conexionDB.connect();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? mapear(rs) : null;
            }
        }
    }

    public Carrera buscarPorCodigo(String codigo) throws SQLException {
        String sql = "SELECT id, codigo, nombre, facultad_id FROM carrera WHERE codigo = ?";
        try (Connection conn = conexionDB.connect();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, codigo);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? mapear(rs) : null;
            }
        }
    }

    public List<Carrera> listar() throws SQLException {
        String sql = "SELECT id, codigo, nombre, facultad_id FROM carrera ORDER BY id";
        List<Carrera> carreras = new ArrayList<>();
        try (Connection conn = conexionDB.connect();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                carreras.add(mapear(rs));
            }
        }
        return carreras;
    }

    public boolean tieneReferencias(Integer id) throws SQLException {
        String sql = "SELECT EXISTS (SELECT 1 FROM usuario WHERE carrera_id = ?) "
                + "OR EXISTS (SELECT 1 FROM tramite WHERE carrera_id = ?)";
        try (Connection conn = conexionDB.connect();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, id);
            ps.setInt(2, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() && rs.getBoolean(1);
            }
        }
    }

    private Carrera mapear(ResultSet rs) throws SQLException {
        Carrera carrera = new Carrera();
        carrera.setId(rs.getInt("id"));
        carrera.setCodigo(rs.getString("codigo"));
        carrera.setNombre(rs.getString("nombre"));
        carrera.setFacultadId(rs.getInt("facultad_id"));
        return carrera;
    }
}
