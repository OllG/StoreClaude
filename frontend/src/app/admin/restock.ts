import { Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MAT_DIALOG_DATA, MatDialog, MatDialogModule } from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatPaginatorModule, PageEvent } from '@angular/material/paginator';
import { filter } from 'rxjs';
import { AdminApi } from '../core/admin-api.service';
import { AdminProductDto, Page } from '../core/models';

@Component({
  selector: 'app-restock-dialog',
  imports: [FormsModule, MatButtonModule, MatDialogModule, MatFormFieldModule, MatInputModule],
  template: `
    <h2 mat-dialog-title>Restock {{ data.product.name }}</h2>
    <mat-dialog-content class="adm-form" data-testid="restock-dialog">
      <p>Current stock: {{ data.product.stock }}</p>
      <mat-form-field>
        <mat-label>Quantity received</mat-label>
        <input matInput type="number" min="1" step="1" [ngModel]="qty()" (ngModelChange)="qty.set($event)" data-testid="restock-quantity" />
      </mat-form-field>
      <mat-form-field>
        <mat-label>Note (optional)</mat-label>
        <input matInput [ngModel]="note()" (ngModelChange)="note.set($event)" data-testid="restock-note" />
      </mat-form-field>
    </mat-dialog-content>
    <mat-dialog-actions align="end">
      <button mat-button mat-dialog-close data-testid="restock-cancel">Cancel</button>
      <button mat-flat-button [mat-dialog-close]="{ quantity: +qty(), note: note().trim() || undefined }"
        [disabled]="!(+qty() > 0) || !Number.isInteger(+qty())" data-testid="restock-confirm">Restock</button>
    </mat-dialog-actions>
  `,
})
export class RestockDialog {
  protected readonly data = inject<{ product: AdminProductDto }>(MAT_DIALOG_DATA);
  protected readonly qty = signal<number>(1);
  protected readonly note = signal('');
  protected readonly Number = Number;
}

@Component({
  selector: 'app-restock',
  imports: [FormsModule, MatButtonModule, MatFormFieldModule, MatInputModule, MatPaginatorModule],
  template: `
    <h1>Restock</h1>
    <div class="adm-toolbar">
      <mat-form-field subscriptSizing="dynamic">
        <mat-label>Search products</mat-label>
        <input matInput [(ngModel)]="q" (keyup.enter)="reload(true)" data-testid="restock-search" />
      </mat-form-field>
      <button mat-stroked-button (click)="reload(true)" data-testid="restock-search-submit">Search</button>
    </div>
    @if (data(); as d) {
      @if (d.content.length === 0) { <p class="adm-muted" data-testid="restock-empty">No products found.</p> }
      @else {
        <table class="adm-table" data-testid="restock-table">
          <thead><tr><th>Product</th><th>Status</th><th>Stock</th><th></th></tr></thead>
          <tbody>
            @for (p of d.content; track p.id) {
              <tr [attr.data-testid]="'restock-row-' + p.id" [attr.data-product-name]="p.name">
                <td data-testid="restock-row-name">{{ p.name }}</td>
                <td data-label="Status">{{ p.status }}</td>
                <td data-label="Stock" data-testid="restock-row-stock">{{ p.stock }}</td>
                <td><button mat-stroked-button (click)="open(p)" data-testid="restock-open">Restock</button></td>
              </tr>
            }
          </tbody>
        </table>
        <mat-paginator [length]="d.totalElements" [pageSize]="size" [pageIndex]="d.page" [pageSizeOptions]="[10, 20, 50]"
          (page)="onPage($event)" data-testid="restock-paginator" />
      }
    }
  `,
})
export class Restock {
  private readonly api = inject(AdminApi);
  private readonly dialog = inject(MatDialog);
  protected readonly data = signal<Page<AdminProductDto> | null>(null);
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
    this.api.products({ q: this.q.trim(), page: this.page, size: this.size }).subscribe((d) => this.data.set(d));
  }
  protected open(p: AdminProductDto) {
    this.dialog
      .open(RestockDialog, { data: { product: p } })
      .afterClosed()
      .pipe(filter((r) => !!r))
      .subscribe((r) =>
        this.api.restock(p.id, r.quantity, r.note).subscribe((n) =>
          this.data.update((d) => (d ? { ...d, content: d.content.map((x) => (x.id === n.id ? n : x)) } : d)),
        ),
      );
  }
}
