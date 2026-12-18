package org.example.services;

import java.util.List;

/** Resultado de un comando: cuerpo HTML del correo de respuesta y archivos a adjuntar. */
public record Respuesta(String html, List<Adjunto> adjuntos) {

    public Respuesta {
        adjuntos = adjuntos == null ? List.of() : List.copyOf(adjuntos);
    }

    public boolean tieneAdjuntos() {
        return !adjuntos.isEmpty();
    }
}
