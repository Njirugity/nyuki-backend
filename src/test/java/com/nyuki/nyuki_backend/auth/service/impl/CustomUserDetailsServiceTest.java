package com.nyuki.nyuki_backend.auth.service.impl;

import com.nyuki.nyuki_backend.users.entity.Users;
import com.nyuki.nyuki_backend.users.repository.UsersRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UsernameNotFoundException;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CustomUserDetailsServiceTest {

    @Mock
    private UsersRepository usersRepository;
    @InjectMocks
    private CustomUserDetailsService userDetailsService;

    @Test
    void loadUserByUsername_UsesEmailAsUsername() {
        Users u = new Users();
        u.setUserName("Kelvin");
        u.setEmail("kelvin@nyuki.com");
        u.setPassword("hashed");
        when(usersRepository.findByEmail("kelvin@nyuki.com")).thenReturn(Optional.of(u));

        UserDetails details = userDetailsService.loadUserByUsername("kelvin@nyuki.com");

        assertEquals("kelvin@nyuki.com", details.getUsername());
        assertEquals("hashed", details.getPassword());
        assertTrue(details.getAuthorities().isEmpty());
    }

    @Test
    void loadUserByUsername_ThrowsWhenMissing() {
        when(usersRepository.findByEmail("ghost@nyuki.com")).thenReturn(Optional.empty());

        assertThrows(UsernameNotFoundException.class, () -> userDetailsService.loadUserByUsername("ghost@nyuki.com"));
    }
}
