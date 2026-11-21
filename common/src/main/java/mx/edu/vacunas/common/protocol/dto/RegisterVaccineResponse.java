package mx.edu.vacunas.common.protocol.dto;

public record RegisterVaccineResponse(
        PacienteDto paciente,
        boolean removedFromUpcoming,
        boolean persisted) {
}
