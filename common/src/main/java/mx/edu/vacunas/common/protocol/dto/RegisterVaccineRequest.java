package mx.edu.vacunas.common.protocol.dto;

public record RegisterVaccineRequest(
        String nombrePaciente,
        String nombreVacuna,
        String fechaVacuna,
        boolean removeMatchingUpcoming) {
}
