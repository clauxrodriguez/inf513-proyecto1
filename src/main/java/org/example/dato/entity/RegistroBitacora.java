package org.example.dato.entity;

import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

// RF-10: evento inalterable de la bitacora (encadenado por hash)
@Setter
@Getter
public class RegistroBitacora {

    private Integer id;
    private Integer tramiteId;
    private Integer usuarioId;
    private String rol;               // texto: el rol que tenia al momento del evento (puede ser uno ya retirado)
    private String accion;
    private String entidad;
    private String entidadId;
    private String detalle;                // JSONB como texto
    private LocalDateTime fecha;
    private String hashActual;
}
