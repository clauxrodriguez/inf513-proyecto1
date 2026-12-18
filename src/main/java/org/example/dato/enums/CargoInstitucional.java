package org.example.dato.enums;

// Puesto institucional real de la persona (distinto del rol de acceso al sistema)
public enum CargoInstitucional {
    RECTOR,
    VICERRECTOR,
    SECRETARIO_GENERAL,
    DECANO,
    VICEDECANO,
    DIRECTOR_CARRERA,
    JEFE_ADMISIONES,
    JEFE_DAGA,
    ENCARGADO_LEGALIZACIONES,
    FUNCIONARIO_VENTANILLA,
    SECRETARIO_RECTORADO;

    // Cargos de autoridad facultativa: requieren carrera para identificar su facultad
    public boolean requiereCarrera() {
        return this == DECANO || this == VICEDECANO || this == DIRECTOR_CARRERA;
    }
}
