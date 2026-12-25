package com.store.product;

import com.store.common.AuditService;
import com.store.common.ConflictException;
import com.store.common.NotFoundException;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class CategoryService {

    private final CategoryRepository categories;
    private final AuditService audit;

    public CategoryService(CategoryRepository categories, AuditService audit) {
        this.categories = categories;
        this.audit = audit;
    }

    @Transactional(readOnly = true)
    public List<CategoryController.CategoryDto> list() {
        return categories.findAllWithCounts();
    }

    public CategoryController.CategoryDto create(String name, long actorId) {
        requireFree(name.trim(), null);
        Category c = new Category();
        c.setName(name.trim());
        categories.saveAndFlush(c);
        audit.record(actorId, "CATEGORY_CREATED", "CATEGORY", c.getId(), c.getName());
        return dto(c);
    }

    public CategoryController.CategoryDto rename(long id, String name, long actorId) {
        Category c = find(id);
        requireFree(name.trim(), id);
        audit.record(actorId, "CATEGORY_RENAMED", "CATEGORY", id, c.getName() + " -> " + name.trim());
        c.setName(name.trim());
        categories.flush();
        return dto(c);
    }

    /** Only an unused one: every product keeps at least one category. The foreign key covers a parallel change. */
    public void delete(long id, long actorId) {
        Category c = find(id);
        long used = categories.countProducts(id);
        if (used > 0) {
            throw new ConflictException("CATEGORY_IN_USE", "\"" + c.getName() + "\" is used by " + used
                    + (used == 1 ? " product" : " products") + "; choose another category there first");
        }
        audit.record(actorId, "CATEGORY_DELETED", "CATEGORY", id, c.getName());
        categories.delete(c);
        categories.flush();
    }

    private void requireFree(String name, Long ownId) {
        Category other = categories.findByName(name);
        if (other != null && !other.getId().equals(ownId)) {
            throw new ConflictException("CATEGORY_EXISTS", "The category \"" + other.getName() + "\" already exists");
        }
    }

    private Category find(long id) {
        return categories.findById(id).orElseThrow(() -> new NotFoundException("Category not found"));
    }

    private CategoryController.CategoryDto dto(Category c) {
        return new CategoryController.CategoryDto(c.getId(), c.getName(), categories.countProducts(c.getId()));
    }
}
