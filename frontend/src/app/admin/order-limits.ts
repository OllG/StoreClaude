import { Component, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatSnackBar } from '@angular/material/snack-bar';
import { AdminApi } from '../core/admin-api.service';

/** Admin only: how much unpaid orders may hold. Errors are shown by the error interceptor. */
@Component({
  selector: 'app-order-limits',
  imports: [ReactiveFormsModule, MatButtonModule, MatFormFieldModule, MatInputModule],
  template: `
    <h1>Order limits</h1>
    <p>Unpaid orders hold stock for up to 24 hours. An IPv6 /64 network counts as one IP address.</p>
    @if (loadFailed()) {
      <p role="alert" data-testid="limits-load-error">Could not load the current limits.
        <button mat-button type="button" (click)="load()" data-testid="limits-retry">Try again</button></p>
    }
    <form [formGroup]="form" (ngSubmit)="save()" class="form" data-testid="limits-form">
      <mat-form-field>
        <mat-label>Unpaid guest orders per email</mat-label>
        <input matInput type="number" min="1" formControlName="maxUnpaidPerEmail" data-testid="limit-unpaid-email" />
      </mat-form-field>
      <mat-form-field>
        <mat-label>Unpaid orders per registered account</mat-label>
        <input matInput type="number" min="1" formControlName="maxUnpaidPerUser" data-testid="limit-unpaid-user" />
      </mat-form-field>
      <mat-form-field>
        <mat-label>Unpaid guest orders per IP address</mat-label>
        <input matInput type="number" min="1" formControlName="maxUnpaidPerIp" data-testid="limit-unpaid-ip" />
      </mat-form-field>
      <mat-form-field>
        <mat-label>Reserved pieces per IP address</mat-label>
        <input matInput type="number" min="1" formControlName="maxReservedPiecesPerIp" data-testid="limit-pieces-ip" />
      </mat-form-field>
      <mat-form-field>
        <mat-label>Reserved pieces per registered account</mat-label>
        <input matInput type="number" min="1" formControlName="maxReservedPiecesPerUser" data-testid="limit-pieces-user" />
      </mat-form-field>
      <mat-form-field>
        <mat-label>Email addresses per IP address in 24 hours</mat-label>
        <input matInput type="number" min="1" formControlName="maxEmailsPerIp" data-testid="limit-emails-ip" />
      </mat-form-field>
      <button mat-flat-button type="submit" [disabled]="form.invalid || busy()" data-testid="limits-save">Save</button>
    </form>
  `,
  styles: `.form { display: flex; flex-direction: column; max-width: 22.5rem; }`,
})
export class OrderLimitsPage {
  private readonly api = inject(AdminApi);
  private readonly snack = inject(MatSnackBar);
  private readonly rules = [Validators.required, Validators.min(1), Validators.max(100000), Validators.pattern(/^\d+$/)];
  /** Disabled until the current values are loaded, so empty fields cannot overwrite them. */
  protected readonly busy = signal(true);
  protected readonly form = inject(FormBuilder).nonNullable.group({
    maxUnpaidPerEmail: [0, this.rules],
    maxUnpaidPerUser: [0, this.rules],
    maxUnpaidPerIp: [0, this.rules],
    maxReservedPiecesPerIp: [0, this.rules],
    maxReservedPiecesPerUser: [0, this.rules],
    maxEmailsPerIp: [0, this.rules],
  });

  protected readonly loadFailed = signal(false);

  constructor() {
    this.load();
  }

  protected load(): void {
    this.loadFailed.set(false);
    this.api.orderLimits().subscribe({
      next: (limits) => {
        this.form.setValue(limits);
        this.busy.set(false);
      },
      error: () => this.loadFailed.set(true),
    });
  }

  protected save(): void {
    if (this.form.invalid || this.busy()) return;
    this.busy.set(true);
    this.api.setOrderLimits(this.form.getRawValue()).subscribe({
      next: () => {
        this.busy.set(false);
        this.snack.open('Limits saved', undefined, { duration: 2000 });
      },
      error: () => this.busy.set(false),
    });
  }
}
