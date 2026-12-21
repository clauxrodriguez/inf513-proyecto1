package org.example.dato.entity;

import lombok.Getter;
import lombok.Setter;
import org.example.dato.enums.TipoAlerta;

import java.math.BigDecimal;
import java.time.LocalDateTime;

// RF-17: alerta preventiva o de vencimiento (una de cada tipo por tramite)
@Setter
@Getter
public class AlertaSla {

    private Integer id;
    private Integer tramiteId;
    private Integer slaConfigId;
    private String codigoTramite;
    private TipoAlerta tipo;
    private BigDecimal horasTranscurridas;
    private BigDecimal plazoHoras;
    private LocalDateTime fecha;
    private boolean atendida;
}
