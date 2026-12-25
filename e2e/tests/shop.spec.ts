import { test, expect } from '../support/fixtures';
import { Api, PASSWORD, createProduct, placeOrder, registerCustomer, advanceOrder, setStatus, uid } from '../support/api';
import { Page } from '@playwright/test';

async function addToCartViaUi(page: Page, productId: number, qty = 1) {
  await page.goto(`/products/${productId}`);
  const detail = page.getByTestId(`product-detail-${productId}`);
  await expect(detail).toBeVisible();
  if (qty > 1) await detail.getByTestId('product-quantity').fill(String(qty));
  await detail.getByTestId('add-to-cart').click();
  await page.getByTestId('added-continue').click();
  await expect(page.getByTestId('cart-count')).toHaveText(String(qty));
}

test('guest checkout then tracking shows AWAITING_PAYMENT', async ({ page, manager }) => {
  const product = await createProduct(manager, { price: 30, stock: 10 });
  const email = `guest-${uid()}@example.com`;
  await addToCartViaUi(page, product.id);
  await page.goto('/checkout');
  await page.getByTestId('checkout-first-name').fill('Gosia');
  await page.getByTestId('checkout-last-name').fill('Guest');
  await page.getByTestId('checkout-email').fill(email);
  await page.getByTestId('checkout-phone').fill('600700800');
  await page.getByTestId('shipment-method-COURIER').click();
  await page.getByTestId('checkout-street').fill('Polna 5');
  await page.getByTestId('checkout-postal-code').fill('30-001');
  await page.getByTestId('checkout-city').fill('Krakow');
  await page.getByTestId('place-order').click();

  const numberEl = page.getByTestId('confirmation-order-number');
  await expect(numberEl).toContainText(/ST-\d{4}-[2-9A-HJKMNP-Z]{10}/);
  const orderNumber = (await numberEl.innerText()).match(/ST-\d{4}-[2-9A-HJKMNP-Z]{10}/)![0];

  await expect(page.getByTestId('confirmation-payment-due')).toBeVisible();

  // the link prefills the form without putting the email in the URL
  await page.getByTestId('confirmation-track-link').click();
  await expect(page.getByTestId('order-status')).toHaveAttribute('data-status', 'AWAITING_PAYMENT');
  expect(page.url()).toMatch(/\/track$/);
  await expect(page.getByTestId('order-view')).not.toContainText('Polna 5'); // no address in public tracking

  await page.goto('/track');
  await page.getByTestId('track-number').fill(orderNumber);
  await page.getByTestId('track-email').fill(email);
  await page.getByTestId('track-submit').click();
  await expect(page.getByTestId('order-status')).toHaveAttribute('data-status', 'AWAITING_PAYMENT');
  await expect(page.getByTestId('order-number')).toContainText(orderNumber);
});

test('seeded guest SHIPPED order can be tracked with number and email', async ({ page }) => {
  await page.goto('/track');
  await page.getByTestId('track-number').fill('ST-2026-000014');
  await page.getByTestId('track-email').fill('ewa.dabrowska@example.pl');
  await page.getByTestId('track-submit').click();
  await expect(page.getByTestId('order-status')).toHaveAttribute('data-status', 'SHIPPED');
  await page.goto('/track');
  await page.getByTestId('track-number').fill('ST-2026-000014');
  await page.getByTestId('track-email').fill('wrong@example.pl');
  await page.getByTestId('track-submit').click();
  await expect(page.getByTestId('track-not-found')).toBeVisible();
});

test('customer registers, saves address, orders via parcel locker, checkout prefills next time', async ({ page, manager }) => {
  const product = await createProduct(manager, { stock: 20 });
  const email = `cust-${uid()}@example.com`;

  await page.goto('/register');
  await page.getByTestId('register-first-name').fill('Ola');
  await page.getByTestId('register-last-name').fill('Nowak');
  await page.getByTestId('register-email').fill(email);
  await page.getByTestId('register-phone').fill('511222333');
  await page.getByTestId('register-password').fill(PASSWORD);
  await page.getByTestId('register-submit').click();
  await expect(page.getByTestId('nav-account-menu')).toBeVisible();

  await page.goto('/account');
  await page.getByTestId('address-input-label').fill('Home');
  await page.getByTestId('address-input-street').fill('Lipowa 3');
  await page.getByTestId('address-input-postal-code').fill('80-001');
  await page.getByTestId('address-input-city').fill('Gdansk');
  await page.getByTestId('address-input-country').fill('Poland');
  await page.getByTestId('address-save').click();
  await expect(page.getByTestId('address-list')).toContainText('Lipowa 3');

  await addToCartViaUi(page, product.id);
  await page.goto('/checkout');
  await expect(page.getByTestId('checkout-street')).toHaveValue('Lipowa 3'); // default address prefilled
  await page.getByTestId('shipment-method-PARCEL_LOCKER').click();
  await page.getByTestId('checkout-locker-code').fill('GDA12M');
  await page.getByTestId('place-order').click();
  await expect(page.getByTestId('confirmation-order-number')).toBeVisible();

  // second checkout is prefilled
  await addToCartViaUi(page, product.id);
  await page.goto('/checkout');
  await expect(page.getByTestId('shipment-method-PARCEL_LOCKER').getByRole('radio')).toBeChecked();
  await expect(page.getByTestId('checkout-locker-code')).toHaveValue('GDA12M');

  // preference is visible in the account
  await page.goto('/account');
  await expect(page.getByTestId('profile-shipment-method')).toContainText(/parcel/i);
  await expect(page.getByTestId('profile-locker-code')).toHaveValue('GDA12M');
});

test('stock badges: Only N left, Out of stock, add to cart disabled', async ({ page, manager, baseURL }) => {
  const low = await createProduct(manager, { stock: 3, threshold: 5 });
  const out = await createProduct(manager, { stock: 1 });
  const buyer = await Api.anonymous(baseURL!);
  await placeOrder(buyer, { items: [{ productId: out.id, quantity: 1 }] }); // takes the last copy
  await buyer.dispose();

  await page.goto(`/products?q=${encodeURIComponent(low.name)}`);
  const lowCard = page.getByTestId(`product-card-${low.id}`);
  await expect(lowCard.getByTestId('stock-badge')).toHaveText(/Only 3 left/);
  await expect(lowCard.getByTestId('add-to-cart')).toBeEnabled();

  await page.goto(`/products?q=${encodeURIComponent(out.name)}`);
  const outCard = page.getByTestId(`product-card-${out.id}`);
  await expect(outCard.getByTestId('stock-badge')).toHaveText(/Out of stock/);
  await expect(outCard.getByTestId('add-to-cart')).toBeDisabled();
});

test('guest cannot order with the email of an account', async ({ page, manager, baseURL }) => {
  const product = await createProduct(manager, { stock: 5 });
  const { email, api } = await registerCustomer(baseURL!);
  await api.dispose();

  await addToCartViaUi(page, product.id);
  await page.goto('/checkout');
  await page.getByTestId('checkout-first-name').fill('Gosia');
  await page.getByTestId('checkout-last-name').fill('Guest');
  await page.getByTestId('checkout-email').fill(email);
  await page.getByTestId('checkout-phone').fill('600700800');
  await page.getByTestId('shipment-method-STORE_PICKUP').click();
  await page.getByTestId('place-order').click();
  await expect(page.getByTestId('checkout-error')).toContainText('already used by an account');
  await expect(page.getByTestId('checkout-login')).toBeVisible();
});

test('buyers cancel an unpaid order: guest on the tracking page, customer in My orders', async ({ page, manager, baseURL }) => {
  const product = await createProduct(manager, { stock: 10 });
  const email = `guest-${uid()}@example.com`;
  const guest = await Api.anonymous(baseURL!);
  const { orderNumber } = await placeOrder(guest, { items: [{ productId: product.id, quantity: 2 }], email });
  await guest.dispose();
  page.on('dialog', (d) => d.accept());

  await page.goto('/track');
  await page.getByTestId('track-number').fill(orderNumber);
  await page.getByTestId('track-email').fill(email);
  await page.getByTestId('track-submit').click();
  await page.getByTestId('track-cancel').click();
  await expect(page.getByTestId('order-status')).toHaveAttribute('data-status', 'CANCELLED');

  const account = `cust-${uid()}@example.com`;
  await page.goto('/register');
  await page.getByTestId('register-first-name').fill('Ola');
  await page.getByTestId('register-last-name').fill('Nowak');
  await page.getByTestId('register-email').fill(account);
  await page.getByTestId('register-phone').fill('511222333');
  await page.getByTestId('register-password').fill('only-lowercase');
  await page.getByTestId('register-submit').click();
  await expect(page.getByTestId('nav-account-menu')).toBeVisible();
  await addToCartViaUi(page, product.id);
  await page.goto('/checkout');
  await page.getByTestId('shipment-method-STORE_PICKUP').click();
  await page.getByTestId('place-order').click();
  await expect(page.getByTestId('confirmation-order-number')).toBeVisible();

  await page.goto('/my-orders');
  await page.getByTestId('cancel-order').click();
  await expect(page.getByTestId('my-orders-finished').getByTestId('my-order-status')).toHaveAttribute('data-status', 'CANCELLED');
});

test('the forgot password page is reachable from the login page', async ({ page }) => {
  await page.goto('/login');
  await page.getByTestId('login-forgot').click();
  await page.getByTestId('forgot-email').fill(`nobody-${uid()}@example.com`);
  await page.getByTestId('forgot-submit').click();
  await expect(page.getByTestId('forgot-sent')).toBeVisible();
});

test('a customer returns a delivered order and gets a return tracking number', async ({ page, manager, employee }) => {
  const product = await createProduct(manager, { stock: 5 });
  const account = `cust-${uid()}@example.com`;
  await page.goto('/register');
  await page.getByTestId('register-first-name').fill('Ola');
  await page.getByTestId('register-last-name').fill('Nowak');
  await page.getByTestId('register-email').fill(account);
  await page.getByTestId('register-phone').fill('511222333');
  await page.getByTestId('register-password').fill(PASSWORD);
  await page.getByTestId('register-submit').click();
  await expect(page.getByTestId('nav-account-menu')).toBeVisible();
  await addToCartViaUi(page, product.id);
  await page.goto('/checkout');
  await expect(page.getByTestId('checkout-email')).toBeDisabled();
  await page.getByTestId('shipment-method-STORE_PICKUP').click();
  const placed = page.waitForResponse((r) => r.request().method() === 'POST' && r.url().endsWith('/api/orders'));
  await page.getByTestId('place-order').click();
  const { id } = await (await placed).json();
  await advanceOrder(employee, id, 'SHIPPED');
  await setStatus(employee, id, 'DELIVERED');

  page.on('dialog', (d) => d.accept());
  await page.goto('/my-orders');
  await page.getByTestId('return-order').click();
  await expect(page.getByTestId('order-return-tracking')).toContainText('RET-');
});

test('adding to the cart shows the total and offers to go to the cart', async ({ page, manager }) => {
  const product = await createProduct(manager, { price: 12.5, stock: 5 });
  await page.goto(`/products/${product.id}`);
  const detail = page.getByTestId(`product-detail-${product.id}`);
  await detail.getByTestId('product-quantity').fill('2');
  await detail.getByTestId('add-to-cart').click();
  await expect(page.getByTestId('nav-cart-total')).toContainText('25.00');
  await expect(page.getByTestId('cart-count')).toHaveText('2');
  await page.getByTestId('added-go-to-cart').click();
  await expect(page).toHaveURL(/\/cart$/);
});

test('the testing button takes a guest order to delivered', async ({ page, manager }) => {
  const product = await createProduct(manager, { stock: 5 });
  await addToCartViaUi(page, product.id);
  await page.goto('/checkout');
  await page.getByTestId('checkout-first-name').fill('Test');
  await page.getByTestId('checkout-last-name').fill('Steps');
  await page.getByTestId('checkout-email').fill(`steps-${uid()}@example.com`);
  await page.getByTestId('checkout-phone').fill('600700800');
  await page.getByTestId('shipment-method-STORE_PICKUP').click();
  await page.getByTestId('place-order').click();
  await page.getByTestId('confirmation-orders').click();
  for (const step of ['Paid', 'Shipped', 'Received']) {
    await expect(page.getByTestId('test-advance')).toContainText(step);
    await page.getByTestId('test-advance').click();
  }
  await expect(page.getByTestId('test-advance')).toHaveCount(0);

  // the same button takes the return to the end
  page.on('dialog', (d) => d.accept());
  await page.getByTestId('track-return').click();
  await expect(page.getByTestId('order-status')).toHaveText('Return created');
  for (const step of ['Return shipped', 'Return received', 'Refund sent']) {
    await expect(page.getByTestId('test-advance')).toContainText(step);
    await page.getByTestId('test-advance').click();
    await expect(page.getByTestId('order-status')).toHaveText(step);
  }
  await expect(page.getByTestId('test-advance')).toHaveCount(0);
});

test('the cart is remembered per account and empty after logout', async ({ page, manager, baseURL }) => {
  const product = await createProduct(manager, { stock: 9 });
  const { email, password, api } = await registerCustomer(baseURL!);
  await api.dispose();
  const login = async () => {
    await page.goto('/login');
    await page.getByTestId('login-email').fill(email);
    await page.getByTestId('login-password').fill(password);
    await page.getByTestId('login-submit').click();
    await expect(page.getByTestId('nav-account-menu')).toBeVisible();
  };
  // a guest cart moves into the account at login
  await addToCartViaUi(page, product.id, 2);
  const saved = page.waitForResponse((r) => r.request().method() === 'PUT' && r.url().endsWith('/api/me/cart'));
  await login();
  expect((await saved).status()).toBe(204);
  await expect(page.getByTestId('cart-count')).toHaveText('2');

  await page.getByTestId('nav-account-menu').click();
  await page.getByTestId('nav-logout').click();
  await expect(page.getByTestId('cart-count')).toHaveText('0');
  await page.goto('/cart');
  await expect(page.getByTestId('cart-empty')).toBeVisible();

  await login();
  await expect(page.getByTestId('cart-count')).toHaveText('2');
  await page.goto('/cart');
  await expect(page.getByTestId(`cart-item-${product.id}`)).toBeVisible();
});

test('the category list filters the products page', async ({ page }) => {
  await page.goto('/products');
  await page.getByTestId('category-option-Office').click();
  await expect(page.getByTestId('category-option-Office')).toHaveAttribute('aria-pressed', 'true');
  await expect(page.locator('[data-product-name="Ergonomic Desk Lamp"]')).toBeVisible();
  await expect(page.locator('[data-product-name="Ceramic Coffee Mug"]')).toHaveCount(0);
});
