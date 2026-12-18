package org.example.negocio;

import org.example.dato.CertificadoDigitalDato;
import org.example.dato.UsuarioDato;
import org.example.dato.enums.CargoInstitucional;
import org.example.dato.entity.CertificadoDigital;
import org.example.dato.enums.RolUsuario;
import org.example.dato.entity.Usuario;
import org.example.services.Adjunto;
import org.example.services.Almacen;
import org.example.services.ConexionDB;
import org.example.services.FirmaService;
import org.example.services.Sesion;
import org.example.utils.Html;
import org.example.utils.Parametros;

import javax.naming.InvalidNameException;
import javax.naming.ldap.LdapName;
import javax.naming.ldap.Rdn;
import java.io.IOException;
import java.security.cert.CertificateExpiredException;
import java.security.cert.CertificateNotYetValidException;
import java.security.cert.X509Certificate;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

/*
 * CU5 - RF-14: certificado de firma de la autoridad. Cada autoridad registra el suyo (el Vicerrector/a no transfiere
 * su cuenta ni su firma, Anexo punto 4) adjuntando el .p12; el PIN no se guarda: se pide en cada FIRMARLOTE.
 */
public class CertificadoDigitalNegocio {

    private static final int MAX_SERIE = 80;
    private static final int MAX_EMISOR = 150;
    private static final int MAX_PIN = 100;

    private final CertificadoDigitalDato certificadoDato;
    private final UsuarioDato usuarioDato;
    private final Almacen almacen;
    private final FirmaService firmaService;

    public CertificadoDigitalNegocio() {
        ConexionDB conexion = new ConexionDB();
        this.certificadoDato = new CertificadoDigitalDato(conexion);
        this.usuarioDato = new UsuarioDato(conexion);
        this.almacen = new Almacen();
        this.firmaService = new FirmaService();
    }

    /** Ruta del .p12 en el almacén. La serie es hexadecimal, así que no puede salir de la carpeta. */
    public static String rutaP12(CertificadoDigital certificado) {
        return "certificados/" + certificado.getNumeroSerie() + ".p12";
    }

    // ===================== COMANDOS (respuesta HTML) =====================

    // REGCERTDIGITAL["pin"]  con el archivo .p12 / .pfx adjunto
    public String registrar(LinkedList<String> parametros) throws SQLException {
        Parametros.validarCantidad(parametros, 1, "REGCERTDIGITAL[\"pin\"]  (adjunte su certificado .p12 o .pfx)");
        Usuario usuario = Sesion.usuario();
        validarPuedeFirmar(usuario);
        String pin = Parametros.texto(parametros.getFirst(), "PIN", MAX_PIN);
        Adjunto archivo = certificadoAdjunto();

        X509Certificate x509 = firmaService.abrir(archivo.contenido(), pin).certificado();
        try {
            x509.checkValidity();
        } catch (CertificateExpiredException e) {
            throw new IllegalArgumentException("El certificado venció el " + FirmaService.fecha(x509.getNotAfter()) + ".");
        } catch (CertificateNotYetValidException e) {
            throw new IllegalArgumentException("El certificado recién es válido desde el "
                    + FirmaService.fecha(x509.getNotBefore()) + ".");
        }

        CertificadoDigital certificado = new CertificadoDigital();
        certificado.setUsuarioId(usuario.getId());
        certificado.setNumeroSerie(recortar(x509.getSerialNumber().toString(16).toUpperCase(Locale.ROOT), MAX_SERIE));
        certificado.setEmisor(recortar(emisor(x509), MAX_EMISOR));
        certificado.setFechaEmision(FirmaService.fecha(x509.getNotBefore()));
        certificado.setFechaExpiracion(FirmaService.fecha(x509.getNotAfter()));
        if (certificadoDato.buscarPorSerie(certificado.getNumeroSerie()) != null) {
            throw new IllegalStateException("El certificado con serie " + certificado.getNumeroSerie()
                    + " ya está registrado.");
        }

        String ruta = rutaP12(certificado);
        try {
            almacen.guardar(ruta, archivo.contenido());
        } catch (IOException e) {
            throw new IllegalStateException("No se pudo guardar el certificado en el servidor: " + e.getMessage());
        }
        CertificadoDigital registrado;
        try {
            registrado = certificadoDato.guardar(certificado);
        } catch (SQLException | RuntimeException e) {
            almacen.eliminar(ruta);
            throw e;
        }

        Map<String, Object> campos = new LinkedHashMap<>();
        campos.put("ID", registrado.getId());
        campos.put("Titular", x509.getSubjectX500Principal().getName());
        campos.put("N° de serie", registrado.getNumeroSerie());
        campos.put("Emisor", registrado.getEmisor());
        campos.put("Vigencia", registrado.getFechaEmision() + " a " + registrado.getFechaExpiracion());
        return Html.exito("Certificado digital registrado. El PIN no se guarda: se le pedirá en cada firma "
                + "(FIRMARLOTE).", campos);
    }

    // LISCERTDIGITAL[]  o  LISCERTDIGITAL[usuario_id]  (fuera del Administrador, solo los propios)
    public String listar(LinkedList<String> parametros) throws SQLException {
        Usuario usuario = Sesion.usuario();
        boolean admin = usuario.getRol() == RolUsuario.ADMINISTRADOR;
        if (parametros.isEmpty()) {
            return admin ? tabla("Certificados digitales", certificadoDato.listar())
                    : tabla("Sus certificados digitales", certificadoDato.listarPorUsuario(usuario.getId()));
        }
        Parametros.validarCantidad(parametros, 1, "LISCERTDIGITAL[]  o  LISCERTDIGITAL[usuario_id]");
        Integer usuarioId = Parametros.parsearId(parametros.getFirst());
        if (!admin && !usuarioId.equals(usuario.getId())) {
            throw new IllegalStateException("Solo puede consultar sus propios certificados (su id es " + usuario.getId() + ").");
        }
        return tabla("Certificados digitales del usuario " + usuarioId, certificadoDato.listarPorUsuario(usuarioId));
    }

    // ESTCERTDIGITAL[id, true|false]: el Administrador o el titular del certificado (ej. ante pérdida del PIN)
    public String cambiarEstado(LinkedList<String> parametros) throws SQLException {
        Parametros.validarCantidad(parametros, 2, "ESTCERTDIGITAL[id, true|false]");
        CertificadoDigital certificado = obtener(Parametros.parsearId(parametros.get(0)));
        boolean activo = Parametros.parsearBooleano(parametros.get(1));
        Usuario usuario = Sesion.usuario();
        if (usuario.getRol() != RolUsuario.ADMINISTRADOR && !certificado.getUsuarioId().equals(usuario.getId())) {
            throw new IllegalStateException("Solo el Administrador o el titular pueden cambiar el estado del certificado.");
        }
        if (certificado.isActivo() == activo) {
            throw new IllegalStateException("El certificado " + certificado.getId() + " ya está "
                    + (activo ? "activo" : "inactivo") + ".");
        }
        CertificadoDigital actualizado = certificadoDato.actualizarEstado(certificado.getId(), activo);
        return Html.exito("Certificado " + actualizado.getId() + " " + (activo ? "activado" : "desactivado") + ".")
                + tabla("Certificado", List.of(actualizado));
    }

    // ===================== AYUDAS PARA LA FIRMA =====================

    /** Certificado más reciente del usuario que está activo, vigente hoy y tiene su .p12 en el servidor. */
    public CertificadoDigital certificadoParaFirmar(Integer usuarioId) throws SQLException {
        LocalDate hoy = LocalDate.now();
        return certificadoDato.listarPorUsuario(usuarioId).stream()
                .filter(c -> c.vigenteEn(hoy) && almacen.existe(rutaP12(c)))
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("No tiene un certificado digital activo y vigente con su "
                        + "archivo .p12 en el servidor. Regístrelo con REGCERTDIGITAL[\"pin\"] adjuntando el .p12."));
    }

    // ===================== PRIVADOS =====================

    // Firma el Vicerrector/a o el Decano que puede suplirlo (Art. 46): trg_lote_validar exige la delegación al firmar
    private void validarPuedeFirmar(Usuario usuario) {
        boolean vicerrector = usuario.getRol() == RolUsuario.VICERRECTOR;
        boolean decano = usuario.getCargo() == CargoInstitucional.DECANO;
        if (!vicerrector && !decano) {
            throw new IllegalStateException("Solo el Vicerrector/a o un Decano (posible suplente) registran un "
                    + "certificado de firma.");
        }
    }

    private Adjunto certificadoAdjunto() {
        List<Adjunto> p12 = Sesion.adjuntos().stream().filter(CertificadoDigitalNegocio::esPkcs12).toList();
        if (p12.size() != 1) {
            throw new IllegalArgumentException(p12.isEmpty()
                    ? "Adjunte al correo su certificado de firma (.p12 o .pfx)."
                    : "Adjunte un solo certificado .p12 / .pfx.");
        }
        return p12.getFirst();
    }

    private static boolean esPkcs12(Adjunto adjunto) {
        String nombre = adjunto.nombre() == null ? "" : adjunto.nombre().toLowerCase(Locale.ROOT);
        String tipo = adjunto.tipoContenido() == null ? "" : adjunto.tipoContenido().toLowerCase(Locale.ROOT);
        return nombre.endsWith(".p12") || nombre.endsWith(".pfx") || tipo.startsWith("application/x-pkcs12");
    }

    // CN del emisor (ej. "ADSIB"); si no tiene CN, el nombre completo
    private static String emisor(X509Certificate certificado) {
        String nombre = certificado.getIssuerX500Principal().getName();
        try {
            for (Rdn rdn : new LdapName(nombre).getRdns()) {
                if ("CN".equalsIgnoreCase(rdn.getType())) {
                    return rdn.getValue().toString();
                }
            }
        } catch (InvalidNameException e) {
            // se usa el nombre completo
        }
        return nombre;
    }

    private static String recortar(String texto, int maximo) {
        return texto.length() <= maximo ? texto : texto.substring(0, maximo);
    }

    private CertificadoDigital obtener(Integer id) throws SQLException {
        CertificadoDigital certificado = certificadoDato.buscarPorId(id);
        if (certificado == null) {
            throw new IllegalArgumentException("No existe el certificado digital con id " + id + ".");
        }
        return certificado;
    }

    private String tabla(String titulo, List<CertificadoDigital> certificados) throws SQLException {
        if (certificados.isEmpty()) {
            return Html.exito(titulo + ": no hay certificados registrados.");
        }
        Map<Integer, String> usuarios = usuarioDato.listar().stream()
                .collect(Collectors.toMap(Usuario::getId, u -> u.getNombres() + " " + u.getApellidos()));
        LocalDate hoy = LocalDate.now();
        List<List<Object>> filas = certificados.stream()
                .map(c -> Arrays.<Object>asList(c.getId(), usuarios.get(c.getUsuarioId()), c.getNumeroSerie(),
                        c.getEmisor(), c.getFechaEmision(), c.getFechaExpiracion(), c.isActivo() ? "Sí" : "No",
                        c.vigenteEn(hoy) ? "Sí" : "No", almacen.existe(rutaP12(c)) ? "Sí" : "No"))
                .toList();
        return Html.tabla(titulo, List.of("ID", "Titular", "N° de serie", "Emisor", "Emisión", "Expiración", "Activo",
                "Vigente hoy", "Archivo .p12"), filas);
    }
}
