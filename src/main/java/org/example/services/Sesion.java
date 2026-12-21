package org.example.services;

import org.example.dato.entity.Usuario;

import java.util.ArrayList;
import java.util.List;

/**
 * Contexto del comando que se esta procesando: quien lo envio y que archivos adjunto.
 * Route lo fija al identificar al remitente y lo limpia al terminar; ConexionDB publica el usuario en
 * PostgreSQL (app.usuario_id) para que la bitacora, registrado_por y responsable_id lo registren.
 */
public final class Sesion {

    private static final ThreadLocal<Usuario> USUARIO = new ThreadLocal<>();
    private static final ThreadLocal<List<Adjunto>> ADJUNTOS = ThreadLocal.withInitial(List::of);
    // Archivos que el comando devuelve al remitente (ej. el legajo en VERLEGAJO)
    private static final ThreadLocal<List<Adjunto>> RESPUESTA = ThreadLocal.withInitial(ArrayList::new);

    private Sesion() {
    }

    public static void iniciar(Usuario usuario, List<Adjunto> adjuntos) {
        USUARIO.set(usuario);
        ADJUNTOS.set(adjuntos == null ? List.of() : List.copyOf(adjuntos));
        RESPUESTA.set(new ArrayList<>());
    }

    public static void iniciar(Usuario usuario) {
        iniciar(usuario, List.of());
    }

    public static void cerrar() {
        USUARIO.remove();
        ADJUNTOS.remove();
        RESPUESTA.remove();
    }

    public static Usuario usuario() {
        return USUARIO.get();
    }

    public static Integer usuarioId() {
        Usuario usuario = USUARIO.get();
        return usuario == null ? null : usuario.getId();
    }

    /** Adjuntos PDF del correo, en el orden en que vienen en el mensaje. */
    public static List<Adjunto> pdfs() {
        return ADJUNTOS.get().stream().filter(Adjunto::esPdf).toList();
    }

    /** Todos los adjuntos del correo (ej. el certificado .p12 de REGCERTDIGITAL). */
    public static List<Adjunto> adjuntos() {
        return ADJUNTOS.get();
    }

    /** Agrega un archivo a la respuesta que se enviara al remitente. */
    public static void adjuntarRespuesta(Adjunto adjunto) {
        RESPUESTA.get().add(adjunto);
    }

    public static List<Adjunto> adjuntosRespuesta() {
        return List.copyOf(RESPUESTA.get());
    }
}
