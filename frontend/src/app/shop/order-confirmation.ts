import { Component, computed, input } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { Router, RouterLink } from '@angular/router';
import { inject } from '@angular/core';

@Component({
  selector: 'app-order-confirmation',
  imports: [RouterLink, MatButtonModule],
  template: `
    <h1>Thank you for your order!</h1>
    <p>Your order number is <b data-testid="confirmation-order-number">{{ number() }}</b>.</p>
    <p>
      Track it any time on the <a routerLink="/track" [queryParams]="{ number: number(), email: email() }" data-testid="confirmation-track-link">tracking page</a>
      with this number and the email you used at checkout.
    </p>
    <p>The order is awaiting payment; we will start preparing it once the payment is confirmed.</p>
    <a mat-flat-button routerLink="/products" data-testid="confirmation-continue">Continue shopping</a>
  `,
})
export class OrderConfirmation {
  readonly number = input.required<string>();
  private readonly nav = inject(Router).getCurrentNavigation()?.extras.state as { email?: string } | undefined;
  protected readonly email = computed(() => this.nav?.email ?? (history.state?.email as string | undefined) ?? '');
}
