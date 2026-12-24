package com.mitienda.catalog.web;

import java.util.List;

import com.mitienda.catalog.domain.Category;
import com.mitienda.catalog.service.CategoryService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/categories")
public class CategoryController {

	private final CategoryService categoryService;

	public CategoryController(CategoryService categoryService) {
		this.categoryService = categoryService;
	}

	@GetMapping
	public List<CategoryResponse> list() {
		return categoryService.list().stream().map(CategoryController::toResponse).toList();
	}

	private static CategoryResponse toResponse(Category category) {
		return new CategoryResponse(category.getId(), category.getName());
	}

	public record CategoryResponse(long id, String name) {
	}

}
