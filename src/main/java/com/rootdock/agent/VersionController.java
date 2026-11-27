package com.rootdock.agent;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/versions")
public class VersionController {
    private final VersionService service;

    public VersionController(VersionService service) { this.service = service; }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public VersionService.Result create(@Valid @RequestBody Request request) {
        return service.create(request.userId(), request.prompt());
    }

    public record Request(
            @NotBlank @Pattern(regexp = "[A-Za-z0-9][A-Za-z0-9_-]{0,63}") String userId,
            @NotBlank @Size(max = 32000) @Pattern(regexp = "[^\\x00]*") String prompt) {}
}
