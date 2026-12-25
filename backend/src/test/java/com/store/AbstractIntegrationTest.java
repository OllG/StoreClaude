package com.store;

import com.store.common.JwtService;
import com.store.product.Product;
import com.store.product.ProductRepository;
import com.store.user.Role;
import com.store.user.User;
import com.store.user.UserRepository;
import java.math.BigDecimal;
import java.time.Clock;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Base for all integration tests: one Spring context and one Testcontainers Postgres shared by every subclass
 * (do not add @MockitoBean/@DynamicPropertySource in subclasses, that would create a new context).
 * Tests stay independent by creating their own users/products with unique names ({@link #unique}).
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@ActiveProfiles("test")
public abstract class AbstractIntegrationTest {

    @Autowired protected MockMvc mvc;
    @Autowired protected ObjectMapper json;
    @Autowired protected UserRepository userRepository;
    @Autowired protected ProductRepository productRepository;
    @Autowired protected PasswordEncoder passwordEncoder;
    @Autowired protected JwtService jwtService;
    @Autowired protected Clock clock;

    protected static String unique(String prefix) {
        return prefix + "-" + UUID.randomUUID().toString().substring(0, 8);
    }

    /** Saves a user with a unique email and the plaintext password "secret". */
    protected User createUser(Role role) {
        User u = new User();
        u.setEmail(unique(role.name().toLowerCase()) + "@test.local");
        u.setFirstName("Test");
        u.setLastName(role.name());
        u.setPhone("123");
        u.setRole(role);
        u.setPasswordHash(passwordEncoder.encode("secret"));
        u.setCreatedAt(clock.instant());
        return userRepository.saveAndFlush(u);
    }

    /** "Bearer &lt;jwt&gt;" for the user, for the Authorization header. */
    protected String bearer(User user) {
        return "Bearer " + jwtService.generate(user);
    }

    /** Creates a fresh user with the role and returns its Authorization header value. */
    protected String bearer(Role role) {
        return bearer(createUser(role));
    }

    protected Product createProduct(String name, String price, int stock) {
        Product p = new Product();
        p.setName(name);
        p.setCategory("test");
        p.setRegularPrice(new BigDecimal(price));
        p.setCostPrice(new BigDecimal("1.00"));
        p.setStock(stock);
        p.setCreatedAt(clock.instant());
        return productRepository.saveAndFlush(p);
    }

    protected MockHttpServletRequestBuilder withAuth(MockHttpServletRequestBuilder b, String bearer) {
        return bearer == null ? b : b.header("Authorization", bearer);
    }

    protected JsonNode parse(String body) {
        return json.readTree(body);
    }
}
