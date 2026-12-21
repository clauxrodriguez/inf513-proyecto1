package org.example.presentation;

import org.example.dato.enums.RolUsuario;
import org.example.dato.entity.Usuario;

import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedList;
import java.util.Map;
import java.util.Set;

import static org.example.dato.enums.RolUsuario.ADMINISTRADOR;
import static org.example.dato.enums.RolUsuario.RECEPCION;
import static org.example.dato.enums.RolUsuario.RECTORADO;
import static org.example.dato.enums.RolUsuario.SUPLENTE;
import static org.example.dato.enums.RolUsuario.VICERRECTOR;

/**
 * RF-01: que roles pueden ejecutar cada comando.
 * Un comando que no figura aqui no se ejecuta para nadie (Route responde "no reconocido" si tampoco existe).
 */
public final class Permisos {

    // Comandos que no exigen estar registrado
    // RF-15 / RF-16: verificacion de certificados y seguimiento del estudiante son publicos
    private static final Set<String> PUBLICOS = Set.of("HELP", "VERIFICARCERT", "SEGUIMIENTO");

    private static final Set<RolUsuario> TODOS = EnumSet.allOf(RolUsuario.class);
    private static final Set<RolUsuario> SOLO_ADMIN = EnumSet.of(ADMINISTRADOR);
    // Personal del area: consulta los catalogos y datos de gestion
    private static final Set<RolUsuario> PERSONAL = EnumSet.of(ADMINISTRADOR, VICERRECTOR, RECTORADO, RECEPCION);
    // Mantenimiento de los catalogos del area de Legalizaciones
    private static final Set<RolUsuario> CATALOGO = EnumSet.of(ADMINISTRADOR, RECEPCION);
    // ESTTRAMITE y observaciones: tambien la autoridad vigente, que puede ser el Decano suplente (rol SUPLENTE);
    // el negocio verifica que sea la autoridad vigente y que el tramite este en la bandeja de despacho
    private static final Set<RolUsuario> FLUJO = EnumSet.of(RECEPCION, VICERRECTOR, RECTORADO, SUPLENTE);
    // Recepcion y procesamiento de tramites (Flujos A y B)
    private static final Set<RolUsuario> OPERADOR = EnumSet.of(RECEPCION);
    // CU5: bandeja y legajos para el personal y la autoridad vigente (un Decano suplente tiene rol SUPLENTE;
    // el negocio comprueba que sea la autoridad vigente)
    private static final Set<RolUsuario> DESPACHO = EnumSet.of(ADMINISTRADOR, VICERRECTOR, RECTORADO, RECEPCION,
            SUPLENTE);
    // Firman el Vicerrector/a o el Decano suplente; el negocio y trg_lote_validar verifican la delegacion
    private static final Set<RolUsuario> FIRMANTES = EnumSet.of(VICERRECTOR, SUPLENTE);

    private static final Map<String, Set<RolUsuario>> ROLES = new HashMap<>();

    static {
        // CU1 - Usuarios (PASSUSUARIO: cada uno la suya, ver validar)
        permitir(PERSONAL, "LISUSUARIO", "BUSUSUARIO");
        permitir(SOLO_ADMIN, "REGUSUARIO", "MODUSUARIO", "ESTUSUARIO", "DELUSUARIO");
        permitir(TODOS, "PASSUSUARIO");

        // CU1 - Facultades y carreras
        permitir(PERSONAL, "LISFACULTAD", "BUSFACULTAD", "LISCARRERA", "BUSCARRERA");
        permitir(SOLO_ADMIN, "REGFACULTAD", "MODFACULTAD", "DELFACULTAD", "REGCARRERA", "MODCARRERA", "DELCARRERA");

        // CU2 - Delegacion: la registra el Administrador con la Resolucion Rectoral o del ICU (Anexo, punto 4)
        permitir(PERSONAL, "LISDELEGACION", "BUSDELEGACION", "AUTVIGENTE");
        permitir(SOLO_ADMIN, "REGDELEGACION", "MODDELEGACION", "REVDELEGACION", "FINDELEGACION");

        // CU3 / CU4 - Catalogos
        permitir(PERSONAL, "LISUNIDADORIGEN", "BUSUNIDADORIGEN", "LISCATDOCUMENTO", "BUSCATDOCUMENTO",
                "LISFIRMAPREC", "LISREQUISITO", "BUSREQUISITO", "LISFLUJOPASO", "BUSFLUJOPASO");
        permitir(CATALOGO, "REGUNIDADORIGEN", "REGCATDOCUMENTO", "MODCATDOCUMENTO", "ESTCATDOCUMENTO",
                "DELCATDOCUMENTO", "REGFIRMAPREC", "MODFIRMAPREC", "DELFIRMAPREC", "REGREQUISITO", "MODREQUISITO",
                "DELREQUISITO", "REGFLUJOPASO", "MODFLUJOPASO", "DELFLUJOPASO");

        // CU3 - Tramites, documentos, requisitos, descuento y expediente
        permitir(PERSONAL, "LISTRAMITE", "BUSTRAMITE", "LISDOCTRAMITE", "LISREQTRAMITE", "LISEXPEDIENTE");
        permitir(OPERADOR, "REGTRAMITE", "MODTRAMITE", "REGDOCTRAMITE", "MODDOCTRAMITE", "PDFDOCTRAMITE",
                "VALDOCTRAMITE", "FIRDOCTRAMITE", "DELDOCTRAMITE", "VERREQTRAMITE", "REGDESCUENTO", "MODDESCUENTO",
                "REPDESCUENTO", "ENTDESCUENTO", "COMPEXPEDIENTE");

        // CU4 - Estados, observaciones, guia procesal y bitacora
        permitir(FLUJO, "ESTTRAMITE", "REGOBSERVACION", "ANUOBSERVACION");
        permitir(OPERADOR, "SUBOBSERVACION");
        permitir(PERSONAL, "LISOBSERVACION", "FLUJOTRAMITE", "BITACORA");
        permitir(TODOS, "GUIAPROCESAL");
        permitir(EnumSet.of(ADMINISTRADOR, VICERRECTOR), "VERBITACORA");

        // CU5 - Despacho, previsualizacion y firma digital
        permitir(DESPACHO, "BANDEJA", "VERLEGAJO");
        permitir(FIRMANTES, "FIRMARLOTE", "REGCERTDIGITAL");
        permitir(PERSONAL, "LISFIRMA", "LISLOTE");
        // Fuera del Administrador, cada firmante consulta y desactiva solo los suyos (ver CertificadoDigitalNegocio)
        permitir(EnumSet.of(ADMINISTRADOR, VICERRECTOR, SUPLENTE), "LISCERTDIGITAL", "ESTCERTDIGITAL");

        // CU6 - Certificado oficial: el estudiante descarga solo los suyos (ver CertificadoOficialNegocio)
        permitir(EnumSet.of(ADMINISTRADOR, VICERRECTOR, RECTORADO, RECEPCION, RolUsuario.ESTUDIANTE), "VERCERT");
        permitir(PERSONAL, "LISCERT");
        // Anulacion definitiva: la autoridad titular o el Administrador
        permitir(EnumSet.of(ADMINISTRADOR, VICERRECTOR), "ANULCERT");

        // CU7 - SLA: consulta el personal; atiende las alertas Recepcion; el plazo lo fija el Administrador.
        // Notificaciones: cada usuario las suyas
        permitir(PERSONAL, "SEMAFORO", "TIEMPOSTRAMITE", "LISALERTA", "LISSLA");
        permitir(EnumSet.of(ADMINISTRADOR, RECEPCION), "ATENDERALERTA", "GENALERTAS");
        permitir(SOLO_ADMIN, "MODSLA");
        permitir(TODOS, "LISNOTIFICACION", "LEERNOTIFICACION");

        // CU8 - Reportes e indicadores de gestion: personal del area
        permitir(PERSONAL, "REPTRAMITES", "REPCARRERA", "REPTIEMPOS", "REPVALORADOS", "REPDESCUENTOS",
                "REPOBSERVACIONES", "INDICADORES");
    }

    private Permisos() {
    }

    private static void permitir(Set<RolUsuario> roles, String... comandos) {
        for (String comando : comandos) {
            ROLES.put(comando, roles);
        }
    }

    public static boolean esPublico(String comando) {
        return PUBLICOS.contains(comando);
    }

    /** Roles que pueden ejecutar el comando (vacio si es publico o no existe). */
    public static Set<RolUsuario> roles(String comando) {
        Set<RolUsuario> roles = ROLES.get(comando);
        return roles == null ? Set.of() : java.util.Collections.unmodifiableSet(EnumSet.copyOf(roles));
    }

    public static boolean esConocido(String comando) {
        return esPublico(comando) || ROLES.containsKey(comando);
    }

    /** Lanza IllegalStateException si el usuario no puede ejecutar el comando con esos parametros. */
    public static void validar(Usuario usuario, String comando, LinkedList<String> parametros) {
        if (esPublico(comando)) {
            return;
        }
        Set<RolUsuario> roles = ROLES.get(comando);
        if (roles == null || !roles.contains(usuario.getRol())) {
            throw new IllegalStateException("Su rol (" + usuario.getRol() + ") no tiene permiso para ejecutar "
                    + comando + ".");
        }
        // Solo el Administrador cambia contraseñas ajenas
        if ("PASSUSUARIO".equals(comando) && usuario.getRol() != ADMINISTRADOR && !parametros.isEmpty()
                && !parametros.getFirst().trim().equals(String.valueOf(usuario.getId()))) {
            throw new IllegalStateException("Solo puede cambiar su propia contraseña (su id es " + usuario.getId() + ").");
        }
    }
}
