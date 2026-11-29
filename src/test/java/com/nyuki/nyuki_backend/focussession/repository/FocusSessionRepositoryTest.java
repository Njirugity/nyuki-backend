package com.nyuki.nyuki_backend.focussession.repository;

import com.nyuki.nyuki_backend.NyukiBackendApplication;
import com.nyuki.nyuki_backend.common.enums.Priority;
import com.nyuki.nyuki_backend.common.enums.ProgressStatus;
import com.nyuki.nyuki_backend.focussession.entity.FocusSession;
import com.nyuki.nyuki_backend.schedule.entity.Schedule;
import com.nyuki.nyuki_backend.tasks.entity.Task;
import com.nyuki.nyuki_backend.users.entity.Users;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.test.context.ContextConfiguration;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@ContextConfiguration(classes = NyukiBackendApplication.class)
class FocusSessionRepositoryTest {
    @Autowired
    private FocusSessionRepository focusSessionRepository;
    @Autowired
    private TestEntityManager testEntityManager;

    private Users user;
    private Users user2;
    private Task task;
    private Schedule morning;
    private Schedule evening;
    private final Pageable pageable = PageRequest.of(0, 10);

    @BeforeEach
    void setUp(){
        Instant now = Instant.now();
        user = testEntityManager.persistAndFlush(createUser("Kelvin", "kelvin@nyuki.com"));
        user2 = testEntityManager.persistAndFlush(createUser("Njeri", "njeri@nyuki.com"));
        task = createTask("Morning run", user);
        morning = createSchedule(task, user, now.minus(3, ChronoUnit.HOURS));
        evening = createSchedule(task, user, now.plus(8, ChronoUnit.HOURS));
        Task njerisTask = createTask("Piano", user2);
        Schedule njerisSchedule = createSchedule(njerisTask, user2, now);

        createSession(morning, user, now.minus(3, ChronoUnit.HOURS), ProgressStatus.COMPLETED);
        createSession(morning, user, now.minus(2, ChronoUnit.HOURS), ProgressStatus.CANCELLED);
        createSession(evening, user, now.minus(10, ChronoUnit.MINUTES), ProgressStatus.ACTIVE);
        createSession(njerisSchedule, user2, now, ProgressStatus.ACTIVE);
        testEntityManager.clear();
    }

    private Users createUser(String userName, String email){
        Users u = new Users();
        u.setUserName(userName);
        u.setEmail(email);
        u.setPassword("Password12!");
        return u;
    }

    private Task createTask(String title, Users owner){
        Task t = new Task();
        t.setTitle(title);
        t.setStatus(ProgressStatus.ACTIVE);
        t.setPriority(Priority.MEDIUM);
        t.setOwner(owner);
        return testEntityManager.persistAndFlush(t);
    }

    private Schedule createSchedule(Task task, Users owner, Instant start){
        Schedule s = new Schedule();
        s.setTask(task);
        s.setOwner(owner);
        s.setStartDateTime(start);
        return testEntityManager.persistAndFlush(s);
    }

    private void createSession(Schedule schedule, Users owner, Instant startedAt, ProgressStatus status){
        FocusSession f = new FocusSession();
        f.setSchedule(schedule);
        f.setTask(schedule.getTask());
        f.setOwner(owner);
        f.setStartedAt(startedAt);
        f.setStatus(status);
        f.setPausedSeconds(0L);
        testEntityManager.persistAndFlush(f);
    }

    @Test
    void searchByOwner_noFilters_newestFirst() {
        Page<FocusSession> result = focusSessionRepository.searchByOwner(user.getEmail(), null, null, null, pageable);

        assertEquals(3, result.getTotalElements());
        List<ProgressStatus> statuses = result.getContent().stream().map(FocusSession::getStatus).toList();
        assertEquals(List.of(ProgressStatus.ACTIVE, ProgressStatus.CANCELLED, ProgressStatus.COMPLETED), statuses);
    }

    @Test
    void searchByOwner_filtersBySchedule() {
        Page<FocusSession> result = focusSessionRepository.searchByOwner(user.getEmail(), morning.getId(), null, null, pageable);
        assertEquals(2, result.getTotalElements());
    }

    @Test
    void searchByOwner_filtersByTaskAndStatus() {
        Page<FocusSession> result = focusSessionRepository.searchByOwner(
                user.getEmail(), null, task.getId(), ProgressStatus.ACTIVE, pageable);
        assertEquals(1, result.getTotalElements());
        assertEquals(evening.getId(), result.getContent().get(0).getSchedule().getId());
    }

    @Test
    void findByIdAndOwnerEmail_rejectsOtherOwner() {
        FocusSession session = focusSessionRepository.searchByOwner(user.getEmail(), null, null, null, pageable).getContent().get(0);

        assertTrue(focusSessionRepository.findByIdAndOwnerEmail(session.getId(), user.getEmail()).isPresent());
        assertTrue(focusSessionRepository.findByIdAndOwnerEmail(session.getId(), user2.getEmail()).isEmpty());
    }
}
