# API contract (backend ⇄ frontend)

Binding for both sides. The business rules live in CLAUDE.md; this file fixes the **shapes**. If a change is needed, update this file in the same change.

## Conventions
- All paths are under `/api`. JSON in camelCase. Money is a JSON number with 2 decimals (BigDecimal). Timestamps are ISO-8601 UTC strings (`Instant`). Dates are `yyyy-MM-dd`.
- Auth: `Authorization: Bearer <jwt>`. JWT claims: `sub` = user id, `email`, `role`, `name`, `ver` (token version; an older one is rejected with 401). Tokens last 24 h for customers and 8 h for staff.
- Error body for every 4xx/5xx: `{ "status": 409, "code": "INSUFFICIENT_STOCK", "message": "Only 0 left of \"Desk Lamp\"", "fieldErrors": { "email": "must not be blank" } }`. `fieldErrors` is present only for validation errors (code `VALIDATION_FAILED`, 400).
  - Codes: `VALIDATION_FAILED` 400, `BAD_CREDENTIALS` 401, `UNAUTHORIZED` 401, `FORBIDDEN` 403, `NOT_FOUND` 404, `INSUFFICIENT_STOCK` 409, `INVALID_STATUS_TRANSITION` 409, `EMAIL_TAKEN` 409, `DISCOUNT_OVERLAP` 409, `ACCOUNT_INACTIVE` 403, `BAD_REQUEST` 400, `WEAK_PASSWORD` 400, `PASSWORD_CHANGE_REQUIRED` 403, `TOO_MANY_UNPAID_ORDERS` 409, `TOO_MANY_RESERVED_PIECES` 409, `TOO_MANY_ATTEMPTS` 429 (failed logins, from the backend), `TOO_MANY_REQUESTS` 429 (rate limit, from nginx), `CONFLICT` 409 (concurrent change, or a new regular price that is not above a current or scheduled fixed-price discount).
- Page: `{ "content": [...], "page": 0, "size": 20, "totalElements": 42, "totalPages": 3 }`. Query params `page` (0-based), `size` (default 20, max 100).
- Enums:
  - `Role`: CUSTOMER, EMPLOYEE, MANAGER, ADMIN
  - `ProductStatus`: ACTIVE, PHASING_OUT, INACTIVE
  - `StockState`: IN_STOCK, LOW, OUT
  - `ShipmentMethod`: COURIER, PARCEL_LOCKER, STORE_PICKUP
  - `OrderStatus`: AWAITING_PAYMENT, IN_REALIZATION, AWAITING_COURIER, SHIPPED, DELIVERED, CANCELLED_AWAITING_REFUND, CANCELLED, and for returns by the buyer RETURN_CREATED, RETURN_IN_TRANSIT (also a shipped order cancelled by staff), RETURN_RECEIVED, REFUNDED
  - `OrderGroup`: ACTIVE (AWAITING_PAYMENT..SHIPPED), CANCELLING (RETURN_CREATED, RETURN_IN_TRANSIT, RETURN_RECEIVED, CANCELLED_AWAITING_REFUND), FINISHED (DELIVERED, CANCELLED, REFUNDED)
  - `PaymentMethod`: FAST, BANK_TRANSFER
  - `DiscountType`: PERCENT, PRICE
  - `Granularity`: DAY, WEEK, MONTH

## DTOs
```
UserDto        { id, email, firstName, lastName, phone, role, active, preferredShipmentMethod|null, lastParcelLockerCode|null, createdAt, mustChangePassword }
AuthResponse   { token, user: UserDto }
AddressDto     { id, label, street, city, postalCode, country, isDefault }          // request: same without id
AddressInput   { street, city, postalCode, country }                                // order snapshot, no id
ContactDto     { firstName, lastName, email, phone }
DiscountInfo   { id, type, value, endsAt }
ProductDto     { id, name, description, imageUrl|null, categories: string[], regularPrice, price, discount: DiscountInfo|null,
                 stock, lowStockThreshold, stockState, status }                     // price = effective price
AdminProductDto = ProductDto + { costPrice, soldCount, createdAt }
DiscountDto    { id, productId, productName, type, value, startsAt, endsAt, createdBy (name), active (boolean, now within range) }
OrderItemDto   { id, productId, productName, quantity, unitPrice, lineTotal, returnedQuantity, restockedQuantity }
HistoryDto     { status, changedAt, changedBy|null (staff/customer name, null = system/guest), note|null }
OrderDto       { id, orderNumber, status, group, createdAt, userId|null, contact: ContactDto, shippingAddress: AddressInput|null,
                 shipmentMethod, parcelLockerCode|null, carrier|null, trackingNumber|null,
                 items: OrderItemDto[], totalAmount, paymentMethod, paymentDueAt|null,
                 paidAt|null, cancellationReason|null, cancelledAt|null, returnTrackingNumber|null, returnReceivedAt|null,
                 refundAmount|null, refundReference|null, refundedAt|null, history: HistoryDto[] }
TrackingDto    = OrderDto without { id, userId, contact, shippingAddress, parcelLockerCode, refundReference }
OrderSummaryDto{ id, orderNumber, status, group, createdAt, customerName, email, guest (boolean), totalAmount, itemCount }
UserDetailDto  { user: UserDto, addresses: AddressDto[], orders: OrderSummaryDto[] }
StatsDto       { granularity, from, to, buckets: [{ period (date of bucket start), orders, revenue, income }], totals: { orders, revenue, income } }
```
Order numbers look like `ST-2026-7KQ2MX9RTB`: the year and 10 random characters (no 0, O, 1, I, L), so they cannot be guessed. Seeded orders keep `ST-<year>-000001` to `000017`. Tracking needs both the number and the email (case-insensitive); a mismatch is 404.

## Public
| Method | Path | Body / params | Returns |
|---|---|---|---|
| POST | /auth/register | `{ firstName, lastName, email, phone, password }` (password: see "Passwords") | 201 AuthResponse (role CUSTOMER) |
| POST | /auth/login | `{ email, password }` | AuthResponse; 401 BAD_CREDENTIALS; 403 ACCOUNT_INACTIVE; 429 TOO_MANY_ATTEMPTS |
| GET | /products | `q, category, sort (name\|priceAsc\|priceDesc\|newest), page, size` | Page<ProductDto> (ACTIVE + PHASING_OUT only) |
| GET | /products/categories | | string[] |
| GET | /products/{id} | | ProductDto; 404 if INACTIVE |
| GET | /home | | `{ discounted: ProductDto[], popular: ProductDto[] }` |
| POST | /orders | `{ items: [{ productId, quantity }], contact: ContactDto, shipmentMethod, parcelLockerCode?, address?: AddressInput }` | 201 OrderDto |
| POST | /orders/track | `{ number, email }` (in the body, so they stay out of logs and browser history) | TrackingDto |

`POST /orders` works with or without a token; with a CUSTOMER token the order is linked to the user and the shipment preference is updated (rule 10). COURIER requires `address`; PARCEL_LOCKER requires `parcelLockerCode`; STORE_PICKUP needs neither. Any price fields sent are ignored. New orders start as AWAITING_PAYMENT.

`priceAsc`/`priceDesc` order by the effective price (`price`). `popular` holds up to 8 products by quantity in non-cancelled orders of the last 30 days, so it can be shorter or empty. `POST /orders` accepts at most 50 entries in `items` (400 VALIDATION_FAILED), 10 pieces per product and 50 pieces in total after merging (400 BAD_REQUEST). At a limit of unpaid orders (default 2: guest orders per email and per IP address, or orders per account for a logged-in caller) the answer is 409 TOO_MANY_UNPAID_ORDERS; more reserved pieces per account (default 20) or per IP address (default 50) than allowed is 409 TOO_MANY_RESERVED_PIECES. An email that belongs to an account other than the caller's is 409 EMAIL_TAKEN (also in order contact corrections).

`paymentMethod` is always FAST for new orders (BANK_TRANSFER appears only on old ones), and `paymentDueAt` is 24 h after the order. An order still unpaid after that is cancelled automatically (checked every 10 minutes): status CANCELLED, stock returned, `changedBy: null` in the history.

### Passwords
Every newly set password needs at least 8 characters for customers and 12 for staff, a lowercase letter, a capital letter and a digit, and at most 72 bytes (400 WEAK_PASSWORD).

### Limits
Text fields are limited to their database column length, money to 10 integer and 2 decimal digits (400 VALIDATION_FAILED). nginx limits requests per visitor IP: login 10/min, register 5/min, orders 6/min, tracking 30/min, each with a small burst.

## Customer (any logged-in user)
| Method | Path | Body | Returns |
|---|---|---|---|
| GET | /me | | UserDto |
| PUT | /me | `{ firstName, lastName, phone, preferredShipmentMethod?, lastParcelLockerCode? }` | UserDto |
| PUT | /me/password | `{ currentPassword, newPassword }` | AuthResponse (new token; all other sessions end). Wrong current password: 400 BAD_REQUEST |
| GET | /me/addresses | | AddressDto[] |
| POST | /me/addresses | AddressDto without id | 201 AddressDto |
| PUT | /me/addresses/{id} | AddressDto without id | AddressDto |
| DELETE | /me/addresses/{id} | | 204 |
| GET | /me/orders | | OrderDto[] newest first |
| POST | /me/orders/{id}/confirm-delivery | | OrderDto (SHIPPED → DELIVERED only) |

While `mustChangePassword` is true (new staff account, reset password, customer promoted to staff), everything under `/me` and `/admin` answers 403 PASSWORD_CHANGE_REQUIRED, except `GET /me` and `PUT /me/password`.

Setting `isDefault: true` on one address clears it on the others. The first address becomes the default.

## Employee+ (`/admin`)
| Method | Path | Body / params | Returns |
|---|---|---|---|
| GET | /admin/orders | `group, status, q (number/email/name), page, size` | Page<OrderSummaryDto> newest first |
| GET | /admin/orders/{id} | | OrderDto |
| POST | /admin/orders/{id}/mark-paid | `{ note? }` | OrderDto |
| PATCH | /admin/orders/{id}/status | `{ status, note? }` | OrderDto. Allowed: IN_REALIZATION→AWAITING_COURIER, AWAITING_COURIER→SHIPPED (needs trackingNumber), SHIPPED→DELIVERED, RETURN_CREATED→RETURN_IN_TRANSIT |
| PATCH | /admin/orders/{id}/shipment | `{ carrier, trackingNumber }` | OrderDto (not after DELIVERED or any cancellation status) |
| PATCH | /admin/orders/{id}/contact | `{ contact: ContactDto, address?: AddressInput, parcelLockerCode? }` | OrderDto (only before SHIPPED) |
| POST | /admin/orders/{id}/cancel | `{ reason }` | OrderDto (path from rule 5a) |
| PATCH | /admin/orders/{id}/return-shipment | `{ returnTrackingNumber }` | OrderDto (RETURN_CREATED or RETURN_IN_TRANSIT only) |
| POST | /admin/orders/{id}/return-received | `{ items: [{ orderItemId, restockQuantity }], note? }` (missing item = full quantity) | OrderDto (RETURN_IN_TRANSIT only): RETURN_RECEIVED if it had been delivered, else CANCELLED_AWAITING_REFUND |
| POST | /admin/orders/{id}/refund | `{ amount?, reference }` | OrderDto: CANCELLED_AWAITING_REFUND→CANCELLED, RETURN_RECEIVED→REFUNDED |
| GET | /admin/users | `q (email/first/last/full name), role, page, size` | Page<UserDto> |
| GET | /admin/users/{id} | | UserDetailDto |
| PATCH | /admin/users/{id}/contact | `{ email?, phone? }` | UserDto; 409 EMAIL_TAKEN |
| GET/POST | /admin/users/{id}/addresses | as /me/addresses | |
| PUT/DELETE | /admin/users/{id}/addresses/{addressId} | | |
| GET | /admin/products | `q, status, page, size` | Page<AdminProductDto> (all statuses) |
| POST | /admin/products/{id}/restock | `{ quantity (>0), note? }` | AdminProductDto |

Staff accounts are for ADMIN only: for others, `GET /admin/users` returns only customers (whatever `role` says), and reading or changing a staff account or its addresses is 403 FORBIDDEN.

## Manager+
| Method | Path | Body / params | Returns |
|---|---|---|---|
| POST | /admin/products | `{ name, description, imageUrl? (https only), categories (1–10 names; unknown ones are created), regularPrice, costPrice, stock, lowStockThreshold? }` | 201 AdminProductDto |
| PUT | /admin/products/{id} | same without `stock` | AdminProductDto |
| PATCH | /admin/products/{id}/status | `{ status }` | AdminProductDto |
| PATCH | /admin/products/{id}/price | `{ regularPrice }` | AdminProductDto |
| GET | /admin/discounts | `productId?, activeOnly?` | DiscountDto[] |
| POST | /admin/discounts | `{ productId, type, value, startsAt, endsAt }` | 201 DiscountDto; 409 DISCOUNT_OVERLAP |
| PUT | /admin/discounts/{id} | same | DiscountDto |
| DELETE | /admin/discounts/{id} | | 204 |
| GET | /admin/stats | `granularity, from, to` (dates; default last 30 days) | StatsDto |

`PUT /admin/products/{id}` and `PATCH .../price` return 409 CONFLICT while a current or scheduled PRICE discount is >= the new regular price.

## Admin
| Method | Path | Body | Returns |
|---|---|---|---|
| POST | /admin/employees | `{ firstName, lastName, email, phone, password, role (EMPLOYEE\|MANAGER\|ADMIN) }` | 201 UserDto (`mustChangePassword: true`) |
| POST | /admin/users/{id}/reset-password | `{ password }` (temporary) | UserDto (`mustChangePassword: true`; the user's sessions end). Not for your own account (400) |
| PATCH | /admin/users/{id}/role | `{ role }` | UserDto |
| PATCH | /admin/users/{id}/active | `{ active }` | UserDto |

An admin cannot change their own role or deactivate themselves (400 BAD_REQUEST).

## Backend implementation notes (orders and stats)
- `POST /orders`: items with the same `productId` are merged. A missing product is 404 NOT_FOUND; an INACTIVE product or too little stock is 409 INSUFFICIENT_STOCK (message `Only N left of "<name>"`), and the whole order is rolled back. Any logged-in user (not only CUSTOMER) gets the order linked to them and their shipment preference updated; for PARCEL_LOCKER `lastParcelLockerCode` is also updated. `address` is only stored for COURIER, `parcelLockerCode` only for PARCEL_LOCKER.
- Staff names in `history[].changedBy` are shown only on `/admin/orders*` responses. `POST /orders`, `POST /orders/track` and `/me/orders*` return `changedBy: null` and `note: null` for every entry (`cancellationReason` stays visible).
- `history` also gets a row without a status change when staff edit shipment, contact or the return tracking number: it repeats the current `status` and carries a `note` (for example "Shipment set: DPD TRK-1"). Group rows by status change if you draw a timeline.
- `PATCH /admin/orders/{id}/status` to SHIPPED without a tracking number is 409 INVALID_STATUS_TRANSITION. Every rejected transition, including an unknown target such as AWAITING_PAYMENT, is 409 INVALID_STATUS_TRANSITION (payment goes through `mark-paid`).
- `POST /admin/orders/{id}/return-received`: the body is optional (empty means full quantities). Invalid `orderItemId`, duplicates, or `restockQuantity` outside 0..quantity are 400. `returnedQuantity` is set to the full item quantity, `restockedQuantity` to the restocked part.
- Cancelling an unpaid or paid-not-shipped order sets `restockedQuantity = quantity` on every item and logs a `stock_deliveries` row with source RETURN.
- A PHASING_OUT product that became INACTIVE by selling out goes back to PHASING_OUT when a cancellation, expiry or return puts stock back. A product whose status a manager set stays as it is.
- Changes by staff to users, addresses, products, prices and discounts, and corrections of an order's contact details, are written to the `audit_log` table (actor, action, target, old and new values; never passwords). There is no endpoint for it.
- `POST /admin/orders/{id}/refund`: `amount` must be above 0 and at most the order total (400 otherwise); `reference` is required. Only CANCELLED_AWAITING_REFUND accepts it.
- `GET /admin/stats`: UTC dates. `period` is the first day of the bucket (WEEK starts on Monday, MONTH on the 1st). The first bucket may start before `from` (the week/month that contains it) and counts only orders inside `from..to`. Empty buckets are returned with zeros. Income uses the order's `total_cost` snapshot (= sum of `unit_cost × quantity`). `from > to` or a range over about 10 years is 400.

## Settings (ADMIN)
| Method | Path | Body | Response |
|---|---|---|---|
| GET | /admin/settings/order-limits | – | OrderLimits |
| PUT | /admin/settings/order-limits | OrderLimits | OrderLimits; 400 VALIDATION_FAILED outside 1–100000 |

OrderLimits: `{ maxUnpaidPerEmail, maxUnpaidPerUser, maxUnpaidPerIp, maxReservedPiecesPerIp, maxReservedPiecesPerUser }`

## Email confirmation, password reset and buyer cancellation
| Method | Path | Body | Response |
|---|---|---|---|
| POST | /auth/register | RegisterRequest | 201 `{ token, user, confirmationRequired }`; token and user are null while confirmation is required |
| POST | /auth/confirm-email | `{ token }` | 204; 400 INVALID_LINK |
| POST | /auth/resend-confirmation | `{ email }` | 204 always |
| POST | /auth/forgot-password | `{ email }` | 204 always (mail goes to active customers only, and not within 3 days of a staff email change) |
| POST | /auth/reset-password | `{ token, password }` | 204; 400 INVALID_LINK or WEAK_PASSWORD |
| POST | /me/orders/{id}/cancel | – | OrderDto; 404 not yours; 409 INVALID_STATUS_TRANSITION once shipped |
| POST | /orders/track/cancel | `{ number, email }` | TrackingDto; 404; 409 LOGIN_REQUIRED (account order) or INVALID_STATUS_TRANSITION |

Login of an unconfirmed account is 403 EMAIL_NOT_CONFIRMED. Customer passwords need 8 characters only; staff need 12 with mixed characters.

## Returns and the limit of addresses per IP
| Method | Path | Body | Response |
|---|---|---|---|
| POST | /me/orders/{id}/return | – | OrderDto (RETURN_CREATED); 404 not yours; 409 INVALID_STATUS_TRANSITION unless DELIVERED, or RETURN_PERIOD_OVER after 14 days |
| POST | /orders/track/return | `{ number, email }` | TrackingDto; 404; 409 as above, or LOGIN_REQUIRED |

OrderDto and TrackingDto have `returnUntil` (null unless DELIVERED). Buyer cancellation is refused once a tracking number is set.
`POST /auth/register` and guest `POST /orders` answer 429 TOO_MANY_EMAILS for a 4th different address from one IP in 24 h.
OrderLimits also has `maxEmailsPerIp` (default 3).

For a signed-in caller, `POST /orders` ignores `contact.email` and uses the account's email.

## Testing aid (dev profile only, `app.testing.order-steps`)
| Method | Path | Body | Response |
|---|---|---|---|
| GET | /testing | – | `{ orderSteps: boolean }` |
| POST | /me/orders/{id}/test-advance | – | OrderDto, moved to its next step; 404 when off or not yours; 409 when there is no next step |
| POST | /orders/track/test-advance | `{ number, email }` | TrackingDto; same, or 409 LOGIN_REQUIRED |

Every change to SHIPPED (by staff or by this) emails the carrier and tracking number to the order's contact.

## Categories (MANAGER+)
| Method | Path | Body | Response |
|---|---|---|---|
| GET | /admin/categories | – | `[{ id, name, productCount }]`, also those without a product |
| POST | /admin/categories | `{ name }` | 201, the category; 409 CATEGORY_EXISTS |
| PUT | /admin/categories/{id} | `{ name }` | the category; 404; 409 CATEGORY_EXISTS |
| DELETE | /admin/categories/{id} | – | 204; 404; 409 CATEGORY_IN_USE while a product has it |

Names are unique regardless of letter case. The shipping email holds the carrier and tracking number, never the order number.

## Cart of an account (CUSTOMER+)
| Method | Path | Body | Response |
|---|---|---|---|
| GET | /me/cart | – | `[{ product: ProductDto, quantity }]`, without INACTIVE products |
| PUT | /me/cart | `{ items: [{ productId, quantity (1–10) }] }`, at most 100 | 204; replaces the whole cart, unknown products are skipped |

A guest's cart exists only in the browser (sessionStorage).
