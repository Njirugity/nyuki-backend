package com.nyuki.nyuki_backend.users.service.impl;

import com.nyuki.nyuki_backend.common.exceptions.UserExistsException;
import com.nyuki.nyuki_backend.common.exceptions.UserNotFoundException;
import com.nyuki.nyuki_backend.users.dto.CreateUserDto;
import com.nyuki.nyuki_backend.users.dto.UserListDto;
import com.nyuki.nyuki_backend.users.entity.Users;
import com.nyuki.nyuki_backend.users.mapper.UsersMapper;
import com.nyuki.nyuki_backend.users.mapper.UsersMapperImpl;
import com.nyuki.nyuki_backend.users.repository.UsersRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class UsersServiceImplTest {

    @Mock
    private UsersRepository usersRepository;
    @Spy
    private UsersMapper usersMapper = new UsersMapperImpl();
    @Mock
    private PasswordEncoder passwordEncoder;
    @InjectMocks
    private UsersServiceImpl usersService;

    private Users u1(){
        Users u = new Users();
        u.setUserName("Kelvin");
        u.setEmail("kelvin@nyuki.com");
        u.setPassword("hashed");
        return u;
    }

    @Test
    void create_EncodesPasswordAndSaves() {
        CreateUserDto dto = new CreateUserDto("Kelvin", "kelvin@nyuki.com", "demo1234#");
        when(usersRepository.existsByEmail("kelvin@nyuki.com")).thenReturn(false);
        when(usersRepository.existsByUserName("Kelvin")).thenReturn(false);
        when(passwordEncoder.encode("demo1234#")).thenReturn("hashed");

        UserListDto result = usersService.create(dto);

        ArgumentCaptor<Users> captor = ArgumentCaptor.forClass(Users.class);
        verify(usersRepository).save(captor.capture());
        Users saved = captor.getValue();
        assertEquals("hashed", saved.getPassword());
        assertEquals("kelvin@nyuki.com", saved.getEmail());
        assertEquals(new UserListDto("Kelvin", "kelvin@nyuki.com"), result);
    }

    @Test
    void create_ThrowsWhenEmailExists() {
        CreateUserDto dto = new CreateUserDto("Kelvin", "kelvin@nyuki.com", "demo1234#");
        when(usersRepository.existsByEmail("kelvin@nyuki.com")).thenReturn(true);

        UserExistsException e = assertThrows(UserExistsException.class, () -> usersService.create(dto));
        assertEquals("User with this email already exists", e.getMessage());
        verify(usersRepository, never()).save(any());
    }

    @Test
    void create_ThrowsWhenUserNameTaken() {
        CreateUserDto dto = new CreateUserDto("Kelvin", "kelvin@nyuki.com", "demo1234#");
        when(usersRepository.existsByEmail("kelvin@nyuki.com")).thenReturn(false);
        when(usersRepository.existsByUserName("Kelvin")).thenReturn(true);

        UserExistsException e = assertThrows(UserExistsException.class, () -> usersService.create(dto));
        assertEquals("User name is already taken", e.getMessage());
        verify(usersRepository, never()).save(any());
        verifyNoInteractions(passwordEncoder);
    }

    @Test
    void getUser_ReturnsDto() {
        UUID id = UUID.randomUUID();
        when(usersRepository.findById(id)).thenReturn(Optional.of(u1()));

        assertEquals(new UserListDto("Kelvin", "kelvin@nyuki.com"), usersService.getUser(id));
    }

    @Test
    void getUser_ThrowsWhenMissing() {
        UUID id = UUID.randomUUID();
        when(usersRepository.findById(id)).thenReturn(Optional.empty());

        assertThrows(UserNotFoundException.class, () -> usersService.getUser(id));
    }

    @Test
    void getUserByEmail_ReturnsDto() {
        when(usersRepository.findByEmail("kelvin@nyuki.com")).thenReturn(Optional.of(u1()));

        assertEquals("Kelvin", usersService.getUserByEmail("kelvin@nyuki.com").userName());
    }

    @Test
    void getUserByEmail_ThrowsWhenMissing() {
        when(usersRepository.findByEmail("ghost@nyuki.com")).thenReturn(Optional.empty());

        assertThrows(UserNotFoundException.class, () -> usersService.getUserByEmail("ghost@nyuki.com"));
    }
}
