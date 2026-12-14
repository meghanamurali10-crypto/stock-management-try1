package com.college.inventory.security;

import com.college.inventory.entity.User;
import com.college.inventory.entity.enums.UserStatus;
import com.college.inventory.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class CustomUserDetailsService implements UserDetailsService {

    private final UserRepository userRepository;

    @Override
    @Transactional(readOnly = true)
    public UserDetails loadUserByUsername(String username) throws UsernameNotFoundException {
        User user = userRepository.findByUsername(username)
            .orElseThrow(() -> new UsernameNotFoundException("User not found: " + username));
        if (user.getStatus() != UserStatus.ACTIVE) {
            throw new DisabledException("User account is inactive: " + username);
        }
        // Touch department to initialize inside transaction
        user.getDepartment().getCode();
        return new CustomUserDetails(user);
    }
}
