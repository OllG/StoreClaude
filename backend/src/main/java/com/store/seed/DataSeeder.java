package com.store.seed;

import com.store.common.AddressInput;
import com.store.common.ContactDto;
import com.store.common.SettableClock;
import com.store.discount.DiscountRequest;
import com.store.discount.DiscountService;
import com.store.discount.DiscountType;
import com.store.order.OrderDto;
import com.store.order.OrderNumberGenerator;
import com.store.order.OrderRequests;
import com.store.order.OrderService;
import com.store.order.OrderStatus;
import com.store.product.ProductRequests;
import com.store.product.ProductService;
import com.store.product.ProductStatus;
import com.store.user.AddressRequest;
import com.store.user.AddressService;
import com.store.user.Role;
import com.store.user.ShipmentMethod;
import com.store.user.User;
import com.store.user.UserRepository;
import com.store.user.UserService;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/**
 * Mock data for the {@code dev} profile. Runs only when the users table is empty. Everything goes through the
 * real services (products, users, orders), with the application clock set back in time so orders, payments and
 * status history are spread over the last ~60 days. The clock is always reset afterwards.
 *
 * <h2>Accounts (login, role, password in parentheses)</h2>
 * <pre>
 * owner@store.local                 ADMIN     (owner123)
 * manager@store.local               MANAGER   (manager123)
 * anna.employee@store.local         EMPLOYEE  (anna123)
 * piotr.employee@store.local        EMPLOYEE  (piotr123)
 * jan.kowalski@example.com          CUSTOMER  (jan123)         customer 1, parcel locker KRA01M
 * katarzyna.wisniewska@example.com  CUSTOMER  (katarzyna123)   customer 2, courier, 2 addresses
 * michal.zielinski@example.com      CUSTOMER  (michal123)       customer 3
 * </pre>
 *
 * <h2>Orders (numbers are fixed for seeded orders only, all others are random; the year is the year of the order date)</h2>
 * <pre>
 * #01 ST-yyyy-000001  guest marek.kaminski@example.pl      DELIVERED   (extra, for charts)
 * #02 ST-yyyy-000002  guest agnieszka.krol@example.pl      DELIVERED   (extra)
 * #03 ST-yyyy-000003  jan.kowalski@example.com             DELIVERED
 * #04 ST-yyyy-000004  guest bartosz.mazur@example.pl       DELIVERED   (extra)
 * #05 ST-yyyy-000005  katarzyna.wisniewska@example.com     DELIVERED
 * #06 ST-yyyy-000006  guest zofia.wrobel@example.pl        DELIVERED   (extra)
 * #07 ST-yyyy-000007  guest tomasz.lewandowski@example.pl  DELIVERED
 * #08 ST-yyyy-000008  guest lukasz.pawlak@example.pl       DELIVERED   (extra)
 * #09 ST-yyyy-000009  jan.kowalski@example.com             DELIVERED
 * #10 ST-yyyy-000010  guest magdalena.sikora@example.pl    DELIVERED   (extra)
 * #11 ST-yyyy-000011  guest robert.baran@example.pl        DELIVERED   (extra)
 * #12 ST-yyyy-000012  guest joanna.duda@example.pl         DELIVERED   (extra)
 * #13 ST-yyyy-000013  katarzyna.wisniewska@example.com     DELIVERED
 * #14 ST-yyyy-000014  guest ewa.dabrowska@example.pl       SHIPPED     tracking 620000000014PL
 * #15 ST-yyyy-000015  jan.kowalski@example.com             SHIPPED     tracking 620000000015PL
 * #16 ST-yyyy-000016  michal.zielinski@example.com         IN_REALIZATION
 * #17 ST-yyyy-000017  guest pawel.wojcik@example.pl        AWAITING_PAYMENT
 * </pre>
 * Orders #01 to #17 are created oldest first, so the numbers follow the dates.
 */
@Component
@Profile("dev")
public class DataSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DataSeeder.class);

    private final UserRepository userRepository;
    private final UserService users;
    private final AddressService addresses;
    private final ProductService productService;
    private final DiscountService discounts;
    private final OrderService orders;
    private final SettableClock clock;
    private final OrderNumberGenerator numbers;

    public DataSeeder(UserRepository userRepository, UserService users, AddressService addresses,
                      ProductService productService, DiscountService discounts, OrderService orders,
                      SettableClock clock, OrderNumberGenerator numbers) {
        this.userRepository = userRepository;
        this.users = users;
        this.addresses = addresses;
        this.productService = productService;
        this.discounts = discounts;
        this.orders = orders;
        this.clock = clock;
        this.numbers = numbers;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (userRepository.count() > 0) {
            log.info("Users exist, skipping the data seeder");
            return;
        }
        log.info("Seeding mock data");
        numbers.useFixedSuffix(() -> "%06d".formatted(index)); // documented numbers: 000001 to 000017
        try {
            seed();
        } finally {
            numbers.reset();
            clock.reset();
        }
        log.info("Mock data seeded");
    }

    private record Line(String product, int quantity) {
    }

    /** One scripted order. customer == null means a guest (contact fields are used). */
    private record Plan(int daysAgo, int hour, User customer, String first, String last, String email, String phone,
                        ShipmentMethod method, String locker, AddressInput address, List<Line> items,
                        OrderStatus finalStatus, String tracking) {
    }

    private final Map<String, Long> productIds = new HashMap<>();
    private User owner;
    private User manager;
    private User anna;
    private User piotr;
    private int index;

    private void seed() {
        Instant now = Instant.now().truncatedTo(ChronoUnit.DAYS);
        at(now, 66, 8);
        seedProducts();
        // owner@store.local (owner123)
        owner = users.create("Olgierd", "Nowicka", "owner@store.local", "+48 600 100 100", "owner123", Role.ADMIN);
        // manager@store.local (manager123)
        manager = users.create("Marek", "Sobczak", "manager@store.local", "+48 600 100 200", "manager123", Role.MANAGER);
        // anna.employee@store.local (anna123)
        anna = users.create("Anna", "Lis", "anna.employee@store.local", "+48 600 100 301", "anna123", Role.EMPLOYEE);
        // piotr.employee@store.local (piotr123)
        piotr = users.create("Piotr", "Maj", "piotr.employee@store.local", "+48 600 100 302", "piotr123", Role.EMPLOYEE);

        at(now, 51, 9);
        // jan.kowalski@example.com (jan123): customer 1, parcel locker
        User jan = users.create("Jan", "Kowalski", "jan.kowalski@example.com", "+48 501 200 301", "jan123", Role.CUSTOMER);
        addresses.create(jan.getId(), new AddressRequest("Home", "ul. Floriańska 12/4", "Kraków", "31-021", "Poland", true));
        at(now, 45, 9);
        // katarzyna.wisniewska@example.com (katarzyna123): customer 2, courier, 2 addresses
        User kasia = users.create("Katarzyna", "Wiśniewska", "katarzyna.wisniewska@example.com", "+48 502 300 402",
                "katarzyna123", Role.CUSTOMER);
        var home = addresses.create(kasia.getId(),
                new AddressRequest("Home", "ul. Marszałkowska 85/12", "Warszawa", "00-683", "Poland", true));
        var work = addresses.create(kasia.getId(),
                new AddressRequest("Work", "al. Jerozolimskie 44", "Warszawa", "00-024", "Poland", false));
        at(now, 3, 9);
        // michal.zielinski@example.com (michal123): customer 3
        User michal = users.create("Michał", "Zieliński", "michal.zielinski@example.com", "+48 503 400 503", "michal123",
                Role.CUSTOMER);
        addresses.create(michal.getId(),
                new AddressRequest("Home", "ul. Długa 7/3", "Gdańsk", "80-827", "Poland", true));

        AddressInput homeAddress = new AddressInput(home.street(), home.city(), home.postalCode(), home.country());
        AddressInput workAddress = new AddressInput(work.street(), work.city(), work.postalCode(), work.country());
        AddressInput gdansk = new AddressInput("ul. Długa 7/3", "Gdańsk", "80-827", "Poland");

        // Oldest first, so the order numbers follow the dates (see the table in the class comment).
        List<Plan> plans = List.of(
                guest(58, 10, "Marek", "Kamiński", "marek.kaminski@example.pl", "+48 511 000 001",
                        new AddressInput("ul. Piotrkowska 101", "Łódź", "90-425", "Poland"),
                        OrderStatus.DELIVERED, line("Ceramic Coffee Mug", 2), line("A5 Dotted Notebook", 3)),
                guest(52, 15, "Agnieszka", "Król", "agnieszka.krol@example.pl", "+48 511 000 002",
                        new AddressInput("ul. Półwiejska 3", "Poznań", "61-888", "Poland"),
                        OrderStatus.DELIVERED, line("Wool Blanket Karpaty", 1)),
                customer(50, 11, jan, ShipmentMethod.PARCEL_LOCKER, "KRA05M", null, OrderStatus.DELIVERED,
                        line("Cast Iron Skillet 26 cm", 1), line("Ceramic Coffee Mug", 2)),
                guest(47, 9, "Bartosz", "Mazur", "bartosz.mazur@example.pl", "+48 511 000 004",
                        new AddressInput("ul. Świdnicka 20", "Wrocław", "50-068", "Poland"),
                        OrderStatus.DELIVERED, line("Trekking Backpack 35L", 1), line("Insulated Bottle 750 ml", 1)),
                customer(44, 13, kasia, ShipmentMethod.COURIER, null, homeAddress, OrderStatus.DELIVERED,
                        line("Chef's Knife 20 cm", 1), line("Linen Tea Towel Set", 1)),
                guest(41, 12, "Zofia", "Wróbel", "zofia.wrobel@example.pl", "+48 511 000 006",
                        new AddressInput("ul. Mickiewicza 15", "Katowice", "40-092", "Poland"),
                        OrderStatus.DELIVERED, line("Scented Soy Candle", 3), line("Linen Tea Towel Set", 2)),
                guest(38, 17, "Tomasz", "Lewandowski", "tomasz.lewandowski@example.pl", "+48 511 000 007",
                        new AddressInput("ul. Wały Chrobrego 1", "Szczecin", "70-500", "Poland"),
                        OrderStatus.DELIVERED, line("Cast Iron Skillet 26 cm", 1), line("Scented Soy Candle", 1)),
                guest(34, 10, "Łukasz", "Pawlak", "lukasz.pawlak@example.pl", "+48 511 000 008",
                        new AddressInput("ul. Jagiellońska 9", "Bydgoszcz", "85-097", "Poland"),
                        OrderStatus.DELIVERED, line("Chef's Knife 20 cm", 1), line("Cast Iron Skillet 26 cm", 1)),
                customer(28, 14, jan, ShipmentMethod.PARCEL_LOCKER, "KRA01M", null, OrderStatus.DELIVERED,
                        line("Wool Blanket Karpaty", 1), line("Scented Soy Candle", 2)),
                guest(27, 9, "Magdalena", "Sikora", "magdalena.sikora@example.pl", "+48 511 000 010",
                        new AddressInput("ul. Lipowa 22", "Lublin", "20-020", "Poland"),
                        OrderStatus.DELIVERED, line("Ergonomic Desk Lamp", 1), line("Standing Desk Mat", 1)),
                guest(21, 16, "Robert", "Baran", "robert.baran@example.pl", "+48 511 000 011",
                        new AddressInput("ul. Rynek 5", "Rzeszów", "35-064", "Poland"),
                        OrderStatus.DELIVERED, line("Oak Wall Shelf", 2)),
                guest(15, 11, "Joanna", "Duda", "joanna.duda@example.pl", "+48 511 000 012",
                        new AddressInput("ul. Sienkiewicza 30", "Białystok", "15-092", "Poland"),
                        OrderStatus.DELIVERED, line("Ceramic Coffee Mug", 4), line("Scented Soy Candle", 2),
                        line("A5 Dotted Notebook", 5)),
                customer(11, 10, kasia, ShipmentMethod.COURIER, null, workAddress, OrderStatus.DELIVERED,
                        line("Oak Wall Shelf", 1), line("A5 Dotted Notebook", 2)),
                guestShipped(4, 11, "Ewa", "Dąbrowska", "ewa.dabrowska@example.pl", "+48 511 000 014",
                        new AddressInput("ul. Kościuszki 18", "Toruń", "87-100", "Poland"), "620000000014PL",
                        line("Standing Desk Mat", 1), line("Ceramic Coffee Mug", 2)),
                new Plan(3, 10, jan, null, null, null, null, ShipmentMethod.PARCEL_LOCKER, "KRA01M", null,
                        List.of(line("Trekking Backpack 35L", 1), line("Insulated Bottle 750 ml", 1)),
                        OrderStatus.SHIPPED, "620000000015PL"),
                customer(2, 18, michal, ShipmentMethod.COURIER, null, gdansk, OrderStatus.IN_REALIZATION,
                        line("Ergonomic Desk Lamp", 1), line("A5 Dotted Notebook", 2)),
                guest(1, 10, "Paweł", "Wójcik", "pawel.wojcik@example.pl", "+48 511 000 017",
                        new AddressInput("ul. Warszawska 40", "Kielce", "25-312", "Poland"),
                        OrderStatus.AWAITING_PAYMENT, line("A5 Dotted Notebook", 3), line("Linen Tea Towel Set", 1)));

        try {
            for (Plan plan : plans) {
                run(now, plan);
            }
        } finally {
            clock.reset();
        }

        // Discounts are created at the real time so they are active now.
        Instant start = Instant.now().minus(Duration.ofDays(2));
        Instant end = Instant.now().plus(Duration.ofDays(21));
        discounts.create(new DiscountRequest(productIds.get("Cast Iron Skillet 26 cm"), DiscountType.PERCENT,
                new BigDecimal("20"), start, end), manager.getId());
        discounts.create(new DiscountRequest(productIds.get("Ergonomic Desk Lamp"), DiscountType.PRICE,
                new BigDecimal("89.00"), start, end), manager.getId());
        discounts.create(new DiscountRequest(productIds.get("Insulated Bottle 750 ml"), DiscountType.PERCENT,
                new BigDecimal("15"), start, end), manager.getId());
    }

    // ---- scripted order life cycle, always through the real services ----

    private void run(Instant today, Plan p) {
        index++;
        User staff = index % 2 == 0 ? piotr : anna;
        Instant placed = today.minus(Duration.ofDays(p.daysAgo())).plus(Duration.ofHours(p.hour()));
        // The unpaid order must be recent, or the expiry job cancels it soon after seeding.
        clock.setFixed(p.finalStatus() == OrderStatus.AWAITING_PAYMENT ? Instant.now().minus(Duration.ofHours(1)) : placed);
        ContactDto contact = p.customer() != null
                ? new ContactDto(p.customer().getFirstName(), p.customer().getLastName(), p.customer().getEmail(),
                p.customer().getPhone())
                : new ContactDto(p.first(), p.last(), p.email(), p.phone());
        var req = new OrderRequests.Place(
                p.items().stream().map(l -> new OrderRequests.Item(productIds.get(l.product()), l.quantity())).toList(),
                contact, p.method(), p.locker(), p.address());
        OrderDto order = orders.place(req, p.customer() == null ? null : p.customer().getId(), null);
        if (p.finalStatus() == OrderStatus.AWAITING_PAYMENT) {
            return;
        }
        long id = order.id();
        clock.setFixed(placed.plus(Duration.ofHours(2)));
        orders.markPaid(id, staff.getId(), null);
        if (p.finalStatus() == OrderStatus.IN_REALIZATION) {
            return;
        }
        Instant nextMorning = placed.truncatedTo(ChronoUnit.DAYS).plus(Duration.ofHours(24 + 9));
        clock.setFixed(nextMorning);
        orders.changeStatus(id, staff.getId(), OrderStatus.AWAITING_COURIER, null);
        clock.setFixed(nextMorning.plus(Duration.ofHours(5)));
        String carrier = switch (p.method()) {
            case PARCEL_LOCKER -> "InPost Paczkomat";
            case COURIER -> "DPD";
            case STORE_PICKUP -> "Store";
        };
        String tracking = p.tracking() != null ? p.tracking() : "6200000000%02dPL".formatted(index);
        orders.setShipment(id, staff.getId(), carrier, tracking);
        orders.changeStatus(id, staff.getId(), OrderStatus.SHIPPED, null);
        if (p.finalStatus() == OrderStatus.SHIPPED) {
            return;
        }
        clock.setFixed(placed.truncatedTo(ChronoUnit.DAYS).plus(Duration.ofHours(3 * 24 + 16)));
        if (p.customer() != null) {
            orders.confirmDelivery(p.customer().getId(), id);
        } else {
            orders.changeStatus(id, staff.getId(), OrderStatus.DELIVERED, "Courier confirmed delivery");
        }
    }

    private static Line line(String product, int quantity) {
        return new Line(product, quantity);
    }

    private static Plan guest(int daysAgo, int hour, String first, String last, String email, String phone,
                              AddressInput address, OrderStatus status, Line... items) {
        return new Plan(daysAgo, hour, null, first, last, email, phone, ShipmentMethod.COURIER, null, address,
                List.of(items), status, null);
    }

    private static Plan guestShipped(int daysAgo, int hour, String first, String last, String email, String phone,
                                     AddressInput address, String tracking, Line... items) {
        return new Plan(daysAgo, hour, null, first, last, email, phone, ShipmentMethod.COURIER, null, address,
                List.of(items), OrderStatus.SHIPPED, tracking);
    }

    private static Plan customer(int daysAgo, int hour, User user, ShipmentMethod method, String locker,
                                 AddressInput address, OrderStatus status, Line... items) {
        return new Plan(daysAgo, hour, user, null, null, null, null, method, locker, address, List.of(items), status,
                null);
    }

    private void at(Instant today, int daysAgo, int hour) {
        clock.setFixed(today.minus(Duration.ofDays(daysAgo)).plus(Duration.ofHours(hour)));
    }

    // ---- products ----

    private void seedProducts() {
        product("Ceramic Coffee Mug", "Kitchen", "Hand-glazed stoneware mug, 350 ml.", "24.90", "9.00", 120, null);
        product("Cast Iron Skillet 26 cm", "Kitchen", "Pre-seasoned skillet that works on induction and in the oven.", "129.00", "70.00", 40, null);
        product("Chef's Knife 20 cm", "Kitchen", "Forged stainless steel blade with an oak handle.", "159.00", "85.00", 35, null);
        product("Linen Tea Towel Set", "Kitchen", "Set of three washed linen towels.", "39.90", "15.00", 80, null);
        product("Glass Pitcher 1.5 L", "Kitchen", "Borosilicate glass pitcher. Being phased out, last pieces.", "54.00", "20.00", 4, ProductStatus.PHASING_OUT);
        product("Wool Blanket Karpaty", "Home", "Warm blanket woven from Polish wool, 150 x 200 cm.", "249.00", "130.00", 25, null);
        product("Scented Soy Candle", "Home", "Cedar and amber, around 40 hours of burn time.", "45.00", "16.00", 90, null);
        product("Oak Wall Shelf", "Home", "Solid oak floating shelf, 60 cm.", "189.00", "95.00", 18, null);
        product("Ergonomic Desk Lamp", "Office", "LED lamp with adjustable colour temperature.", "119.00", "55.00", 50, null);
        product("A5 Dotted Notebook", "Office", "Hardcover notebook, 192 pages of 100 g paper.", "19.90", "6.00", 200, null);
        product("Standing Desk Mat", "Office", "Anti-fatigue mat, 90 x 60 cm.", "149.00", "70.00", 30, null);
        product("Vintage Desk Clock", "Office", "Brass desk clock. Discontinued.", "99.00", "45.00", 12, ProductStatus.INACTIVE);
        product("Trekking Backpack 35L", "Outdoor", "Lightweight backpack with a rain cover.", "279.00", "150.00", 22, null);
        product("Insulated Bottle 750 ml", "Outdoor", "Double-wall steel bottle, keeps drinks cold for 24 h.", "69.00", "28.00", 70, null);
        product("Camping Headlamp", "Outdoor", "Rechargeable headlamp, 400 lumens. Running low.", "59.00", "24.00", 3, null);
        product("Folding Camp Stool", "Outdoor", "Compact stool, supports 120 kg. Sold out.", "89.00", "38.00", 0, null);
    }

    private void product(String name, String category, String description, String price, String cost, int stock,
                         ProductStatus status) {
        String slug = name.toLowerCase().replaceAll("[^a-z0-9]+", "-").replaceAll("(^-|-$)", "");
        var created = productService.create(new ProductRequests.Create(name, description,
                "https://picsum.photos/seed/" + slug + "/600/400", List.of(category), new BigDecimal(price),
                new BigDecimal(cost), stock, 5), null);
        productIds.put(name, created.id());
        if (status != null) {
            productService.changeStatus(created.id(), status, null);
        }
    }
}
