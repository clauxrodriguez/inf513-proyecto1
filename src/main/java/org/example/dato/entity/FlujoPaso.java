package org.example.dato.entity;

import lombok.Getter;
import lombok.Setter;
import org.example.dato.enums.DestinoTramite;
import org.example.dato.enums.EstadoTramite;
import org.example.dato.enums.TipoTramite;

@Setter
@Getter
public class FlujoPaso {

    private Integer id;
    private TipoTramite tipo;
    private DestinoTramite destino;        // null = aplica a ambos destinos
    private Integer orden;
    private Integer unidadId;
    private String nombre;
    private String descripcion;
    private String firmaRequerida;
    private String selloRequerido;
    private EstadoTramite estadoAsociado;  // null = paso externo, no lo cumple ningun estado del sistema
}
