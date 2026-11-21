package mx.edu.vacunas.common.protocol.dto;

import mx.edu.vacunas.common.model.TipoVacuna;

public record ModifyVaccineRequest(
        String nombrePaciente,
        TipoVacuna tipo,
        int vaccineIndex,
        VaccineAction action,
        String nuevoNombreVacuna,
        String nuevaFechaVacuna) {
}
