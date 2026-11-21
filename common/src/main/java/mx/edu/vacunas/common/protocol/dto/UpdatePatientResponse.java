package mx.edu.vacunas.common.protocol.dto;

public record UpdatePatientResponse(
        PacienteDto paciente,
        boolean persisted) {
}
