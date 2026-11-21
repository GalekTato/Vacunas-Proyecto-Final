package mx.edu.vacunas.common.protocol.dto;

public record PaginatedPatientsRequest(int page, int pageSize) {
    public static final int DEFAULT_PAGE_SIZE = 5;

    public PaginatedPatientsRequest {
        if (page < 1) {
            page = 1;
        }
        if (pageSize < 1) {
            pageSize = DEFAULT_PAGE_SIZE;
        }
    }
}
