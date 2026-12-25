import { test, expect, loginViaApi } from '../support/fixtures';
import { Api, stockOf, advanceOrder, createProduct, markPaid, placeOrder, registerCustomer } from '../support/api';

test.use({ storageState: '.auth/employee.json' });

test('employee ships an order, then the owner confirms delivery', async ({ page, browser, manager, employee, baseURL }) => {
  const product = await createProduct(manager, { stock: 5 });
  const cust = await registerCustomer(baseURL!);
  const order = await placeOrder(cust.api, { items: [{ productId: product.id, quantity: 1 }], email: cust.email });
  expect(order.userId).not.toBeNull();

  await page.goto(`/admin/orders/${order.id}`);
  const detail = page.getByTestId('admin-order-detail');
  await expect(detail).toHaveAttribute('data-status', 'AWAITING_PAYMENT');
  await page.getByTestId('action-mark-paid').click();
  await expect(detail).toHaveAttribute('data-status', 'IN_REALIZATION');
  await page.getByTestId('action-awaiting-courier').click();
  await expect(detail).toHaveAttribute('data-status', 'AWAITING_COURIER');
  await expect(page.getByTestId('action-mark-shipped')).toBeDisabled();
  await page.getByTestId('shipment-carrier').fill('InPost');
  await page.getByTestId('shipment-tracking').fill('TRK-E2E-123');
  await page.getByTestId('shipment-save').click();
  await expect(page.getByTestId('action-mark-shipped')).toBeEnabled();
  await page.getByTestId('action-mark-shipped').click();
  await expect(detail).toHaveAttribute('data-status', 'SHIPPED');
  await expect(page.getByTestId('order-tracking-number')).toContainText('TRK-E2E-123');

  // the owner confirms delivery in "My orders"
  const ctx = await browser.newContext({ storageState: { cookies: [], origins: [] } }); // not the employee
  const cpage = await ctx.newPage();
  await loginViaApi(cpage, cust.email, cust.password, baseURL!);
  await cpage.goto('/my-orders');
  const row = cpage.getByTestId(`my-order-${order.orderNumber}`);
  await expect(row.getByTestId('my-order-status')).toHaveAttribute('data-status', 'SHIPPED');
  await row.getByTestId('confirm-delivery').click();
  await expect(row.getByTestId('my-order-status')).toHaveAttribute('data-status', 'DELIVERED');
  await expect(cpage.getByTestId('my-orders-finished').getByTestId(`my-order-${order.orderNumber}`)).toBeVisible();
  await ctx.close();
  expect((await employee.get(`/api/admin/orders/${order.id}`)).status).toBe('DELIVERED');
});

test('cancel unpaid order: CANCELLED and stock restored', async ({ page, manager, anon }) => {
  const product = await createProduct(manager, { stock: 5 });
  const order = await placeOrder(anon, { items: [{ productId: product.id, quantity: 2 }] });
  expect(await stockOf(manager, product.id)).toBe(3);

  await page.goto(`/admin/orders/${order.id}`);
  await page.getByTestId('action-cancel').click();
  await page.getByTestId('cancel-reason').fill('Customer changed mind');
  await page.getByTestId('cancel-confirm').click();
  await expect(page.getByTestId('admin-order-detail')).toHaveAttribute('data-status', 'CANCELLED');
  expect(await stockOf(manager, product.id)).toBe(5);
});

test('cancel paid order: awaiting refund, stock restored, refund sent -> CANCELLED', async ({ page, manager, employee, anon }) => {
  const product = await createProduct(manager, { stock: 5 });
  const order = await placeOrder(anon, { items: [{ productId: product.id, quantity: 2 }] });
  await advanceOrder(employee, order.id, 'IN_REALIZATION');
  expect(await stockOf(manager, product.id)).toBe(3);

  await page.goto(`/admin/orders/${order.id}`);
  await page.getByTestId('action-cancel').click();
  await page.getByTestId('cancel-reason').fill('Out of courier capacity');
  await page.getByTestId('cancel-confirm').click();
  const detail = page.getByTestId('admin-order-detail');
  await expect(detail).toHaveAttribute('data-status', 'CANCELLED_AWAITING_REFUND');
  expect(await stockOf(manager, product.id)).toBe(5);

  await page.getByTestId('action-refund').click();
  await page.getByTestId('refund-reference').fill('REF-E2E-1');
  await page.getByTestId('refund-confirm').click();
  await expect(detail).toHaveAttribute('data-status', 'CANCELLED');
  await expect(page.getByTestId('order-refund')).toContainText('REF-E2E-1');
  expect(await stockOf(manager, product.id)).toBe(5);
});

test('cancel shipped order: return in transit, partial restock, refund -> CANCELLED', async ({ page, manager, employee, anon }) => {
  const product = await createProduct(manager, { stock: 10 });
  const order = await placeOrder(anon, { items: [{ productId: product.id, quantity: 3 }] });
  await advanceOrder(employee, order.id, 'SHIPPED');
  expect(await stockOf(manager, product.id)).toBe(7);
  const itemId = order.items[0].id;

  await page.goto(`/admin/orders/${order.id}`);
  const detail = page.getByTestId('admin-order-detail');
  await page.getByTestId('action-cancel').click();
  await page.getByTestId('cancel-reason').fill('Parcel refused');
  await page.getByTestId('cancel-confirm').click();
  await expect(detail).toHaveAttribute('data-status', 'RETURN_IN_TRANSIT');
  expect(await stockOf(manager, product.id)).toBe(7); // unchanged

  await page.getByTestId('return-tracking').fill('RET-E2E-9');
  await page.getByTestId('return-save').click();
  await expect(page.getByTestId('order-return-tracking')).toContainText('RET-E2E-9');

  await page.getByTestId('action-receive').click();
  await page.getByTestId(`receive-qty-${itemId}`).fill('2'); // one item damaged
  await page.getByTestId('receive-confirm').click();
  await expect(detail).toHaveAttribute('data-status', 'CANCELLED_AWAITING_REFUND');
  expect(await stockOf(manager, product.id)).toBe(9); // only 2 of 3 restocked

  await page.getByTestId('action-refund').click();
  await page.getByTestId('refund-reference').fill('REF-E2E-2');
  await page.getByTestId('refund-confirm').click();
  await expect(detail).toHaveAttribute('data-status', 'CANCELLED');
  expect(await stockOf(manager, product.id)).toBe(9);
});

test('delivered orders offer no cancel action', async ({ page, manager, employee, anon }) => {
  const product = await createProduct(manager, { stock: 5 });
  const order = await placeOrder(anon, { items: [{ productId: product.id, quantity: 1 }] });
  await advanceOrder(employee, order.id, 'SHIPPED');
  await employee.patch(`/api/admin/orders/${order.id}/status`, { status: 'DELIVERED' });
  await page.goto(`/admin/orders/${order.id}`);
  await expect(page.getByTestId('admin-order-detail')).toHaveAttribute('data-status', 'DELIVERED');
  await expect(page.getByTestId('action-cancel')).toHaveCount(0);
});
