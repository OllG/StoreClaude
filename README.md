# Web Store

A web store for a single shop. Customers browse a catalog with live stock levels, buy as guests or with an account, and track their orders. Staff work in a role-based panel to handle payments, shipping, returns, refunds, products, discounts and sales stats.

Spring Boot API with PostgreSQL, and an Angular single-page app served by nginx, which also proxies `/api`. Everything runs in Docker.

## Features

- **Catalog:** product list with search, categories and sorting. "Only N left" and "Out of stock" badges. Out-of-stock products cannot be added to the cart.
- **Home page:** products with an active discount, and the most popular products of the last 30 days.
- **Checkout:** as a guest, or logged in with saved addresses. Shipment methods are courier, parcel locker and store pickup. Logged-in customers get their preferred method and parcel locker prefilled next time.
- **Stock safety:** stock is decremented with one atomic conditional `UPDATE`, so the last copy of a product cannot be sold twice. An order that would oversell gets HTTP 409 and is rolled back.
- **Server-side prices:** the server applies active discounts. Prices sent by the client are ignored.
- **Order tracking:** by a random order number and the email. It shows no name, address or phone.
- **Payment deadline:** unpaid orders are cancelled and their stock returned after 24 hours. There is no payment gateway; staff confirm payments by hand.
- **Unpaid-order limits:** guests can have 2 per email and 2 per IP address, a registered account 2 orders with 20 reserved pieces, and one IP address can hold 50 reserved pieces in total; an admin can change these under "Order limits". Everyone behind one address shares its limits, including all browsers on the machine running Docker.
- **Testing aid (dev profile only):** buyers can push their own order to paid, shipped and received, and a return to shipped, received and refunded, with a button marked TESTING. Do not put a dev-profile site online.
- **Returns:** buyers can return a delivered order within 14 days and get a return tracking number.
- **Email addresses per IP:** 3 different ones in 24 hours for registering and guest orders (changeable under "Order limits").
- **Account emails:** an email that belongs to an account can only be used by that account.
- **Customer account:** profile, addresses, order history, and "Confirm delivery".
- **Staff panel:** orders, payments, shipping, cancellations, returns, refunds, customers, restocking, products, discounts, stats charts (orders, revenue and income by day, week or month), and user and role management.

## Tech stack

| Layer | Technology |
|---|---|
| Backend | JDK 25, Spring Boot 4.2.1 (Web MVC, Data JPA, Security, Validation, Flyway, Actuator), jjwt 0.13.0, MapStruct 1.6.3, Lombok 1.18.48, springdoc-openapi 3.3.0 |
| Database | PostgreSQL 17, schema managed by Flyway |
| Frontend | Angular 22, Angular Material 22, ng2-charts 11 (Chart.js), Vitest (jsdom) |
| Serving | nginx (SPA and `/api` proxy) |
| Tests | Testcontainers (PostgreSQL), Vitest, Playwright 1.66 |

## Prerequisites

- Docker with Compose v2. Nothing else is needed: Java, Maven, Node and Postgres run inside containers.

## Quick start

```bash
cp .env.example .env
chmod 600 .env
# edit .env: set POSTGRES_PASSWORD and JWT_SECRET (the file shows how to generate them),
# and SPRING_PROFILES_ACTIVE=dev if you want the mock data
docker compose up --build
```

- Shop: http://localhost:4200
- Swagger UI (`dev` profile only): http://localhost:8080/swagger-ui.html
- Health: http://localhost:8080/actuator/health

The `dev` profile seeds the mock data in [Mock data](#mock-data), but only when the `users` table is empty. To reset to fresh seed data:

```bash
docker compose down -v   # removes the database volume
docker compose up --build
```

`.env` settings:

| Variable | Default | Purpose |
|---|---|---|
| `POSTGRES_DB`, `POSTGRES_USER` | `store` | Database name and user |
| `POSTGRES_PASSWORD` | none (required) | Stored in the database volume at the first start; changing it later needs `ALTER USER` in the database too |
| `SPRING_PROFILES_ACTIVE` | empty | `dev` enables the seeder (accounts with published passwords) and Swagger |
| `ADMIN_EMAIL`, `ADMIN_PASSWORD` | empty | First admin, created only without `dev` and while there is none. Must be changed at the first login |
| `JWT_SECRET` | none (required) | HS256 key, at least 32 bytes |

PostgreSQL is not published to the host.

## Roles

Roles are hierarchical: ADMIN > MANAGER > EMPLOYEE > CUSTOMER. Each higher role has all the rights of the roles below it.

| Role | Can do |
|---|---|
| Guest | Browse, buy without an account, track an order by number and email |
| CUSTOMER | Guest rights, plus profile, saved addresses, order history, confirm delivery |
| EMPLOYEE | See orders and customers. Mark paid, change status, add carrier and tracking number. Cancel orders, record returns and refunds. Restock after delivery. Correct customer contact details, and order contact details before shipping |
| MANAGER | Add products, deactivate or phase out products, change regular prices, set discounts, view stats charts |
| ADMIN | Everything above, plus create employee accounts, assign roles, activate or deactivate accounts, reset passwords, change the unpaid-order limits. Only an ADMIN can see or edit staff accounts |

Authentication is stateless JWT with the role in its claims. Passwords are BCrypt-hashed. New passwords need at least 8 characters (12 for staff) with a lowercase letter, a capital letter and a digit. The seeded accounts are an exception. Passwords chosen by an admin must be changed at the first login, and changing a password ends all other sessions.

## Order lifecycle

```mermaid
stateDiagram-v2
    [*] --> AWAITING_PAYMENT
    AWAITING_PAYMENT --> IN_REALIZATION: mark paid
    AWAITING_PAYMENT --> CANCELLED: cancel or payment deadline passed (stock restored)
    IN_REALIZATION --> AWAITING_COURIER
    AWAITING_COURIER --> SHIPPED: tracking number required
    SHIPPED --> DELIVERED: employee or customer confirms
    IN_REALIZATION --> CANCELLED_AWAITING_REFUND: cancel (stock restored)
    AWAITING_COURIER --> CANCELLED_AWAITING_REFUND: cancel (stock restored)
    SHIPPED --> RETURN_IN_TRANSIT: cancel (return tracking number)
    RETURN_IN_TRANSIT --> CANCELLED_AWAITING_REFUND: return received (partial restock)
    CANCELLED_AWAITING_REFUND --> CANCELLED: refund sent
    DELIVERED --> RETURN_CREATED: buyer returns within 14 days
    RETURN_CREATED --> RETURN_IN_TRANSIT: return shipped
    RETURN_IN_TRANSIT --> RETURN_RECEIVED: return received (partial restock)
    RETURN_RECEIVED --> REFUNDED: refund sent
    DELIVERED --> [*]
    REFUNDED --> [*]
    CANCELLED --> [*]
```

- **Finished** orders are DELIVERED, CANCELLED or REFUNDED. All other statuses are active or cancelling.
- **Unpaid cancel:** the order goes straight to CANCELLED and the stock is returned.
- **Paid, not shipped, cancel:** stock is returned at once. The employee sends the refund and records "Refund sent" (amount and reference), which moves the order to CANCELLED.
- **Shipped cancel:** the order goes to RETURN_IN_TRANSIT and the stock is not returned yet. When the parcel arrives, the employee records the restockable quantity per item. Only that quantity goes back to stock. Then the refund is recorded as above.
- Delivered orders cannot be cancelled by staff; the buyer can return them. An order that was delivered goes through RETURN_RECEIVED and ends as REFUNDED, a cancelled shipment ends as CANCELLED. Stock is returned exactly once per order.

## Mock data

Dev seed data. Passwords are stored only as BCrypt hashes in the database. The plaintext shown here is for testing only.

Accounts (login, role, password in parentheses):

| Login | Role | Password | Notes |
|---|---|---|---|
| owner@store.local | ADMIN | (owner123) | Login is deliberately not "admin" |
| manager@store.local | MANAGER | (manager123) | |
| anna.employee@store.local | EMPLOYEE | (anna123) | Handles about half of the seeded status changes |
| piotr.employee@store.local | EMPLOYEE | (piotr123) | Handles about half of the seeded status changes |
| jan.kowalski@example.com | CUSTOMER | (jan123) | Customer 1: preferred shipment PARCEL_LOCKER, locker KRA01M, 1 address |
| katarzyna.wisniewska@example.com | CUSTOMER | (katarzyna123) | Customer 2: COURIER, 2 addresses (Home default, Work) |
| michal.zielinski@example.com | CUSTOMER | (michal123) | Customer 3: COURIER, 1 address |

Orders. Seeded orders have fixed numbers (oldest first); all other orders get random ones. The year is the year of the order date, so it reflects the seed run (2026 here). Tracking numbers follow `6200000000NNPL`.

| # | Order number | Customer or guest email | Status | Tracking |
|---|---|---|---|---|
| 1 | ST-2026-000001 | marek.kaminski@example.pl (guest) | DELIVERED | 620000000001PL |
| 2 | ST-2026-000002 | agnieszka.krol@example.pl (guest) | DELIVERED | 620000000002PL |
| 3 | ST-2026-000003 | jan.kowalski@example.com | DELIVERED | 620000000003PL |
| 4 | ST-2026-000004 | bartosz.mazur@example.pl (guest) | DELIVERED | 620000000004PL |
| 5 | ST-2026-000005 | katarzyna.wisniewska@example.com | DELIVERED | 620000000005PL |
| 6 | ST-2026-000006 | zofia.wrobel@example.pl (guest) | DELIVERED | 620000000006PL |
| 7 | ST-2026-000007 | tomasz.lewandowski@example.pl (guest) | DELIVERED | 620000000007PL |
| 8 | ST-2026-000008 | lukasz.pawlak@example.pl (guest) | DELIVERED | 620000000008PL |
| 9 | ST-2026-000009 | jan.kowalski@example.com | DELIVERED | 620000000009PL |
| 10 | ST-2026-000010 | magdalena.sikora@example.pl (guest) | DELIVERED | 620000000010PL |
| 11 | ST-2026-000011 | robert.baran@example.pl (guest) | DELIVERED | 620000000011PL |
| 12 | ST-2026-000012 | joanna.duda@example.pl (guest) | DELIVERED | 620000000012PL |
| 13 | ST-2026-000013 | katarzyna.wisniewska@example.com | DELIVERED | 620000000013PL |
| 14 | ST-2026-000014 | ewa.dabrowska@example.pl (guest) | SHIPPED | 620000000014PL |
| 15 | ST-2026-000015 | jan.kowalski@example.com | SHIPPED | 620000000015PL |
| 16 | ST-2026-000016 | michal.zielinski@example.com | IN_REALIZATION | none |
| 17 | ST-2026-000017 | pawel.wojcik@example.pl (guest) | AWAITING_PAYMENT | none |

Guest orders have no account. Track them with the order number and email. Orders 1 to 17 cover the cases of the seed data as follows: customer 1 has 2 DELIVERED and 1 SHIPPED, customer 2 has 2 DELIVERED, customer 3 has 1 IN_REALIZATION, and the guests have 1 DELIVERED (#7), 1 SHIPPED (#14) and 1 AWAITING_PAYMENT (#17). The other orders add data for the charts. Orders #16 and #17 hold stock but are not finished. #17 is unpaid and dated one hour before seeding, so it is cancelled automatically about 23 hours later.

Products (16, prices in PLN):

| Case | Product |
|---|---|
| Low stock (3 left, threshold 5) | Camping Headlamp |
| Out of stock | Folding Camp Stool |
| PHASING_OUT (4 left) | Glass Pitcher 1.5 L |
| INACTIVE (hidden from the shop) | Vintage Desk Clock |
| Active discount | Cast Iron Skillet 26 cm (20%), Ergonomic Desk Lamp (fixed price 89.00), Insulated Bottle 750 ml (15%) |

The seed data and `DataSeeder.java` must stay in sync. When you change seed accounts, orders or products, update this section and `docs/seed-data.md` too.

## Emails

A new account is confirmed through an emailed link, every order placed on the site is confirmed by email, and customers can reset a forgotten password by email. Without a mail account, accounts work at once and no reset link can be sent. It is off until a mail account is set.

1. Turn on 2-step verification for the Google account, then create an app password (Google account > Security).
2. Copy `mail.env.example` to `mail.env` (git ignores it) and fill in `MAIL_USERNAME` and `MAIL_PASSWORD`, then run `chmod 600 mail.env`.
3. Run `docker compose up -d --build`.

A failed email never blocks an order; `docker compose logs backend` shows `Could not send the ...`. There is no retry. Guest addresses are not verified, so a message can reach someone who did not order, and Gmail limits how many a personal account may send per day. Another mail server can be set with `MAIL_HOST` and `MAIL_PORT`.

## Running the tests

### Backend

```bash
docker compose -f docker-compose.test.yml run --rm backend-test
docker compose -f docker-compose.test.yml down
```

Testcontainers talks to a `docker:dind` sidecar over TCP (`DOCKER_HOST=tcp://dind:2375`). The Maven container never mounts `/var/run/docker.sock`, so it cannot reach the host's Docker daemon. The `dind` service runs privileged and its TCP API is unauthenticated, so it is not a hard security boundary; its port is never published to the host.

The services run as `UID:GID` (default `1000:1000`). If your user has other IDs, set the `UID` and `GID` variables in your environment before running these commands.

The backend tests include the concurrency test (10 parallel orders on a product with stock 1, against real PostgreSQL), order lifecycle and cancellation tests, role access matrix, stats buckets, and the seeder check.

### Frontend unit tests

Vitest with jsdom, no browser needed:

```bash
docker run --rm --user "$(id -u):$(id -g)" -e HOME=/tmp \
  -v "$PWD/frontend":/app -w /app node:24 npm install
docker run --rm --user "$(id -u):$(id -g)" -e HOME=/tmp \
  -v "$PWD/frontend":/app -w /app node:24 npx ng test --watch=false
```

### End-to-end tests (Playwright)

The E2E suite in `e2e/` runs against the full stack, so start it first. The override raises the rate limits, because the suite logs in many times from one address. The separate project name (`-p`) gives it its own database, so your data stays clean; stop your normal stack first, because both use the same ports:

```bash
docker compose down
SPRING_PROFILES_ACTIVE=dev docker compose -p store-e2e -f docker-compose.yml -f docker-compose.e2e.yml up --build -d

docker run --rm --user "$(id -u):$(id -g)" -e HOME=/tmp -v "$PWD/e2e":/e2e -w /e2e mcr.microsoft.com/playwright:v1.66.0-noble npm install

docker run --rm --ipc=host --user "$(id -u):$(id -g)" -e HOME=/tmp --network store-e2e_default -v "$PWD/e2e":/e2e -w /e2e \
  -e BASE_URL=http://frontend:8080 mcr.microsoft.com/playwright:v1.66.0-noble \
  npx playwright test
```

Traces and screenshots of failed tests are written to `e2e/test-results/`. Do not commit that folder. When you are done, remove the test stack and its database with `docker compose -p store-e2e -f docker-compose.yml -f docker-compose.e2e.yml down -v`.

Ports 4200 and 8080 are bound to 127.0.0.1 only, because the seeded accounts have published passwords. The stack does not start without `JWT_SECRET` and `POSTGRES_PASSWORD`.

## Sharing it through a public link

```bash
docker compose --profile tunnel up -d
docker compose logs tunnel      # shows the https://....trycloudflare.com address
docker compose --profile tunnel stop tunnel
```

This Cloudflare Quick Tunnel needs no account and is meant for demos: the address changes at every start and there is no uptime guarantee. **While it runs, the site is on the public internet.** With the `dev` profile the accounts above, including the admin, have published passwords, so share the link privately and ask people not to enter real details.

## Real use

- Start with an empty database and an empty `SPRING_PROFILES_ACTIVE`. Turning `dev` off later does not remove the mock accounts.
- Set `ADMIN_EMAIL` and `ADMIN_PASSWORD` for the first start, log in, change the password, then remove both.
- Put an HTTPS proxy in front, or use a named Cloudflare tunnel. If the proxy is not the `tunnel` service, set `TRUSTED_PROXY` (and the header in `frontend/nginx/default.conf.template`), or all visitors share one rate limit.
- Run one backend instance: failed-login counters are kept in memory.
- Who changed users, products, prices and discounts is in the `audit_log` table.

### Updating the images

Images are pinned by digest, so the base images do not change by themselves. The Dockerfiles also install the latest OS security updates, so a build without cache can still differ. To update one, look up the current digest and replace it in the compose file or Dockerfile:

```bash
docker buildx imagetools inspect postgres:17 --format '{{.Manifest.Digest}}'
```

## Project layout

```
docker-compose.yml          app stack: db, backend, frontend
docker-compose.e2e.yml      raised rate limits for the E2E tests
docker-compose.test.yml     backend tests with the dind sidecar
.env.example                copy to .env
backend/                    Spring Boot app (com.store.*), Flyway migrations
frontend/                   Angular app (src/app/core, shop, admin, shared)
e2e/                        Playwright tests
docs/api-contract.md        API shapes (backend and frontend contract)
docs/seed-data.md           seed accounts and orders
CLAUDE.md                   project spec, domain rules and build order
```

For the full endpoint list and DTO shapes, see [docs/api-contract.md](docs/api-contract.md). For business rules, see [CLAUDE.md](CLAUDE.md).
