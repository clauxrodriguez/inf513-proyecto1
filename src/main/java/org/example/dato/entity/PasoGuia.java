package org.example.dato.entity;

import lombok.Getter;
import lombok.Setter;

// RF-06: fila de v_guia_procesal o de v_tramite_flujo (completado solo en esta ultima)
@Setter
@Getter
public class PasoGuia {

    private String tipo;
    private String destino;
    private int orden;
    private String unidad;
    private String paso;
    private String descripcion;
    private String firmaRequerida;
    private String selloRequerido;
    private Boolean completado;
}
