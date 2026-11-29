package com.nyuki.nyuki_backend.comments.repository;

import com.nyuki.nyuki_backend.NyukiBackendApplication;
import com.nyuki.nyuki_backend.comments.entity.Comment;
import com.nyuki.nyuki_backend.common.enums.Priority;
import com.nyuki.nyuki_backend.common.enums.ProgressStatus;
import com.nyuki.nyuki_backend.tasks.entity.Task;
import com.nyuki.nyuki_backend.users.entity.Users;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.test.context.ContextConfiguration;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@ContextConfiguration(classes = NyukiBackendApplication.class)
class CommentsRepositoryTest {
    @Autowired
    private CommentsRepository commentsRepository;
    @Autowired
    private TestEntityManager testEntityManager;

    private Users user;
    private Users user2;
    private Task task;
    private Task otherTask;
    private Comment first;

    @BeforeEach
    void setUp(){
        user = testEntityManager.persistAndFlush(createUser("Kelvin", "kelvin@nyuki.com"));
        user2 = testEntityManager.persistAndFlush(createUser("Njeri", "njeri@nyuki.com"));
        task = createTask("Morning run");
        otherTask = createTask("Gym session");

        first = createComment("Started slow", user, task);
        createComment("Picked up pace", user2, task);
        createComment("Finished strong", user, task);
        createComment("Leg day", user, otherTask);
        testEntityManager.clear();
    }

    private Users createUser(String userName, String email){
        Users u = new Users();
        u.setUserName(userName);
        u.setEmail(email);
        u.setPassword("Password12!");
        return u;
    }

    private Task createTask(String title){
        Task t = new Task();
        t.setTitle(title);
        t.setStatus(ProgressStatus.ACTIVE);
        t.setPriority(Priority.LOW);
        t.setOwner(user);
        return testEntityManager.persistAndFlush(t);
    }

    private Comment createComment(String content, Users author, Task task){
        Comment c = new Comment();
        c.setContent(content);
        c.setAuthor(author);
        c.setTask(task);
        return testEntityManager.persistAndFlush(c);
    }

    @Test
    void findByTaskOrderByCreatedAtAsc_returnsTaskCommentsOldestFirst() {
        List<String> contents = commentsRepository.findByTaskOrderByCreatedAtAsc(task)
                .stream().map(Comment::getContent).toList();
        assertEquals(List.of("Started slow", "Picked up pace", "Finished strong"), contents);
    }

    @Test
    void findByIdAndAuthorEmail_onlyMatchesAuthor() {
        assertTrue(commentsRepository.findByIdAndAuthorEmail(first.getId(), user.getEmail()).isPresent());
        assertTrue(commentsRepository.findByIdAndAuthorEmail(first.getId(), user2.getEmail()).isEmpty());
    }

    @Test
    void auditing_setsCreatedAt() {
        Comment reloaded = commentsRepository.findById(first.getId()).orElseThrow();
        assertNotNull(reloaded.getCreatedAt());
        assertNotNull(reloaded.getUpdatedAt());
    }
}
