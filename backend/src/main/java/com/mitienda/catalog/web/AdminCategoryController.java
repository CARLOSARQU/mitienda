package com.mitienda.catalog.web;

import com.mitienda.catalog.domain.Category;
import com.mitienda.catalog.service.CategoryService;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/categories")
public class AdminCategoryController {

	private final CategoryService categoryService;

	public AdminCategoryController(CategoryService categoryService) {
		this.categoryService = categoryService;
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	public CategoryResponse create(@RequestBody CategoryBody body) {
		return toResponse(categoryService.create(body.name()));
	}

	@PutMapping("/{id}")
	public CategoryResponse update(@PathVariable long id, @RequestBody CategoryBody body) {
		return toResponse(categoryService.update(id, body.name()));
	}

	private static CategoryResponse toResponse(Category category) {
		return new CategoryResponse(category.getId(), category.getName());
	}

	public record CategoryBody(String name) {
	}

	public record CategoryResponse(long id, String name) {
	}

}
