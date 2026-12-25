import { Component, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { Router, RouterLink } from '@angular/router';
import { AuthService } from '../core/auth.service';
import { passwordRules, passwordValidator } from '../shared/password';
import { apiError } from '../shared/util';

@Component({
  selector: 'app-register',
  imports: [ReactiveFormsModule, MatButtonModule, MatFormFieldModule, MatInputModule, RouterLink],
  template: `
    <h1>Create an account</h1>
    <form [formGroup]="form" (ngSubmit)="submit()" class="form" data-testid="register-form">
      <mat-form-field><mat-label>First name</mat-label><input matInput formControlName="firstName" data-testid="register-first-name" /></mat-form-field>
      <mat-form-field><mat-label>Last name</mat-label><input matInput formControlName="lastName" data-testid="register-last-name" /></mat-form-field>
      <mat-form-field><mat-label>Email</mat-label><input matInput type="email" formControlName="email" autocomplete="username" data-testid="register-email" /></mat-form-field>
      <mat-form-field><mat-label>Phone</mat-label><input matInput formControlName="phone" data-testid="register-phone" /></mat-form-field>
      <mat-form-field><mat-label>Password</mat-label><input matInput type="password" formControlName="password" autocomplete="new-password" data-testid="register-password" /></mat-form-field>
      <p class="hint" data-testid="register-password-rules">{{ rules }}</p>
      @if (error(); as e) { <p class="error" role="alert" data-testid="register-error">{{ e }}</p> }
      <button mat-flat-button type="submit" [disabled]="form.invalid || busy()" data-testid="register-submit">Register</button>
    </form>
    <p>Already registered? <a routerLink="/login">Log in</a></p>
  `,
  styles: `.form { display: flex; flex-direction: column; max-width: 400px; } .hint { margin: 0 0 12px; font-size: 13px; } .error { color: var(--mat-sys-error); }`,
})
export class Register {
  private readonly auth = inject(AuthService);
  private readonly router = inject(Router);
  protected readonly rules = passwordRules('CUSTOMER');
  protected readonly error = signal<string | null>(null);
  protected readonly busy = signal(false);
  protected readonly form = inject(FormBuilder).nonNullable.group({
    firstName: ['', Validators.required],
    lastName: ['', Validators.required],
    email: ['', [Validators.required, Validators.email]],
    phone: ['', Validators.required],
    password: ['', [Validators.required, passwordValidator('CUSTOMER')]],
  });

  protected submit(): void {
    if (this.form.invalid) return;
    this.busy.set(true);
    this.error.set(null);
    this.auth.register(this.form.getRawValue()).subscribe({
      next: () => this.router.navigateByUrl('/'),
      error: (e) => {
        this.busy.set(false);
        this.error.set(apiError(e).message);
      },
    });
  }
}
