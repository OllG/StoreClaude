import { Injectable, computed, signal } from '@angular/core';
import { ProductDto } from './models';

export interface CartItem {
  productId: number;
  name: string;
  unitPrice: number;
  quantity: number;
  /** The most that can be ordered: the stock, capped at MAX_PER_PRODUCT. */
  maxStock: number;
  imageUrl: string | null;
}
const KEY = 'store.cart';
/** Same limit as the server (OrderService.MAX_PER_PRODUCT). */
export const MAX_PER_PRODUCT = 10;
export const maxQuantity = (stock: number) => Math.min(stock, MAX_PER_PRODUCT);

@Injectable({ providedIn: 'root' })
export class CartService {
  private readonly _items = signal<CartItem[]>(this.load());
  readonly items = this._items.asReadonly();
  readonly count = computed(() => this._items().reduce((n, i) => n + i.quantity, 0));
  readonly total = computed(() => this._items().reduce((n, i) => n + i.unitPrice * i.quantity, 0));

  /** Adds up to the available stock or the per-product limit; returns the quantity really in the cart for that product. */
  add(p: ProductDto, qty = 1): number {
    if (p.stock <= 0 || qty <= 0) return this.quantityOf(p.id);
    const items = this._items();
    const existing = items.find((i) => i.productId === p.id);
    const quantity = Math.min((existing?.quantity ?? 0) + qty, maxQuantity(p.stock));
    const item: CartItem = {
      productId: p.id,
      name: p.name,
      unitPrice: p.price,
      quantity,
      maxStock: maxQuantity(p.stock),
      imageUrl: p.imageUrl,
    };
    this.save(existing ? items.map((i) => (i.productId === p.id ? item : i)) : [...items, item]);
    return quantity;
  }

  setQuantity(productId: number, qty: number | null | undefined): void {
    // A cleared number input emits null: keep the row until a number is typed.
    if (qty === null || qty === undefined) return;
    if (qty <= 0) return this.remove(productId);
    this.save(
      this._items().map((i) =>
        i.productId === productId ? { ...i, quantity: Math.min(Math.floor(qty), i.maxStock) } : i,
      ),
    );
  }

  /**
   * Applies fresh server data to the cart rows. `null` marks a product that no longer exists.
   * Rows not in the map are kept. Returns the names of the removed rows.
   */
  sync(fresh: ReadonlyMap<number, ProductDto | null>): string[] {
    const removed: string[] = [];
    const items = this._items().flatMap((i) => {
      const p = fresh.get(i.productId);
      if (p === undefined) return [i];
      if (p === null || p.stock <= 0) {
        removed.push(i.name);
        return [];
      }
      return [{ ...i, unitPrice: p.price, maxStock: maxQuantity(p.stock), quantity: Math.min(i.quantity, maxQuantity(p.stock)) }];
    });
    this.save(items);
    return removed;
  }

  remove(productId: number): void {
    this.save(this._items().filter((i) => i.productId !== productId));
  }

  clear(): void {
    this.save([]);
  }

  quantityOf(productId: number): number {
    return this._items().find((i) => i.productId === productId)?.quantity ?? 0;
  }

  private save(items: CartItem[]): void {
    this._items.set(items);
    localStorage.setItem(KEY, JSON.stringify(items));
  }

  private load(): CartItem[] {
    try {
      const raw = JSON.parse(localStorage.getItem(KEY) ?? '[]');
      return Array.isArray(raw) ? raw : [];
    } catch {
      return [];
    }
  }
}
