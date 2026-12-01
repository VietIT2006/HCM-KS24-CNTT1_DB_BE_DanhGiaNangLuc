package vn.rikkei.cinemabox.showtime;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ShowtimeRepository extends JpaRepository<Showtime, Long> {

    @Query("select count(s) from Showtime s where s.room.id = :roomId")
    long countByRoomId(@Param("roomId") Long roomId);

    @Modifying
    @Query("update Showtime s set s.availableSeats = s.availableSeats - :quantity "
            + "where s.id = :showtimeId and s.availableSeats >= :quantity")
    int reserveSeats(@Param("showtimeId") Long showtimeId, @Param("quantity") int quantity);

    @Modifying
    @Query("update Showtime s set s.availableSeats = s.availableSeats + :quantity "
            + "where s.id = :showtimeId")
    int returnSeats(@Param("showtimeId") Long showtimeId, @Param("quantity") int quantity);
}
