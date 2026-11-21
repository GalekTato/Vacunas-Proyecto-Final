package mx.edu.vacunas.common.protocol.dto;

public record DeletePatientResponse(
        PacienteDto deletedPaciente,
        int totalPatients,
        boolean persisted) {
}
