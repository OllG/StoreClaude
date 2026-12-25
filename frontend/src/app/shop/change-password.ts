import { Component, computed, inject, signal } from '@angular/core';
import { AbstractControl, FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatSnackBar } from '@angular/material/snack-bar';
import { Router } from '@angular/router';
import { AuthService } from '../core/auth.service';
import { passwordRules, passwordValidator } from '../shared/password';
import { apiError } from '../shared/util';

/** Voluntary change from the account page, and the forced one after an admin chose the password. */
@Component({
  selector: 'app-change-password',
  imports: [ReactiveFormsModule, MatButtonModule, MatFormFieldModule, MatInputModule],
  template: `
    <h1>Change password</h1>
    @if (auth.mustChangePassword()) {
      <p data-testid="password-required">Your password was set by an administrator. Choose your own to continue.</p>
    }
    <form [formGroup]="form" (ngSubmit)="submit()" class="form" data-testid="password-form">
      <mat-form-field><mat-label>Current password</mat-label><input matInput type="password" formControlName="current" autocomplete="current-password" data-testid="password-current" /></mat-form-field>
      <mat-form-field>
        <mat-label>New password</mat-label>
        <input matInput type="password" formControlName="next" autocomplete="new-password" data-testid="password-new" />
      </mat-form-field>
      <p class="hint" data-testid="password-rules">{{ rules() }}</p>
      <mat-form-field><mat-label>Repeat new password</mat-label><input matInput type="password" formControlName="repeat" autocomplete="new-password" data-testid="password-repeat" /></mat-form-field>
      @if (error(); as e) { <p class="error" role="alert" data-testid="password-error">{{ e }}</p> }
      <button mat-flat-button type="submit" [disabled]="form.invalid || busy()" data-testid="password-submit">Change password</button>
    </form>
  `,
  styles: `.form { display: flex; flex-direction: column; max-width: 25rem; } .error { color: var(--mat-sys-error); } .hint { margin: 0 0 0.75rem; font-size: 0.8125rem; }`,
})
export class ChangePassword {
  protected readonly auth = inject(AuthService);
  private readonly router = inject(Router);
  private readonly snack = inject(MatSnackBar);
  /** Read on every use: the user may be reloaded while this page is open. */
  private readonly role = computed(() => this.auth.role() ?? 'CUSTOMER');
  protected readonly rules = computed(() => passwordRules(this.role()));
  protected readonly error = signal<string | null>(null);
  protected readonly busy = signal(false);
  protected readonly form = inject(FormBuilder).nonNullable.group({
    current: ['', Validators.required],
    next: ['', [Validators.required, (c: AbstractControl<string>) => passwordValidator(this.role())(c)]],
    repeat: ['', Validators.required],
  });

  protected submit(): void {
    if (this.form.invalid || this.busy()) return;
    const { current, next, repeat } = this.form.getRawValue();
    if (next !== repeat) {
      this.error.set('The new passwords do not match');
      return;
    }
    this.busy.set(true);
    this.error.set(null);
    this.auth.changePassword(current, next).subscribe({
      next: () => {
        this.snack.open('Password changed', undefined, { duration: 2000 });
        this.router.navigateByUrl('/');
      },
      error: (e) => {
        this.busy.set(false);
        this.error.set(apiError(e).message);
      },
    });
  }
}
