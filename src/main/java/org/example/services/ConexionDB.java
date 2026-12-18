package org.example.services;

import java.io.InputStream;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.util.Properties;

public class ConexionDB {

    private final String URL;
    private final String USER;
    private final String PASSWORD;

    public ConexionDB() {
        Properties props = new Properties();

        try (InputStream input = getClass().getClassLoader().getResourceAsStream("config.properties")) {
            if (input == null) {
                throw new RuntimeException("No se encontro config.properties en classpath");
            }
            props.load(input);
            this.URL = props.getProperty("db.url");
            this.USER = props.getProperty("db.user");
            this.PASSWORD = props.getProperty("db.password");
        } catch (Exception e) {
            throw new RuntimeException("Error al cargar config.properties: " + e.getMessage());

        }
    }

    /**
     * Abre una conexión nueva y publica en ella el usuario de la sesión.
     * Si la base no está disponible lanza SQLException: Route responde "error en la base de datos"
     * en lugar de dejar el correo sin respuesta. El driver de PostgreSQL se registra solo (JDBC 4).
     */
    public Connection connect() throws SQLException {
        Connection conexion = DriverManager.getConnection(this.URL, this.USER, this.PASSWORD);
        try {
            publicarUsuario(conexion);
        } catch (SQLException e) {
            conexion.close();
            throw e;
        }
        return conexion;
    }

    /*
     * fn_usuario_actual() lee app.usuario_id: así la bitácora, registrado_por y responsable_id registran
     * a quien envió el comando. Se fija a nivel de sesión (false) y no de transacción (true) porque las
     * conexiones trabajan en autocommit: con true el valor se perdería al terminar el propio SELECT.
     * Cada conexión se abre para una operación y se cierra (no hay pool), así que no se filtra a otro usuario.
     */
    private void publicarUsuario(Connection conn) throws SQLException {
        Integer usuarioId = Sesion.usuarioId();
        if (usuarioId == null) {
            return;
        }
        try (PreparedStatement ps = conn.prepareStatement("SELECT set_config('app.usuario_id', ?, false)")) {
            ps.setString(1, usuarioId.toString());
            ps.execute();
        }
    }
}
