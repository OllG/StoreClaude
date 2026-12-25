import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { MatSnackBar } from '@angular/material/snack-bar';
import { CartSyncService } from './cart-sync.service';
import { CartService } from './cart.service';
import { ProductDto } from './models';

const product = (id: number, over: Partial<ProductDto> = {}): ProductDto => ({
  id, name: `P${id}`, description: '', imageUrl: null, categories: ['c'], regularPrice: 10, price: 10, discount: null,
  stock: 5, lowStockThreshold: 5, stockState: 'LOW', status: 'ACTIVE', ...over,
});

describe('CartSyncService', () => {
  const open = vi.fn();

  beforeEach(() => {
    localStorage.clear();
    sessionStorage.clear();
    open.mockClear();
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting(), { provide: MatSnackBar, useValue: { open } }],
    });
  });

  it('updates price, stock and quantity, and removes unavailable products', () => {
    const cart = TestBed.inject(CartService);
    for (const id of [1, 2, 3, 4]) cart.add(product(id), 4);
    TestBed.inject(CartSyncService).refresh();
    const ctrl = TestBed.inject(HttpTestingController);

    ctrl.expectOne('/api/products/1').flush(product(1, { price: 7, stock: 2 }));
    ctrl.expectOne('/api/products/2').flush({}, { status: 404, statusText: 'Not Found' });
    ctrl.expectOne('/api/products/3').flush(product(3, { stock: 0, stockState: 'OUT' }));
    ctrl.expectOne('/api/products/4').flush({}, { status: 500, statusText: 'Error' });

    expect(cart.items().map((i) => [i.productId, i.unitPrice, i.maxStock, i.quantity])).toEqual([
      [1, 7, 2, 2],
      [4, 10, 5, 4],
    ]);
    expect(open).toHaveBeenCalledTimes(1);
    expect(open.mock.calls[0][0]).toContain('P2, P3');
  });

  it('requests nothing for an empty cart', () => {
    TestBed.inject(CartSyncService).refresh();
    TestBed.inject(HttpTestingController).verify();
    expect(open).not.toHaveBeenCalled();
  });
});
