package com.phoneshop.security;

import com.phoneshop.entity.User;
import com.phoneshop.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.*;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.stream.Stream;

@Service
@RequiredArgsConstructor
public class UserDetailsServiceImpl implements UserDetailsService {

    private final UserRepository userRepository;

    @Override
    public UserDetails loadUserByUsername(String email) throws UsernameNotFoundException {
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new UsernameNotFoundException("User not found with email: " + email));

        return new org.springframework.security.core.userdetails.User(
                user.getEmail(),
                user.getPassword(),
                user.getIsActive(),
                true, true, true,
                rolesFor(user)
        );
    }

    /** SUPERUSER gets ROLE_ADMIN so existing @PreAuthorize("hasRole('ADMIN')") still applies */
    private static List<SimpleGrantedAuthority> rolesFor(User user) {
        if (user.getRole() == User.Role.SUPERUSER) {
            return Stream.of("ROLE_SUPERUSER", "ROLE_ADMIN")
                    .map(SimpleGrantedAuthority::new)
                    .toList();
        }
        return List.of(new SimpleGrantedAuthority("ROLE_" + user.getRole().name()));
    }
}
