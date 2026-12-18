package org.example.dato.entity;

import lombok.Getter;
import lombok.Setter;
import org.example.dato.enums.CargoInstitucional;
import org.example.dato.enums.RolUsuario;

@Setter
@Getter
public class Usuario {

    private Integer id;
    private String nombres;
    private String apellidos;
    private String ci;
    private String registro;
    private String email;
    private String telefono;
    private String password;
    private RolUsuario rol;
    private Integer carreraId;
    private CargoInstitucional cargo;
    private boolean activo;

    public Usuario() {}

}
