package kursach.server.web;

import jakarta.validation.Valid;
import kursach.server.dto.Dtos;
import kursach.server.service.SettingsService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/settings")
public class SettingsController {
    private final SettingsService settingsService;

    public SettingsController(SettingsService settingsService) {
        this.settingsService = settingsService;
    }

    @GetMapping
    public Dtos.SettingsResponse current() {
        return settingsService.current();
    }

    @PutMapping("/analysis")
    public Dtos.SettingsResponse analysis(@Valid @RequestBody Dtos.AnalysisSettingsRequest request) {
        return settingsService.updateAnalysis(request);
    }

    @PutMapping("/generator")
    public Dtos.SettingsResponse generator(@Valid @RequestBody Dtos.GeneratorSettingsRequest request) {
        return settingsService.updateGenerator(request);
    }
}
