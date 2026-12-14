package com.g123.sfems.module.school.facility;

import com.g123.sfems.module.school.facility.FacilityTodoService.TodoItem;
import java.util.List;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** API danh sách "Cần hoàn thiện" về CSVC của một trường {@code /api/facility_todo/{schoolId}}. */
@RestController
@RequestMapping("/api/facility_todo")
public class FacilityTodoController {

    private final FacilityTodoService service;

    public FacilityTodoController(FacilityTodoService service) {
        this.service = service;
    }

    @GetMapping("/{schoolId}")
    @PreAuthorize("hasAuthority('rooms:read')")
    public List<TodoItem> get(@PathVariable Long schoolId) {
        return service.todo(schoolId);
    }
}
