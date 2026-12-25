import { Injectable, Component, inject } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MAT_DIALOG_DATA, MatDialog, MatDialogModule } from '@angular/material/dialog';
import { Router } from '@angular/router';

interface Added {
  name: string;
  /** Pieces of this product now in the cart. */
  quantity: number;
}

@Component({
  selector: 'app-added-to-cart-dialog',
  imports: [MatButtonModule, MatDialogModule],
  template: `
    <h2 mat-dialog-title>Added to cart</h2>
    <mat-dialog-content data-testid="added-dialog">{{ data.name }} – {{ data.quantity }} in your cart.</mat-dialog-content>
    <mat-dialog-actions align="end">
      <button mat-button [mat-dialog-close]="false" data-testid="added-continue">Continue shopping</button>
      <button mat-flat-button [mat-dialog-close]="true" data-testid="added-go-to-cart">Go to cart</button>
    </mat-dialog-actions>
  `,
})
export class AddedToCartDialog {
  protected readonly data = inject<Added>(MAT_DIALOG_DATA);
}

/** Asks whether to go to the cart after a product was added. */
@Injectable({ providedIn: 'root' })
export class AddedToCart {
  private readonly dialog = inject(MatDialog);
  private readonly router = inject(Router);

  ask(name: string, quantity: number): void {
    this.dialog
      .open(AddedToCartDialog, { data: { name, quantity } satisfies Added, width: '22.5rem' })
      .afterClosed()
      .subscribe((goToCart) => {
        if (goToCart) this.router.navigate(['/cart']);
      });
  }
}
