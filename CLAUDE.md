# Web Store – Spring Boot + Angular

A web store for a single shop. It has a public catalog with stock tracking, guest or account checkout, and a staff panel for the Employee, Manager and Admin roles.
The project is **built** (all steps in "Implementation order"). Update this file when a decision changes.

## Working rules
- Ask before large refactors or before changing a decision recorded here. Keep each change to the task at hand.
- Build in small vertical slices. After each slice, check that it compiles and its tests pass before moving on.
- Never edit files outside this project directory.
- Do not read or edit `node_modules/`, `dist/`, `target/`, `.angular/`, `coverage/` or lockfiles.
- When a detail is unclear or unverified, mark it as an assumption and ask, instead of guessing.

## Subagents: check before every new task
Before starting any new task, check the list of available agent types. If one fits the task, spawn it as a subagent with the Agent tool and give it the relevant parts of this file in its prompt. Do the task yourself only when no agent fits, or for trivial one-line changes.
After the subagent finishes, review its result and verify it (build and tests) before reporting back.

Agents that are a likely match (check that they are still available):

| Task | Agent |
|---|---|
| Spring Boot code: entities, services, controllers, security | `spring-boot-engineer` |
| Backend architecture decisions | `java-architect` |
| Angular components, routing, state, Material UI | `angular-architect` |
| Flyway schema, queries, indexes | `database-administrator` |
| Dockerfiles and docker-compose | `docker-expert` |
| Unit, integration, concurrency and Playwright E2E tests | `test-automator` |
| JWT, roles and auth flows | `auth-integration-engineer` |
| Security review of auth and endpoints | `security-auditor` |
| Code review after a slice is finished | `code-reviewer` |
| Charts on the stats dashboard | `dataviz` skill + `angular-architect` |
| Bugs and failing builds | `debugger` |
| README and docs | `documentation-engineer` |

Independent tasks (for example a backend module and an unrelated frontend page) can be given to subagents that run in parallel.

## Environment
- The host has only Java 8, Node 26 and Docker. Maven, Angular CLI, JDK 25 and Postgres are **not installed**.
  Run every build, test and scaffold step inside Docker:
  - Backend: `docker compose -f docker-compose.test.yml run --rm backend-test`, then `docker compose -f docker-compose.test.yml down` (see "Backend tests")
  - Frontend: `docker run --rm --user "$(id -u):$(id -g)" -e HOME=/tmp -v "$PWD/frontend":/app -w /app node:24 npx ng test --watch=false`
- Run the whole app with `docker compose up --build`. The frontend is at http://localhost:4200, and Swagger UI (`dev` profile only) at http://localhost:8080/swagger-ui.html.

## Backend tests: Docker-in-Docker sidecar
Testcontainers talks to a dedicated `docker:dind` sidecar over TCP. **Never mount `/var/run/docker.sock`** into the Maven container.
`docker-compose.test.yml` defines:
- `dind`: `docker:dind`, `privileged: true`, `DOCKER_TLS_CERTDIR=""`, a healthcheck (`docker info`)
- `backend-test`: `maven:3.9-eclipse-temurin-25`, mounts `./backend`, runs `./mvnw -q test`, waits for `dind` to be healthy, with
  `DOCKER_HOST=tcp://dind:2375` and `TESTCONTAINERS_HOST_OVERRIDE=dind`

The TCP API is unencrypted and unauthenticated, so **never publish its port to the host**, and keep these two services on their own network.
Limitation: `dind` itself runs privileged, so this keeps Maven away from the host's Docker daemon but is not a hard security boundary.

## End-to-end tests: Playwright (added after the app runs end to end)
- Location: `e2e/` at the project root, as its own npm project with `@playwright/test` (1.66 or newer). Use TypeScript with `data-testid` selectors.
- Stop the normal stack first (`docker compose down`, since both stacks bind ports 4200 and 8080), then start the E2E stack with the `dev` profile so `DataSeeder` populates the mock data (`SPRING_PROFILES_ACTIVE=dev docker compose -p store-e2e -f docker-compose.yml -f docker-compose.e2e.yml up --build -d`, a separate project with its own database and raised rate limits). Run the suite using the official image matching the package version:
  `docker run --rm --ipc=host --user "$(id -u):$(id -g)" -e HOME=/tmp --network store-e2e_default -v "$PWD/e2e":/e2e -w /e2e -e BASE_URL=http://frontend:8080 https://microsoft.com npx playwright test`
  (`BASE_URL` points to the nginx service, which also proxies `/api`). Clean up afterward with `docker compose -p store-e2e -f docker-compose.yml -f docker-compose.e2e.yml down -v`.

- Each test starts from known data: either reset the DB and rerun the seeder, or create its own products and orders through the API with a unique suffix. Tests must not depend on each other.
- Log in through the API and reuse the saved `storageState` for each role, instead of filling in the login form in every test.
- Required flows:
  - Guest checkout, then tracking the order with its number and email.
  - A customer registers, saves an address, chooses a parcel locker, orders, and checkout prefills the locker the next time.
  - "Only N left" and "Out of stock" badges; an out-of-stock product cannot be added to the cart.
  - Employee: mark paid → IN_REALIZATION → AWAITING_COURIER → add tracking → SHIPPED; the customer confirms delivery.
  - Employee cancellation paths: unpaid order, paid order with refund, shipped order with a return (partial restock) and refund. Check the stock after each one.
  - Manager: add a product, set a discount (it shows on the home page), phase out a product, see the stats charts render.
  - Admin: create an employee, who can then log in and sees only the employee menu.
  - Role guard: a customer or employee who opens a manager or admin URL is redirected, and the API returns 403.
- On failure, keep traces and screenshots (`trace: 'retain-on-failure'`) in `e2e/test-results/`, and don't commit that folder.

## Stack
- Backend: **JDK 25**, with the latest stable Spring Boot that supports Java 25 (4.x; check the exact version when scaffolding). Spring Boot modules: Web, Data JPA, Security, Validation. Lombok must be 1.18.40 or newer to work on JDK 25. PostgreSQL 17, Flyway, JWT (jjwt), MapStruct, Lombok, springdoc-openapi, the Maven wrapper. Testcontainers for integration tests.
- Frontend: Angular 22, the latest stable release (standalone components, signals, lazy routes), Angular Material 22, ng2-charts 11 (Chart.js). Needs Node ^22.22.3, ^24.15.0 or >=26; Docker images use `node:24`.
- Frontend tests: Vitest with jsdom (the Angular CLI default, no browser needed) for services, guards, interceptors and components.
- Docker Compose services:
  - `db`: postgres
  - `backend`: multi-stage build, Maven then a JRE 25 image (eclipse-temurin)
  - `frontend`: Node build, then nginx (non-root, port 8080). nginx serves the SPA, proxies `/api` to the backend, sets the security headers (CSP) and limits requests per visitor IP.
  - `tunnel`: optional Cloudflare Quick Tunnel, only with `--profile tunnel`. nginx trusts `CF-Connecting-IP` only from its fixed address. Never start it without asking: it puts the site online.
- Images are pinned by digest.

## Layout
    docker-compose.yml  .env.example  README.md
    backend/   com.store.{auth,user,product,cart,discount,order,stats,common,seed}
    frontend/  src/app/{core,shop,admin}

## Roles (hierarchy ADMIN > MANAGER > EMPLOYEE > CUSTOMER; each higher role inherits the rights below it)
- **Guest**: browse, buy without an account, track an order with its order number and email (the answer contains no personal data).
- **CUSTOMER**: everything a guest can do, plus a profile, saved addresses, order history and "Confirm delivery".
- Buyers (customers in "My orders", guests on the tracking page) can cancel their own order until it has a tracking number or is shipped; rule 5a paths apply.
- Buyers can return a DELIVERED order within 14 days of delivery (whole order). The store makes a return tracking number (`RET-…`, not registered with a carrier) and the order goes RETURN_CREATED → RETURN_IN_TRANSIT (shown as "Return shipped", set by an employee) → RETURN_RECEIVED (inspected, restocked) → REFUNDED (shown as "Refund sent").
- **EMPLOYEE**:
  - See orders and customer info.
  - Change an order's status, add a carrier and tracking number.
  - Cancel orders and handle the return and refund steps (see rule 5a).
  - Restock a product after a delivery (adds to the stock, and is logged).
  - Correct a customer's email, phone or addresses.
  - Correct the contact details of an order that has not been shipped yet.
- **MANAGER**:
  - Add products, and new categories (a product has one or more).
  - Deactivate a product, or phase it out.
  - Change regular prices.
  - Set temporary discounts.
  - See stats charts (orders, revenue, income) by day, week or month.
- **ADMIN**: everything above, plus create employee accounts and assign roles, activate or deactivate accounts, reset passwords, and change the unpaid-order limits. Only an ADMIN can see or edit staff accounts.

Authentication: stateless JWT with the role in its claims, and `@PreAuthorize` on endpoints. Passwords use BCrypt.
- New passwords: at least 8 characters for customers and 12 for staff, at most 72 bytes (`PasswordPolicy`). Only staff also need a lowercase letter, a capital letter and a digit. The seeder bypasses the rules.
- A self-registered customer must confirm the email through an emailed link before logging in (confirmed at once when no mail account is set). Customers can reset a forgotten password by email; staff passwords are reset by an ADMIN only. Links are single-use, stored hashed (`email_tokens`), valid 24 h (confirm) or 1 h (reset). No reset link for 3 days after staff change the email, at most 10 emails a day to one address, and an unconfirmed user cannot be promoted to staff.
- A password chosen by an admin, or kept from before a promotion to staff, must be changed first (`must_change_password`).
- The JWT carries `token_version`; changing or resetting a password and deactivating an account end all sessions. Tokens last 24 h (customers) or 8 h (staff).
- `LoginThrottle` slows down password guessing (in memory, so one backend instance).
- Staff changes to users, addresses, products, prices and discounts go to `audit_log` through `AuditService`.

## Domain rules (must hold)
1. **Last-copy race protection.** Stock is decremented only with an atomic conditional UPDATE inside the order transaction:
   `UPDATE products SET stock = stock - :q, sold_count = sold_count + :q WHERE id = :id AND stock >= :q AND status <> 'INACTIVE'`
   - Process the cart items sorted by product id, so concurrent orders take row locks in the same order and cannot deadlock.
   - If the UPDATE changes 0 rows: throw `InsufficientStockException`, which rolls back the whole order and returns HTTP 409 with the product name.
   - Never use read-then-write on stock.
2. **Prices come from the server.** Use the active discount price if there is one, otherwise the regular price. Ignore any price the client sends. Store `unit_price` and `unit_cost` on each order item as a snapshot.
3. **No hard deletes of products.** Product status is ACTIVE, PHASING_OUT or INACTIVE:
   - PHASING_OUT keeps selling, and becomes INACTIVE automatically when the stock reaches 0. If a cancellation, expiry or return puts stock back, it returns to PHASING_OUT (`auto_deactivated`), unless a manager set the status in the meantime.
   - INACTIVE products are hidden from the shop.
4. **Low stock.** The shop shows "Only N left" when `stock <= low_stock_threshold` (default 5), and "Out of stock" when the stock is 0.
5. **Order statuses:** AWAITING_PAYMENT → IN_REALIZATION → AWAITING_COURIER → SHIPPED → DELIVERED.
   - Any transition not listed in this rule or in rule 5a is rejected.
   - SHIPPED requires a `tracking_number`. It is added after the shipment has been created with the delivery company.
   - DELIVERED is set by an employee, or by the customer with "Confirm delivery".
   - Every change, including each cancellation step, is written to `order_status_history`, together with the employee who made it.
   - **Finished** orders are those with status DELIVERED, CANCELLED or REFUNDED. All other statuses are active, and the UI groups orders this way.

5a. **Cancellation (Employee+).** It needs a cancellation reason. Which path it takes depends on how far the order has gone:
   - **Not paid yet** (AWAITING_PAYMENT): the order moves straight to CANCELLED, which is finished. The stock is returned atomically right away. `UnpaidOrderExpiryJob` does the same without an employee when `payment_due_at` has passed.
   - **Paid, not yet shipped** (IN_REALIZATION or AWAITING_COURIER):
     - The order moves to CANCELLED_AWAITING_REFUND, and the stock is returned atomically right away, because the goods are still in the store.
     - An employee sends the refund, then confirms it with "Refund sent" (amount and reference). The order then moves to CANCELLED.
   - **Already shipped** (SHIPPED):
     1. The order moves to RETURN_IN_TRANSIT. The employee enters a `return_tracking_number` so the return can be followed back to the store. Stock is **not** returned yet.
     2. When the parcel arrives, an employee records "Received & inspected" with a restockable quantity per order item (default: the full quantity; damaged items can be left out). Only that quantity is added back to stock, atomically, and the inspection is logged.
     3. The order moves to CANCELLED_AWAITING_REFUND. The employee sends the refund and confirms it with "Refund sent", and the order moves to CANCELLED.
   - DELIVERED orders cannot be cancelled by staff; only the buyer can start a return (within 14 days).
   - Stock is returned exactly once per order. Guard this with the status transition, so a repeated click cannot add the stock twice.

6. **Payment and refunds are manual.** There is no payment gateway.
   - Only fast payment is offered; an unpaid order is cancelled automatically after 24 h. (`BANK_TRANSFER` remains only on old orders.)
   - Order limits: 10 pieces per product, 50 per order. Unpaid orders: guests 2 per email and 2 per IP address; a registered account 2 (so one person can have 4: 2 on the account and 2 as a guest). 20 reserved pieces per registered account, and 50 per IP address, guest and account orders together (an IPv6 /64 is one address). An ADMIN can change these five (`order_limits`).
   - One IP address can register or order as a guest with at most 3 different email addresses in 24 h (`ip_emails`; 429 `TOO_MANY_EMAILS`; an ADMIN can change it).
   - An email that belongs to an account can be used only by that account, at checkout and in order contact corrections (409 `EMAIL_TAKEN`).
   - An employee confirms payment, which sets `paid_at` and moves the order from AWAITING_PAYMENT to IN_REALIZATION.
   - An employee confirms a refund, which sets `refund_amount` (defaults to the order total), `refund_reference` and `refunded_at`.
7. **Discounts.** A discount is a percent or a fixed price, with `starts_at` and `ends_at`. Overlapping discounts on the same product are rejected.
8. **Home page:**
   - Products with an active discount.
   - Most popular products: the sum of quantities in non-cancelled orders over the last 30 days, top 8.
9. **Stats.**
   - Exclude orders with any cancellation status: CANCELLED_AWAITING_REFUND and CANCELLED, or any return status: RETURN_CREATED, RETURN_IN_TRANSIT, RETURN_RECEIVED and REFUNDED.
   - Buckets come from Postgres `date_trunc` (DAY, WEEK or MONTH).
   - Revenue = the sum of order totals.
   - Income = revenue − the sum of `unit_cost × qty`.
10. **Shipment preference.**
    - Methods: COURIER, PARCEL_LOCKER, STORE_PICKUP.
    - When a logged-in customer places an order, store the method as `preferred_shipment_method`. For a locker, also store `last_parcel_locker_code` (free text, no carrier API).
    - Checkout prefills the method, the locker and the default address.
11. **Emails** (Gmail SMTP, account in the git-ignored `mail.env`): a confirmation after a self-registration and after every order placed on the site, and, when an order is shipped, the delivery company's tracking number (without the order number); sent after commit (never to `@example.com` or `@example.pl`) and containing nothing the customer typed. Off while `MAIL_USERNAME` is empty; a failure never affects the order.
12. Orders store a **snapshot of the shipping address and contact details**, so later edits to an address do not change past orders.
13. **Testing aid** (`app.testing.order-steps`, on only in the `dev` profile): buyers advance their own order (paid → shipped with a `TEST-` tracking number → delivered) and their return (shipped → received → refund sent) without payment or staff. Never turn it on for a real shop.

## Data model (Flyway, `backend/src/main/resources/db/migration`)
- `users`: email (unique, used as the login), password_hash, first_name, last_name, phone, role, active, preferred_shipment_method, last_parcel_locker_code, must_change_password, token_version, email_verified
- `email_tokens`: user_id, purpose, token_hash, created_at, expires_at
- `addresses`: user_id, label, street, city, postal_code, country, is_default. There can be several per user.
- `categories`: name (unique, any case); `product_categories`: a product has one or more
- `products`: name, description, image_url, regular_price, cost_price, stock, low_stock_threshold, status, auto_deactivated, sold_count, version
- `cart_items`: user_id, product_id, quantity, position
- `discounts`: product_id, percent or price, starts_at, ends_at, created_by
- `orders`:
  - order_number, user_id (null for a guest order)
  - contact snapshot (name, email, phone) and address snapshot
  - shipment_method, parcel_locker_code, carrier, tracking_number
  - status, total_amount, total_cost, payment_method, payment_due_at, client_ip (only while unpaid), timestamps
  - paid_at, cancellation_reason, cancelled_at, return_tracking_number, return_received_at, refund_amount, refund_reference, refunded_at
- `order_items` (with `returned_quantity`, `restocked_quantity`), `order_status_history`, `stock_deliveries` (restock log, including restocks from returns)
- `order_limits`: one row, max_unpaid_per_email, max_unpaid_per_user, max_unpaid_per_ip, max_reserved_pieces_per_ip, max_reserved_pieces_per_user, max_emails_per_ip
- `ip_emails`: ip, email, used_at (last 24 h only)
- `audit_log`: actor, action, target, details

## API (`/api`)
Exact request/response shapes, error codes and enums: **`docs/api-contract.md`** (binding for backend and frontend; update it together with any API change).

- Public:
  - `GET /products`, `GET /products/{id}`, `GET /home`
  - `POST /orders`, `POST /orders/track` (number and email in the body)
  - `POST /auth/register` (first and last name, email, phone, password), `POST /auth/login`, `POST /auth/{confirm-email,resend-confirmation,forgot-password,reset-password}`, `POST /orders/track/cancel`, `POST /orders/track/return`
- Customer:
  - `GET/PUT /me`, `GET/PUT /me/cart`, `PUT /me/password`, CRUD on `/me/addresses`
  - `GET /me/orders`, `POST /me/orders/{id}/cancel`, `POST /me/orders/{id}/return`, `POST /me/orders/{id}/confirm-delivery`
- Employee+:
  - `GET /admin/orders`
  - `PATCH /admin/orders/{id}/status`, `PATCH /admin/orders/{id}/shipment`, `PATCH /admin/orders/{id}/contact`
  - `POST /admin/orders/{id}/mark-paid`
  - `POST /admin/orders/{id}/cancel` (reason; chooses the path from rule 5a)
  - `PATCH /admin/orders/{id}/return-shipment` (return tracking number)
  - `POST /admin/orders/{id}/return-received` (restockable quantity per item)
  - `POST /admin/orders/{id}/refund` (amount, reference)
  - `GET /admin/users[/{id}]`, `PATCH /admin/users/{id}/contact`, CRUD on `/admin/users/{id}/addresses`
  - `POST /admin/products/{id}/restock`
- Manager+:
  - `POST/PUT /admin/products`
  - `PATCH /admin/products/{id}/status`, `PATCH /admin/products/{id}/price`
  - CRUD on `/admin/discounts` and `/admin/categories`
  - `GET /admin/stats?granularity=DAY|WEEK|MONTH&from&to`
- Admin: `POST /admin/employees`, `PATCH /admin/users/{id}/role`, `PATCH /admin/users/{id}/active`, `POST /admin/users/{id}/reset-password`, `GET/PUT /admin/settings/order-limits`

Errors use one consistent JSON body (`status`, `code`, `message`), produced by a `@RestControllerAdvice`.

## Seed data (`com.store.seed.DataSeeder`, profile `dev`, runs only when the users table is empty)
It is written in Java, not SQL, so that orders go through the real order service. `.env.example` leaves the profile empty; without `dev`, `AdminBootstrap` creates the first admin from `ADMIN_EMAIL` and `ADMIN_PASSWORD`.

**Passwords**: the database only ever stores BCrypt hashes. The seeder passes each plaintext password to `PasswordEncoder` at startup.
For testing convenience, the plaintext is shown in parentheses in two places:
- next to each account, in a comment in `DataSeeder.java`, e.g. `// owner@store.local (owner123)`
- in a "Mock data" section of `README.md`, a table that lists every seeded account (login, role, password in parentheses) and its orders with their statuses

Keep the README table and the seeder in sync whenever seed data changes.

- Staff (login: plaintext password):
  - `owner@store.local` (`owner123`): ADMIN; its login is deliberately not "admin"
  - `manager@store.local` (`manager123`): MANAGER
  - `anna.employee@store.local` (`anna123`) and `piotr.employee@store.local` (`piotr123`): EMPLOYEE
- Customer passwords follow the same pattern, e.g. `jan.kowalski@example.com` (`jan123`).
- About 15 products covering these cases:
  - low stock
  - out of stock
  - one PHASING_OUT
  - one INACTIVE
  - 2 or 3 with an active discount
- Customers, each with addresses and a shipment preference:
  - Customer 1 (parcel locker): 2 orders DELIVERED, plus 1 order SHIPPED with a tracking number.
  - Customer 2 (courier, 2 addresses): 2 orders DELIVERED.
  - Customer 3: 1 order IN_REALIZATION.
- Guest orders, each from a different email: 1 DELIVERED, 1 SHIPPED with a tracking number, 1 AWAITING_PAYMENT.
- Order dates spread over the last ~60 days, with a matching status history, so the charts have data.

## Frontend
- Sizes in styles are in rem, so they grow with the root font size on windows wider than 1920 px (up to 24 px at 4K); px only for borders, media queries and phone rules. Material's px boxes are matched in `_large-screens.scss`. Checked by `e2e/tests/desktop.spec.ts`.
- Phones: every page must fit 360 px (`e2e/tests/phone.spec.ts`). Staff tables turn into cards there, so give each new `adm-table` cell a `data-label`; the staff menu is behind a "Menu" button.
- Footer on every page: contact email `store@test.com` and the "Track order" link.
- `core/`: auth service (signals), JWT interceptor, error interceptor that shows a snackbar, role guard.
- `shop/` pages:
  - home, product list and detail
  - cart (an account's cart is stored on the server; a guest's only in sessionStorage, and is added to the account at login; empty after logout), checkout, order tracking
  - the products page has a clickable category list on the left (a sideways-scrolling row on phones)
  - login and register, account (profile, addresses, shipment preference), my orders
- `admin/` (lazy loaded; the menu depends on the role):
  - Employee: orders (filter: active, finished or cancellation in progress), order detail with buttons that depend on the status (mark paid, cancel, return tracking, receive & inspect, refund sent), customers, restock.
  - Manager: products, categories (add, rename, delete when unused), discounts, stats dashboard.
  - Admin: users and roles, order limits.

## Implementation order
1. Scaffold `backend/` and `frontend/` inside Docker. Add `docker-compose.yml` and `.env.example`.
2. Backend: Flyway schema, entities and repositories, security and JWT, then the products, discounts, orders (including the stock logic), users/admin and stats modules, then the seeder.
3. Frontend: core, then the shop pages, then the admin panel, then the charts.
4. Playwright E2E tests (see "End-to-end tests").
5. README covering how to run the app and the tests, plus the "Mock data" section (accounts with their plaintext passwords in parentheses, and their orders).

## Required tests
- **Concurrency**: a product with stock 1, and 10 parallel orders. Exactly 1 succeeds, 9 get 409, and the final stock is 0. (Testcontainers Postgres; H2 is not acceptable for this test.)
- A PHASING_OUT product becomes INACTIVE when sold out.
- Cancellation paths:
  - Unpaid order: CANCELLED immediately, stock restored.
  - Paid order: CANCELLED_AWAITING_REFUND with stock restored, then refund → CANCELLED.
  - Shipped order: RETURN_IN_TRANSIT with stock unchanged, then received → only the restockable quantity is added, then refund → CANCELLED.
  - A repeated cancel or receive call does not add the stock twice.
  - DELIVERED orders cannot be cancelled.
- Invalid status transitions are rejected.
- SHIPPED is blocked when there is no tracking number.
- The discount price is applied, and a price sent by the client is ignored.
- Role access matrix: 401 or 403 for each protected endpoint.
- Stats buckets are correct for DAY, WEEK and MONTH.
- A parcel-locker order updates the customer's shipment preference.
- An email correction that duplicates an existing email is rejected.
- The seeder creates the expected accounts and orders. Stored passwords are BCrypt hashes, never plaintext, and logging in with each documented plaintext password works.
