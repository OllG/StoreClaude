# data-testid reference

Scheme: kebab-case; ids/enums as suffix (`product-card-12`, `shipment-method-PARCEL_LOCKER`). Repeating rows have a row id testid, with generic child testids to be used scoped inside the row (`page.getByTestId('product-card-12').getByTestId('add-to-cart')`).

## Nav (app shell)
`nav-home-logo`, `nav-home`, `nav-products`, `nav-track`, `nav-search` (input), `nav-search-submit`, `nav-cart`, `cart-count` (visually hidden text, the number of items), `nav-login`, `nav-register`, `nav-account-menu` (opens menu), `nav-account`, `nav-my-orders`, `nav-admin` (Staff panel, role >= EMPLOYEE), `nav-logout`. Menu items exist in DOM only after `nav-account-menu` is clicked.

## Products / home
- Home: `home-discounted`, `home-popular` (sections), `home-all-products`.
- List: `product-search` (input, Enter applies), `product-category` (select; options `category-option-<name>`, `category-option-all`), `product-sort`, `product-grid`, `product-paginator`, `no-products`.
- Card: `product-card-<id>` (attribute `data-product-name`), inside: `product-link`, `product-name`, `product-price`, `product-regular-price` (only with discount), `discount-badge`, `stock-badge` (`data-state` = LOW|OUT, text "Only N left"/"Out of stock"; absent when plenty in stock), `add-to-cart` (disabled when out of stock), `image-placeholder`.
- Detail: `product-detail-<id>`, `product-name`, `product-category`, `product-price`, `product-regular-price`, `discount-badge`, `stock-badge`, `product-description`, `product-quantity` (input), `add-to-cart`, `product-not-found`.

## Cart / checkout
- Cart: `cart-empty`, `cart-table`, `cart-item-<productId>` rows with `cart-item-name`, `cart-item-price`, `cart-item-quantity` (input), `cart-item-total`, `cart-item-remove`; `cart-total`, `go-to-checkout`, `cart-clear`.
- Checkout: `checkout-form`, `checkout-first-name`, `checkout-last-name`, `checkout-email`, `checkout-phone`, `shipment-method-group`, `shipment-method-COURIER|PARCEL_LOCKER|STORE_PICKUP` (mat-radio-button; click it), `saved-address-select`, `saved-address-option-<id>`, `checkout-street`, `checkout-postal-code`, `checkout-city`, `checkout-country`, `checkout-locker-code`, `checkout-pickup-info`, `checkout-summary`, `checkout-summary-item`, `checkout-total`, `checkout-error` (e.g. 409 message), `checkout-back-to-cart`, `place-order`, `checkout-empty`.
- Checkout also: `checkout-payment` (note), `checkout-login` (instead of `checkout-back-to-cart` when the email belongs to an account).
- Order limits (`/admin/limits`, admin): `admin-menu-limits`, `limits-form`, `limit-unpaid-email`, `limit-unpaid-user`, `limit-unpaid-ip`, `limit-pieces-ip`, `limit-pieces-user`, `limits-save`, `limits-load-error`, `limits-retry`.
- Confirmation (`/order-confirmation/:number`): `confirmation-order-number`, `confirmation-payment-due`, `confirmation-track-link`, `confirmation-continue`.

## Tracking (`/track`, prefilled from the router state by the confirmation page)
`track-form`, `track-number`, `track-email`, `track-submit`, `track-not-found`, `track-error`; result (shared `app-order-view`, also used in my-orders details): `order-view`, `order-number`, `order-status` (`data-status` = enum value, text = label), `order-shipment`, `order-payment`, `order-tracking-number`, `order-return-tracking`, `order-cancel-reason`, `order-refund`, `order-items`, `order-item`, `order-total`, `order-timeline`, `order-history-entry`.

## Auth
`login-form`, `login-email`, `login-password`, `login-submit`, `login-error`, `login-to-register`; `register-form`, `register-first-name`, `register-last-name`, `register-email`, `register-phone`, `register-password`, `register-password-rules`, `register-submit`, `register-error`.

## Change password (`/change-password`)
`password-form`, `password-required` (only when forced), `password-current`, `password-new`, `password-rules`, `password-repeat`, `password-error`, `password-submit`.

## Account (`/account`)
Profile: `profile-form`, `profile-email`, `profile-first-name`, `profile-last-name`, `profile-phone`, `profile-shipment-method` (select), `profile-shipment-option-<METHOD>`, `profile-locker-code`, `profile-save`, `account-change-password`.
Addresses: `address-list`, `address-<id>` rows (children `address-label`, `address-text`, `address-default-badge`, `address-edit`, `address-delete`), `address-empty`; form `address-form`, `address-input-label|street|postal-code|city|country`, `address-input-default` (checkbox), `address-save`, `address-cancel-edit`.

## My orders (`/my-orders`)
Sections `my-orders-active` (includes cancellation in progress), `my-orders-finished`, `my-orders-empty`; rows `my-order-<orderNumber>` with `my-order-number`, `my-order-status` (`data-status`), `my-order-total`, `my-order-details` (expands `order-view`), `confirm-delivery` (SHIPPED only).

## Admin
Routes under `/admin`: `orders`, `orders/:id`, `customers`, `customers/:id`, `restock`, `products`, `discounts`, `stats`, `users` (manager/admin ones are role-guarded and redirect to `/`). Dialog buttons close the dialog on confirm; the API call follows.

- Menu: `admin-menu`; items `admin-menu-orders|customers|restock` (Employee+), `admin-menu-products|discounts|stats` (Manager+), `admin-menu-users` (Admin only). Items not allowed for the role are absent from the DOM.
- Orders list: `orders-filter` (toggle group), `orders-filter-ACTIVE|CANCELLING|FINISHED`, `orders-status-select` (options `orders-status-option-<STATUS>` / `orders-status-option-ALL`), `orders-search` (Enter applies), `orders-search-submit`, `orders-table`, `orders-empty`, `orders-paginator`. Rows `order-row-<orderNumber>` (`data-status`) with `order-row-number`, `order-row-status` (`data-status`), `order-row-guest` (guest orders only), `order-row-open`.
- Order detail: `admin-order-detail` (`data-status`), the shared `order-view` testids, `order-contact`, `order-customer-link`, `order-paid`, `order-return-received`, `order-back`, `order-actions`, `no-actions`.
  - Action buttons (present only when valid for the status): `action-mark-paid`, `action-awaiting-courier`, `action-mark-shipped` (disabled until a tracking number is saved; hint `shipped-hint`), `action-mark-delivered`, `action-cancel`, `action-receive`, `action-refund`, `action-edit-contact`.
  - Shipment form (AWAITING_COURIER): `shipment-form`, `shipment-carrier`, `shipment-tracking`, `shipment-save`. Return form (RETURN_IN_TRANSIT): `return-form`, `return-tracking`, `return-save`, `return-warning`.
  - Cancel dialog: `cancel-dialog`, `cancel-path-info`, `cancel-reason`, `cancel-confirm`, `cancel-dialog-close`.
  - Receive dialog: `receive-dialog`, `receive-warning`, `receive-qty-<orderItemId>`, `receive-note`, `receive-confirm`, `receive-dialog-close`.
  - Refund dialog: `refund-dialog`, `refund-amount`, `refund-reference`, `refund-confirm`, `refund-dialog-close`.
  - Contact dialog: `contact-dialog`, `contact-first-name|last-name|email|phone`, `contact-street|postal-code|city|country` (COURIER), `contact-locker` (PARCEL_LOCKER), `contact-save`, `contact-dialog-close`.
- Customers: `customers-search`, `customers-search-submit`, `customers-table`, `customers-empty`, `customers-paginator`; rows `customer-row-<userId>` (`data-email`) with `customer-row-email`, `customer-row-open`.
  - Detail: `customer-name`, `customer-preference`, `customer-back`, `customer-email`, `customer-phone`, `customer-contact-save`, `customer-contact-error` (inline, e.g. EMAIL_TAKEN), `customer-contact-ok`; addresses `customer-address-list`, `customer-address-<id>` (children `customer-address-label|text|default|edit|delete`), `customer-address-empty`, form `customer-address-form`, `customer-address-input-label|street|postal-code|city|country|default`, `customer-address-save`, `customer-address-cancel-edit`; orders `customer-orders`, `customer-order-<orderNumber>` (children `customer-order-status`, `customer-order-open`), `customer-orders-empty`.
- Restock: `restock-search`, `restock-search-submit`, `restock-table`, `restock-empty`, `restock-paginator`; rows `restock-row-<productId>` (`data-product-name`; children `restock-row-name`, `restock-row-stock`, `restock-open`); dialog `restock-dialog`, `restock-quantity`, `restock-note`, `restock-confirm`, `restock-cancel`.
- Products (Manager+): `products-search`, `products-status-filter` (options `products-status-option-<STATUS>`), `products-search-submit`, `product-add`, `products-table`, `products-empty`, `products-paginator`; rows `product-row-<id>` (`data-product-name`, `data-status`) with `product-row-name|status|stock|sold|regular-price|price|discount`, `product-edit`, `product-status`, `product-price`.
  - Form dialog: `product-dialog`, `product-input-name|description|image-url|category|price|cost|stock|threshold` (stock only when creating), `product-save`, `product-cancel`. Status dialog: `status-dialog`, `status-select`, `status-option-<STATUS>`, `status-help`, `status-confirm`, `status-cancel`. Price dialog: `price-dialog`, `price-input`, `price-confirm`, `price-cancel`.
- Discounts (Manager+): `discount-add`, `discounts-table`, `discounts-empty`; rows `discount-row-<id>` (`data-product-name`; children `discount-row-product|value|active` (`data-active`), `discount-edit`, `discount-delete`). Form dialog: `discount-form`, `discount-product` (options `discount-product-option-<id>`), `discount-type` (`discount-type-PERCENT|PRICE`), `discount-value`, `discount-starts-at`, `discount-ends-at` (datetime-local inputs; fill with `yyyy-MM-ddTHH:mm`), `discount-save`, `discount-cancel`, `discount-error` (inline, e.g. DISCOUNT_OVERLAP).
- Stats (Manager+): `stats-granularity`, `stats-granularity-DAY|WEEK|MONTH`, `stats-from`, `stats-to` (datepicker inputs, type e.g. `1/31/2026` in en-US format), tiles `stats-tile-orders|revenue|income` with values `stats-orders|revenue|income`, chart containers `chart-orders` (bar), `chart-money` (line) each holding a `<canvas>`, `stats-empty`.
- Users & roles (Admin): `users-search`, `users-role-filter` (options `users-role-filter-option-<ROLE>`), `users-search-submit`, `users-table`, `users-paginator`, `employee-add`; rows `user-row-<id>` (`data-email`) with `user-row-email`, `user-role-select` (options `user-role-option-<ROLE>`), `user-active-toggle`, `user-reset-password` (all disabled on the logged-in admin's own row). Reset dialog: `reset-password-form`, `reset-password-input`, `reset-password-save`, `reset-password-error`. Create dialog: `employee-form`, `employee-first-name|last-name|email|phone|password`, `employee-role` (options `employee-role-option-<ROLE>`), `employee-password-rules`, `employee-save`, `employee-cancel`, `employee-error`.
