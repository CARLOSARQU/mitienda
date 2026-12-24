package com.mitienda.catalog.service;

import java.time.Instant;
import java.util.List;

import com.mitienda.catalog.domain.Category;
import com.mitienda.catalog.repo.CategoryRepository;
import com.mitienda.shared.web.NotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Category operations shared by shop products and the master catalog.
 */
@Service
@Transactional
public class CategoryService {

	private final CategoryRepository categoryRepository;

	public CategoryService(CategoryRepository categoryRepository) {
		this.categoryRepository = categoryRepository;
	}

	/**
	 * Lists all categories ordered by name.
	 * @return all categories ordered by name ascending
	 */
	@Transactional(readOnly = true)
	public List<Category> list() {
		return categoryRepository.findAllByOrderByNameAsc();
	}

	/**
	 * Creates a category.
	 * @param name the category name
	 * @return the saved category
	 * @throws IllegalArgumentException if the name is blank or already exists
	 * ignoring case
	 */
	public Category create(String name) {
		String normalizedName = normalizeName(name);
		if (categoryRepository.existsByNameIgnoreCase(normalizedName)) {
			throw new IllegalArgumentException("A category with this name already exists");
		}
		Category category = new Category(normalizedName);
		Instant now = Instant.now();
		category.setCreatedAt(now);
		category.setUpdatedAt(now);
		return categoryRepository.save(category);
	}

	/**
	 * Renames a category.
	 * @param id the category id
	 * @param name the new category name
	 * @return the saved category
	 * @throws NotFoundException if the category does not exist
	 * @throws IllegalArgumentException if the name is blank or already exists
	 * ignoring case on another category
	 */
	public Category update(long id, String name) {
		String normalizedName = normalizeName(name);
		Category category = categoryRepository.findById(id)
				.orElseThrow(() -> new NotFoundException("Category not found"));
		if (categoryRepository.existsByNameIgnoreCaseAndIdNot(normalizedName, id)) {
			throw new IllegalArgumentException("A category with this name already exists");
		}
		category.setName(normalizedName);
		category.setUpdatedAt(Instant.now());
		return categoryRepository.save(category);
	}

	private static String normalizeName(String raw) {
		String name = raw == null ? "" : raw.trim();
		if (name.isEmpty()) {
			throw new IllegalArgumentException("Category name is required");
		}
		return name;
	}

}
