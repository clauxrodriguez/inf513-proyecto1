package org.example.dato.entity;

import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

// Requisito asignado a un tramite, con los datos del catalogo para mostrarlo
@Setter
@Getter
public class TramiteRequisito {

    private Integer tramiteId;
    private Integer requisitoId;
    private boolean cumplido;
    private Integer verificadoPor;
    private LocalDateTime fechaVerificacion;

    private String codigo;
    private String descripcion;
    private boolean obligatorio;
    private String paisAplica;
}
