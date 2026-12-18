package org.example.dato.entity;

import lombok.Getter;
import lombok.Setter;
import org.example.dato.enums.DestinoTramite;
import org.example.dato.enums.PrioridadTramite;
import org.example.dato.enums.TipoTramite;

import java.math.BigDecimal;
import java.time.LocalDateTime;

// RF-11: fila de v_bandeja_despacho
@Setter
@Getter
public class ItemBandeja {

    private Integer tramiteId;
    private String codigo;
    private TipoTramite tipo;
    private DestinoTramite destino;
    private String paisDestino;
    private String institucionDestino;
    private String solicitante;
    private String registro;
    private String carrera;
    private PrioridadTramite prioridad;
    private int totalFojas;
    private Integer expedienteId;
    private String rutaPdf;
    private BigDecimal horasConsumidas;
    private String semaforo;
    private LocalDateTime fechaIngreso;
}
