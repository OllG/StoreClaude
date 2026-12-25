import { Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MAT_DIALOG_DATA, MatDialog, MatDialogModule, MatDialogRef } from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatPaginatorModule, PageEvent } from '@angular/material/paginator';
import { MatSelectModule } from '@angular/material/select';
import { MatSlideToggleModule } from '@angular/material/slide-toggle';
import { MatSnackBar } from '@angular/material/snack-bar';
import { filter } from 'rxjs';
import { AdminApi, CreateEmployeeRequest } from '../core/admin-api.service';
import { AuthService } from '../core/auth.service';
import { ROLE_LABELS } from '../core/labels';
import { Page, Role, UserDto } from '../core/models';
import { isStrongPassword, passwordRules } from '../shared/password';
import { apiError } from '../shared/util';

const ROLES: Role[] = ['CUSTOMER', 'EMPLOYEE', 'MANAGER', 'ADMIN'];
const STAFF_ROLES: CreateEmployeeRequest['role'][] = ['EMPLOYEE', 'MANAGER', 'ADMIN'];

@Component({
  selector: 'app-create-employee-dialog',
  imports: [FormsModule, MatButtonModule, MatDialogModule, MatFormFieldModule, MatInputModule, MatSelectModule],
  template: `
    <h2 mat-dialog-title>Create employee</h2>
    <mat-dialog-content class="adm-form" data-testid="employee-form">
      <mat-form-field><mat-label>First name</mat-label><input matInput [(ngModel)]="f.firstName" data-testid="employee-first-name" /></mat-form-field>
      <mat-form-field><mat-label>Last name</mat-label><input matInput [(ngModel)]="f.lastName" data-testid="employee-last-name" /></mat-form-field>
      <mat-form-field><mat-label>Email</mat-label><input matInput type="email" [(ngModel)]="f.email" data-testid="employee-email" /></mat-form-field>
      <mat-form-field><mat-label>Phone</mat-label><input matInput [(ngModel)]="f.phone" data-testid="employee-phone" /></mat-form-field>
      <mat-form-field><mat-label>Password</mat-label><input matInput type="password" [(ngModel)]="f.password" data-testid="employee-password" /></mat-form-field>
      <p class="adm-muted" data-testid="employee-password-rules">{{ rules }} It must be changed at the first login.</p>
      <mat-form-field>
        <mat-label>Role</mat-label>
        <mat-select [(value)]="f.role" data-testid="employee-role">
          @for (r of staffRoles; track r) { <mat-option [value]="r" [attr.data-testid]="'employee-role-option-' + r">{{ roleLabels[r] }}</mat-option> }
        </mat-select>
      </mat-form-field>
      @if (error()) { <p class="adm-error" role="alert" data-testid="employee-error">{{ error() }}</p> }
    </mat-dialog-content>
    <mat-dialog-actions align="end">
      <button mat-button mat-dialog-close data-testid="employee-cancel">Cancel</button>
      <button mat-flat-button [disabled]="!valid() || busy()" (click)="save()" data-testid="employee-save">Create</button>
    </mat-dialog-actions>
  `,
})
export class CreateEmployeeDialog {
  private readonly api = inject(AdminApi);
  private readonly ref = inject(MatDialogRef<CreateEmployeeDialog, UserDto>);
  protected readonly staffRoles = STAFF_ROLES;
  protected readonly roleLabels = ROLE_LABELS;
  protected readonly rules = passwordRules('EMPLOYEE');
  protected f: CreateEmployeeRequest = { firstName: '', lastName: '', email: '', phone: '', password: '', role: 'EMPLOYEE' };
  protected readonly error = signal<string | null>(null);
  protected readonly busy = signal(false);
  protected valid() {
    const f = this.f;
    return !!(f.firstName.trim() && f.lastName.trim() && f.email.trim() && isStrongPassword(f.password, f.role));
  }
  protected save() {
    this.busy.set(true);
    this.error.set(null);
    this.api.createEmployee({ ...this.f, email: this.f.email.trim() }).subscribe({
      next: (u) => this.ref.close(u),
      error: (e) => {
        this.busy.set(false);
        this.error.set(apiError(e).message);
      },
    });
  }
}

@Component({
  selector: 'app-reset-password-dialog',
  imports: [FormsModule, MatButtonModule, MatDialogModule, MatFormFieldModule, MatInputModule],
  template: `
    <h2 mat-dialog-title>Reset password</h2>
    <mat-dialog-content class="adm-form" data-testid="reset-password-form">
      <p>{{ user.email }} is logged out everywhere and must change this password at the next login.</p>
      <mat-form-field><mat-label>Temporary password</mat-label><input matInput type="password" autocomplete="new-password" [(ngModel)]="password" data-testid="reset-password-input" /></mat-form-field>
      <p class="adm-muted">{{ rules }}</p>
      @if (error()) { <p class="adm-error" role="alert" data-testid="reset-password-error">{{ error() }}</p> }
    </mat-dialog-content>
    <mat-dialog-actions align="end">
      <button mat-button mat-dialog-close>Cancel</button>
      <button mat-flat-button [disabled]="!valid() || busy()" (click)="save()" data-testid="reset-password-save">Reset</button>
    </mat-dialog-actions>
  `,
})
export class ResetPasswordDialog {
  private readonly api = inject(AdminApi);
  private readonly ref = inject(MatDialogRef<ResetPasswordDialog, UserDto>);
  protected readonly user = inject<UserDto>(MAT_DIALOG_DATA);
  protected readonly rules = passwordRules(this.user.role);
  protected password = '';
  protected readonly error = signal<string | null>(null);
  protected readonly busy = signal(false);
  protected valid = () => isStrongPassword(this.password, this.user.role);
  protected save() {
    this.busy.set(true);
    this.error.set(null);
    this.api.resetPassword(this.user.id, this.password).subscribe({
      next: (u) => this.ref.close(u),
      error: (e) => {
        this.busy.set(false);
        this.error.set(apiError(e).message);
      },
    });
  }
}

@Component({
  selector: 'app-users',
  imports: [FormsModule, MatButtonModule, MatFormFieldModule, MatInputModule, MatPaginatorModule, MatSelectModule, MatSlideToggleModule],
  template: `
    <h1>Users &amp; roles</h1>
    <div class="adm-toolbar">
      <mat-form-field subscriptSizing="dynamic">
        <mat-label>Search</mat-label>
        <input matInput [(ngModel)]="q" (keyup.enter)="reload(true)" data-testid="users-search" />
      </mat-form-field>
      <mat-form-field subscriptSizing="dynamic">
        <mat-label>Role</mat-label>
        <mat-select [value]="roleFilter()" (selectionChange)="roleFilter.set($event.value); reload(true)" data-testid="users-role-filter">
          <mat-option value="">Any</mat-option>
          @for (r of roles; track r) { <mat-option [value]="r" [attr.data-testid]="'users-role-filter-option-' + r">{{ roleLabels[r] }}</mat-option> }
        </mat-select>
      </mat-form-field>
      <button mat-stroked-button (click)="reload(true)" data-testid="users-search-submit">Search</button>
      <button mat-flat-button (click)="create()" data-testid="employee-add">Create employee</button>
    </div>
    @if (data(); as d) {
      <table class="adm-table" data-testid="users-table">
        <thead><tr><th>Name</th><th>Email</th><th>Role</th><th>Active</th><th></th></tr></thead>
        <tbody>
          @for (u of d.content; track u.id) {
            @let self = u.id === auth.user()?.id;
            <tr [attr.data-testid]="'user-row-' + u.id" [attr.data-email]="u.email">
              <td>{{ u.firstName }} {{ u.lastName }}</td>
              <td data-label="Email" data-testid="user-row-email">{{ u.email }}</td>
              <td data-label="Role">
                <mat-select [value]="u.role" [disabled]="self" (selectionChange)="changeRole(u, $event.value)" aria-label="Role" data-testid="user-role-select">
                  @for (r of roles; track r) { <mat-option [value]="r" [attr.data-testid]="'user-role-option-' + r">{{ roleLabels[r] }}</mat-option> }
                </mat-select>
              </td>
              <td data-label="Active"><mat-slide-toggle [checked]="u.active" [disabled]="self" (change)="changeActive(u, $event.checked)" aria-label="Active" data-testid="user-active-toggle" /></td>
              <td><button mat-button [disabled]="self" (click)="resetPassword(u)" data-testid="user-reset-password">Reset password</button></td>
            </tr>
          }
        </tbody>
      </table>
      <mat-paginator [length]="d.totalElements" [pageSize]="size" [pageIndex]="d.page" [pageSizeOptions]="[10, 20, 50]"
        (page)="onPage($event)" data-testid="users-paginator" />
    }
  `,
})
export class Users {
  private readonly api = inject(AdminApi);
  private readonly dialog = inject(MatDialog);
  private readonly snack = inject(MatSnackBar);
  protected readonly auth = inject(AuthService);
  protected readonly roles = ROLES;
  protected readonly roleLabels = ROLE_LABELS;
  protected readonly data = signal<Page<UserDto> | null>(null);
  protected readonly roleFilter = signal<Role | ''>('');
  protected q = '';
  protected size = 20;
  private page = 0;
  constructor() {
    this.reload();
  }
  protected onPage(e: PageEvent) {
    this.page = e.pageIndex;
    this.size = e.pageSize;
    this.reload();
  }
  protected reload(reset = false) {
    if (reset) this.page = 0;
    this.api.users({ q: this.q.trim(), role: this.roleFilter(), page: this.page, size: this.size }).subscribe((d) => this.data.set(d));
  }
  private replace(n: UserDto) {
    this.data.update((d) => (d ? { ...d, content: d.content.map((x) => (x.id === n.id ? n : x)) } : d));
  }
  protected changeRole(u: UserDto, role: Role) {
    this.api.setRole(u.id, role).subscribe({ next: (n) => this.replace(n), error: () => this.reload() });
  }
  protected changeActive(u: UserDto, active: boolean) {
    this.api.setActive(u.id, active).subscribe({ next: (n) => this.replace(n), error: () => this.reload() });
  }
  protected resetPassword(u: UserDto) {
    this.dialog
      .open(ResetPasswordDialog, { data: u })
      .afterClosed()
      .pipe(filter((r) => !!r))
      .subscribe((n: UserDto) => {
        this.replace(n);
        this.snack.open(`Temporary password set for ${n.email}`, undefined, { duration: 3000 });
      });
  }
  protected create() {
    this.dialog
      .open(CreateEmployeeDialog)
      .afterClosed()
      .pipe(filter((r) => !!r))
      .subscribe(() => this.reload(true));
  }
}
