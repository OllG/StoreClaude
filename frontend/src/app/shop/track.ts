import { HttpErrorResponse } from '@angular/common/http';
import { Component, OnInit, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { RETURN_QUESTION, canBuyerCancel, canBuyerReturn, cancelQuestion } from '../core/labels';
import { TrackingDto } from '../core/models';
import { ShopApi } from '../core/shop-api.service';
import { OrderView } from '../shared/order-view';
import { TestStep } from '../shared/test-step';
import { apiError } from '../shared/util';

@Component({
  selector: 'app-track',
  imports: [ReactiveFormsModule, MatButtonModule, MatFormFieldModule, MatInputModule, OrderView, TestStep],
  template: `
    <h1>Track your order</h1>
    <form [formGroup]="form" (ngSubmit)="submit()" class="form" data-testid="track-form">
      <mat-form-field><mat-label>Order number</mat-label><input matInput formControlName="number" placeholder="ST-2026-7KQ2MX9RTB" data-testid="track-number" /></mat-form-field>
      <mat-form-field><mat-label>Email</mat-label><input matInput type="email" formControlName="email" data-testid="track-email" /></mat-form-field>
      <button mat-flat-button type="submit" [disabled]="form.invalid" data-testid="track-submit">Track</button>
    </form>
    @if (notFound()) { <p class="error" role="alert" data-testid="track-not-found">No order found for this number and email.</p> }
    @if (error(); as e) { <p class="error" role="alert" data-testid="track-error">{{ e }}</p> }
    @if (order(); as o) {
      <app-order-view [order]="o" />
      <app-test-step [status]="o.status" (advance)="testAdvance(o)" />
      @if (returnable(o)) { <button mat-button (click)="sendBack(o)" data-testid="track-return">Return order</button> }
      @if (cancellable(o)) { <button mat-button (click)="cancel(o)" data-testid="track-cancel">Cancel order</button> }
    }
  `,
  styles: `.form { display: flex; flex-direction: column; max-width: 25rem; } .error { color: var(--mat-sys-error); }`,
})
export class TrackOrder {
  private readonly api = inject(ShopApi);
  /** Prefill from the router state (set by the confirmation page). Never from the URL: it would leak the email. */
  private readonly prefill = history.state as { number?: string; email?: string } | null;
  protected readonly order = signal<TrackingDto | null>(null);
  protected readonly notFound = signal(false);
  protected readonly error = signal<string | null>(null);
  protected readonly form = inject(FormBuilder).nonNullable.group({
    number: ['', Validators.required],
    email: ['', [Validators.required, Validators.email]],
  });

  ngOnInit(): void {
    this.form.patchValue({ number: this.prefill?.number ?? '', email: this.prefill?.email ?? '' });
    if (this.form.valid) this.submit();
  }

  protected readonly cancellable = canBuyerCancel;
  protected readonly returnable = canBuyerReturn;

  protected sendBack(o: TrackingDto): void {
    if (!window.confirm(RETURN_QUESTION)) return;
    const email = this.form.getRawValue().email.trim();
    this.api.returnAsGuest(o.orderNumber, email).subscribe((returned) => this.order.set(returned));
  }

  protected testAdvance(o: TrackingDto): void {
    const email = this.form.getRawValue().email.trim();
    this.api.testAdvanceAsGuest(o.orderNumber, email).subscribe((next) => this.order.set(next));
  }

  protected cancel(o: TrackingDto): void {
    if (!window.confirm(cancelQuestion(o.status))) return;
    const email = this.form.getRawValue().email.trim();
    this.api.cancelAsGuest(o.orderNumber, email).subscribe((cancelled) => this.order.set(cancelled));
  }

  protected submit(): void {
    if (this.form.invalid) return;
    const { number, email } = this.form.getRawValue();
    this.order.set(null);
    this.notFound.set(false);
    this.error.set(null);
    this.api.track(number.trim(), email.trim()).subscribe({
      next: (o) => this.order.set(o),
      error: (e: HttpErrorResponse) => (e.status === 404 ? this.notFound.set(true) : this.error.set(apiError(e).message)),
    });
  }
}
