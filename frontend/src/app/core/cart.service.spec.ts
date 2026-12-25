import { TestBed } from '@angular/core/testing';
import { CartService } from './cart.service';
import { ProductDto } from './models';

const product = (over: Partial<ProductDto> = {}): ProductDto => ({
  id: 1, name: 'Lamp', description: '', imageUrl: null, category: 'c', regularPrice: 10, price: 8, discount: null,
  stock: 3, lowStockThreshold: 5, stockState: 'LOW', status: 'ACTIVE', ...over,
});

describe('CartService', () => {
  beforeEach(() => localStorage.clear());

  it('computes count and total and persists', () => {
    const cart = TestBed.inject(CartService);
    cart.add(product(), 2);
    cart.add(product({ id: 2, name: 'B', price: 5, stock: 9 }), 1);
    expect(cart.count()).toBe(3);
    expect(cart.total()).toBe(21);
    expect(JSON.parse(localStorage.getItem('store.cart')!)).toHaveLength(2);
    TestBed.resetTestingModule();
    expect(TestBed.inject(CartService).count()).toBe(3);
  });

  it('caps quantity at stock', () => {
    const cart = TestBed.inject(CartService);
    cart.add(product(), 2);
    expect(cart.add(product(), 5)).toBe(3);
    cart.setQuantity(1, 99);
    expect(cart.quantityOf(1)).toBe(3);
  });

  it('caps quantity at the per-product limit', () => {
    const cart = TestBed.inject(CartService);
    expect(cart.add(product({ stock: 100 }), 25)).toBe(10);
    cart.setQuantity(1, 11);
    expect(cart.quantityOf(1)).toBe(10);
    cart.sync(new Map([[1, product({ stock: 4 })]]));
    expect(cart.quantityOf(1)).toBe(4);
  });

  it('keeps the row when the quantity input is cleared', () => {
    const cart = TestBed.inject(CartService);
    cart.add(product(), 2);
    cart.setQuantity(1, null);
    cart.setQuantity(1, undefined);
    expect(cart.quantityOf(1)).toBe(2);
  });

  it('ignores out-of-stock products and removes at quantity 0', () => {
    const cart = TestBed.inject(CartService);
    cart.add(product({ stock: 0, stockState: 'OUT' }), 1);
    expect(cart.count()).toBe(0);
    cart.add(product(), 1);
    cart.setQuantity(1, 0);
    expect(cart.items()).toEqual([]);
  });
});
