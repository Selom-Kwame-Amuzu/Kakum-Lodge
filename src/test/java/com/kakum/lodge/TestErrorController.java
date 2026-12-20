package com.kakum.lodge;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Test-only endpoint that throws an unexpected exception so the generic 500
 * error contract can be verified.
 */
@RestController
public class TestErrorController {

    @GetMapping("/test/unexpected-error")
    public String fail() {
        throw new IllegalStateException("Simulated unexpected failure");
    }
}
