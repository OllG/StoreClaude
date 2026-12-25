import { menuFor } from './admin-menu';

describe('menuFor', () => {
  const paths = (r: Parameters<typeof menuFor>[0]) => menuFor(r).map((m) => m.path);
  it('employee', () => expect(paths('EMPLOYEE')).toEqual(['orders', 'customers', 'restock']));
  it('manager adds products, categories, discounts, stats', () =>
    expect(paths('MANAGER')).toEqual(['orders', 'customers', 'restock', 'products', 'categories', 'discounts', 'stats']));
  it('admin adds users', () => expect(paths('ADMIN')).toEqual(expect.arrayContaining(['users', 'limits'])));
  it('customer and anonymous see nothing', () => {
    expect(paths('CUSTOMER')).toEqual([]);
    expect(paths(null)).toEqual([]);
  });
});
