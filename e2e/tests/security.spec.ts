import { test, expect, pageAs } from '../support/fixtures';

test('pages load without Content-Security-Policy violations', async ({ browser }) => {
  const { context, page } = await pageAs(browser, 'manager');
  const problems: string[] = [];
  page.on('console', (m) => { if (/content security policy/i.test(m.text())) problems.push(m.text()); });
  await page.addInitScript(() => {
    document.addEventListener('securitypolicyviolation', (e) => console.error(`Content Security Policy: ${e.violatedDirective} ${e.blockedURI}`));
  });
  const shown: [string, string][] = [
    ['/', 'home-all-products'], ['/products', 'nav-products'], ['/track', 'track-form'], ['/account', 'profile-form'],
    ['/admin/orders', 'admin-menu'], ['/admin/products', 'products-search'], ['/admin/discounts', 'discount-add'], ['/admin/stats', 'chart-money'],
  ];
  for (const [path, testid] of shown) {
    await page.goto(path);
    await expect(page.getByTestId(testid).first()).toBeVisible();
  }
  expect(problems).toEqual([]);
  await context.close();
});

test('responses carry the security headers', async ({ request }) => {
  for (const path of ['/', '/api/home']) {
    const h = (await request.get(path)).headers();
    expect(h['content-security-policy'], path).toContain("script-src 'self'");
    expect(h['x-content-type-options']).toBe('nosniff');
    expect(h['x-frame-options']).toBe('DENY');
    expect(h['strict-transport-security']).toContain('max-age=');
  }
});

test('login works with a public Origin header', async ({ request }) => {
  const r = await request.post('/api/auth/login', {
    headers: { Origin: 'https://something.trycloudflare.com' },
    data: { email: 'manager@store.local', password: 'manager123' },
  });
  expect(r.status()).toBe(200);
});
