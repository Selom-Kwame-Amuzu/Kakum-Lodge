package com.kakum.lodge;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.hamcrest.Matchers.endsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class BookCabinApiTest extends ApiTestSupport {

    private static final String BODY = """
            {"checkIn":"2027-01-08","checkOut":"2027-01-11","guests":5,
             "guestName":"Nana Asante","phone":"0277001122"}
            """;

    private static final String KEY_CREATE = "11111111-1111-4111-8111-111111111111";
    private static final String KEY_RETRY = "22222222-2222-4222-8222-222222222222";
    private static final String KEY_REUSE = "33333333-3333-4333-8333-333333333333";
    private static final String KEY_OVERLAP = "44444444-4444-4444-8444-444444444444";
    private static final String KEY_BACK_TO_BACK = "55555555-5555-4555-8555-555555555555";
    private static final String KEY_UNKNOWN_CABIN = "66666666-6666-4666-8666-666666666666";
    private static final String KEY_DATES = "77777777-7777-4777-8777-777777777777";
    private static final String KEY_CAPACITY = "88888888-8888-4888-8888-888888888888";
    private static final String KEY_INVALID = "99999999-9999-4999-8999-999999999999";
    private static final String KEY_MALFORMED = "aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa";
    private static final String KEY_BAD_PATH = "bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbbbbbb";
    private static final String KEY_CABIN_CHANGE = "cccccccc-cccc-4ccc-8ccc-cccccccccccc";
    private static final String KEY_AFTER_FAILURE = "dddddddd-dddd-4ddd-8ddd-dddddddddddd";
    private static final String KEY_CONCURRENT = "eeeeeeee-eeee-4eee-8eee-eeeeeeeeeeee";
    private static final String KEY_CONCURRENT_A = "e1111111-1111-4111-8111-111111111111";
    private static final String KEY_CONCURRENT_B = "e2222222-2222-4222-8222-222222222222";
    private static final String KEY_HISTORY = "f1111111-1111-4111-8111-111111111111";
    private static final String KEY_HISTORY_LIFECYCLE = "f2222222-2222-4222-8222-222222222222";
    private static final String KEY_REPLAY_DELETED = "f3333333-3333-4333-8333-333333333333";
    private static final String KEY_CASE = "f4444444-4444-4444-8444-444444444444";
    private static final String KEY_MAX_STAY = "f5555555-5555-4555-8555-555555555555";
    private static final String KEY_MAX_STAY_OK = "f6666666-6666-4666-8666-666666666666";
    private static final String KEY_TYPE_MISMATCH = "f7777777-7777-4777-8777-777777777777";
    private static final String KEY_SYMMETRIC = "f8888888-8888-4888-8888-888888888888";
    private static final String KEY_BEFORE = "f9999999-9999-4999-8999-999999999999";
    private static final String KEY_PHONE = "fa111111-1111-4111-8111-111111111111";
    private static final String KEY_GUEST_NAME = "fb111111-1111-4111-8111-111111111111";

    @Test
    void createsABookingForACabin() throws Exception {
        mockMvc.perform(post("/api/cabins/3/bookings")
                        .header("Idempotency-Key", KEY_CREATE)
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
                        .header("Idempotency-Key", KEY_RETRY)
                        .contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", endsWith("/api/bookings/3")))
                .andExpect(jsonPath("$.id").value(3));

        mockMvc.perform(post("/api/cabins/3/bookings")
                        .header("Idempotency-Key", KEY_RETRY)
                        .contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", endsWith("/api/bookings/3")))
                .andExpect(jsonPath("$.id").value(3));

        mockMvc.perform(get("/api/bookings"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(3));
    }

    @Test
    void idempotencyKeyComparisonIsCaseInsensitiveForUuids() throws Exception {
        mockMvc.perform(post("/api/cabins/3/bookings")
                        .header("Idempotency-Key", KEY_CASE)
                        .contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(3));

        mockMvc.perform(post("/api/cabins/3/bookings")
                        .header("Idempotency-Key", KEY_CASE.toUpperCase())
                        .contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(3));

        mockMvc.perform(get("/api/bookings"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(3));

        mockMvc.perform(get("/api/bookings/3/history"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));
    }

    @Test
    void reusingAKeyWithADifferentRequestIsAConflict() throws Exception {
        mockMvc.perform(post("/api/cabins/3/bookings")
                        .header("Idempotency-Key", KEY_REUSE)
                        .contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/cabins/3/bookings")
                        .header("Idempotency-Key", KEY_REUSE)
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
                        .header("Idempotency-Key", KEY_OVERLAP)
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
                        .header("Idempotency-Key", KEY_BACK_TO_BACK)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"checkIn":"2026-12-23","checkOut":"2026-12-25","guests":3,
                                 "guestName":"Ama Mensah","phone":"0200000000"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.cabinId").value(2));
    }

    @Test
    void allowsSymmetricBackToBackStays() throws Exception {
        // Seed booking 1 checks in on 2026-12-20, so a stay ending that day is free too.
        mockMvc.perform(post("/api/cabins/2/bookings")
                        .header("Idempotency-Key", KEY_SYMMETRIC)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"checkIn":"2026-12-18","checkOut":"2026-12-20","guests":3,
                                 "guestName":"Ama Mensah","phone":"0200000000"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.cabinId").value(2));
    }

    @Test
    void refusesAnUnknownCabin() throws Exception {
        mockMvc.perform(post("/api/cabins/99/bookings")
                        .header("Idempotency-Key", KEY_UNKNOWN_CABIN)
                        .contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    void refusesAMissingIdempotencyKey() throws Exception {
        mockMvc.perform(post("/api/cabins/3/bookings")
                        .contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Invalid Idempotency-Key header"))
                .andExpect(jsonPath("$.fields['Idempotency-Key']").exists());
    }

    @Test
    void refusesABlankIdempotencyKey() throws Exception {
        mockMvc.perform(post("/api/cabins/3/bookings")
                        .header("Idempotency-Key", "   ")
                        .contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields['Idempotency-Key']").exists());

        mockMvc.perform(get("/api/bookings"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));
    }

    @Test
    void refusesANonUuidIdempotencyKey() throws Exception {
        mockMvc.perform(post("/api/cabins/3/bookings")
                        .header("Idempotency-Key", "not-a-uuid")
                        .contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.fields['Idempotency-Key']").exists());

        // A non-canonical UUID must be rejected too.
        mockMvc.perform(post("/api/cabins/3/bookings")
                        .header("Idempotency-Key", "1-1-1-1-1")
                        .contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields['Idempotency-Key']").exists());

        mockMvc.perform(get("/api/bookings"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));
    }

    @Test
    void refusesACheckOutThatIsNotAfterCheckIn() throws Exception {
        mockMvc.perform(post("/api/cabins/3/bookings")
                        .header("Idempotency-Key", KEY_DATES)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(BODY.replace("2027-01-11", "2027-01-08")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields.checkOut").exists());
    }

    @Test
    void refusesACheckOutBeforeCheckIn() throws Exception {
        mockMvc.perform(post("/api/cabins/3/bookings")
                        .header("Idempotency-Key", KEY_BEFORE)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(BODY.replace("2027-01-11", "2027-01-07")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields.checkOut").exists());
    }

    @Test
    void refusesMoreGuestsThanTheCabinSleeps() throws Exception {
        // Cabin 1 sleeps 2.
        mockMvc.perform(post("/api/cabins/1/bookings")
                        .header("Idempotency-Key", KEY_CAPACITY)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"checkIn":"2027-02-01","checkOut":"2027-02-03","guests":3,
                                 "guestName":"Ama Mensah","phone":"0200000000"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields.guests").exists());
    }

    @Test
    void refusesAStayLongerThanNinetyNights() throws Exception {
        // 2027-01-01 to 2027-04-02 is 91 nights.
        mockMvc.perform(post("/api/cabins/3/bookings")
                        .header("Idempotency-Key", KEY_MAX_STAY)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"checkIn":"2027-01-01","checkOut":"2027-04-02","guests":2,
                                 "guestName":"Ama Mensah","phone":"0200000000"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields.checkOut").exists());

        mockMvc.perform(get("/api/bookings"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));
    }

    @Test
    void acceptsAStayOfExactlyNinetyNights() throws Exception {
        // 2027-01-01 to 2027-04-01 is exactly 90 nights.
        mockMvc.perform(post("/api/cabins/3/bookings")
                        .header("Idempotency-Key", KEY_MAX_STAY_OK)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"checkIn":"2027-01-01","checkOut":"2027-04-01","guests":2,
                                 "guestName":"Ama Mensah","phone":"0200000000"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.checkOut").value("2027-04-01"));
    }

    @Test
    void rejectsInvalidInputWithFieldDetail() throws Exception {
        mockMvc.perform(post("/api/cabins/3/bookings")
                        .header("Idempotency-Key", KEY_INVALID)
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
    void rejectsAnInvalidPhoneNumber() throws Exception {
        mockMvc.perform(post("/api/cabins/3/bookings")
                        .header("Idempotency-Key", KEY_PHONE)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(BODY.replace("0277001122", "call-me-maybe")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields.phone").exists());
    }

    @Test
    void rejectsAnOverlongGuestName() throws Exception {
        mockMvc.perform(post("/api/cabins/3/bookings")
                        .header("Idempotency-Key", KEY_GUEST_NAME)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(BODY.replace("Nana Asante", "N".repeat(101))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields.guestName").exists());
    }

    @Test
    void rejectsMalformedJsonWithApiError() throws Exception {
        mockMvc.perform(post("/api/cabins/3/bookings")
                        .header("Idempotency-Key", KEY_MALFORMED)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"checkIn\":"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.error").value("Bad Request"))
                .andExpect(jsonPath("$.message").exists())
                .andExpect(jsonPath("$.fields").isMap());
    }

    @Test
    void rejectsAFieldTypeMismatchWithFieldDetail() throws Exception {
        mockMvc.perform(post("/api/cabins/3/bookings")
                        .header("Idempotency-Key", KEY_TYPE_MISMATCH)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"checkIn":"2027-01-08","checkOut":"2027-01-11","guests":"many",
                                 "guestName":"Nana Asante","phone":"0277001122"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.fields.guests").exists());
    }

    @Test
    void rejectsANonNumericCabinIdWithFieldDetail() throws Exception {
        mockMvc.perform(post("/api/cabins/not-a-number/bookings")
                        .header("Idempotency-Key", KEY_BAD_PATH)
                        .contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields.cabinId").exists());
    }

    @Test
    void reusingAKeyForADifferentCabinIsAConflict() throws Exception {
        mockMvc.perform(post("/api/cabins/3/bookings")
                        .header("Idempotency-Key", KEY_CABIN_CHANGE)
                        .contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/cabins/1/bookings")
                        .header("Idempotency-Key", KEY_CABIN_CHANGE)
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
                        .header("Idempotency-Key", KEY_AFTER_FAILURE)
                        .contentType(MediaType.APPLICATION_JSON).content(overlapping))
                .andExpect(status().isConflict());

        // Remove the conflicting seed booking, then retry the exact same request.
        mockMvc.perform(delete("/api/bookings/1")).andExpect(status().isNoContent());

        mockMvc.perform(post("/api/cabins/2/bookings")
                        .header("Idempotency-Key", KEY_AFTER_FAILURE)
                        .contentType(MediaType.APPLICATION_JSON).content(overlapping))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.cabinId").value(2));

        mockMvc.perform(get("/api/bookings"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));
    }

    @Test
    void replayingAKeyAfterTheBookingIsDeletedReturnsConflict() throws Exception {
        mockMvc.perform(post("/api/cabins/3/bookings")
                        .header("Idempotency-Key", KEY_REPLAY_DELETED)
                        .contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(3));

        mockMvc.perform(delete("/api/bookings/3")).andExpect(status().isNoContent());

        mockMvc.perform(post("/api/cabins/3/bookings")
                        .header("Idempotency-Key", KEY_REPLAY_DELETED)
                        .contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409));

        mockMvc.perform(get("/api/bookings/3")).andExpect(status().isNotFound());
        mockMvc.perform(get("/api/bookings")).andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(2));
    }

    @Test
    void historyRecordsCreationAndReplayDoesNotAddAnEvent() throws Exception {
        mockMvc.perform(post("/api/cabins/3/bookings")
                        .header("Idempotency-Key", KEY_HISTORY)
                        .contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isCreated());

        // An identical retry replays the response and must not append another event.
        mockMvc.perform(post("/api/cabins/3/bookings")
                        .header("Idempotency-Key", KEY_HISTORY)
                        .contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isCreated());

        mockMvc.perform(get("/api/bookings/3/history"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].bookingId").value(3))
                .andExpect(jsonPath("$[0].type").value("CREATED"))
                .andExpect(jsonPath("$[0].occurredAt").exists())
                .andExpect(jsonPath("$[0].booking.guestName").value("Nana Asante"))
                .andExpect(jsonPath("$[0].priceQuote.cabinId").value(3))
                .andExpect(jsonPath("$[0].priceQuote.nights").value(3))
                .andExpect(jsonPath("$[0].priceQuote.total").value(3600.00))
                .andExpect(jsonPath("$[0].priceQuote.nightlyRates.length()").value(3));
    }

    @Test
    void historySurvivesUpdateAndDelete() throws Exception {
        mockMvc.perform(post("/api/cabins/3/bookings")
                        .header("Idempotency-Key", KEY_HISTORY_LIFECYCLE)
                        .contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isCreated());

        mockMvc.perform(put("/api/bookings/3").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"cabinId":3,"checkIn":"2027-01-08","checkOut":"2027-01-11","guests":4,
                                 "guestName":"Nana Asante","phone":"0277001122"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.guests").value(4));

        mockMvc.perform(delete("/api/bookings/3")).andExpect(status().isNoContent());
        mockMvc.perform(get("/api/bookings/3")).andExpect(status().isNotFound());

        mockMvc.perform(get("/api/bookings/3/history"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(3))
                .andExpect(jsonPath("$[0].type").value("CREATED"))
                .andExpect(jsonPath("$[0].booking.guests").value(5))
                .andExpect(jsonPath("$[1].type").value("UPDATED"))
                .andExpect(jsonPath("$[1].booking.guests").value(4))
                .andExpect(jsonPath("$[2].type").value("DELETED"))
                .andExpect(jsonPath("$[2].booking.guests").value(4))
                .andExpect(jsonPath("$[2].priceQuote.total").value(3600.00));
    }

    @Test
    void seededBookingsHaveCreationHistory() throws Exception {
        // Seed booking 1: cabin 2, 2026-12-20 to 2026-12-23 (3 nights at 900.00).
        mockMvc.perform(get("/api/bookings/1/history"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].bookingId").value(1))
                .andExpect(jsonPath("$[0].type").value("CREATED"))
                .andExpect(jsonPath("$[0].priceQuote.total").value(2700.00));

        // Seed booking 2: cabin 1, 2026-12-27 to 2026-12-29 (2 nights at 650.00).
        mockMvc.perform(get("/api/bookings/2/history"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].bookingId").value(2))
                .andExpect(jsonPath("$[0].type").value("CREATED"))
                .andExpect(jsonPath("$[0].priceQuote.total").value(1300.00));
    }

    @Test
    void unknownBookingHistoryReturnsNotFound() throws Exception {
        mockMvc.perform(get("/api/bookings/999/history"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    void unsupportedMediaTypeUsesApiErrorShape() throws Exception {
        mockMvc.perform(post("/api/cabins/3/bookings")
                        .header("Idempotency-Key", KEY_CREATE)
                        .contentType(MediaType.TEXT_PLAIN).content(BODY))
                .andExpect(status().isUnsupportedMediaType())
                .andExpect(jsonPath("$.status").value(415))
                .andExpect(jsonPath("$.error").value("Unsupported Media Type"))
                .andExpect(jsonPath("$.message").exists())
                .andExpect(jsonPath("$.timestamp").exists())
                .andExpect(jsonPath("$.fields").isMap());
    }

    @Test
    void methodNotAllowedUsesApiErrorShape() throws Exception {
        mockMvc.perform(patch("/api/bookings/1").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(jsonPath("$.status").value(405))
                .andExpect(jsonPath("$.error").value("Method Not Allowed"))
                .andExpect(jsonPath("$.message").exists())
                .andExpect(jsonPath("$.timestamp").exists())
                .andExpect(jsonPath("$.fields").isMap());
    }

    @Test
    void unknownRouteUsesApiErrorShape() throws Exception {
        mockMvc.perform(get("/api/does-not-exist"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.error").value("Not Found"))
                .andExpect(jsonPath("$.message").value("Resource not found"))
                .andExpect(jsonPath("$.timestamp").exists())
                .andExpect(jsonPath("$.fields").isMap());
    }

    @Test
    void unexpectedErrorUsesApiErrorShape() throws Exception {
        mockMvc.perform(get("/test/unexpected-error"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.status").value(500))
                .andExpect(jsonPath("$.error").value("Internal Server Error"))
                .andExpect(jsonPath("$.message").value("Internal server error"))
                .andExpect(jsonPath("$.timestamp").exists())
                .andExpect(jsonPath("$.fields").isMap());
    }

    @Test
    void concurrentIdenticalRetriesCreateOnlyOneBooking() throws Exception {
        int statusOne;
        int statusTwo;
        String bodyOne;
        String bodyTwo;
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Callable<MvcResult> call = () -> {
                start.await();
                return mockMvc.perform(post("/api/cabins/3/bookings")
                                .header("Idempotency-Key", KEY_CONCURRENT)
                                .contentType(MediaType.APPLICATION_JSON).content(BODY))
                        .andReturn();
            };
            Future<MvcResult> first = pool.submit(call);
            Future<MvcResult> second = pool.submit(call);
            start.countDown();
            MvcResult resultOne = first.get();
            MvcResult resultTwo = second.get();
            statusOne = resultOne.getResponse().getStatus();
            statusTwo = resultTwo.getResponse().getStatus();
            bodyOne = resultOne.getResponse().getContentAsString();
            bodyTwo = resultTwo.getResponse().getContentAsString();
        } finally {
            pool.shutdownNow();
        }

        Assertions.assertEquals(201, statusOne);
        Assertions.assertEquals(201, statusTwo);
        Object idOne = com.jayway.jsonpath.JsonPath.read(bodyOne, "$.id");
        Object idTwo = com.jayway.jsonpath.JsonPath.read(bodyTwo, "$.id");
        Assertions.assertEquals(idOne, idTwo);

        mockMvc.perform(get("/api/bookings"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(3));
    }

    @Test
    void concurrentDifferentKeysForTheSameCabinCreateOnlyOneBooking() throws Exception {
        int statusOne;
        int statusTwo;
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<MvcResult> first = pool.submit(() -> {
                start.await();
                return mockMvc.perform(post("/api/cabins/3/bookings")
                                .header("Idempotency-Key", KEY_CONCURRENT_A)
                                .contentType(MediaType.APPLICATION_JSON).content(BODY))
                        .andReturn();
            });
            Future<MvcResult> second = pool.submit(() -> {
                start.await();
                return mockMvc.perform(post("/api/cabins/3/bookings")
                                .header("Idempotency-Key", KEY_CONCURRENT_B)
                                .contentType(MediaType.APPLICATION_JSON).content(BODY))
                        .andReturn();
            });
            start.countDown();
            statusOne = first.get().getResponse().getStatus();
            statusTwo = second.get().getResponse().getStatus();
        } finally {
            pool.shutdownNow();
        }

        Assertions.assertEquals(Set.of(201, 409), Set.of(statusOne, statusTwo));

        mockMvc.perform(get("/api/bookings"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(3));
    }
}
