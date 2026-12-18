package org.example.dato.entity;

import lombok.Getter;
import lombok.Setter;

@Setter
@Getter
public class Facultad {

    private Integer id;
    private String codigo;
    private String nombre;
    private Integer ordenPrelacion;   // 1 = la más antigua (suple primero al Vicerrector)
    private Integer anioCreacion;

    public Facultad() {}
}
