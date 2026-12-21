package org.example.dato.entity;

import lombok.Getter;
import lombok.Setter;
import org.example.dato.enums.EstadoTramite;

import java.math.BigDecimal;
import java.time.LocalDateTime;

// RF-17: permanencia del tramite en cada estado (fecha_fin NULL = fase en curso)
@Setter
@Getter
public class TiempoFase {

    private Integer id;
    private Integer tramiteId;
    private EstadoTramite estado;
    private LocalDateTime fechaInicio;
    private LocalDateTime fechaFin;
    private BigDecimal horasHabiles;    // en la fase en curso, calculadas hasta ahora
    private Integer responsableId;
}
