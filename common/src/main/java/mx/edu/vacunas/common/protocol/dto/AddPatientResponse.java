package mx.edu.vacunas.common.protocol.dto;

public record AddPatientResponse(
        PacienteDto paciente,
        int totalPatients,
        boolean persisted) {
}
