package mx.edu.vacunas.common.protocol.dto;

public record SearchRequest(String query, SearchCriteria criteria) {
    public SearchRequest {
        if (criteria == null) {
            criteria = SearchCriteria.ALL;
        }
    }
}
