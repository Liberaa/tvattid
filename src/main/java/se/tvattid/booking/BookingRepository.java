package se.tvattid.booking;

import java.time.LocalDate;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface BookingRepository extends JpaRepository<Booking, Long> {

    boolean existsByRoomIdAndDateAndSlot(Long roomId, LocalDate date, Slot slot);

    /** Everything in one room over a span of days, with the households, for the schedule. */
    @Query("""
            select b from Booking b
            left join fetch b.household
            where b.room.id = :roomId and b.date between :from and :to
            """)
    List<Booking> findInRoom(@Param("roomId") Long roomId,
                             @Param("from") LocalDate from,
                             @Param("to") LocalDate to);

    /** A household's bookings from a date on. Few rows, so "has it started yet" is checked in Java. */
    @Query("""
            select b from Booking b
            join fetch b.room
            where b.household.id = :householdId and b.date >= :from
            """)
    List<Booking> findForHouseholdFrom(@Param("householdId") Long householdId,
                                       @Param("from") LocalDate from);

    /** Every room over a span of days, for the board's overview. */
    @Query("""
            select b from Booking b
            join fetch b.room
            left join fetch b.household
            where b.date between :from and :to
            """)
    List<Booking> findAllBetween(@Param("from") LocalDate from, @Param("to") LocalDate to);
}
