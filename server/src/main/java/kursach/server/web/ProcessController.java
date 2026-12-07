package kursach.server.web;

import jakarta.validation.Valid;
import kursach.server.dto.Dtos;
import kursach.server.service.ProcessService;
import kursach.server.service.Support;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/processes")
public class ProcessController {
    private final ProcessService processService;

    public ProcessController(ProcessService processService) {
        this.processService = processService;
    }

    @GetMapping
    public List<Dtos.ProcessResponse> list() {
        return processService.list();
    }

    @GetMapping("/{id}")
    public Dtos.ProcessResponse get(@PathVariable String id) {
        return processService.get(Support.uuid(id, "процесс"));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Dtos.ProcessResponse create(@Valid @RequestBody Dtos.ProcessRequest request) {
        return processService.create(request);
    }

    @PutMapping("/{id}")
    public Dtos.ProcessResponse update(@PathVariable String id, @Valid @RequestBody Dtos.ProcessRequest request) {
        return processService.update(Support.uuid(id, "процесс"), request);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable String id) {
        processService.delete(Support.uuid(id, "процесс"));
    }
}
