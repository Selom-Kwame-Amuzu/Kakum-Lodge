package com.kakum.lodge;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class CabinQuoteApiTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void returnsPriceQuoteWithoutCreatingABooking() throws Exception {
        // Cabin 3 (Forest Family) is 1200.00 per night.
        mockMvc.perform(get("/api/cabins/3/quote")
                        .param("from", "2027-01-08")
                        .param("to", "2027-01-11"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.cabinId").value(3))
                .andExpect(jsonPath("$.from").value("2027-01-08"))
                .andExpect(jsonPath("$.to").value("2027-01-11"))
                .andExpect(jsonPath("$.nights").value(3))
                .andExpect(jsonPath("$.total").value(3600.00))
                .andExpect(jsonPath("$.nightlyRates.length()").value(3))
                .andExpect(jsonPath("$.nightlyRates[0].date").value("2027-01-08"))
                .andExpect(jsonPath("$.nightlyRates[0].rate").value(1200.00))
                .andExpect(jsonPath("$.nightlyRates[2].date").value("2027-01-10"))
                .andExpect(jsonPath("$.nightlyRates[2].rate").value(1200.00));

        mockMvc.perform(get("/api/bookings"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));
    }

    @Test
    void quoteUsesTheCabinsOwnNightlyRate() throws Exception {
        // Cabin 1 (Canopy) is 650.00 per night.
        mockMvc.perform(get("/api/cabins/1/quote")
                        .param("from", "2027-03-01")
                        .param("to", "2027-03-03"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nights").value(2))
                .andExpect(jsonPath("$.total").value(1300.00))
                .andExpect(jsonPath("$.nightlyRates.length()").value(2))
                .andExpect(jsonPath("$.nightlyRates[0].rate").value(650.00));
    }

    @Test
    void refusesAnUnknownCabin() throws Exception {
        mockMvc.perform(get("/api/cabins/99/quote")
                        .param("from", "2027-01-08")
                        .param("to", "2027-01-11"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    void refusesMissingDateParametersWithFieldDetail() throws Exception {
        mockMvc.perform(get("/api/cabins/3/quote"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.fields.from").exists())
                .andExpect(jsonPath("$.fields.to").exists());
    }

    @Test
    void refusesARangeWhereToIsNotAfterFrom() throws Exception {
        mockMvc.perform(get("/api/cabins/3/quote")
                        .param("from", "2027-01-08")
                        .param("to", "2027-01-08"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.fields.to").exists());
    }

    @Test
    void refusesMalformedDatesWithFieldDetail() throws Exception {
        mockMvc.perform(get("/api/cabins/3/quote")
                        .param("from", "not-a-date")
                        .param("to", "2027-01-11"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.fields.from").exists());
    }

    @Test
    void refusesARangeLongerThanNinetyNights() throws Exception {
        // 2027-01-01 to 2027-04-02 is 91 nights.
        mockMvc.perform(get("/api/cabins/3/quote")
                        .param("from", "2027-01-01")
                        .param("to", "2027-04-02"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.fields.to").exists());
    }

    @Test
    void acceptsARangeOfExactlyNinetyNights() throws Exception {
        // 2027-01-01 to 2027-04-01 is exactly 90 nights.
        mockMvc.perform(get("/api/cabins/3/quote")
                        .param("from", "2027-01-01")
                        .param("to", "2027-04-01"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nights").value(90))
                .andExpect(jsonPath("$.nightlyRates.length()").value(90))
                .andExpect(jsonPath("$.total").value(108000.00));
    }
}
