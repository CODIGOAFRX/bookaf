package dev.pedrogomez.bookaf.adapter.in.rest;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** Perfil, adaptador de persistencia y versión. */
@RestController
public class SystemController {

    private final SystemInfo info;

    public SystemController(SystemInfo info) {
        this.info = info;
    }

    @GetMapping("/api/system/info")
    public SystemInfo info() {
        return info;
    }
}
