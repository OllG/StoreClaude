import { Component, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { Router, RouterLink } from '@angular/router';
import { AuthService } from '../core/auth.service';
import { apiError } from '../shared/util';

@Component({
  selector: 'app-login',
  imports: [ReactiveFormsModule, MatButtonModule, MatFormFieldModule, MatInputModule, RouterLink],
  template: `
    <h1>Log in</h1>
    <form [formGroup]="form" (ngSubmit)="submit()" class="form" data-testid="login-form">
      <mat-form-field><mat-label>Email</mat-label><input matInput type="email" formControlName="email" autocomplete="username" data-testid="login-email" /></mat-form-field>
      <mat-form-field><mat-label>Password</mat-label><input matInput type="password" formControlName="password" autocomplete="current-password" data-testid="login-password" /></mat-form-field>
      @if (error(); as e) { <p class="error" role="alert" data-testid="login-error">{{ e }}</p> }
      @if (unconfirmed()) {
        <p><button mat-button type="button" (click)="resend()" [disabled]="resent()" data-testid="login-resend">
          {{ resent() ? 'Requested. If nothing arrives, register again' : 'Send the confirmation link again' }}</button></p>
      }
      <button mat-flat-button type="submit" [disabled]="form.invalid || busy()" data-testid="login-submit">Log in</button>
    </form>
    <p><a routerLink="/forgot-password" data-testid="login-forgot">Forgot your password?</a></p>
    <p>No account? <a routerLink="/register" data-testid="login-to-register">Register</a></p>
  `,
  styles: `.form { display: flex; flex-direction: column; max-width: 25rem; } .error { color: var(--mat-sys-error); }`,
})
export class Login {
  private readonly auth = inject(AuthService);
  private readonly router = inject(Router);
  protected readonly error = signal<string | null>(null);
  protected readonly busy = signal(false);
  protected readonly unconfirmed = signal(false);
  protected readonly resent = signal(false);
  protected readonly form = inject(FormBuilder).nonNullable.group({
    email: ['', [Validators.required, Validators.email]],
    password: ['', Validators.required],
  });

  protected resend(): void {
    this.auth.resendConfirmation(this.form.getRawValue().email).subscribe(() => this.resent.set(true));
  }

  protected submit(): void {
    if (this.form.invalid) return;
    this.busy.set(true);
    this.error.set(null);
    const { email, password } = this.form.getRawValue();
    this.auth.login(email, password).subscribe({
      next: () => this.router.navigateByUrl(this.auth.mustChangePassword() ? '/change-password' : '/'),
      error: (e) => {
        this.busy.set(false);
        const { code, message } = apiError(e);
        this.unconfirmed.set(code === 'EMAIL_NOT_CONFIRMED');
        this.error.set(message);
      },
    });
  }
}
