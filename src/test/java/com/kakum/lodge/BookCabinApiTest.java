package com.kakum.lodge;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.endsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class BookCabinApiTest {

    @Autowired
    private MockMvc mockMvc;

    private static final String BODY = """
            {"checkIn":"2027-01-08","checkOut":"2027-01-11","guests":5,
             "guestName":"Nana Asante","phone":"0277001122"}
            """;

    @Test
    void createsABookingForACabin() throws Exception {
        mockMvc.perform(post("/api/cabins/3/bookings")
                        .header("Idempotency-Key", "key-create")
                        .contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", endsWith("/api/bookings/3")))
                .andExpect(jsonPath("$.id").value(3))
                .andExpect(jsonPath("$.cabinId").value(3))
                .andExpect(jsonPath("$.checkIn").value("2027-01-08"))
                .andExpect(jsonPath("$.checkOut").value("2027-01-11"))
                .andExpect(jsonPath("$.guests").value(5))
                .andExpect(jsonPath("$.guestName").value("Nana Asante"));

        mockMvc.perform(get("/api/bookings"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(3));
    }

    @Test
    void retryingTheSameRequestDoesNotCreateADuplicate() throws Exception {
        mockMvc.perform(post("/api/cabins/3/bookings")
                        .header("Idempotency-Key", "key-retry")
                        .contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", endsWith("/api/bookings/3")))
                .andExpect(jsonPath("$.id").value(3));

        mockMvc.perform(post("/api/cabins/3/bookings")
                        .header("Idempotency-Key", "key-retry")
                        .contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", endsWith("/api/bookings/3")))
                .andExpect(jsonPath("$.id").value(3));

        mockMvc.perform(get("/api/bookings"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(3));
    }

    @Test
    void reusingAKeyWithADifferentRequestIsAConflict() throws Exception {
        mockMvc.perform(post("/api/cabins/3/bookings")
                        .header("Idempotency-Key", "key-reuse")
                        .contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/cabins/3/bookings")
                        .header("Idempotency-Key", "key-reuse")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(BODY.replace("2027-01-11", "2027-01-12")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409));

        mockMvc.perform(get("/api/bookings"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(3));
    }

    @Test
    void refusesOverlappingDatesWithConflict() throws Exception {
        // Seed booking 1 is cabin 2, 2026-12-20 to 2026-12-23.
        mockMvc.perform(post("/api/cabins/2/bookings")
                        .header("Idempotency-Key", "key-overlap")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"checkIn":"2026-12-22","checkOut":"2026-12-24","guests":3,
                                 "guestName":"Ama Mensah","phone":"0200000000"}
                                """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409));

        mockMvc.perform(get("/api/bookings"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));
    }

    @Test
    void allowsBackToBackStays() throws Exception {
        // Seed booking 1 checks out on 2026-12-23, so a stay starting then is free.
        mockMvc.perform(post("/api/cabins/2/bookings")
                        .header("Idempotency-Key", "key-back-to-back")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"checkIn":"2026-12-23","checkOut":"2026-12-25","guests":3,
                                 "guestName":"Ama Mensah","phone":"0200000000"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.cabinId").value(2));
    }

    @Test
    void refusesAnUnknownCabin() throws Exception {
        mockMvc.perform(post("/api/cabins/99/bookings")
                        .header("Idempotency-Key", "key-unknown-cabin")
                        .contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    void refusesAMissingIdempotencyKey() throws Exception {
        mockMvc.perform(post("/api/cabins/3/bookings")
                        .contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields['Idempotency-Key']").exists());
    }

    @Test
    void refusesACheckOutThatIsNotAfterCheckIn() throws Exception {
        mockMvc.perform(post("/api/cabins/3/bookings")
                        .header("Idempotency-Key", "key-dates")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(BODY.replace("2027-01-11", "2027-01-08")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields.checkOut").exists());
    }

    @Test
    void refusesMoreGuestsThanTheCabinSleeps() throws Exception {
        // Cabin 1 sleeps 2.
        mockMvc.perform(post("/api/cabins/1/bookings")
                        .header("Idempotency-Key", "key-capacity")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"checkIn":"2027-02-01","checkOut":"2027-02-03","guests":3,
                                 "guestName":"Ama Mensah","phone":"0200000000"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields.guests").exists());
    }

    @Test
    void rejectsInvalidInputWithFieldDetail() throws Exception {
        mockMvc.perform(post("/api/cabins/3/bookings")
                        .header("Idempotency-Key", "key-invalid")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"guests\":0,\"guestName\":\"\",\"phone\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields.checkIn").exists())
                .andExpect(jsonPath("$.fields.checkOut").exists())
                .andExpect(jsonPath("$.fields.guests").exists())
                .andExpect(jsonPath("$.fields.guestName").exists())
                .andExpect(jsonPath("$.fields.phone").exists());
    }

    @Test
    void rejectsMalformedJsonWithApiError() throws Exception {
        mockMvc.perform(post("/api/cabins/3/bookings")
                        .header("Idempotency-Key", "key-malformed")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"checkIn\":"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.error").value("Bad Request"))
                .andExpect(jsonPath("$.message").exists())
                .andExpect(jsonPath("$.fields").isMap());
    }

    @Test
    void rejectsANonNumericCabinIdWithFieldDetail() throws Exception {
        mockMvc.perform(post("/api/cabins/not-a-number/bookings")
                        .header("Idempotency-Key", "key-bad-path")
                        .contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields.cabinId").exists());
    }

    @Test
    void reusingAKeyForADifferentCabinIsAConflict() throws Exception {
        mockMvc.perform(post("/api/cabins/3/bookings")
                        .header("Idempotency-Key", "key-cabin-change")
                        .contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/cabins/1/bookings")
                        .header("Idempotency-Key", "key-cabin-change")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"checkIn":"2027-02-01","checkOut":"2027-02-03","guests":2,
                                 "guestName":"Nana Asante","phone":"0277001122"}
                                """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409));

        mockMvc.perform(get("/api/bookings"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(3));
    }

    @Test
    void aFailedAttemptDoesNotConsumeTheIdempotencyKey() throws Exception {
        String overlapping = """
                {"checkIn":"2026-12-22","checkOut":"2026-12-24","guests":3,
                 "guestName":"Ama Mensah","phone":"0200000000"}
                """;
        mockMvc.perform(post("/api/cabins/2/bookings")
                        .header("Idempotency-Key", "key-after-failure")
                        .contentType(MediaType.APPLICATION_JSON).content(overlapping))
                .andExpect(status().isConflict());

        // Remove the conflicting seed booking, then retry the exact same request.
        mockMvc.perform(delete("/api/bookings/1")).andExpect(status().isNoContent());

        mockMvc.perform(post("/api/cabins/2/bookings")
                        .header("Idempotency-Key", "key-after-failure")
                        .contentType(MediaType.APPLICATION_JSON).content(overlapping))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.cabinId").value(2));

        mockMvc.perform(get("/api/bookings"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));
    }

    @Test
    void concurrentIdenticalRetriesCreateOnlyOneBooking() throws Exception {
        int statusOne;
        int statusTwo;
        String bodyOne;
        String bodyTwo;
        java.util.concurrent.CountDownLatch start = new java.util.concurrent.CountDownLatch(1);
        java.util.concurrent.ExecutorService pool = java.util.concurrent.Executors.newFixedThreadPool(2);
        try {
            java.util.concurrent.Callable<org.springframework.test.web.servlet.MvcResult> call = () -> {
                start.await();
                return mockMvc.perform(post("/api/cabins/3/bookings")
                                .header("Idempotency-Key", "key-concurrent")
                                .contentType(MediaType.APPLICATION_JSON).content(BODY))
                        .andReturn();
            };
            java.util.concurrent.Future<org.springframework.test.web.servlet.MvcResult> first = pool.submit(call);
            java.util.concurrent.Future<org.springframework.test.web.servlet.MvcResult> second = pool.submit(call);
            start.countDown();
            org.springframework.test.web.servlet.MvcResult resultOne = first.get();
            org.springframework.test.web.servlet.MvcResult resultTwo = second.get();
            statusOne = resultOne.getResponse().getStatus();
            statusTwo = resultTwo.getResponse().getStatus();
            bodyOne = resultOne.getResponse().getContentAsString();
            bodyTwo = resultTwo.getResponse().getContentAsString();
        } finally {
            pool.shutdownNow();
        }

        org.junit.jupiter.api.Assertions.assertEquals(201, statusOne);
        org.junit.jupiter.api.Assertions.assertEquals(201, statusTwo);
        Object idOne = com.jayway.jsonpath.JsonPath.read(bodyOne, "$.id");
        Object idTwo = com.jayway.jsonpath.JsonPath.read(bodyTwo, "$.id");
        org.junit.jupiter.api.Assertions.assertEquals(idOne, idTwo);

        mockMvc.perform(get("/api/bookings"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(3));
    }
}
