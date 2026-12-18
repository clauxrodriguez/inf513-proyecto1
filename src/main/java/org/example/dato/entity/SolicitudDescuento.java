package org.example.dato.entity;

import lombok.Getter;
import lombok.Setter;
import org.example.dato.enums.EstadoFinanciamiento;
import org.example.dato.enums.RegimenCarrera;

import java.time.LocalDate;

// RF-02 / RN-02 / RN-03: datos del formulario de descuento del 50% (Secciones II y III)
@Setter
@Getter
public class SolicitudDescuento {

    private Integer tramiteId;
    private String unidadPostgrado;
    private String nombreDiplomado;
    private String gestionDiplomado;       // ej. I-2026
    private LocalDate fechaInicioDiplomado;
    private String nroAvanceAcademico;
    private RegimenCarrera regimen;
    private Integer anioUltimaNota;
    private Integer periodoUltimaNota;     // 1 o 2, solo SEMESTRAL
    private EstadoFinanciamiento financiamiento;   // trigger (RN-02 / RN-03)
    private String moduloReprobado;
    private LocalDate fechaPerdida;
    private String nroFormularioEmitido;
    private LocalDate fechaEntrega;
}
