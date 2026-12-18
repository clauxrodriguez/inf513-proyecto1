package org.example.dato.entity;

import lombok.Getter;
import lombok.Setter;
import org.example.dato.enums.EstadoObservacion;
import org.example.dato.enums.TipoObservacion;

import java.time.LocalDateTime;

// RF-09: inconsistencia puntual del trámite o de uno de sus documentos
@Setter
@Getter
public class Observacion {

    private Integer id;
    private Integer tramiteId;
    private Integer tramiteDocumentoId;       // null = observación del trámite en general
    private TipoObservacion tipo;
    private String descripcion;
    private EstadoObservacion estado;
    private Integer registradoPor;            // null = generada por un trigger
    private LocalDateTime fechaRegistro;
    private LocalDateTime fechaSubsanacion;
}
