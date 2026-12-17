package se.tvattid.household;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** An apartment. Bookings belong to the household, so everyone living there shares them. */
@Entity
@Table(name = "household")
public class Household {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 10, unique = true)
    private String apartment;

    protected Household() {
    }

    public Household(String apartment) {
        this.apartment = apartment;
    }

    public Long getId() {
        return id;
    }

    public String getApartment() {
        return apartment;
    }
}
