package org.example.dato.entity;

import lombok.Getter;
import lombok.Setter;
import org.example.dato.enums.TipoTramite;

import java.math.BigDecimal;

// RF-17: plazo en horas hábiles por tipo de trámite (tipo NULL = configuración general)
@Setter
@Getter
public class SlaConfig {

    private Integer id;
    private TipoTramite tipo;
    private BigDecimal plazoHoras;
    private BigDecimal porcentajeAlerta;
}
