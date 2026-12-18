package org.example.dato.entity;

import lombok.Getter;
import lombok.Setter;
import org.example.dato.enums.TipoTramite;

@Setter
@Getter
public class Requisito {

    private Integer id;
    private TipoTramite tipo;
    private String codigo;
    private String descripcion;
    private boolean obligatorio = true;
    private String paisAplica;   // RN-05: null = aplica a todos los destinos
}
