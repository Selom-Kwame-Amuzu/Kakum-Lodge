package com.kakum.lodge;

import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Shared test setup: one cached Spring context and MockMvc instance for the
 * suite, with the in-memory stores reset before every test case.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import({TestStateReset.class, TestErrorController.class})
abstract class ApiTestSupport {

    @Autowired
    protected MockMvc mockMvc;

    @Autowired
    private TestStateReset testStateReset;

    @BeforeEach
    void resetState() {
        testStateReset.reset();
    }
}
