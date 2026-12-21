package org.example.dato.entity;

import lombok.Getter;
import lombok.Setter;
import org.example.dato.enums.DestinoTramite;
import org.example.dato.enums.EstadoTramite;
import org.example.dato.enums.PrioridadTramite;
import org.example.dato.enums.TipoTramite;

import java.time.LocalDateTime;

@Setter
@Getter
public class Tramite {

    private Integer id;
    private String codigo;                 // LEG-2026-000001 / DES-2026-000002 (trigger)
    private TipoTramite tipo;
    private Integer solicitanteId;
    private Integer carreraId;
    private Integer slaConfigId;
    private DestinoTramite destino;
    private String paisDestino;            // RF-03: obligatorio si es EXTERIOR
    private String institucionDestino;
    private String finalidad;
    private PrioridadTramite prioridad;
    private EstadoTramite estado;
    private int totalFojas;                // trigger: suma de paginas de los documentos no rechazados
    private Integer registradoPor;
    private LocalDateTime fechaIngreso;
    private LocalDateTime fechaConclusion;
}
