package mx.edu.vacunas.client.gui.ui.components;

import mx.edu.vacunas.client.core.ClientException;
import mx.edu.vacunas.client.core.ServiceResult;
import mx.edu.vacunas.client.core.VacunasClientService;
import mx.edu.vacunas.common.parser.NombreFormato;
import mx.edu.vacunas.common.protocol.dto.PacienteDto;
import mx.edu.vacunas.common.protocol.dto.PaginatedPatientsResponse;
import mx.edu.vacunas.common.protocol.dto.PatientNamesResponse;
import mx.edu.vacunas.common.protocol.dto.VacunaDto;

import javax.swing.*;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Catálogo en memoria de nombres visibles de pacientes y vacunas para autocompletado instantáneo
 * en la GUI sin bloquear el Swing EDT ni saturar la red por cada tecla pulsada.
 */
public final class SuggestionCatalog {

    private static final List<String> DEFAULT_VACCINES = List.of(
            "bcg", "difteria", "hepatitis A", "hepatitis B", "hexavalente",
            "influenza", "meningococo B", "polio", "refuerzo DPT",
            "rotavirus", "sarampion", "tetanos", "triple viral", "tuberculosis", "varicela"
    );

    private volatile List<String> patientNames = List.of();
    private volatile List<String> vaccineNames = DEFAULT_VACCINES;

    public List<String> patientNames() {
        return patientNames;
    }

    public List<String> vaccineNames() {
        return vaccineNames;
    }

    /**
     * Consulta los catálogos en un hilo de fondo (debe llamarse fuera del Swing EDT).
     */
    public void refreshFromServer(VacunasClientService service) {
        if (service == null || !service.isConnected()) {
            return;
        }
        try {
            ServiceResult<PatientNamesResponse> namesRes = service.listPatientNames();
            this.patientNames = List.copyOf(namesRes.data().names());

            Map<String, String> vacByNorm = new LinkedHashMap<>();
            for (String base : DEFAULT_VACCINES) {
                vacByNorm.putIfAbsent(NombreFormato.normalizeForSearch(base), base);
            }

            int page = 1;
            int totalPages = 1;
            do {
                ServiceResult<PaginatedPatientsResponse> pageRes = service.listPatientsPaginated(page, 25);
                PaginatedPatientsResponse data = pageRes.data();
                totalPages = Math.max(1, data.totalPages());
                for (PacienteDto p : data.items()) {
                    collectVaccines(vacByNorm, p.aplicadas());
                    collectVaccines(vacByNorm, p.proximas());
                }
                page++;
            } while (page <= totalPages);

            List<String> sortedVaccines = vacByNorm.values().stream()
                    .sorted(String.CASE_INSENSITIVE_ORDER)
                    .toList();
            this.vaccineNames = List.copyOf(sortedVaccines);
        } catch (ClientException ignored) {
            // Si hay un microcorte de red, conserva el último catálogo válido
        }
    }

    public void refreshAsync(VacunasClientService service) {
        if (service == null || !service.isConnected()) {
            return;
        }
        new SwingWorker<Void, Void>() {
            @Override
            protected Void doInBackground() {
                refreshFromServer(service);
                return null;
            }
        }.execute();
    }

    private static void collectVaccines(Map<String, String> byNorm, List<VacunaDto> list) {
        for (VacunaDto v : list) {
            String clean = v.nombre().trim();
            if (!clean.isEmpty()) {
                byNorm.putIfAbsent(NombreFormato.normalizeForSearch(clean), clean);
            }
        }
    }
}
