package vn.rikkei.cinemabox;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import vn.rikkei.cinemabox.booking.Booking;
import vn.rikkei.cinemabox.booking.BookingRepository;
import vn.rikkei.cinemabox.showtime.Showtime;
import vn.rikkei.cinemabox.showtime.ShowtimeRepository;

@SpringBootTest
@AutoConfigureMockMvc
class BookingApiTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private BookingRepository bookingRepository;

    @Autowired
    private ShowtimeRepository showtimeRepository;

    @Test
    void paymentFailureRollsBackSeatAndBooking() throws Exception {
        long showtimeId = 14L;
        int seatsBefore = showtimeRepository.findById(showtimeId).orElseThrow().getAvailableSeats();
        long bookingsBefore = bookingRepository.countByShowtimeIdAndStatus(showtimeId, "CONFIRMED");

        mvc.perform(post("/api/bookings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"customerId\":2,\"showtimeId\":14,\"quantity\":5}"))
                .andExpect(status().isPaymentRequired())
                .andExpect(jsonPath("$.error").value("PAYMENT_FAILED"));

        assertEquals(seatsBefore,
                showtimeRepository.findById(showtimeId).orElseThrow().getAvailableSeats());
        assertEquals(bookingsBefore, bookingRepository.countByShowtimeIdAndStatus(showtimeId, "CONFIRMED"));
    }

    @Test
    void simultaneousBookingsNeverOversell() throws Exception {
        long showtimeId = 1L;
        int seatsBefore = showtimeRepository.findById(showtimeId).orElseThrow().getAvailableSeats();
        long bookingsBefore = bookingRepository.countByShowtimeIdAndStatus(showtimeId, "CONFIRMED");
        long paidBookingsBefore = bookingRepository
                .countByShowtimeIdAndStatusAndPaymentRefIsNotNull(showtimeId, "CONFIRMED");
        int requestCount = 12;

        ExecutorService executor = Executors.newFixedThreadPool(requestCount);
        try {
            List<Callable<Integer>> requests = new ArrayList<>();
            for (int i = 0; i < requestCount; i++) {
                requests.add(() -> {
                    MvcResult result = mvc.perform(post("/api/bookings")
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content("{\"customerId\":2,\"showtimeId\":1,\"quantity\":1}"))
                            .andReturn();
                    return result.getResponse().getStatus();
                });
            }
            List<Future<Integer>> responses = executor.invokeAll(requests);
            for (Future<Integer> response : responses) {
                assertEquals(201, response.get());
            }
        } finally {
            executor.shutdownNow();
        }

        Showtime showtime = showtimeRepository.findById(showtimeId).orElseThrow();
        assertEquals(seatsBefore - requestCount, showtime.getAvailableSeats());
        assertEquals(bookingsBefore + requestCount,
                bookingRepository.countByShowtimeIdAndStatus(showtimeId, "CONFIRMED"));
        assertEquals(paidBookingsBefore + requestCount,
                bookingRepository.countByShowtimeIdAndStatusAndPaymentRefIsNotNull(showtimeId, "CONFIRMED"));
    }

    @Test
    void simultaneousPaymentFailuresDoNotConsumeSeats() throws Exception {
        long showtimeId = 14L;
        int seatsBefore = showtimeRepository.findById(showtimeId).orElseThrow().getAvailableSeats();
        long bookingsBefore = bookingRepository.countByShowtimeIdAndStatus(showtimeId, "CONFIRMED");
        long paidBookingsBefore = bookingRepository
                .countByShowtimeIdAndStatusAndPaymentRefIsNotNull(showtimeId, "CONFIRMED");
        int requestCountPerKind = 8;

        ExecutorService executor = Executors.newFixedThreadPool(requestCountPerKind * 2);
        try {
            List<Callable<Integer>> requests = new ArrayList<>();
            for (int i = 0; i < requestCountPerKind; i++) {
                requests.add(() -> performBooking("{\"customerId\":2,\"showtimeId\":14,\"quantity\":1}"));
                requests.add(() -> performBooking("{\"customerId\":2,\"showtimeId\":14,\"quantity\":5}"));
            }
            List<Future<Integer>> responses = executor.invokeAll(requests);
            int successful = 0;
            int rejected = 0;
            for (Future<Integer> response : responses) {
                int statusCode = response.get();
                if (statusCode == 201) {
                    successful++;
                } else if (statusCode == 402) {
                    rejected++;
                }
            }
            assertEquals(requestCountPerKind, successful);
            assertEquals(requestCountPerKind, rejected);
        } finally {
            executor.shutdownNow();
        }

        assertEquals(seatsBefore - requestCountPerKind,
                showtimeRepository.findById(showtimeId).orElseThrow().getAvailableSeats());
        assertEquals(bookingsBefore + requestCountPerKind,
                bookingRepository.countByShowtimeIdAndStatus(showtimeId, "CONFIRMED"));
        assertEquals(paidBookingsBefore + requestCountPerKind,
                bookingRepository.countByShowtimeIdAndStatusAndPaymentRefIsNotNull(showtimeId, "CONFIRMED"));
    }

    @Test
    void goldDiscountAndCancellationRestoreSeats() throws Exception {
        long showtimeId = 13L;
        int seatsBefore = showtimeRepository.findById(showtimeId).orElseThrow().getAvailableSeats();

        MvcResult createResult = mvc.perform(post("/api/bookings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"customerId\":1,\"showtimeId\":13,\"quantity\":1}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.totalAmount").value(68000))
                .andExpect(jsonPath("$.status").value("CONFIRMED"))
                .andReturn();

        long bookingId = com.fasterxml.jackson.databind.json.JsonMapper.builder().build()
                .readTree(createResult.getResponse().getContentAsString()).get("id").asLong();
        assertNotNull(bookingRepository.findById(bookingId).orElse(null));

        mvc.perform(post("/api/bookings/{id}/cancel", bookingId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));

        assertEquals(seatsBefore,
                showtimeRepository.findById(showtimeId).orElseThrow().getAvailableSeats());
        Booking cancelled = bookingRepository.findById(bookingId).orElseThrow();
        assertEquals("CANCELLED", cancelled.getStatus());
        assertTrue(cancelled.getPaymentRef() != null && !cancelled.getPaymentRef().isBlank());
    }

    private int performBooking(String body) throws Exception {
        MvcResult result = mvc.perform(post("/api/bookings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andReturn();
        return result.getResponse().getStatus();
    }
}
