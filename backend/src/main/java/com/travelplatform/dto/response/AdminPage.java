package com.travelplatform.dto.response;

import com.travelplatform.exception.BadRequestException;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;

public record AdminPage<T>(List<T> items, int totalPages) {
    public static PageRequest request(int page) {
        if (page < 0) throw new BadRequestException("Page must be zero or greater");
        return PageRequest.of(page, 20, Sort.Direction.DESC, "id");
    }

    public static <T> AdminPage<T> from(Page<T> page) {
        return new AdminPage<>(page.getContent(), page.getTotalPages());
    }
}
