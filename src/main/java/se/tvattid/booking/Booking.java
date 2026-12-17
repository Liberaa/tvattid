package se.tvattid.booking;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Objects;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import se.tvattid.household.Household;
import se.tvattid.room.LaundryRoom;
import se.tvattid.user.AppUser;

/** One slot in one laundry room on one day: booked by a household, or blocked by the board. */
@Entity
@Table(name = "booking", uniqueConstraints = @UniqueConstraint(
        name = "uq_booking_slot", columnNames = {"room_id", "booking_date", "slot"}))
public class Booking {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "room_id")
    private LaundryRoom room;

    @Column(name = "booking_date", nullable = false)
    private LocalDate date;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Slot slot;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private BookingKind kind;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "household_id")
    private Household household;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "created_by")
    private AppUser createdBy;

    @Column(length = 120)
    private String note;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected Booking() {
    }

    private Booking(LaundryRoom room, LocalDate date, Slot slot, BookingKind kind,
                    Household household, AppUser createdBy, String note, Instant createdAt) {
        this.room = Objects.requireNonNull(room);
        this.date = Objects.requireNonNull(date);
        this.slot = Objects.requireNonNull(slot);
        this.kind = kind;
        this.household = household;
        this.createdBy = createdBy;
        this.note = note;
        this.createdAt = createdAt;
    }

    public static Booking forHousehold(LaundryRoom room, LocalDate date, Slot slot,
                                       Household household, AppUser bookedBy, Instant now) {
        return new Booking(room, date, slot, BookingKind.BOOKING,
                Objects.requireNonNull(household), bookedBy, null, now);
    }

    public static Booking block(LaundryRoom room, LocalDate date, Slot slot,
                                AppUser boardMember, String reason, Instant now) {
        return new Booking(room, date, slot, BookingKind.BLOCKED, null, boardMember, reason, now);
    }

    public LocalDateTime start() {
        return slot.startOn(date);
    }

    /** True until the slot starts; after that it can no longer be booked or cancelled. */
    public boolean isUpcoming(LocalDateTime now) {
        return start().isAfter(now);
    }

    public boolean isBlocked() {
        return kind == BookingKind.BLOCKED;
    }

    public boolean belongsTo(Long householdId) {
        return household != null && household.getId().equals(householdId);
    }

    public Long getId() {
        return id;
    }

    public LaundryRoom getRoom() {
        return room;
    }

    public LocalDate getDate() {
        return date;
    }

    public Slot getSlot() {
        return slot;
    }

    public BookingKind getKind() {
        return kind;
    }

    public Household getHousehold() {
        return household;
    }

    public String getNote() {
        return note;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
