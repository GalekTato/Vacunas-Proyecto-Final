package mx.edu.vacunas.common.protocol.dto;

public record UpdatePatientRequest(
        String originalName,
        String newName,
        String newBirthDate) {
}
