package com.store;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.store.product.Product;
import com.store.user.Role;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import tools.jackson.databind.JsonNode;

/** Rule 1 and the "exactly once" guards, against the real Postgres container. */
class OrderConcurrencyTest extends AbstractOrderTest {

    private <T> List<T> runParallel(int threads, Callable<T> task) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch go = new CountDownLatch(1);
        try {
            List<Future<T>> futures = new ArrayList<>();
            for (int i = 0; i < threads; i++) {
                futures.add(pool.submit(() -> {
                    ready.countDown();
                    go.await();
                    return task.call();
                }));
            }
            ready.await();
            go.countDown();
            List<T> results = new ArrayList<>();
            for (Future<T> f : futures) {
                results.add(f.get());
            }
            return results;
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void lastCopyGoesToExactlyOneOfTenParallelOrders() throws Exception {
        Product p = createProduct(unique("LastCopy"), "10.00", 1);
        List<Integer> statuses = runParallel(10, () -> mvc.perform(post("/api/orders")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(courierBody(unique("race") + "@test.local", p.getId(), 1)))
                .andReturn().getResponse().getStatus());

        assertThat(statuses.stream().filter(s -> s == 201).count()).isEqualTo(1);
        assertThat(statuses.stream().filter(s -> s == 409).count()).isEqualTo(9);
        assertThat(stock(p)).isZero();
        assertThat(productRepository.findById(p.getId()).orElseThrow().getSoldCount()).isEqualTo(1);
    }

    @Test
    void parallelOrdersOfSeveralProductsInDifferentOrderDoNotDeadlockOrOversell() throws Exception {
        Product a = createProduct(unique("A"), "10.00", 5);
        Product b = createProduct(unique("B"), "10.00", 5);
        // half of the requests list a first, half list b first; items are processed sorted by id anyway
        List<Integer> statuses = runParallel(12, new Callable<>() {
            int n;

            @Override
            public Integer call() throws Exception {
                boolean flip;
                synchronized (this) {
                    flip = n++ % 2 == 0;
                }
                String body = flip ? courierBody(unique("r") + "@test.local", a.getId(), 1, b.getId(), 1)
                        : courierBody(unique("r") + "@test.local", b.getId(), 1, a.getId(), 1);
                return mvc.perform(post("/api/orders").contentType(MediaType.APPLICATION_JSON).content(body))
                        .andReturn().getResponse().getStatus();
            }
        });
        assertThat(statuses.stream().filter(s -> s == 201).count()).isEqualTo(5);
        assertThat(statuses.stream().filter(s -> s == 409).count()).isEqualTo(7);
        assertThat(stock(a)).isZero();
        assertThat(stock(b)).isZero();
    }

    @Test
    void concurrentDoubleCancelReturnsStockOnce() throws Exception {
        Product p = createProduct(unique("Cancel"), "10.00", 5);
        JsonNode order = placeGuest(p, 3);
        long id = order.get("id").asLong();
        String employee = bearer(Role.EMPLOYEE);
        assertThat(stock(p)).isEqualTo(2);

        List<Integer> statuses = runParallel(2, () -> mvc.perform(post("/api/admin/orders/" + id + "/cancel")
                        .header("Authorization", employee).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"double click\"}"))
                .andReturn().getResponse().getStatus());

        assertThat(statuses).containsExactlyInAnyOrder(200, 409);
        assertThat(stock(p)).isEqualTo(5);
        assertThat(deliveries.findByProductIdOrderByIdAsc(p.getId())).hasSize(1);
    }

    @Test
    void concurrentDoubleReturnReceiveAddsStockOnce() throws Exception {
        Product p = createProduct(unique("Return"), "10.00", 5);
        JsonNode order = placeGuest(p, 4);
        long id = order.get("id").asLong();
        String employee = bearer(Role.EMPLOYEE);
        ship(employee, id);
        adminPost(employee, id, "cancel", "{\"reason\":\"changed mind\"}", 200);
        assertThat(stock(p)).isEqualTo(1);

        List<Integer> statuses = runParallel(2, () -> mvc.perform(post("/api/admin/orders/" + id + "/return-received")
                        .header("Authorization", employee).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andReturn().getResponse().getStatus());

        assertThat(statuses).containsExactlyInAnyOrder(200, 409);
        assertThat(stock(p)).isEqualTo(5);
    }

    @Test
    void parallelOrdersCannotExceedTheUnpaidLimit() throws Exception {
        Product p = createProduct(unique("Limit"), "10.00", 50);
        String email = unique("limit") + "@test.local";
        List<Integer> statuses = runParallel(10, () -> mvc.perform(post("/api/orders")
                        .contentType(MediaType.APPLICATION_JSON).content(courierBody(email, p.getId(), 1)))
                .andReturn().getResponse().getStatus());

        assertThat(statuses.stream().filter(s -> s == 201).count()).isEqualTo(2);
        assertThat(statuses.stream().filter(s -> s == 409).count()).isEqualTo(8);
        assertThat(stock(p)).isEqualTo(48);
    }

    @Test
    void parallelOrdersFromOneAddressCannotExceedItsLimit() throws Exception {
        Product p = createProduct(unique("IpRace"), "10.00", 50);
        List<Integer> statuses = runParallel(10, () -> mvc.perform(post("/api/orders").header("X-Real-IP", "192.0.2.99")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(courierBody(unique("iprace") + "@test.local", p.getId(), 1)))
                .andReturn().getResponse().getStatus());

        assertThat(statuses.stream().filter(s -> s == 201).count()).isEqualTo(2);
        assertThat(stock(p)).isEqualTo(48);
    }
}
