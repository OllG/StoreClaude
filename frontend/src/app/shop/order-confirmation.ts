import { DatePipe } from '@angular/common';
import { Component, computed, input } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { Router, RouterLink } from '@angular/router';
import { inject } from '@angular/core';
import { AuthService } from '../core/auth.service';

@Component({
  selector: 'app-order-confirmation',
  imports: [DatePipe, RouterLink, MatButtonModule],
  template: `
    <h1>Thank you for your order!</h1>
    <p>Your order number is <b data-testid="confirmation-order-number">{{ number() }}</b>.</p>
    <p>
      Track it any time on the <a routerLink="/track" [state]="{ number: number(), email: email() }" data-testid="confirmation-track-link">tracking page</a>
      with this number and the email you used at checkout.
    </p>
    <p>The order is awaiting payment; we will start preparing it once the payment is confirmed.</p>
    @if (paymentDueAt(); as due) {
      <p data-testid="confirmation-payment-due">Please pay by <b>{{ due | date: 'medium' }}</b>. After that the order is cancelled automatically.</p>
    }
    <div class="actions">
      @if (signedIn) {
        <a mat-flat-button routerLink="/my-orders" data-testid="confirmation-orders">Go to my orders</a>
      } @else {
        <a mat-flat-button routerLink="/track" [state]="{ number: number(), email: email() }" data-testid="confirmation-orders">View your order</a>
      }
      <a mat-button routerLink="/products" data-testid="confirmation-continue">Back to products</a>
    </div>
  `,
  styles: `.actions { display: flex; gap: 0.5rem; flex-wrap: wrap; }`,
})
export class OrderConfirmation {
  readonly number = input.required<string>();
  protected readonly signedIn = inject(AuthService).isLoggedIn();
  private readonly nav = inject(Router).getCurrentNavigation()?.extras.state as
    | { email?: string; paymentDueAt?: string }
    | undefined;
  protected readonly email = computed(() => this.nav?.email ?? (history.state?.email as string | undefined) ?? '');
  protected readonly paymentDueAt = computed(
    () => this.nav?.paymentDueAt ?? (history.state?.paymentDueAt as string | undefined) ?? null,
  );
}
