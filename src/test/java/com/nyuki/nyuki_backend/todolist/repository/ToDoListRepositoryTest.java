package com.nyuki.nyuki_backend.todolist.repository;

import com.nyuki.nyuki_backend.NyukiBackendApplication;
import com.nyuki.nyuki_backend.common.enums.Priority;
import com.nyuki.nyuki_backend.common.enums.ProgressStatus;
import com.nyuki.nyuki_backend.tasks.entity.Task;
import com.nyuki.nyuki_backend.todoitem.entity.ToDoItem;
import com.nyuki.nyuki_backend.todoitem.repository.ToDoItemRepository;
import com.nyuki.nyuki_backend.todolist.entity.ToDoList;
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

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@ContextConfiguration(classes = NyukiBackendApplication.class)
class ToDoListRepositoryTest {
    @Autowired
    private ToDoListRepository toDoListRepository;
    @Autowired
    private ToDoItemRepository toDoItemRepository;
    @Autowired
    private TestEntityManager testEntityManager;

    private Users user;
    private Users user2;
    private Task task;
    private ToDoList packing;
    private ToDoList groceries;
    private final Pageable pageable = PageRequest.of(0, 10);

    @BeforeEach
    void setUp(){
        user = testEntityManager.persistAndFlush(createUser("Kelvin", "kelvin@nyuki.com"));
        user2 = testEntityManager.persistAndFlush(createUser("Njeri", "njeri@nyuki.com"));
        Task t = new Task();
        t.setTitle("Trip to Naivasha");
        t.setStatus(ProgressStatus.ACTIVE);
        t.setPriority(Priority.MEDIUM);
        t.setOwner(user);
        task = testEntityManager.persistAndFlush(t);

        packing = createList("Packing list", user, task);
        groceries = createList("Groceries", user, null);
        createList("Weekend chores", user, null);
        createList("Packing for Njeri", user2, null);

        createItem("Pack socks", false, packing);
        createItem("Pack shoes", true, packing);
        createItem("Pack tent", false, packing);
        createItem("Milk", false, groceries);
        testEntityManager.clear();
    }

    private Users createUser(String userName, String email){
        Users u = new Users();
        u.setUserName(userName);
        u.setEmail(email);
        u.setPassword("Password12!");
        return u;
    }

    private ToDoList createList(String title, Users owner, Task task){
        ToDoList l = new ToDoList();
        l.setTitle(title);
        l.setOwner(owner);
        l.setTask(task);
        return testEntityManager.persistAndFlush(l);
    }

    private void createItem(String description, boolean completed, ToDoList list){
        ToDoItem i = new ToDoItem();
        i.setDescription(description);
        i.setCompleted(completed);
        i.setToDoList(list);
        testEntityManager.persistAndFlush(i);
    }

    // ---- ToDoListRepository ----

    @Test
    void searchByOwner_returnsOwnListsNewestFirst() {
        List<String> titles = toDoListRepository.searchByOwner(user.getEmail(), null, null, pageable)
                .getContent().stream().map(ToDoList::getTitle).toList();
        assertEquals(List.of("Weekend chores", "Groceries", "Packing list"), titles);
    }

    @Test
    void searchByOwner_searchesTitleIgnoringCase() {
        Page<ToDoList> result = toDoListRepository.searchByOwner(user.getEmail(), "PACK", null, pageable);
        assertEquals(1, result.getTotalElements());
        assertEquals("Packing list", result.getContent().get(0).getTitle());
    }

    @Test
    void searchByOwner_filtersByTask() {
        Page<ToDoList> result = toDoListRepository.searchByOwner(user.getEmail(), null, task.getId(), pageable);
        assertEquals(1, result.getTotalElements());
    }

    @Test
    void findByIdAndOwnerEmail_rejectsOtherOwner() {
        assertTrue(toDoListRepository.findByIdAndOwnerEmail(packing.getId(), user.getEmail()).isPresent());
        assertTrue(toDoListRepository.findByIdAndOwnerEmail(packing.getId(), user2.getEmail()).isEmpty());
    }

    // ---- ToDoItemRepository ----

    @Test
    void findByToDoListOrderByCreatedAtAsc_returnsItemsInInsertionOrder() {
        List<String> items = toDoItemRepository.findByToDoListOrderByCreatedAtAsc(packing)
                .stream().map(ToDoItem::getDescription).toList();
        assertEquals(List.of("Pack socks", "Pack shoes", "Pack tent"), items);
    }

    @Test
    void findByToDoListAndCompleted_filtersOnCompletion() {
        assertEquals(1, toDoItemRepository.findByToDoListAndCompletedOrderByCreatedAtAsc(packing, true).size());
        assertEquals(2, toDoItemRepository.findByToDoListAndCompletedOrderByCreatedAtAsc(packing, false).size());
    }

    @Test
    void findByIdAndToDoList_rejectsItemFromAnotherList() {
        ToDoItem milk = toDoItemRepository.findByToDoListOrderByCreatedAtAsc(groceries).get(0);

        assertTrue(toDoItemRepository.findByIdAndToDoList(milk.getId(), groceries).isPresent());
        assertTrue(toDoItemRepository.findByIdAndToDoList(milk.getId(), packing).isEmpty());
    }

    @Test
    void deletingList_cascadesToItems() {
        testEntityManager.getEntityManager()
                .createQuery("DELETE FROM ToDoList l WHERE l.id = :id")
                .setParameter("id", packing.getId())
                .executeUpdate();
        testEntityManager.clear();

        assertEquals(1, toDoItemRepository.count());
    }
}
