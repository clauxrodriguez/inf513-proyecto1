package org.example.negocio;

import org.example.dato.CarreraDato;
import org.example.dato.UsuarioDato;
import org.example.dato.enums.CargoInstitucional;
import org.example.dato.entity.Carrera;
import org.example.dato.enums.RolUsuario;
import org.example.dato.entity.Usuario;
import org.example.services.ConexionDB;
import org.example.utils.Html;
import org.example.utils.Parametros;

import java.sql.SQLException;
import java.util.Arrays;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

public class UsuarioNegocio {

    private static final int MAX_NOMBRES = 100;
    private static final int MAX_APELLIDOS = 100;
    private static final int MAX_CI = 20;
    private static final int MAX_REGISTRO = 20;
    private static final int MAX_EMAIL = 150;
    private static final int MAX_TELEFONO = 30;
    private static final int MAX_PASSWORD = 100;
    private static final int MIN_PASSWORD = 6;

    private static final Pattern EMAIL = Pattern.compile("^[\\w.+-]+@[\\w-]+(\\.[\\w-]+)+$");
    private static final String FK_VIOLATION = "23503";

    private final UsuarioDato usuarioDato;
    private final CarreraDato carreraDato;

    public UsuarioNegocio() {
        this(new UsuarioDato(new ConexionDB()), new CarreraDato(new ConexionDB()));
    }

    public UsuarioNegocio(UsuarioDato usuarioDato, CarreraDato carreraDato) {
        this.usuarioDato = usuarioDato;
        this.carreraDato = carreraDato;
    }

    // ===================== COMANDOS (respuesta HTML) =====================

    // LISUSUARIO[] o LISUSUARIO["rol"]
    public String listar(LinkedList<String> parametros) throws SQLException {
        if (parametros.isEmpty()) {
            return tabla("Listado de usuarios", listar());
        }
        Parametros.validarCantidad(parametros, 1, "LISUSUARIO[] o LISUSUARIO[\"rol\"]");
        String rol = parametros.getFirst();
        return tabla("Listado de usuarios con rol " + rol.toUpperCase(), listarPorRol(rol));
    }

    // BUSUSUARIO[id] o BUSUSUARIO["email"]
    public String buscar(LinkedList<String> parametros) throws SQLException {
        Parametros.validarCantidad(parametros, 1, "BUSUSUARIO[id] o BUSUSUARIO[\"email\"]");
        String valor = parametros.getFirst();
        Usuario usuario = valor.contains("@") ? obtenerPorEmail(valor) : obtener(Parametros.parsearId(valor));
        return tabla("Usuario encontrado", List.of(usuario));
    }

    // REGUSUARIO["nombres","apellidos","ci","registro","email","telefono","password","rol",carrera_id,"cargo"]
    public String registrar(LinkedList<String> parametros) throws SQLException {
        Parametros.validarCantidad(parametros, 10, "REGUSUARIO[\"nombres\",\"apellidos\",\"ci\",\"registro\",\"email\","
                + "\"telefono\",\"password\",\"rol\",carrera_id,\"cargo\"]");
        Usuario usuario = registrar(parametros.get(0), parametros.get(1), parametros.get(2), parametros.get(3),
                parametros.get(4), parametros.get(5), parametros.get(6), parametros.get(7),
                Parametros.parsearEnteroOpcional(parametros.get(8), "carrera_id"), parametros.get(9));
        return tabla("Usuario registrado correctamente", List.of(usuario));
    }

    // MODUSUARIO[id,"nombres","apellidos","ci","registro","email","telefono","rol",carrera_id,"cargo"]
    public String modificar(LinkedList<String> parametros) throws SQLException {
        Parametros.validarCantidad(parametros, 10, "MODUSUARIO[id,\"nombres\",\"apellidos\",\"ci\",\"registro\",\"email\","
                + "\"telefono\",\"rol\",carrera_id,\"cargo\"]");
        Integer id = Parametros.parsearId(parametros.get(0));
        Usuario usuario = modificar(id, parametros.get(1), parametros.get(2), parametros.get(3), parametros.get(4),
                parametros.get(5), parametros.get(6), parametros.get(7),
                Parametros.parsearEnteroOpcional(parametros.get(8), "carrera_id"), parametros.get(9));
        return tabla("Usuario modificado correctamente", List.of(usuario));
    }

    // PASSUSUARIO[id,"password_actual","password_nueva"]
    public String cambiarPassword(LinkedList<String> parametros) throws SQLException {
        Parametros.validarCantidad(parametros, 3, "PASSUSUARIO[id,\"password_actual\",\"password_nueva\"]");
        Integer id = Parametros.parsearId(parametros.get(0));
        cambiarPassword(id, parametros.get(1), parametros.get(2));
        return Html.exito("La contraseña del usuario con id " + id + " fue cambiada correctamente.");
    }

    // ESTUSUARIO[id,true|false]
    public String cambiarEstado(LinkedList<String> parametros) throws SQLException {
        Parametros.validarCantidad(parametros, 2, "ESTUSUARIO[id,true|false]");
        Integer id = Parametros.parsearId(parametros.get(0));
        Usuario usuario = cambiarEstado(id, Parametros.parsearBooleano(parametros.get(1)));
        return tabla("Usuario " + (usuario.isActivo() ? "activado" : "desactivado") + " correctamente", List.of(usuario));
    }

    // DELUSUARIO[id]
    public String eliminar(LinkedList<String> parametros) throws SQLException {
        Parametros.validarCantidad(parametros, 1, "DELUSUARIO[id]");
        Integer id = Parametros.parsearId(parametros.getFirst());
        eliminar(id);
        return Html.exito("El usuario con id " + id + " fue eliminado correctamente.");
    }

    // La contraseña nunca se incluye en la respuesta
    private String tabla(String titulo, List<Usuario> usuarios) throws SQLException {
        if (usuarios.isEmpty()) {
            return Html.exito("No hay usuarios registrados.");
        }
        Map<Integer, String> carreras = carreraDato.listar().stream()
                .collect(Collectors.toMap(Carrera::getId, Carrera::getCodigo));
        List<List<Object>> filas = usuarios.stream()
                .map(u -> Arrays.<Object>asList(
                        u.getId(),
                        u.getNombres(),
                        u.getApellidos(),
                        u.getCi(),
                        u.getRegistro(),
                        u.getEmail(),
                        u.getTelefono(),
                        u.getRol(),
                        u.getCarreraId() == null ? null : carreras.get(u.getCarreraId()),
                        u.getCargo(), u.isActivo() ? "Activo" : "Inactivo"))
                .toList();
        return Html.tabla(titulo, List.of("ID", "Nombres", "Apellidos", "CI", "Registro", "Email", "Teléfono",
                "Rol", "Carrera", "Cargo", "Estado"), filas);
    }

    // ===================== OPERACIONES =====================

    public Usuario registrar(String nombres, String apellidos, String ci, String registro, String email,
                             String telefono, String password, String rol, Integer carreraId, String cargo)
            throws SQLException {
        Usuario usuario = construir(nombres, apellidos, ci, registro, email, telefono, rol, carreraId, cargo);
        usuario.setPassword(validarPassword(password));
        usuario.setActivo(true);

        validarUnicos(usuario, null);
        validarCarrera(usuario.getCarreraId());
        validarVicerrectorUnico(usuario.getRol(), null);
        return usuarioDato.guardar(usuario);
    }

    public Usuario modificar(Integer id, String nombres, String apellidos, String ci, String registro, String email,
                             String telefono, String rol, Integer carreraId, String cargo) throws SQLException {
        Usuario actual = obtener(id);
        Usuario usuario = construir(nombres, apellidos, ci, registro, email, telefono, rol, carreraId, cargo);
        usuario.setId(id);
        usuario.setPassword(actual.getPassword());
        usuario.setActivo(actual.isActivo());

        validarUnicos(usuario, id);
        validarCarrera(usuario.getCarreraId());
        if (usuario.isActivo()) {
            validarVicerrectorUnico(usuario.getRol(), id);
        }
        usuarioDato.actualizar(usuario);
        return usuario;
    }

    public void cambiarPassword(Integer id, String actual, String nueva) throws SQLException {
        Usuario usuario = obtener(id);
        if (!usuario.getPassword().equals(actual)) {
            throw new IllegalArgumentException("La contraseña actual no es correcta.");
        }
        usuarioDato.actualizarPassword(id, validarPassword(nueva));
    }

    public Usuario cambiarEstado(Integer id, boolean activo) throws SQLException {
        Usuario usuario = obtener(id);
        if (usuario.isActivo() == activo) {
            throw new IllegalStateException("El usuario ya se encuentra " + (activo ? "activo" : "inactivo") + ".");
        }
        if (activo) {
            validarVicerrectorUnico(usuario.getRol(), id);
        }
        usuarioDato.actualizarEstado(id, activo);
        usuario.setActivo(activo);
        return usuario;
    }

    public void eliminar(Integer id) throws SQLException {
        obtener(id);
        try {
            usuarioDato.eliminar(id);
        } catch (SQLException e) {
            if (FK_VIOLATION.equals(e.getSQLState())) {
                throw new IllegalStateException("No se puede eliminar el usuario: tiene trámites, firmas u otros "
                        + "registros asociados. Desactívelo en su lugar.");
            }
            throw e;
        }
    }

    public Usuario obtener(Integer id) throws SQLException {
        if (id == null || id <= 0) {
            throw new IllegalArgumentException("El id del usuario debe ser un número positivo.");
        }
        Usuario usuario = usuarioDato.buscarPorId(id);
        if (usuario == null) {
            throw new IllegalArgumentException("No existe un usuario con id " + id + ".");
        }
        return usuario;
    }

    public Usuario obtenerPorEmail(String email) throws SQLException {
        String emailLimpio = requerido(email, "email", MAX_EMAIL).toLowerCase();
        Usuario usuario = usuarioDato.buscarPorEmail(emailLimpio);
        if (usuario == null) {
            throw new IllegalArgumentException("No existe un usuario con el email '" + emailLimpio + "'.");
        }
        return usuario;
    }

    public Usuario obtenerPorCi(String ci) throws SQLException {
        String ciLimpio = requerido(ci, "CI", MAX_CI);
        Usuario usuario = usuarioDato.buscarPorCi(ciLimpio);
        if (usuario == null) {
            throw new IllegalArgumentException("No existe un usuario con CI '" + ciLimpio + "'.");
        }
        return usuario;
    }

    public List<Usuario> listar() throws SQLException {
        return usuarioDato.listar();
    }

    public List<Usuario> listarPorRol(String rol) throws SQLException {
        return usuarioDato.listarPorRol(parsearRol(rol));
    }

    // ===================== VALIDACIONES =====================

    private Usuario construir(String nombres, String apellidos, String ci, String registro, String email,
                              String telefono, String rol, Integer carreraId, String cargo) {
        Usuario usuario = new Usuario();
        usuario.setNombres(requerido(nombres, "nombres", MAX_NOMBRES));
        usuario.setApellidos(requerido(apellidos, "apellidos", MAX_APELLIDOS));
        usuario.setCi(requerido(ci, "CI", MAX_CI));
        usuario.setEmail(validarEmail(email));
        usuario.setTelefono(opcional(telefono, "teléfono", MAX_TELEFONO));
        usuario.setRol(parsearRol(rol));
        usuario.setCargo(parsearCargo(cargo));
        usuario.setRegistro(opcional(registro, "registro", MAX_REGISTRO));
        usuario.setCarreraId(carreraId);

        if (usuario.getRol() == RolUsuario.ESTUDIANTE) {
            if (usuario.getRegistro() == null) {
                throw new IllegalArgumentException("El registro universitario es obligatorio para un estudiante.");
            }
            if (usuario.getCarreraId() == null) {
                throw new IllegalArgumentException("La carrera es obligatoria para un estudiante.");
            }
            if (usuario.getCargo() != null) {
                throw new IllegalArgumentException("Un estudiante no puede tener cargo institucional.");
            }
        } else if (usuario.getRegistro() != null) {
            throw new IllegalArgumentException("Solo los estudiantes tienen registro universitario.");
        }

        boolean esVicerrector = usuario.getRol() == RolUsuario.VICERRECTOR;
        if (esVicerrector != (usuario.getCargo() == CargoInstitucional.VICERRECTOR)) {
            throw new IllegalArgumentException("El rol VICERRECTOR y el cargo VICERRECTOR deben ir juntos.");
        }
        // Art. 46: solo un Decano puede suplir al Vicerrector/a
        if (usuario.getRol() == RolUsuario.SUPLENTE && usuario.getCargo() != CargoInstitucional.DECANO) {
            throw new IllegalArgumentException("El rol SUPLENTE exige el cargo DECANO.");
        }
        if (usuario.getCargo() != null && usuario.getCargo().requiereCarrera() && usuario.getCarreraId() == null) {
            throw new IllegalArgumentException("El cargo " + usuario.getCargo()
                    + " requiere carrera_id para identificar su facultad.");
        }
        return usuario;
    }

    private void validarUnicos(Usuario usuario, Integer idActual) throws SQLException {
        if (esDeOtro(usuarioDato.buscarPorCi(usuario.getCi()), idActual)) {
            throw new IllegalArgumentException("Ya existe un usuario con CI '" + usuario.getCi() + "'.");
        }
        if (esDeOtro(usuarioDato.buscarPorEmail(usuario.getEmail()), idActual)) {
            throw new IllegalArgumentException("Ya existe un usuario con el email '" + usuario.getEmail() + "'.");
        }
        if (usuario.getRegistro() != null && esDeOtro(usuarioDato.buscarPorRegistro(usuario.getRegistro()), idActual)) {
            throw new IllegalArgumentException("Ya existe un usuario con el registro '" + usuario.getRegistro() + "'.");
        }
    }

    private boolean esDeOtro(Usuario encontrado, Integer idActual) {
        return encontrado != null && !encontrado.getId().equals(idActual);
    }

    private void validarCarrera(Integer carreraId) throws SQLException {
        if (carreraId != null && carreraDato.buscarPorId(carreraId) == null) {
            throw new IllegalArgumentException("No existe una carrera con id " + carreraId + ".");
        }
    }

    // Solo puede haber un Vicerrector activo (fn_autoridad_vigente toma uno solo)
    private void validarVicerrectorUnico(RolUsuario rol, Integer idActual) throws SQLException {
        if (rol != RolUsuario.VICERRECTOR) {
            return;
        }
        boolean otroActivo = usuarioDato.listarPorRol(RolUsuario.VICERRECTOR).stream()
                .anyMatch(u -> u.isActivo() && !u.getId().equals(idActual));
        if (otroActivo) {
            throw new IllegalStateException("Ya existe un Vicerrector activo. Desactívelo antes de asignar otro.");
        }
    }

    private RolUsuario parsearRol(String rol) {
        String valor = requerido(rol, "rol", 20).toUpperCase();
        try {
            return RolUsuario.valueOf(valor);
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Rol inválido: '" + rol + "'. Valores permitidos: "
                    + Arrays.toString(RolUsuario.values()));
        }
    }

    private CargoInstitucional parsearCargo(String cargo) {
        if (cargo == null || cargo.trim().isEmpty()) {
            return null;
        }
        try {
            return CargoInstitucional.valueOf(cargo.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Cargo inválido: '" + cargo + "'. Valores permitidos: "
                    + Arrays.toString(CargoInstitucional.values()));
        }
    }

    private String validarEmail(String email) {
        String limpio = requerido(email, "email", MAX_EMAIL).toLowerCase();
        if (!EMAIL.matcher(limpio).matches()) {
            throw new IllegalArgumentException("El email '" + limpio + "' no tiene un formato válido.");
        }
        return limpio;
    }

    private String validarPassword(String password) {
        if (password == null || password.length() < MIN_PASSWORD) {
            throw new IllegalArgumentException("La contraseña debe tener al menos " + MIN_PASSWORD + " caracteres.");
        }
        if (password.length() > MAX_PASSWORD) {
            throw new IllegalArgumentException("La contraseña no puede superar " + MAX_PASSWORD + " caracteres.");
        }
        return password;
    }

    private String requerido(String valor, String campo, int maxLongitud) {
        if (valor == null || valor.trim().isEmpty()) {
            throw new IllegalArgumentException("El campo " + campo + " es obligatorio.");
        }
        return opcional(valor, campo, maxLongitud);
    }

    private String opcional(String valor, String campo, int maxLongitud) {
        if (valor == null || valor.trim().isEmpty()) {
            return null;
        }
        String limpio = valor.trim();
        if (limpio.length() > maxLongitud) {
            throw new IllegalArgumentException("El campo " + campo + " no puede superar " + maxLongitud + " caracteres.");
        }
        return limpio;
    }
}
