import { Component, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { AuthService } from '../core/auth.service';
import { passwordRules, passwordValidator } from '../shared/password';
import { apiError } from '../shared/util';

/** The token from a link such as /confirm-email#token=abc. It is after "#", so it never reaches a server log. */
const linkToken = () => new URLSearchParams(inject(ActivatedRoute).snapshot.fragment ?? '').get('token') ?? '';

const styles = `.form { display: flex; flex-direction: column; max-width: 25rem; } .error { color: var(--mat-sys-error); } .hint { margin: 0 0 0.75rem; font-size: 0.8125rem; }`;

/** A button rather than an automatic call, so that mail scanners opening the link confirm nothing. */
@Component({
  selector: 'app-confirm-email',
  imports: [MatButtonModule, RouterLink],
  template: `
    <h1>Confirm your email</h1>
    @if (done()) {
      <p data-testid="confirm-done">Your account is active. <a routerLink="/login">Log in</a></p>
    } @else {
      <button mat-flat-button (click)="confirm()" [disabled]="busy()" data-testid="confirm-submit">Confirm my email</button>
    }
    @if (error(); as e) { <p class="error" role="alert" data-testid="confirm-error">{{ e }} <a routerLink="/login">Log in</a> to get a new link.</p> }
  `,
  styles,
})
export class ConfirmEmail {
  private readonly auth = inject(AuthService);
  private readonly token = linkToken();
  protected readonly done = signal(false);
  protected readonly busy = signal(false);
  protected readonly error = signal<string | null>(null);

  protected confirm(): void {
    this.busy.set(true);
    this.auth.confirmEmail(this.token).subscribe({
      next: () => {
        this.done.set(true);
        this.error.set(null);
      },
      error: (e) => {
        this.busy.set(false);
        this.error.set(apiError(e).message);
      },
    });
  }
}

@Component({
  selector: 'app-forgot-password',
  imports: [ReactiveFormsModule, MatButtonModule, MatFormFieldModule, MatInputModule],
  template: `
    <h1>Forgot your password?</h1>
    @if (sent()) {
      <p data-testid="forgot-sent">If a customer account exists for this address, we have sent a link to it. It works for 1 hour.</p>
    } @else {
      <form [formGroup]="form" (ngSubmit)="submit()" class="form" data-testid="forgot-form">
        <mat-form-field><mat-label>Email</mat-label><input matInput type="email" formControlName="email" data-testid="forgot-email" /></mat-form-field>
        <button mat-flat-button type="submit" [disabled]="form.invalid || busy()" data-testid="forgot-submit">Send the link</button>
      </form>
    }
    @if (error(); as e) { <p class="error" role="alert" data-testid="forgot-error">{{ e }}</p> }
  `,
  styles,
})
export class ForgotPassword {
  private readonly auth = inject(AuthService);
  protected readonly sent = signal(false);
  protected readonly busy = signal(false);
  protected readonly error = signal<string | null>(null);
  protected readonly form = inject(FormBuilder).nonNullable.group({ email: ['', [Validators.required, Validators.email]] });

  protected submit(): void {
    if (this.form.invalid) return;
    this.busy.set(true);
    this.auth.forgotPassword(this.form.getRawValue().email).subscribe({
      next: () => this.sent.set(true),
      error: (e) => {
        this.busy.set(false);
        this.error.set(apiError(e).message);
      },
    });
  }
}

@Component({
  selector: 'app-reset-password',
  imports: [ReactiveFormsModule, MatButtonModule, MatFormFieldModule, MatInputModule, RouterLink],
  template: `
    <h1>Choose a new password</h1>
    @if (done()) {
      <p data-testid="reset-done">Your password was changed. <a routerLink="/login">Log in</a></p>
    } @else {
      <form [formGroup]="form" (ngSubmit)="submit()" class="form" data-testid="reset-form">
        <mat-form-field><mat-label>New password</mat-label><input matInput type="password" formControlName="password" autocomplete="new-password" data-testid="reset-password" /></mat-form-field>
        <p class="hint">{{ rules }}</p>
        <mat-form-field><mat-label>Repeat new password</mat-label><input matInput type="password" formControlName="repeat" autocomplete="new-password" data-testid="reset-repeat" /></mat-form-field>
        <button mat-flat-button type="submit" [disabled]="form.invalid || busy()" data-testid="reset-submit">Change password</button>
      </form>
    }
    @if (error(); as e) { <p class="error" role="alert" data-testid="reset-error">{{ e }}</p> }
  `,
  styles,
})
export class ResetPassword {
  private readonly auth = inject(AuthService);
  private readonly token = linkToken();
  protected readonly rules = passwordRules('CUSTOMER');
  protected readonly done = signal(false);
  protected readonly busy = signal(false);
  protected readonly error = signal<string | null>(null);
  protected readonly form = inject(FormBuilder).nonNullable.group({
    password: ['', [Validators.required, passwordValidator('CUSTOMER')]],
    repeat: ['', Validators.required],
  });

  protected submit(): void {
    if (this.form.invalid) return;
    const { password, repeat } = this.form.getRawValue();
    if (password !== repeat) {
      this.error.set('The passwords do not match');
      return;
    }
    this.busy.set(true);
    this.error.set(null);
    this.auth.resetPassword(this.token, password).subscribe({
      next: () => {
        this.auth.logout(false); // any session in this browser ended with the change
        this.done.set(true);
      },
      error: (e) => {
        this.busy.set(false);
        this.error.set(apiError(e).message);
      },
    });
  }
}
