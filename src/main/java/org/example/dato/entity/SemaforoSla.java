package org.example.dato.entity;

import lombok.Getter;
import lombok.Setter;
import org.example.dato.enums.EstadoTramite;
import org.example.dato.enums.PrioridadTramite;
import org.example.dato.enums.TipoTramite;

import java.math.BigDecimal;
import java.time.LocalDateTime;

// RF-17: fila de v_semaforo_sla
@Setter
@Getter
public class SemaforoSla {

    private Integer tramiteId;
    private Integer slaConfigId;
    private String codigo;
    private TipoTramite tipo;
    private EstadoTramite estado;
    private boolean esFinal;
    private PrioridadTramite prioridad;
    private LocalDateTime fechaIngreso;
    private BigDecimal horasConsumidas;
    private BigDecimal plazoHoras;
    private BigDecimal porcentaje;
    private String semaforo;            // VERDE, AMARILLO o ROJO
}
