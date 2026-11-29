package com.nyuki.nyuki_backend.common.utils;

import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class PageResponseTest {

    @Test
    void from_CopiesPageMetadata() {
        Page<String> page = new PageImpl<>(List.of("a", "b"), PageRequest.of(1, 2), 5);

        PageResponse<String> response = PageResponse.from(page);

        assertEquals(List.of("a", "b"), response.content());
        assertEquals(1, response.page());
        assertEquals(2, response.size());
        assertEquals(5, response.totalElements());
        assertEquals(3, response.totalPages());
        assertFalse(response.last());
    }

    @Test
    void from_LastPage() {
        Page<String> page = new PageImpl<>(List.of("e"), PageRequest.of(2, 2), 5);

        assertTrue(PageResponse.from(page).last());
    }

    @Test
    void from_EmptyPage() {
        PageResponse<String> response = PageResponse.from(Page.empty());

        assertTrue(response.content().isEmpty());
        assertEquals(0, response.totalElements());
        assertTrue(response.last());
    }
}
