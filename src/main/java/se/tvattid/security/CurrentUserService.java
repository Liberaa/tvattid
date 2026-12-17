package se.tvattid.security;

import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import se.tvattid.user.AppUserRepository;

/** Looks up a user by e-mail for Spring Security, at login and on every API call. */
@Service
public class CurrentUserService implements UserDetailsService {

    private final AppUserRepository users;

    public CurrentUserService(AppUserRepository users) {
        this.users = users;
    }

    @Override
    @Transactional(readOnly = true)
    public UserDetails loadUserByUsername(String email) {
        return users.findByEmailIgnoreCase(email.strip())
                .map(CurrentUser::from)
                .orElseThrow(() -> new UsernameNotFoundException("No user with that e-mail"));
    }
}
