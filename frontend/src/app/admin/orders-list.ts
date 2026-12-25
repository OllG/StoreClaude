import { CurrencyPipe, DatePipe } from '@angular/common';
import { Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatButtonToggleModule } from '@angular/material/button-toggle';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatPaginatorModule, PageEvent } from '@angular/material/paginator';
import { MatSelectModule } from '@angular/material/select';
import { RouterLink } from '@angular/router';
import { AdminApi } from '../core/admin-api.service';
import { ORDER_STATUS_LABELS, statusLabel, statusTone } from '../core/labels';
import { OrderGroup, OrderStatus, OrderSummaryDto, Page } from '../core/models';

@Component({
  selector: 'app-orders-list',
  imports: [
    CurrencyPipe, DatePipe, FormsModule, RouterLink, MatButtonModule, MatButtonToggleModule,
    MatFormFieldModule, MatInputModule, MatPaginatorModule, MatSelectModule,
  ],
  template: `
    <h1>Orders</h1>
    <div class="adm-toolbar">
      <mat-button-toggle-group [value]="group()" (change)="setGroup($event.value)" aria-label="Order group" data-testid="orders-filter">
        <mat-button-toggle value="ACTIVE" data-testid="orders-filter-ACTIVE">Active</mat-button-toggle>
        <mat-button-toggle value="CANCELLING" data-testid="orders-filter-CANCELLING">Cancellation or return in progress</mat-button-toggle>
        <mat-button-toggle value="FINISHED" data-testid="orders-filter-FINISHED">Finished</mat-button-toggle>
      </mat-button-toggle-group>
      <mat-form-field subscriptSizing="dynamic">
        <mat-label>Status</mat-label>
        <mat-select [value]="status()" (selectionChange)="setStatus($event.value)" data-testid="orders-status-select">
          <mat-option value="" data-testid="orders-status-option-ALL">Any</mat-option>
          @for (s of statuses; track s) {
            <mat-option [value]="s" [attr.data-testid]="'orders-status-option-' + s">{{ label(s) }}</mat-option>
          }
        </mat-select>
      </mat-form-field>
      <mat-form-field subscriptSizing="dynamic">
        <mat-label>Search number, email or name</mat-label>
        <input matInput [(ngModel)]="q" (keyup.enter)="reload(true)" data-testid="orders-search" />
      </mat-form-field>
      <button mat-stroked-button (click)="reload(true)" data-testid="orders-search-submit">Search</button>
    </div>
    @if (data(); as d) {
      @if (d.content.length === 0) {
        <p class="adm-muted" data-testid="orders-empty">No orders found.</p>
      } @else {
        <table class="adm-table" data-testid="orders-table">
          <thead><tr><th>Number</th><th>Date</th><th>Customer</th><th>Status</th><th>Items</th><th>Total</th><th></th></tr></thead>
          <tbody>
            @for (o of d.content; track o.id) {
              <tr [attr.data-testid]="'order-row-' + o.orderNumber" [attr.data-status]="o.status">
                <td data-testid="order-row-number">{{ o.orderNumber }}</td>
                <td data-label="Date">{{ o.createdAt | date: 'short' }}</td>
                <td data-label="Customer">
                  {{ o.customerName }} <span class="adm-muted">{{ o.email }}</span>
                  @if (o.guest) { <span class="adm-chip" data-testid="order-row-guest">Guest</span> }
                </td>
                <td data-label="Status"><span class="adm-chip" [class]="'adm-chip ' + tone(o.status)" data-testid="order-row-status" [attr.data-status]="o.status">{{ label(o.status) }}</span></td>
                <td data-label="Items">{{ o.itemCount }}</td>
                <td data-label="Total">{{ o.totalAmount | currency: 'PLN' }}</td>
                <td><a mat-button [routerLink]="[o.id]" data-testid="order-row-open">Details</a></td>
              </tr>
            }
          </tbody>
        </table>
        <mat-paginator [length]="d.totalElements" [pageSize]="size" [pageIndex]="d.page" [pageSizeOptions]="[10, 20, 50]"
          (page)="onPage($event)" data-testid="orders-paginator" />
      }
    }
  `,
})
export class OrdersList {
  private readonly api = inject(AdminApi);
  protected readonly statuses = Object.keys(ORDER_STATUS_LABELS) as OrderStatus[];
  protected readonly data = signal<Page<OrderSummaryDto> | null>(null);
  protected readonly group = signal<OrderGroup>('ACTIVE');
  protected readonly status = signal<OrderStatus | ''>('');
  protected q = '';
  protected size = 20;
  private page = 0;
  protected label = statusLabel;
  protected tone = statusTone;

  constructor() {
    this.reload();
  }
  protected setGroup(g: OrderGroup) {
    this.group.set(g);
    this.status.set('');
    this.reload(true);
  }
  protected setStatus(s: OrderStatus | '') {
    this.status.set(s);
    this.reload(true);
  }
  protected onPage(e: PageEvent) {
    this.page = e.pageIndex;
    this.size = e.pageSize;
    this.reload();
  }
  protected reload(reset = false) {
    if (reset) this.page = 0;
    this.api
      .orders({ group: this.status() ? '' : this.group(), status: this.status(), q: this.q.trim(), page: this.page, size: this.size })
      .subscribe((d) => this.data.set(d));
  }
}
