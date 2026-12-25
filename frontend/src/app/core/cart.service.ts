import { Injectable, computed, effect, inject, signal, untracked } from '@angular/core';
import { MatSnackBar } from '@angular/material/snack-bar';
import { Subscription, finalize } from 'rxjs';
import { AuthService } from './auth.service';
import { CartLine, ProductDto } from './models';
import { ShopApi } from './shop-api.service';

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

const toItem = (p: ProductDto, quantity: number): CartItem => ({
  productId: p.id,
  name: p.name,
  unitPrice: p.price,
  quantity: Math.min(quantity, maxQuantity(p.stock)),
  maxStock: maxQuantity(p.stock),
  imageUrl: p.imageUrl,
});

/**
 * An account's cart is stored on the server. A guest's cart lives in sessionStorage, so it ends with the browser tab;
 * logging in adds it to the account's cart, and logging out empties the cart shown here.
 */
@Injectable({ providedIn: 'root' })
export class CartService {
  private readonly api = inject(ShopApi);
  private readonly auth = inject(AuthService);
  private readonly snack = inject(MatSnackBar);
  /** Whose cart this is; null for a guest. The server refuses the cart until a forced password change is done. */
  private readonly accountId = computed(() =>
    this.auth.isLoggedIn() && !this.auth.mustChangePassword() ? (this.auth.user()?.id ?? null) : null,
  );
  private account: number | null = null;
  /** The account's cart has arrived; before that nothing is saved to the server, as it would replace it. */
  private loaded = false;
  private request?: Subscription;
  private saving = false;
  private unsaved = false;

  private readonly _loading = signal(this.accountId() !== null);
  readonly loading = this._loading.asReadonly();
  private readonly _items = signal<CartItem[]>(this.loadGuestCart());
  readonly items = this._items.asReadonly();
  readonly count = computed(() => this._items().reduce((n, i) => n + i.quantity, 0));
  readonly total = computed(() => this._items().reduce((n, i) => n + i.unitPrice * i.quantity, 0));

  constructor() {
    localStorage.removeItem(KEY); // where every cart used to be
    effect(() => {
      const id = this.accountId();
      untracked(() => this.switchTo(id));
    });
  }

  private switchTo(id: number | null): void {
    if (id === this.account) return;
    this.request?.unsubscribe();
    if (this.account !== null) {
      this._items.set([]);
      sessionStorage.removeItem(KEY);
    }
    this.account = id;
    this.loaded = false;
    this.unsaved = false;
    this._loading.set(id !== null);
    if (id === null) return;
    this.request = this.api.cart().subscribe({
      next: (lines) => this.merge(lines),
      error: () => this._loading.set(false), // items added now stay in this tab until the next page load
    });
  }

  /** The account's cart plus what is already here: the guest cart, or products added while loading. */
  private merge(lines: CartLine[]): void {
    const here = this._items();
    const inLines = new Set(lines.map((l) => l.product.id));
    const soldOut = lines.filter((l) => l.product.stock <= 0).map((l) => l.product.name);
    this.loaded = true;
    sessionStorage.removeItem(KEY);
    this._items.set([
      ...lines
        .filter((l) => l.product.stock > 0)
        .map((l) => toItem(l.product, l.quantity + (here.find((i) => i.productId === l.product.id)?.quantity ?? 0))),
      ...here.filter((i) => !inLines.has(i.productId)),
    ]);
    this._loading.set(false);
    if (here.length || soldOut.length) this.saveToAccount();
    if (soldOut.length) {
      this.snack.open(`Removed from your cart, no longer available: ${soldOut.join(', ')}`, 'OK', { duration: 6000 });
    }
  }

  /** One request at a time, so an older cart cannot overwrite a newer one. */
  private saveToAccount(): void {
    if (this.saving) {
      this.unsaved = true;
      return;
    }
    this.saving = true;
    this.unsaved = false;
    this.api
      .saveCart(this._items().map(({ productId, quantity }) => ({ productId, quantity })))
      .pipe(
        finalize(() => {
          this.saving = false;
          if (this.unsaved && this.loaded) this.saveToAccount();
        }),
      )
      .subscribe({ error: () => undefined }); // the error interceptor shows it
  }

  /** Adds up to the available stock or the per-product limit; returns the quantity really in the cart for that product. */
  add(p: ProductDto, qty = 1): number {
    if (p.stock <= 0 || qty <= 0) return this.quantityOf(p.id);
    const items = this._items();
    const existing = items.find((i) => i.productId === p.id);
    const item = toItem(p, (existing?.quantity ?? 0) + qty);
    this.save(existing ? items.map((i) => (i.productId === p.id ? item : i)) : [...items, item]);
    return item.quantity;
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
    if (this.loaded) this.saveToAccount();
    else sessionStorage.setItem(KEY, JSON.stringify(items));
  }

  private loadGuestCart(): CartItem[] {
    try {
      const raw = JSON.parse(sessionStorage.getItem(KEY) ?? '[]');
      return Array.isArray(raw) ? raw : [];
    } catch {
      return [];
    }
  }
}
