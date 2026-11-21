package mx.edu.vacunas.common.protocol;

/**
 * Catálogo completo de operaciones clínicas, búsqueda y salud del servidor.
 */
public enum OperationType {
    // 1. Directorio de Pacientes
    LIST_PATIENT_NAMES,
    LIST_PATIENTS_PAGINATED,
    GET_PATIENT_DETAIL,

    // 2. Gestión de Pacientes (WriteLock)
    ADD_PATIENT,
    UPDATE_PATIENT,
    DELETE_PATIENT,

    // 3. Gestión de Vacunas (WriteLock)
    REGISTER_APPLIED_VACCINE,
    ADD_UPCOMING_VACCINE,
    MODIFY_OR_DELETE_VACCINE,

    // 4. Consultas y Agenda
    FIND_BY_AGE_RANGE,
    UPCOMING_VACCINE_NEXT_7_DAYS,
    APPLIED_VACCINES_CURRENT_MONTH,

    // 5. Estadísticas
    STATS_APPLIED_LAST_WEEK,
    STATS_UPCOMING_VACCINE_NEXT_MONTH,

    // Soporte y Salud
    SEARCH_PATIENTS,
    PING_STATUS
}
