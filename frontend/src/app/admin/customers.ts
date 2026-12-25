import { Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatPaginatorModule, PageEvent } from '@angular/material/paginator';
import { RouterLink } from '@angular/router';
import { AdminApi } from '../core/admin-api.service';
import { Page, UserDto } from '../core/models';

@Component({
  selector: 'app-customers',
  imports: [FormsModule, RouterLink, MatButtonModule, MatFormFieldModule, MatInputModule, MatPaginatorModule],
  template: `
    <h1>Customers</h1>
    <div class="adm-toolbar">
      <mat-form-field subscriptSizing="dynamic">
        <mat-label>Search name or email</mat-label>
        <input matInput [(ngModel)]="q" (keyup.enter)="reload(true)" data-testid="customers-search" />
      </mat-form-field>
      <button mat-stroked-button (click)="reload(true)" data-testid="customers-search-submit">Search</button>
    </div>
    @if (data(); as d) {
      @if (d.content.length === 0) {
        <p class="adm-muted" data-testid="customers-empty">No customers found.</p>
      } @else {
        <table class="adm-table" data-testid="customers-table">
          <thead><tr><th>Name</th><th>Email</th><th>Phone</th><th>Active</th><th></th></tr></thead>
          <tbody>
            @for (u of d.content; track u.id) {
              <tr [attr.data-testid]="'customer-row-' + u.id" [attr.data-email]="u.email">
                <td>{{ u.firstName }} {{ u.lastName }}</td>
                <td data-label="Email" data-testid="customer-row-email">{{ u.email }}</td>
                <td data-label="Phone">{{ u.phone }}</td>
                <td data-label="Active">{{ u.active ? 'Yes' : 'No' }}</td>
                <td><a mat-button [routerLink]="[u.id]" data-testid="customer-row-open">Details</a></td>
              </tr>
            }
          </tbody>
        </table>
        <mat-paginator [length]="d.totalElements" [pageSize]="size" [pageIndex]="d.page" [pageSizeOptions]="[10, 20, 50]"
          (page)="onPage($event)" data-testid="customers-paginator" />
      }
    }
  `,
})
export class Customers {
  private readonly api = inject(AdminApi);
  protected readonly data = signal<Page<UserDto> | null>(null);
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
    this.api.users({ q: this.q.trim(), role: 'CUSTOMER', page: this.page, size: this.size }).subscribe((d) => this.data.set(d));
  }
}
