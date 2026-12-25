package com.store;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.store.user.Role;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

class CategoryTest extends AbstractOrderTest {

    private static List<String> texts(JsonNode array) {
        List<String> out = new ArrayList<>();
        array.forEach(n -> out.add(n.asString()));
        return out;
    }

    private long count(String manager, String name) throws Exception {
        for (JsonNode c : call(get("/api/admin/categories"), manager, null, 200)) {
            if (c.get("name").asString().equals(name)) {
                return c.get("productCount").asLong();
            }
        }
        return -1;
    }

    @Test
    void managersAddRenameAndDeleteCategories() throws Exception {
        String manager = bearer(Role.MANAGER);
        String name = unique("Toys");
        String body = "{\"name\":\"%s\"}";
        long id = call(post("/api/admin/categories"), manager, body.formatted(" " + name + " "), 201).get("id").asLong();
        assertThat(count(manager, name)).isZero();
        assertError(call(post("/api/admin/categories"), manager, body.formatted(name.toUpperCase()), 409), "CATEGORY_EXISTS");
        long other = call(post("/api/admin/categories"), manager, body.formatted(unique("Other")), 201).get("id").asLong();
        assertError(call(put("/api/admin/categories/" + other), manager, body.formatted(name), 409), "CATEGORY_EXISTS");

        String product = unique("Ball");
        call(post("/api/admin/products"), manager, "{\"name\":\"%s\",\"categories\":[\"%s\"],\"regularPrice\":10,\"costPrice\":1,\"stock\":1}"
                .formatted(product, name), 201);
        String renamed = unique("Games");
        call(put("/api/admin/categories/" + id), manager, body.formatted(renamed), 200);
        JsonNode found = call(get("/api/products").param("category", renamed), null, null, 200);
        assertThat(found.get("content").get(0).get("name").asString()).isEqualTo(product);

        assertError(call(delete("/api/admin/categories/" + id), manager, null, 409), "CATEGORY_IN_USE");
        mvc.perform(delete("/api/admin/categories/" + other).header("Authorization", manager))
                .andExpect(status().isNoContent());
        call(delete("/api/admin/categories/" + other), manager, null, 404);
    }

    @Test
    void aProductHasSeveralCategoriesAndNewOnesAreCreated() throws Exception {
        String manager = bearer(Role.MANAGER);
        String first = unique("Garden");
        String second = unique("Gifts");
        String body = "{\"name\":\"%s\",\"categories\":[%s],\"regularPrice\":10,\"costPrice\":1,\"stock\":1}";
        String name = unique("Pot");
        JsonNode pot = call(post("/api/admin/products"), manager,
                body.formatted(name, "\"" + first + "\",\"" + second + "\""), 201);
        assertThat(texts(pot.get("categories"))).containsExactlyInAnyOrder(first, second);
        // the same name in another letter case is the same category
        JsonNode other = call(post("/api/admin/products"), manager,
                body.formatted(unique("Pan"), "\" " + first.toUpperCase() + " \""), 201);
        assertThat(texts(other.get("categories"))).containsExactly(first);
        assertThat(count(manager, first)).isEqualTo(2);
        assertThat(count(manager, second)).isEqualTo(1);
        assertThat(texts(call(get("/api/products/categories"), null, null, 200))).contains(first, second);
        JsonNode found = call(get("/api/products").param("category", second), null, null, 200);
        assertThat(found.get("totalElements").asInt()).isEqualTo(1);
        assertThat(found.get("content").get(0).get("name").asString()).isEqualTo(name);
        call(post("/api/admin/products"), manager, body.formatted(unique("None"), ""), 400);
    }
}
