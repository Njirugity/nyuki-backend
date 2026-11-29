package com.nyuki.nyuki_backend.schedule.repository;

import com.nyuki.nyuki_backend.NyukiBackendApplication;
import com.nyuki.nyuki_backend.analytics.dto.UpcomingScheduleDto;
import com.nyuki.nyuki_backend.common.enums.Priority;
import com.nyuki.nyuki_backend.common.enums.ProgressStatus;
import com.nyuki.nyuki_backend.goals.entity.Goal;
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
import org.springframework.test.context.ContextConfiguration;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@ContextConfiguration(classes = NyukiBackendApplication.class)
class ScheduleRepositoryTest {
    @Autowired
    private ScheduleRepository scheduleRepository;
    @Autowired
    private TestEntityManager testEntityManager;

    private Users user;
    private Users user2;
    private Goal goal;
    private Task run;
    private Task gym;
    private Instant now;

    @BeforeEach
    void setUp(){
        now = Instant.now();
        user = testEntityManager.persistAndFlush(createUser("Kelvin", "kelvin@nyuki.com"));
        user2 = testEntityManager.persistAndFlush(createUser("Njeri", "njeri@nyuki.com"));
        Goal g = new Goal();
        g.setTitle("Get fit");
        g.setStatus(ProgressStatus.ACTIVE);
        g.setPriority(Priority.HIGH);
        g.setOwner(user);
        goal = testEntityManager.persistAndFlush(g);

        run = createTask("Morning run", ProgressStatus.ACTIVE, user, goal);
        gym = createTask("Gym session", ProgressStatus.NOT_STARTED, user, null);
    }

    private Users createUser(String userName, String email){
        Users u = new Users();
        u.setUserName(userName);
        u.setEmail(email);
        u.setPassword("Password12!");
        return u;
    }

    private Task createTask(String title, ProgressStatus status, Users owner, Goal goal){
        Task t = new Task();
        t.setTitle(title);
        t.setStatus(status);
        t.setPriority(Priority.MEDIUM);
        t.setOwner(owner);
        t.setGoal(goal);
        return testEntityManager.persistAndFlush(t);
    }

    private Schedule createSchedule(Task task, Users owner, Instant start){
        Schedule s = new Schedule();
        s.setTask(task);
        s.setOwner(owner);
        s.setStartDateTime(start);
        s.setEndDateTime(start.plus(1, ChronoUnit.HOURS));
        return testEntityManager.persistAndFlush(s);
    }

    @Test
    void listSchedules_filtersByOwnerAndTask() {
        createSchedule(run, user, now);
        createSchedule(run, user, now.plus(1, ChronoUnit.DAYS));
        createSchedule(gym, user, now);
        createSchedule(createTask("Piano", ProgressStatus.ACTIVE, user2, null), user2, now);
        testEntityManager.clear();

        Page<Schedule> all = scheduleRepository.listSchedules(user.getEmail(), null, PageRequest.of(0, 10));
        Page<Schedule> runOnly = scheduleRepository.listSchedules(user.getEmail(), run.getId(), PageRequest.of(0, 10));

        assertEquals(3, all.getTotalElements());
        assertEquals(2, runOnly.getTotalElements());
        assertTrue(runOnly.getContent().stream().allMatch(s -> s.getTask().getId().equals(run.getId())));
    }

    @Test
    void findByIdAndOwnerEmail_rejectsOtherOwner() {
        Schedule s = createSchedule(run, user, now);

        assertTrue(scheduleRepository.findByIdAndOwnerEmail(s.getId(), user.getEmail()).isPresent());
        assertTrue(scheduleRepository.findByIdAndOwnerEmail(s.getId(), user2.getEmail()).isEmpty());
    }

    @Test
    void findUpcomingSchedulesWithinWindow_onlyIncludesWindowAndUnfinishedTasks() {
        Task done = createTask("Finished task", ProgressStatus.COMPLETED, user, null);
        createSchedule(gym, user, now.plus(40, ChronoUnit.MINUTES));
        createSchedule(run, user, now.plus(10, ChronoUnit.MINUTES));
        createSchedule(run, user, now.minus(10, ChronoUnit.MINUTES));   // already started
        createSchedule(run, user, now.plus(2, ChronoUnit.HOURS));       // outside window
        createSchedule(done, user, now.plus(20, ChronoUnit.MINUTES));   // task completed
        testEntityManager.clear();

        List<UpcomingScheduleDto> result = scheduleRepository.findUpcomingSchedulesWithinWindow(
                user.getEmail(), now, now.plus(1, ChronoUnit.HOURS));

        assertEquals(2, result.size());
        assertEquals("Morning run", result.get(0).taskTitle());
        assertEquals("Get fit", result.get(0).goalTitle());
        assertEquals("Gym session", result.get(1).taskTitle());
        assertNull(result.get(1).goalTitle());
    }

    @Test
    void deletingTask_cascadesToSchedules() {
        Schedule s = createSchedule(gym, user, now);
        testEntityManager.getEntityManager()
                .createQuery("DELETE FROM Task t WHERE t.id = :id")
                .setParameter("id", gym.getId())
                .executeUpdate();
        testEntityManager.clear();

        assertTrue(scheduleRepository.findById(s.getId()).isEmpty());
    }
}
