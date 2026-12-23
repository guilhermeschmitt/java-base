package br.com.guilherme.javabase.web;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/** Falhas que o GlobalExceptionHandler tem de traduzir. */
@RestController
public class FailingController {

    @GetMapping("/boom")
    void boom() {
        throw new IllegalStateException("internal detail", new IllegalArgumentException("root cause"));
    }

    @GetMapping("/teapot")
    void teapot() {
        throw new ResponseStatusException(HttpStatus.I_AM_A_TEAPOT);
    }

    @PostMapping("/echo")
    NamedDto echo(@RequestBody final NamedDto dto) {
        return dto;
    }
}
