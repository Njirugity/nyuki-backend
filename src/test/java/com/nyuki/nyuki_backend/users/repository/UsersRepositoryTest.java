package com.nyuki.nyuki_backend.users.repository;

import com.nyuki.nyuki_backend.NyukiBackendApplication;
import com.nyuki.nyuki_backend.users.entity.Users;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.ContextConfiguration;

import static org.junit.jupiter.api.Assertions.*;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@ContextConfiguration(classes = NyukiBackendApplication.class)
class UsersRepositoryTest {
    @Autowired
    private UsersRepository usersRepository;
    @Autowired
    private TestEntityManager testEntityManager;

    @BeforeEach
    void setUp(){
        testEntityManager.persistAndFlush(createUser("Kelvin", "kelvin@nyuki.com"));
        testEntityManager.clear();
    }

    private Users createUser(String userName, String email){
        Users u = new Users();
        u.setUserName(userName);
        u.setEmail(email);
        u.setPassword("Password12!");
        return u;
    }

    @Test
    void findByEmail() {
        assertEquals("Kelvin", usersRepository.findByEmail("kelvin@nyuki.com").orElseThrow().getUserName());
        assertTrue(usersRepository.findByEmail("ghost@nyuki.com").isEmpty());
    }

    @Test
    void existsByEmailAndUserName() {
        assertTrue(usersRepository.existsByEmail("kelvin@nyuki.com"));
        assertFalse(usersRepository.existsByEmail("njeri@nyuki.com"));
        assertTrue(usersRepository.existsByUserName("Kelvin"));
        assertFalse(usersRepository.existsByUserName("Njeri"));
    }

    @Test
    void duplicateEmail_isRejectedByDatabase() {
        assertThrows(DataIntegrityViolationException.class,
                () -> usersRepository.saveAndFlush(createUser("Kelvin2", "kelvin@nyuki.com")));
    }

    @Test
    void duplicateUserName_isRejectedByDatabase() {
        assertThrows(DataIntegrityViolationException.class,
                () -> usersRepository.saveAndFlush(createUser("Kelvin", "other@nyuki.com")));
    }
}
