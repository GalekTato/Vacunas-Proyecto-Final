package mx.edu.vacunas.common.protocol.dto;

public record ModifyVaccineResponse(
        PacienteDto paciente,
        VaccineAction action,
        boolean persisted) {
}
