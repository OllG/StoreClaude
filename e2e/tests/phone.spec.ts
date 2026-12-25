import { test, expect } from '../support/fixtures';
import { expectFits } from '../support/fits';

test.use({ viewport: { width: 360, height: 740 }, isMobile: true, hasTouch: true });

test('shop pages fit a phone', async ({ page }) => {
  await page.goto('/products');
  await page.getByTestId('add-to-cart').first().click();
  await page.getByTestId('added-continue').click();
  for (const path of ['/', '/products', '/cart', '/checkout', '/track', '/login', '/register']) {
    await page.goto(path);
    await expectFits(page);
  }
});

test.describe('staff', () => {
  test.use({ storageState: '.auth/admin.json' });

  test('staff pages fit a phone, with the menu behind a button', async ({ page }) => {
    await page.goto('/admin');
    for (const item of ['customers', 'restock', 'products', 'categories', 'discounts', 'stats', 'users', 'limits', 'orders']) {
      await expect(page.getByTestId(`admin-menu-${item}`)).toBeHidden();
      await page.getByTestId('admin-menu-open').click();
      await page.getByTestId(`admin-menu-${item}`).click();
      await expect(page).toHaveURL(new RegExp(`/admin/${item}$`));
      await expect(page.getByTestId(`admin-menu-${item}`)).toBeHidden();
      await expectFits(page);
    }
  });
});
