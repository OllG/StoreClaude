package com.store;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.store.product.Product;
import com.store.product.ProductStatus;
import com.store.product.StockDelivery;
import com.store.product.StockDeliveryRepository;
import com.store.user.Role;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.transaction.annotation.Transactional;

class ProductDiscountIntegrationTest extends AbstractIntegrationTest {

    @Autowired StockDeliveryRepository deliveries;
    @Autowired jakarta.persistence.EntityManager em;

    private String discountBody(long productId, String type, String value, Instant from, Instant to) {
        return """
                {"productId":%d,"type":"%s","value":%s,"startsAt":"%s","endsAt":"%s"}"""
                .formatted(productId, type, value, from, to);
    }

    @Test
    void discountPriceIsAppliedAndOverlapRejected() throws Exception {
        Product p = createProduct(unique("Lamp"), "100.00", 10);
        String manager = bearer(Role.MANAGER);
        Instant now = clock.instant();

        mvc.perform(post("/api/admin/discounts").header("Authorization", manager)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(discountBody(p.getId(), "PERCENT", "25", now.minus(Duration.ofHours(1)),
                                now.plus(Duration.ofDays(1)))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.active").value(true))
                .andExpect(jsonPath("$.productName").value(p.getName()));

        mvc.perform(get("/api/products/" + p.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.regularPrice").value(100.00))
                .andExpect(jsonPath("$.price").value(75.00))
                .andExpect(jsonPath("$.discount.type").value("PERCENT"));

        mvc.perform(post("/api/admin/discounts").header("Authorization", manager)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(discountBody(p.getId(), "PRICE", "50", now, now.plus(Duration.ofDays(2)))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("DISCOUNT_OVERLAP"));

        // later, non-overlapping discount is fine; adjacent period too
        mvc.perform(post("/api/admin/discounts").header("Authorization", manager)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(discountBody(p.getId(), "PRICE", "50", now.plus(Duration.ofDays(1)),
                                now.plus(Duration.ofDays(2)))))
                .andExpect(status().isCreated());

        // the discounted product is on the home page
        mvc.perform(get("/api/home"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.discounted[?(@.id == %d)].price".formatted(p.getId())).value(75.00));
    }

    @Test
    void discountValidation() throws Exception {
        Product p = createProduct(unique("Chair"), "40.00", 3);
        String manager = bearer(Role.MANAGER);
        Instant now = clock.instant();
        Instant later = now.plus(Duration.ofDays(1));
        for (String[] bad : new String[][]{{"PERCENT", "0"}, {"PERCENT", "100"}, {"PRICE", "40"}, {"PRICE", "45.5"}}) {
            mvc.perform(post("/api/admin/discounts").header("Authorization", manager)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(discountBody(p.getId(), bad[0], bad[1], now, later)))
                    .andExpect(status().isBadRequest());
        }
        mvc.perform(post("/api/admin/discounts").header("Authorization", manager)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(discountBody(p.getId(), "PERCENT", "10", later, now)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void inactiveProductsAreHiddenFromTheShop() throws Exception {
        String name = unique("Hidden");
        Product p = createProduct(name, "10.00", 5);
        mvc.perform(get("/api/products").param("q", name))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1));

        mvc.perform(patch("/api/admin/products/" + p.getId() + "/status").header("Authorization", bearer(Role.MANAGER))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"INACTIVE\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("INACTIVE"));

        mvc.perform(get("/api/products").param("q", name))
                .andExpect(jsonPath("$.totalElements").value(0));
        mvc.perform(get("/api/products/" + p.getId()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
        // staff still see it
        mvc.perform(get("/api/admin/products").param("q", name).header("Authorization", bearer(Role.EMPLOYEE)))
                .andExpect(jsonPath("$.totalElements").value(1));
    }

    @Test
    void stockStateFollowsLowStockRule() throws Exception {
        Product low = createProduct(unique("Low"), "10.00", 5);
        Product out = createProduct(unique("Out"), "10.00", 0);
        Product ok = createProduct(unique("Ok"), "10.00", 6);
        mvc.perform(get("/api/products/" + low.getId())).andExpect(jsonPath("$.stockState").value("LOW"));
        mvc.perform(get("/api/products/" + out.getId())).andExpect(jsonPath("$.stockState").value("OUT"));
        mvc.perform(get("/api/products/" + ok.getId())).andExpect(jsonPath("$.stockState").value("IN_STOCK"));
    }

    @Test
    void restockIncrementsStockAndLogsDelivery() throws Exception {
        Product p = createProduct(unique("Restock"), "10.00", 2);
        mvc.perform(post("/api/admin/products/" + p.getId() + "/restock").header("Authorization", bearer(Role.EMPLOYEE))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"quantity\":7,\"note\":\"pallet 1\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.stock").value(9));
        mvc.perform(post("/api/admin/products/" + p.getId() + "/restock").header("Authorization", bearer(Role.EMPLOYEE))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"quantity\":0}"))
                .andExpect(status().isBadRequest());

        assertThat(productRepository.findById(p.getId()).orElseThrow().getStock()).isEqualTo(9);
        var log = deliveries.findByProductIdOrderByIdAsc(p.getId());
        assertThat(log).hasSize(1);
        StockDelivery d = log.getFirst();
        assertThat(d.getQuantity()).isEqualTo(7);
        assertThat(d.getNote()).isEqualTo("pallet 1");
    }

    @Test
    @Transactional
    void atomicStockQueriesAndPhaseOut() {
        Product p = createProduct(unique("Phase"), "10.00", 2);
        p.setStatus(ProductStatus.PHASING_OUT);
        productRepository.saveAndFlush(p);

        assertThat(productRepository.decrementStock(p.getId(), 3)).isZero();
        assertThat(productRepository.decrementStock(p.getId(), 2)).isEqualTo(1);
        assertThat(productRepository.decrementStock(p.getId(), 1)).isZero();
        assertThat(productRepository.deactivateIfSoldOut(p.getId())).isEqualTo(1);

        em.clear();
        Product reloaded = productRepository.findById(p.getId()).orElseThrow();
        assertThat(reloaded.getStock()).isZero();
        assertThat(reloaded.getSoldCount()).isEqualTo(2);
        assertThat(reloaded.getStatus()).isEqualTo(ProductStatus.INACTIVE);
        // INACTIVE products cannot be decremented even with stock
        assertThat(productRepository.incrementStock(p.getId(), 5)).isEqualTo(1);
        assertThat(productRepository.decrementStock(p.getId(), 1)).isZero();
    }

    @Test
    void managerCreatesProductAndUnsoldProductsAreNotPopular() throws Exception {
        String name = unique("Created");
        mvc.perform(post("/api/admin/products").header("Authorization", bearer(Role.MANAGER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"%s","description":"d","categories":["cat"],"regularPrice":12.50,"costPrice":5,"stock":4}"""
                                .formatted(name)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.lowStockThreshold").value(5))
                .andExpect(jsonPath("$.stockState").value("LOW"))
                .andExpect(jsonPath("$.costPrice").value(5));
        mvc.perform(get("/api/home"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.popular[?(@.name == '%s')]".formatted(name)).isEmpty());
    }

    @Test
    void priceCannotDropToACurrentOrScheduledFixedDiscount() throws Exception {
        Product p = createProduct(unique("Fixed"), "100.00", 5);
        String manager = bearer(Role.MANAGER);
        Instant now = clock.instant();
        // one expired (ignored by the check) and one scheduled
        createDiscount(manager, p, "PRICE", "90", now.minus(Duration.ofDays(2)), now.minus(Duration.ofDays(1)));
        createDiscount(manager, p, "PRICE", "60", now.plus(Duration.ofDays(1)), now.plus(Duration.ofDays(2)));

        for (String price : new String[]{"60", "50"}) {
            mvc.perform(patch("/api/admin/products/" + p.getId() + "/price").header("Authorization", manager)
                            .contentType(MediaType.APPLICATION_JSON).content("{\"regularPrice\":" + price + "}"))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.code").value("CONFLICT"));
            mvc.perform(put("/api/admin/products/" + p.getId()).header("Authorization", manager)
                            .contentType(MediaType.APPLICATION_JSON).content("""
                                    {"name":"%s","categories":["test"],"regularPrice":%s,"costPrice":1}"""
                                    .formatted(p.getName(), price)))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.code").value("CONFLICT"));
        }
        mvc.perform(patch("/api/admin/products/" + p.getId() + "/price").header("Authorization", manager)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"regularPrice\":60.01}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.regularPrice").value(60.01));
    }

    @Test
    void priceSortingUsesTheEffectivePriceAcrossPages() throws Exception {
        String prefix = unique("Sort");
        String manager = bearer(Role.MANAGER);
        Instant now = clock.instant();
        Instant from = now.minus(Duration.ofHours(1));
        Instant to = now.plus(Duration.ofDays(1));
        createProduct(prefix + " plain", "50.00", 1);
        Product percent = createProduct(prefix + " percent", "100.00", 1);
        createDiscount(manager, percent, "PERCENT", "70", from, to); // 30
        Product fixed = createProduct(prefix + " fixed", "200.00", 1);
        createDiscount(manager, fixed, "PRICE", "10", from, to); // 10
        Product future = createProduct(prefix + " future", "40.00", 1);
        createDiscount(manager, future, "PRICE", "1", to, to.plus(Duration.ofDays(1))); // still 40

        String[] ascending = {"fixed", "percent", "future", "plain"};
        for (int i = 0; i < 4; i++) {
            mvc.perform(get("/api/products").param("q", prefix).param("sort", "priceAsc")
                            .param("size", "1").param("page", String.valueOf(i)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.totalElements").value(4))
                    .andExpect(jsonPath("$.content[0].name").value(prefix + " " + ascending[i]));
            mvc.perform(get("/api/products").param("q", prefix).param("sort", "priceDesc")
                            .param("size", "1").param("page", String.valueOf(i)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.content[0].name").value(prefix + " " + ascending[3 - i]));
        }
    }

    @Test
    void parallelOverlappingDiscountsCreateOnlyOne() throws Exception {
        Product p = createProduct(unique("Race"), "100.00", 5);
        String manager = bearer(Role.MANAGER);
        Instant now = clock.instant();
        String body = discountBody(p.getId(), "PERCENT", "10", now, now.plus(Duration.ofDays(1)));
        int threads = 8;
        CountDownLatch go = new CountDownLatch(1);
        try (ExecutorService pool = Executors.newFixedThreadPool(threads)) {
            List<Future<Integer>> futures = new ArrayList<>();
            for (int i = 0; i < threads; i++) {
                futures.add(pool.submit(() -> {
                    go.await();
                    return mvc.perform(post("/api/admin/discounts").header("Authorization", manager)
                                    .contentType(MediaType.APPLICATION_JSON).content(body))
                            .andReturn().getResponse().getStatus();
                }));
            }
            go.countDown();
            List<Integer> statuses = new ArrayList<>();
            for (Future<Integer> f : futures) {
                statuses.add(f.get());
            }
            assertThat(statuses).containsOnly(201, 409);
            assertThat(statuses).filteredOn(s -> s == 201).hasSize(1);
        }
    }

    private void createDiscount(String manager, Product p, String type, String value, Instant from, Instant to)
            throws Exception {
        mvc.perform(post("/api/admin/discounts").header("Authorization", manager)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(discountBody(p.getId(), type, value, from, to)))
                .andExpect(status().isCreated());
    }
}
