package com.nyuki.nyuki_backend.common.jwt;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class JwtAuthenticationFilterTest {

    @Mock
    private JwtUtil jwtUtil;
    @Mock
    private UserDetailsService userDetailsService;
    @InjectMocks
    private JwtAuthenticationFilter filter;

    @AfterEach
    void clearContext(){
        SecurityContextHolder.clearContext();
    }

    private MockHttpServletRequest request(String path){
        MockHttpServletRequest request = new MockHttpServletRequest("GET", path);
        request.setServletPath(path);
        return request;
    }

    @Test
    void validToken_AuthenticatesRequest() throws Exception {
        MockHttpServletRequest request = request("/api/v1/goals");
        MockFilterChain chain = new MockFilterChain();
        when(jwtUtil.getTokenFromHeader(request)).thenReturn("good");
        when(jwtUtil.validateJwtToken("good")).thenReturn(true);
        when(jwtUtil.getUsernameFromToken("good")).thenReturn("kelvin@nyuki.com");
        when(userDetailsService.loadUserByUsername("kelvin@nyuki.com"))
                .thenReturn(User.withUsername("kelvin@nyuki.com").password("x").authorities(List.of()).build());

        filter.doFilter(request, new MockHttpServletResponse(), chain);

        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        assertNotNull(auth);
        assertEquals("kelvin@nyuki.com", auth.getName());
        assertNotNull(chain.getRequest(), "filter chain must continue");
    }

    @Test
    void invalidToken_LeavesRequestAnonymous() throws Exception {
        MockHttpServletRequest request = request("/api/v1/goals");
        MockFilterChain chain = new MockFilterChain();
        when(jwtUtil.getTokenFromHeader(request)).thenReturn("bad");
        when(jwtUtil.validateJwtToken("bad")).thenReturn(false);

        filter.doFilter(request, new MockHttpServletResponse(), chain);

        assertNull(SecurityContextHolder.getContext().getAuthentication());
        assertNotNull(chain.getRequest());
        verifyNoInteractions(userDetailsService);
    }

    @Test
    void missingHeader_LeavesRequestAnonymous() throws Exception {
        MockHttpServletRequest request = request("/api/v1/goals");
        MockFilterChain chain = new MockFilterChain();
        when(jwtUtil.getTokenFromHeader(request)).thenReturn(null);

        filter.doFilter(request, new MockHttpServletResponse(), chain);

        assertNull(SecurityContextHolder.getContext().getAuthentication());
        assertNotNull(chain.getRequest());
    }

    @Test
    void tokenForDeletedUser_DoesNotBreakChain() throws Exception {
        MockHttpServletRequest request = request("/api/v1/goals");
        MockFilterChain chain = new MockFilterChain();
        when(jwtUtil.getTokenFromHeader(request)).thenReturn("good");
        when(jwtUtil.validateJwtToken("good")).thenReturn(true);
        when(jwtUtil.getUsernameFromToken("good")).thenReturn("ghost@nyuki.com");
        when(userDetailsService.loadUserByUsername("ghost@nyuki.com")).thenThrow(new UsernameNotFoundException("User not found"));

        filter.doFilter(request, new MockHttpServletResponse(), chain);

        assertNull(SecurityContextHolder.getContext().getAuthentication());
        assertNotNull(chain.getRequest());
    }

    @Test
    void authEndpoints_AreSkipped() throws Exception {
        MockHttpServletRequest request = request("/api/v1/auth/login");
        MockFilterChain chain = new MockFilterChain();

        filter.doFilter(request, new MockHttpServletResponse(), chain);

        verify(jwtUtil, never()).getTokenFromHeader(any());
        assertNotNull(chain.getRequest());
    }
}
