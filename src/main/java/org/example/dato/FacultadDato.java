package org.example.dato;

import org.example.dato.entity.Facultad;
import org.example.services.ConexionDB;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Types;
import java.util.ArrayList;
import java.util.List;

public class FacultadDato {

    private static final String COLUMNAS = "id, codigo, nombre, orden_prelacion, anio_creacion";

    private final ConexionDB conexionDB;

    public FacultadDato(ConexionDB conexionDB) {
        this.conexionDB = conexionDB;
    }

    public Facultad guardar(Facultad facultad) throws SQLException {
        String sql = "INSERT INTO facultad (codigo, nombre, orden_prelacion, anio_creacion) VALUES (?, ?, ?, ?)";
        try (Connection conn = conexionDB.connect();
             PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            asignar(ps, facultad);
            ps.executeUpdate();

            try (ResultSet rs = ps.getGeneratedKeys()) {
                if (rs.next()) {
                    facultad.setId(rs.getInt(1));
                }
            }
            return facultad;
        }
    }

    public void actualizar(Facultad facultad) throws SQLException {
        String sql = "UPDATE facultad SET codigo = ?, nombre = ?, orden_prelacion = ?, anio_creacion = ? WHERE id = ?";
        try (Connection conn = conexionDB.connect();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            asignar(ps, facultad);
            ps.setInt(5, facultad.getId());
            ps.executeUpdate();
        }
    }

    public void eliminar(Integer id) throws SQLException {
        String sql = "DELETE FROM facultad WHERE id = ?";
        try (Connection conn = conexionDB.connect();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, id);
            ps.executeUpdate();
        }
    }

    public Facultad buscarPorId(Integer id) throws SQLException {
        String sql = "SELECT " + COLUMNAS + " FROM facultad WHERE id = ?";
        try (Connection conn = conexionDB.connect();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, id);
            return buscarUno(ps);
        }
    }

    public Facultad buscarPorCodigo(String codigo) throws SQLException {
        String sql = "SELECT " + COLUMNAS + " FROM facultad WHERE codigo = ?";
        try (Connection conn = conexionDB.connect();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, codigo);
            return buscarUno(ps);
        }
    }

    public Facultad buscarPorNombre(String nombre) throws SQLException {
        String sql = "SELECT " + COLUMNAS + " FROM facultad WHERE lower(nombre) = lower(?)";
        try (Connection conn = conexionDB.connect();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, nombre);
            return buscarUno(ps);
        }
    }

    public Facultad buscarPorOrden(int ordenPrelacion) throws SQLException {
        String sql = "SELECT " + COLUMNAS + " FROM facultad WHERE orden_prelacion = ?";
        try (Connection conn = conexionDB.connect();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, ordenPrelacion);
            return buscarUno(ps);
        }
    }

    // Ordenadas por prelacion: la primera es la que suple al Vicerrector
    public List<Facultad> listar() throws SQLException {
        String sql = "SELECT " + COLUMNAS + " FROM facultad ORDER BY orden_prelacion";
        List<Facultad> facultades = new ArrayList<>();
        try (Connection conn = conexionDB.connect();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                facultades.add(mapear(rs));
            }
        }
        return facultades;
    }

    public boolean tieneCarreras(Integer id) throws SQLException {
        String sql = "SELECT EXISTS (SELECT 1 FROM carrera WHERE facultad_id = ?)";
        try (Connection conn = conexionDB.connect();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() && rs.getBoolean(1);
            }
        }
    }

    private void asignar(PreparedStatement ps, Facultad facultad) throws SQLException {
        ps.setString(1, facultad.getCodigo());
        ps.setString(2, facultad.getNombre());
        ps.setInt(3, facultad.getOrdenPrelacion());
        if (facultad.getAnioCreacion() == null) {
            ps.setNull(4, Types.INTEGER);
        } else {
            ps.setInt(4, facultad.getAnioCreacion());
        }
    }

    private Facultad buscarUno(PreparedStatement ps) throws SQLException {
        try (ResultSet rs = ps.executeQuery()) {
            return rs.next() ? mapear(rs) : null;
        }
    }

    private Facultad mapear(ResultSet rs) throws SQLException {
        Facultad facultad = new Facultad();
        facultad.setId(rs.getInt("id"));
        facultad.setCodigo(rs.getString("codigo"));
        facultad.setNombre(rs.getString("nombre"));
        facultad.setOrdenPrelacion(rs.getInt("orden_prelacion"));
        facultad.setAnioCreacion((Integer) rs.getObject("anio_creacion"));
        return facultad;
    }
}
