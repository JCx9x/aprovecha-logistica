package logistica.juncan.settings;

import jakarta.validation.Valid;
import logistica.juncan.settings.SettingsDtos.SettingsResponse;
import logistica.juncan.settings.SettingsDtos.UpdateSettingsRequest;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Ajustes de la plataforma para el operador. Sin ser operador, {@code 403}. */
@RestController
@RequestMapping("/api/operator/settings")
public class SettingsController {

    private final SettingsService service;

    public SettingsController(SettingsService service) {
        this.service = service;
    }

    @GetMapping
    public SettingsResponse list() {
        return service.list();
    }

    @PutMapping
    public SettingsResponse update(@Valid @RequestBody UpdateSettingsRequest request) {
        return service.update(request.values());
    }
}
