package org.example.dato.entity;

import lombok.Getter;
import lombok.Setter;
import org.example.dato.enums.EstadoDelegacion;
import org.example.dato.enums.MotivoDelegacion;

import java.time.LocalDate;

@Getter
@Setter
public class DelegacionAutoridad {

    private Integer id;
    private Integer titularId;
    private Integer suplenteId;
    private String nroResolucion;
    private LocalDate fechaResolucion;
    private MotivoDelegacion motivo;
    private String detalleMotivo;
    private String justificacionPrelacion;   // Art. 46: por qué se saltan Decanos de mayor prelación
    private LocalDate fechaInicio;
    private LocalDate fechaFin;
    private EstadoDelegacion estado = EstadoDelegacion.ACTIVA;
    private Integer registradoPor;

    public DelegacionAutoridad() {}
}
