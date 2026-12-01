package vn.rikkei.cinemabox.booking;

import java.math.BigDecimal;
import java.math.RoundingMode;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.rikkei.cinemabox.common.ApiException;
import vn.rikkei.cinemabox.common.ResourceNotFoundException;
import vn.rikkei.cinemabox.customer.Customer;
import vn.rikkei.cinemabox.customer.CustomerRepository;
import vn.rikkei.cinemabox.payment.PaymentGateway;
import vn.rikkei.cinemabox.showtime.Showtime;
import vn.rikkei.cinemabox.showtime.ShowtimeRepository;

@Service
public class BookingService {

    private final BookingRepository bookingRepository;
    private final CustomerRepository customerRepository;
    private final ShowtimeRepository showtimeRepository;
    private final PaymentGateway paymentGateway;

    public BookingService(BookingRepository bookingRepository, CustomerRepository customerRepository,
                         ShowtimeRepository showtimeRepository, PaymentGateway paymentGateway) {
        this.bookingRepository = bookingRepository;
        this.customerRepository = customerRepository;
        this.showtimeRepository = showtimeRepository;
        this.paymentGateway = paymentGateway;
    }

    @Transactional
    public BookingResponse create(CreateBookingRequest request) {
        Customer customer = customerRepository.findById(request.customerId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Không tìm thấy khách hàng id=" + request.customerId()));
        Showtime showtime = showtimeRepository.findById(request.showtimeId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Không tìm thấy suất chiếu id=" + request.showtimeId()));

        int reserved = showtimeRepository.reserveSeats(showtime.getId(), request.quantity());
        if (reserved == 0) {
            throw new ApiException(409, "NOT_ENOUGH_SEATS", "Suất chiếu không còn đủ ghế");
        }

        long amount = calculateAmount(showtime.getPrice(), request.quantity(), customer.getMemberLevel());
        String paymentRef = paymentGateway.charge(customer.getId(), amount);

        Booking booking = new Booking();
        booking.setCustomer(customer);
        booking.setShowtime(showtime);
        booking.setQuantity(request.quantity());
        booking.setTotalAmount(amount);
        booking.setStatus("CONFIRMED");
        booking.setPaymentRef(paymentRef);
        return BookingResponse.from(bookingRepository.saveAndFlush(booking));
    }

    @Transactional
    public BookingResponse cancel(Long id) {
        Booking booking = bookingRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy vé id=" + id));
        if (!"CONFIRMED".equals(booking.getStatus())) {
            throw new ApiException(409, "INVALID_STATE", "Chỉ có thể huỷ vé CONFIRMED");
        }
        int returned = showtimeRepository.returnSeats(booking.getShowtime().getId(), booking.getQuantity());
        if (returned == 0) {
            throw new IllegalStateException("Không thể trả ghế cho suất chiếu id="
                    + booking.getShowtime().getId());
        }
        booking.setStatus("CANCELLED");
        return BookingResponse.from(bookingRepository.saveAndFlush(booking));
    }

    private long calculateAmount(long ticketPrice, int quantity, String memberLevel) {
        BigDecimal amount = BigDecimal.valueOf(ticketPrice).multiply(BigDecimal.valueOf(quantity));
        if ("GOLD".equals(memberLevel)) {
            amount = amount.multiply(new BigDecimal("0.8"));
        }
        return amount.setScale(0, RoundingMode.FLOOR).longValueExact();
    }
}
