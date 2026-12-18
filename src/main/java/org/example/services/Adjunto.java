package org.example.services;

import java.util.Locale;

/** Archivo adjunto al correo que contiene el comando. */
public record Adjunto(String nombre, String tipoContenido, byte[] contenido) {

    public boolean esPdf() {
        String tipo = tipoContenido == null ? "" : tipoContenido.toLowerCase(Locale.ROOT);
        String archivo = nombre == null ? "" : nombre.toLowerCase(Locale.ROOT);
        return tipo.startsWith("application/pdf") || archivo.endsWith(".pdf");
    }
}
