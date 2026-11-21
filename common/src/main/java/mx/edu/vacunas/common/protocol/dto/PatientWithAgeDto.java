package mx.edu.vacunas.common.protocol.dto;

public record PatientWithAgeDto(
        PacienteDto paciente,
        int edad) {
}
