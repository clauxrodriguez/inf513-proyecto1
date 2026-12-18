package org.example.dato.entity;

import lombok.Getter;
import lombok.Setter;
import org.example.dato.enums.UnidadCobro;

import java.math.BigDecimal;

@Setter
@Getter
public class CatalogoDocumento {

    private Integer id;
    private String codigo;
    private String nombre;
    private Integer unidadEmisoraId;
    private UnidadCobro unidadCobro;
    private BigDecimal arancelReferencial;
    private boolean activo = true;
}
