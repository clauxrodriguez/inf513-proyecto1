package org.example.dato.entity;


import lombok.Getter;
import lombok.Setter;

@Setter
@Getter
public class Carrera {

    private Integer id;
    private String codigo;
    private String nombre;
    private Integer facultadId;

    public Carrera() {}
}
