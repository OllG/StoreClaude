import { test, expect } from '../support/fixtures';
import { Api, createProduct, registerCustomer, uid } from '../support/api';
import { ACCOUNTS } from '../support/accounts';

test.describe('manager', () => {
  test.use({ storageState: '.auth/manager.json' });

  test('adds a product via the UI', async ({ page, manager }) => {
    const name = `UI Product ${uid()}`;
    await page.goto('/admin/products');
    await page.getByTestId('product-add').click();
    await expect(page.getByTestId('product-input-name')).toBeFocused(); // the dialog is open; typing earlier can get lost
    await page.getByTestId('product-input-name').fill(name);
    await page.getByTestId('product-input-description').fill('Added by e2e');
    await page.getByTestId('product-input-category').fill(`UI ${uid()}`);
    await page.getByTestId('product-category-add').click();
    await page.getByTestId('product-input-price').fill('42.5');
    await page.getByTestId('product-input-cost').fill('20');
    await page.getByTestId('product-input-stock').fill('8');
    const saved = page.waitForResponse((r) => r.request().method() === 'POST' && r.url().endsWith('/api/admin/products'));
    await page.getByTestId('product-save').click();
    expect((await saved).status()).toBe(201); // searching before the save ends would find nothing
    await page.getByTestId('products-search').fill(name);
    await page.getByTestId('products-search-submit').click();
    const row = page.locator(`[data-product-name="${name}"]`);
    await expect(row).toBeVisible();
    await expect(row.getByTestId('product-row-stock')).toHaveText('8');
    await expect(row.getByTestId('product-row-status')).toContainText('ACTIVE');
  });

  test('adds, renames and deletes a category', async ({ page }) => {
    const name = `Cat ${uid()}`;
    page.on('dialog', (d) => d.accept());
    await page.goto('/admin');
    await page.getByTestId('admin-menu-categories').click();
    await page.getByTestId('category-name').fill(name);
    await page.getByTestId('category-add').click();
    const row = page.locator(`[data-category-name="${name}"]`);
    await expect(row.getByTestId('category-row-count')).toHaveText('0');
    await row.getByTestId('category-rename').click();
    await page.getByTestId('category-rename-input').fill(`${name} new`);
    await page.getByTestId('category-rename-save').click();
    const renamed = page.locator(`[data-category-name="${name} new"]`);
    await renamed.getByTestId('category-delete').click();
    await expect(renamed).toHaveCount(0);
  });

  test('sets a discount via the UI and sees it on the home page', async ({ page, manager }) => {
    const product = await createProduct(manager, { price: 100, stock: 10 });
    const fmt = (d: Date) => d.toISOString().slice(0, 16);
    const now = Date.now();
    await page.goto('/admin/discounts');
    await page.getByTestId('discount-add').click();
    await page.getByTestId('discount-product').click();
    await page.getByTestId(`discount-product-option-${product.id}`).click();
    await page.getByTestId('discount-type').click();
    await page.getByTestId('discount-type-PERCENT').click();
    await page.getByTestId('discount-value').fill('25');
    await page.getByTestId('discount-starts-at').fill(fmt(new Date(now - 86_400_000)));
    await page.getByTestId('discount-ends-at').fill(fmt(new Date(now + 7 * 86_400_000)));
    await page.getByTestId('discount-save').click();
    await expect(page.locator(`[data-testid^="discount-row-"][data-product-name="${product.name}"]`)).toBeVisible();

    await page.goto('/');
    const card = page.getByTestId('home-discounted').getByTestId(`product-card-${product.id}`);
    await expect(card).toBeVisible();
    await expect(card.getByTestId('discount-badge')).toBeVisible();
    await expect(card.getByTestId('product-price')).toContainText('75');
    await expect(card.getByTestId('product-regular-price')).toContainText('100');
  });

  test('phases out a product', async ({ page, manager }) => {
    const product = await createProduct(manager, { stock: 4 });
    await page.goto('/admin/products');
    await page.getByTestId('products-search').fill(product.name);
    await page.getByTestId('products-search-submit').click();
    const row = page.getByTestId(`product-row-${product.id}`);
    await row.getByTestId('product-status').click();
    await page.getByTestId('status-select').click();
    await page.getByTestId('status-option-PHASING_OUT').click();
    await page.getByTestId('status-confirm').click();
    await expect(row).toHaveAttribute('data-status', 'PHASING_OUT');
    // still sold in the shop
    expect((await manager.get(`/api/products/${product.id}`)).status).toBe('PHASING_OUT');
  });

  test('stats page renders tiles and both charts', async ({ page }) => {
    await page.goto('/admin/stats');
    for (const t of ['stats-tile-orders', 'stats-tile-revenue', 'stats-tile-income']) {
      await expect(page.getByTestId(t)).toBeVisible();
    }
    await expect(page.getByTestId('chart-orders').locator('canvas')).toBeVisible();
    await expect(page.getByTestId('chart-money').locator('canvas')).toBeVisible();
    await page.getByTestId('stats-granularity-WEEK').click();
    await expect(page.getByTestId('chart-orders').locator('canvas')).toBeVisible();
  });
});

test.describe('admin', () => {
  test.use({ storageState: '.auth/admin.json' });

  test('sees and saves the order limits', async ({ page }) => {
    await page.goto('/admin/limits');
    await expect(page.getByTestId('limit-pieces-ip')).toHaveValue('100000'); // raised by the setup
    await page.getByTestId('limits-save').click();
    await expect(page.getByText('Limits saved')).toBeVisible();
  });

  test('creates an employee who logs in and sees only the employee menu', async ({ page, browser }) => {
    const email = `emp-${uid()}@store.local`;
    await page.goto('/admin/users');
    await page.getByTestId('employee-add').click();
    await page.getByTestId('employee-first-name').fill('Ewa');
    await page.getByTestId('employee-last-name').fill('Pracownik');
    await page.getByTestId('employee-email').fill(email);
    await page.getByTestId('employee-phone').fill('777888999');
    await page.getByTestId('employee-password').fill('Start-pass-1');
    await page.getByTestId('employee-role').click();
    await page.getByTestId('employee-role-option-EMPLOYEE').click();
    await page.getByTestId('employee-save').click();
    await expect(page.getByTestId('employee-form')).toBeHidden();

    // logged out: contexts otherwise inherit the admin storageState of test.use
    const ctx = await browser.newContext({ storageState: { cookies: [], origins: [] } });
    const p = await ctx.newPage();
    await p.goto('/login');
    await p.getByTestId('login-email').fill(email);
    await p.getByTestId('login-password').fill('Start-pass-1');
    await p.getByTestId('login-submit').click();
    // the admin chose this password, so it has to be changed before anything else works
    await expect(p).toHaveURL(/\/change-password$/);
    await p.goto('/admin');
    await expect(p).toHaveURL(/\/change-password$/);
    await p.getByTestId('password-current').fill('Start-pass-1');
    await p.getByTestId('password-new').fill('Own-passw0rd-1');
    await p.getByTestId('password-repeat').fill('Own-passw0rd-1');
    await p.getByTestId('password-submit').click();
    await expect(p).not.toHaveURL(/change-password/);
    await expect(p.getByTestId('nav-account-menu')).toBeVisible();
    await p.goto('/admin');
    await expect(p.getByTestId('admin-menu')).toBeVisible();
    for (const id of ['orders', 'customers', 'restock']) await expect(p.getByTestId(`admin-menu-${id}`)).toBeVisible();
    for (const id of ['products', 'discounts', 'stats', 'users', 'limits']) await expect(p.getByTestId(`admin-menu-${id}`)).toHaveCount(0);
    await ctx.close();
  });

  test('resets a password: old session ends and the user must choose a new one', async ({ page, browser, baseURL }) => {
    const cust = await registerCustomer(baseURL!);
    await page.goto('/admin/users');
    await page.getByTestId('users-search').fill(cust.email);
    await page.getByTestId('users-search-submit').click();
    await page.locator(`[data-email="${cust.email}"]`).getByTestId('user-reset-password').click();
    await page.getByTestId('reset-password-input').fill('Temp-passw0rd');
    await page.getByTestId('reset-password-save').click();
    await expect(page.getByTestId('reset-password-form')).toBeHidden();
    expect(await cust.api.status('/api/me')).toBe(401);

    const ctx = await browser.newContext({ storageState: { cookies: [], origins: [] } });
    const p = await ctx.newPage();
    await p.goto('/login');
    await p.getByTestId('login-email').fill(cust.email);
    await p.getByTestId('login-password').fill('Temp-passw0rd');
    await p.getByTestId('login-submit').click();
    await expect(p.getByTestId('password-required')).toBeVisible();
    await ctx.close();
  });
});

for (const role of ['customer', 'employee'] as const) {
  test.describe(`role guard: ${role}`, () => {
    test.use({ storageState: `.auth/${role}.json` });

    for (const path of ['/admin/stats', '/admin/users']) {
      test(`${path} redirects to the home page`, async ({ page, baseURL }) => {
        await page.goto(path);
        await expect(page).toHaveURL(new URL('/', baseURL).href);
        await expect(page.getByTestId('home-all-products')).toBeVisible();
      });
    }

    test('API returns 403 on manager/admin endpoints', async ({ baseURL }) => {
      const api = await Api.login(baseURL!, ACCOUNTS[role].email, ACCOUNTS[role].password);
      expect(await api.status('/api/admin/stats')).toBe(403);
      expect(await api.status('/api/admin/discounts')).toBe(403);
      const r = await api.ctx.patch('/api/admin/users/1/role', { data: { role: 'ADMIN' } });
      expect(r.status()).toBe(403);
      if (role === 'customer') expect(await api.status('/api/admin/orders')).toBe(403);
      await api.dispose();
    });
  });
}
