package com.nyuki.nyuki_backend.auth.service.impl;

import com.nyuki.nyuki_backend.auth.dto.AuthResponseDto;
import com.nyuki.nyuki_backend.auth.dto.LoginRequestDto;
import com.nyuki.nyuki_backend.common.exceptions.UserExistsException;
import com.nyuki.nyuki_backend.common.jwt.JwtUtil;
import com.nyuki.nyuki_backend.users.dto.CreateUserDto;
import com.nyuki.nyuki_backend.users.dto.UserListDto;
import com.nyuki.nyuki_backend.users.service.UsersService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AuthServiceImplTest {

    @Mock
    private UsersService usersService;
    @Mock
    private AuthenticationManager authenticationManager;
    @Mock
    private UserDetailsService userDetailsService;
    @Mock
    private JwtUtil jwtUtil;
    @InjectMocks
    private AuthServiceImpl authService;

    private final UserListDto kelvin = new UserListDto("Kelvin", "kelvin@nyuki.com");
    private final UserDetails kelvinDetails = User.withUsername("kelvin@nyuki.com")
            .password("hashed").authorities(List.of()).build();

    @Test
    void register_CreatesUserAndReturnsToken() {
        CreateUserDto dto = new CreateUserDto("Kelvin", "kelvin@nyuki.com", "demo1234#");
        when(usersService.create(dto)).thenReturn(kelvin);
        when(userDetailsService.loadUserByUsername("kelvin@nyuki.com")).thenReturn(kelvinDetails);
        when(jwtUtil.generateToken(kelvinDetails)).thenReturn("jwt-token");

        AuthResponseDto result = authService.register(dto);

        assertEquals("jwt-token", result.token());
        assertEquals(kelvin, result.user());
    }

    @Test
    void register_PropagatesUserExists() {
        CreateUserDto dto = new CreateUserDto("Kelvin", "kelvin@nyuki.com", "demo1234#");
        when(usersService.create(dto)).thenThrow(new UserExistsException("User with this email already exists"));

        assertThrows(UserExistsException.class, () -> authService.register(dto));
        verifyNoInteractions(jwtUtil);
    }

    @Test
    void login_AuthenticatesAndReturnsToken() {
        Authentication auth = new UsernamePasswordAuthenticationToken(kelvinDetails, null, List.of());
        when(authenticationManager.authenticate(any())).thenReturn(auth);
        when(usersService.getUserByEmail("kelvin@nyuki.com")).thenReturn(kelvin);
        when(jwtUtil.generateToken(kelvinDetails)).thenReturn("jwt-token");

        AuthResponseDto result = authService.login(new LoginRequestDto("kelvin@nyuki.com", "demo1234#"));

        assertEquals("jwt-token", result.token());
        assertEquals(kelvin, result.user());
        verify(authenticationManager).authenticate(argThat(a ->
                "kelvin@nyuki.com".equals(a.getPrincipal()) && "demo1234#".equals(a.getCredentials())));
    }

    @Test
    void login_PropagatesBadCredentials() {
        when(authenticationManager.authenticate(any())).thenThrow(new BadCredentialsException("bad"));

        assertThrows(BadCredentialsException.class,
                () -> authService.login(new LoginRequestDto("kelvin@nyuki.com", "wrong")));
        verifyNoInteractions(jwtUtil, usersService);
    }
}
