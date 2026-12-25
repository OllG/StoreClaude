import { Component, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { MatButtonModule } from '@angular/material/button';
import { HomeDto } from '../core/models';
import { ShopApi } from '../core/shop-api.service';
import { ProductCard } from '../shared/product-card';

@Component({
  selector: 'app-home',
  imports: [ProductCard, RouterLink, MatButtonModule],
  template: `
    <section data-testid="home-discounted">
      <h2>On sale</h2>
      @if (data(); as d) {
        <div class="grid">
          @for (p of d.discounted; track p.id) { <app-product-card [product]="p" /> } @empty { <p>No discounts right now.</p> }
        </div>
      }
    </section>
    <section data-testid="home-popular">
      <h2>Most popular</h2>
      @if (data(); as d) {
        <div class="grid">
          @for (p of d.popular; track p.id) { <app-product-card [product]="p" /> } @empty { <p>Nothing here yet.</p> }
        </div>
      }
    </section>
    <p><a mat-stroked-button routerLink="/products" data-testid="home-all-products">Browse all products</a></p>
  `,
  styles: `.grid { display: grid; grid-template-columns: repeat(auto-fill, minmax(13.75rem, 1fr)); gap: 1rem; } @media (min-width: 2200px) { .grid { grid-template-columns: repeat(auto-fill, minmax(16.5rem, 1fr)); } } @media (max-width: 600px) { .grid { grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 10px; } }`,
})
export class Home {
  protected readonly data = signal<HomeDto | null>(null);
  constructor() {
    inject(ShopApi).home().subscribe((d) => this.data.set(d));
  }
}
