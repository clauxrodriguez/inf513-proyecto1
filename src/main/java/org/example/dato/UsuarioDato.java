package org.example.dato;

import org.example.dato.enums.CargoInstitucional;
import org.example.dato.enums.RolUsuario;
import org.example.dato.entity.Usuario;
import org.example.services.ConexionDB;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Types;
import java.util.ArrayList;
import java.util.List;

public class UsuarioDato {

    private static final String COLUMNAS =
            "id, nombres, apellidos, ci, registro, email, telefono, password, rol, carrera_id, cargo, activo";

    private final ConexionDB conexionDB;

    public UsuarioDato(ConexionDB conexionDB) {
        this.conexionDB = conexionDB;
    }

    public Usuario guardar(Usuario usuario) throws SQLException {
        String sql = "INSERT INTO usuario (nombres, apellidos, ci, registro, email, telefono, password, rol, carrera_id, cargo, activo) "
                + "VALUES (?, ?, ?, ?, ?, ?, ?, ?::rol_usuario, ?, ?::cargo_institucional, ?)";
        try (Connection conn = conexionDB.connect();
             PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, usuario.getNombres());
            ps.setString(2, usuario.getApellidos());
            ps.setString(3, usuario.getCi());
            ps.setString(4, usuario.getRegistro());
            ps.setString(5, usuario.getEmail());
            ps.setString(6, usuario.getTelefono());
            ps.setString(7, usuario.getPassword());
            ps.setString(8, usuario.getRol().name());
            setEnteroNulable(ps, 9, usuario.getCarreraId());
            setCargo(ps, 10, usuario.getCargo());
            ps.setBoolean(11, usuario.isActivo());
            ps.executeUpdate();

            try (ResultSet rs = ps.getGeneratedKeys()) {
                if (rs.next()) {
                    usuario.setId(rs.getInt(1));
                }
            }
            return usuario;
        }
    }

    // No modifica password ni estado: tienen sus propios métodos
    public void actualizar(Usuario usuario) throws SQLException {
        String sql = "UPDATE usuario SET nombres = ?, apellidos = ?, ci = ?, registro = ?, email = ?, telefono = ?, "
                + "rol = ?::rol_usuario, carrera_id = ?, cargo = ?::cargo_institucional WHERE id = ?";
        try (Connection conn = conexionDB.connect();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, usuario.getNombres());
            ps.setString(2, usuario.getApellidos());
            ps.setString(3, usuario.getCi());
            ps.setString(4, usuario.getRegistro());
            ps.setString(5, usuario.getEmail());
            ps.setString(6, usuario.getTelefono());
            ps.setString(7, usuario.getRol().name());
            setEnteroNulable(ps, 8, usuario.getCarreraId());
            setCargo(ps, 9, usuario.getCargo());
            ps.setInt(10, usuario.getId());
            ps.executeUpdate();
        }
    }

    public void actualizarPassword(Integer id, String password) throws SQLException {
        String sql = "UPDATE usuario SET password = ? WHERE id = ?";
        try (Connection conn = conexionDB.connect();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, password);
            ps.setInt(2, id);
            ps.executeUpdate();
        }
    }

    public void actualizarEstado(Integer id, boolean activo) throws SQLException {
        String sql = "UPDATE usuario SET activo = ? WHERE id = ?";
        try (Connection conn = conexionDB.connect();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setBoolean(1, activo);
            ps.setInt(2, id);
            ps.executeUpdate();
        }
    }

    public void eliminar(Integer id) throws SQLException {
        String sql = "DELETE FROM usuario WHERE id = ?";
        try (Connection conn = conexionDB.connect();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, id);
            ps.executeUpdate();
        }
    }

    public Usuario buscarPorId(Integer id) throws SQLException {
        String sql = "SELECT " + COLUMNAS + " FROM usuario WHERE id = ?";
        try (Connection conn = conexionDB.connect();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, id);
            return buscarUno(ps);
        }
    }

    public Usuario buscarPorCi(String ci) throws SQLException {
        return buscarPorCampo("ci", ci);
    }

    public Usuario buscarPorEmail(String email) throws SQLException {
        String sql = "SELECT " + COLUMNAS + " FROM usuario WHERE lower(email) = lower(?)";
        try (Connection conn = conexionDB.connect();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, email);
            return buscarUno(ps);
        }
    }

    public Usuario buscarPorRegistro(String registro) throws SQLException {
        return buscarPorCampo("registro", registro);
    }

    public List<Usuario> listar() throws SQLException {
        String sql = "SELECT " + COLUMNAS + " FROM usuario ORDER BY id";
        try (Connection conn = conexionDB.connect();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            return buscarVarios(ps);
        }
    }

    public List<Usuario> listarPorRol(RolUsuario rol) throws SQLException {
        String sql = "SELECT " + COLUMNAS + " FROM usuario WHERE rol = ?::rol_usuario ORDER BY id";
        try (Connection conn = conexionDB.connect();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, rol.name());
            return buscarVarios(ps);
        }
    }

    public int contarActivosPorRol(RolUsuario rol) throws SQLException {
        String sql = "SELECT COUNT(*) FROM usuario WHERE rol = ?::rol_usuario AND activo";
        try (Connection conn = conexionDB.connect();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, rol.name());
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getInt(1) : 0;
            }
        }
    }

    // Decano activo de la facultad con mejor orden de prelación (Estatuto Orgánico)
    public Integer buscarIdSuplenteEstatutario() throws SQLException {
        String sql = "SELECT fn_suplente_estatutario()";
        try (Connection conn = conexionDB.connect();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            return rs.next() ? rs.getObject(1, Integer.class) : null;
        }
    }

    // El nombre de la columna es fijo (no viene del usuario), solo el valor se parametriza
    private Usuario buscarPorCampo(String columna, String valor) throws SQLException {
        String sql = "SELECT " + COLUMNAS + " FROM usuario WHERE " + columna + " = ?";
        try (Connection conn = conexionDB.connect();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, valor);
            return buscarUno(ps);
        }
    }

    private Usuario buscarUno(PreparedStatement ps) throws SQLException {
        try (ResultSet rs = ps.executeQuery()) {
            return rs.next() ? mapear(rs) : null;
        }
    }

    private List<Usuario> buscarVarios(PreparedStatement ps) throws SQLException {
        List<Usuario> usuarios = new ArrayList<>();
        try (ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                usuarios.add(mapear(rs));
            }
        }
        return usuarios;
    }

    private void setEnteroNulable(PreparedStatement ps, int indice, Integer valor) throws SQLException {
        if (valor == null) {
            ps.setNull(indice, Types.INTEGER);
        } else {
            ps.setInt(indice, valor);
        }
    }

    private void setCargo(PreparedStatement ps, int indice, CargoInstitucional cargo) throws SQLException {
        ps.setString(indice, cargo == null ? null : cargo.name());
    }

    private Usuario mapear(ResultSet rs) throws SQLException {
        Usuario usuario = new Usuario();
        usuario.setId(rs.getInt("id"));
        usuario.setNombres(rs.getString("nombres"));
        usuario.setApellidos(rs.getString("apellidos"));
        usuario.setCi(rs.getString("ci"));
        usuario.setRegistro(rs.getString("registro"));
        usuario.setEmail(rs.getString("email"));
        usuario.setTelefono(rs.getString("telefono"));
        usuario.setPassword(rs.getString("password"));
        usuario.setRol(RolUsuario.valueOf(rs.getString("rol")));
        usuario.setCarreraId((Integer) rs.getObject("carrera_id"));
        String cargo = rs.getString("cargo");
        usuario.setCargo(cargo == null ? null : CargoInstitucional.valueOf(cargo));
        usuario.setActivo(rs.getBoolean("activo"));
        return usuario;
    }
}
