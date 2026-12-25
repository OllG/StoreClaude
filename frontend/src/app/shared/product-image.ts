import { Component, input, signal } from '@angular/core';
import { MatIconModule } from '@angular/material/icon';

@Component({
  selector: 'app-product-image',
  imports: [MatIconModule],
  template: `
    @if (src() && !failed()) {
      <img [src]="src()" [alt]="alt()" (error)="failed.set(true)" />
    } @else {
      <div class="ph" data-testid="image-placeholder"><mat-icon>image</mat-icon></div>
    }
  `,
  styles: `
    :host { display: block; }
    img, .ph { width: 100%; height: 100%; object-fit: cover; display: block; }
    .ph { display: flex; align-items: center; justify-content: center; background: var(--mat-sys-surface-container);
      color: var(--mat-sys-outline); }
    .ph mat-icon { font-size: 3rem; width: 3rem; height: 3rem; }
  `,
})
export class ProductImage {
  readonly src = input<string | null | undefined>();
  readonly alt = input('');
  readonly failed = signal(false);
}
