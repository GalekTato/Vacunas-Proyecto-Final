package mx.edu.vacunas.common.protocol.dto;

public record PatientDetailResponse(
        PacienteDto paciente,
        int edad) {
}
