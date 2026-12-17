package se.tvattid.security;

import java.util.Collection;
import java.util.List;

import org.springframework.security.core.CredentialsContainer;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import se.tvattid.household.Household;
import se.tvattid.user.AppUser;
import se.tvattid.user.Role;

/**
 * The logged-in user, as kept in the session. Holds what the pages need
 * (name, apartment) so no page has to load the user again. The password hash
 * is dropped as soon as the login has been checked.
 */
public final class CurrentUser implements UserDetails, CredentialsContainer {

    private final Long id;
    private final String email;
    private final String displayName;
    private final Role role;
    private final Long householdId;
    private final String apartment;
    private String password;

    public CurrentUser(Long id, String email, String password, String displayName,
                       Role role, Long householdId, String apartment) {
        this.id = id;
        this.email = email;
        this.password = password;
        this.displayName = displayName;
        this.role = role;
        this.householdId = householdId;
        this.apartment = apartment;
    }

    public static CurrentUser from(AppUser user) {
        Household household = user.getHousehold();
        return new CurrentUser(user.getId(), user.getEmail(), user.getPasswordHash(), user.getDisplayName(),
                user.getRole(), household == null ? null : household.getId(),
                household == null ? null : household.getApartment());
    }

    public Long id() {
        return id;
    }

    public String displayName() {
        return displayName;
    }

    public String firstName() {
        return displayName.split(" ")[0];
    }

    public Role role() {
        return role;
    }

    public boolean isAdmin() {
        return role == Role.ADMIN;
    }

    public Long householdId() {
        return householdId;
    }

    public String apartment() {
        return apartment;
    }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return List.of(new SimpleGrantedAuthority("ROLE_" + role.name()));
    }

    @Override
    public String getPassword() {
        return password;
    }

    @Override
    public String getUsername() {
        return email;
    }

    @Override
    public void eraseCredentials() {
        password = null;
    }
}
