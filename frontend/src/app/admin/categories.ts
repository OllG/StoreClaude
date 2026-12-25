import { Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { AdminApi } from '../core/admin-api.service';
import { CategoryDto } from '../core/models';

/** Manager+: add, rename and delete product categories. Errors are shown by the error interceptor. */
@Component({
  selector: 'app-categories',
  imports: [FormsModule, MatButtonModule, MatFormFieldModule, MatInputModule],
  template: `
    <h1>Categories</h1>
    <p class="adm-muted">A product can have several categories. The shop lists the ones with a visible product.</p>
    <form class="adm-toolbar" (ngSubmit)="add()">
      <mat-form-field subscriptSizing="dynamic">
        <mat-label>New category</mat-label>
        <input matInput name="name" maxlength="100" [(ngModel)]="name" data-testid="category-name" />
      </mat-form-field>
      <button mat-flat-button type="submit" [disabled]="!name.trim()" data-testid="category-add">Add category</button>
    </form>
    @if (categories(); as list) {
      @if (list.length === 0) { <p class="adm-muted" data-testid="categories-empty">No categories yet.</p> }
      @else {
        <table class="adm-table" data-testid="categories-table">
          <thead><tr><th>Name</th><th>Products</th><th></th></tr></thead>
          <tbody>
            @for (c of list; track c.id) {
              <tr [attr.data-testid]="'category-row-' + c.id" [attr.data-category-name]="c.name">
                @if (editing() === c.id) {
                  <td colspan="3">
                    <form class="adm-row" (ngSubmit)="rename(c)">
                      <mat-form-field subscriptSizing="dynamic">
                        <mat-label>Name</mat-label>
                        <input matInput name="newName" maxlength="100" [(ngModel)]="newName" data-testid="category-rename-input" />
                      </mat-form-field>
                      <button mat-flat-button type="submit" [disabled]="!newName.trim()" data-testid="category-rename-save">Save</button>
                      <button mat-button type="button" (click)="editing.set(null)" data-testid="category-rename-cancel">Cancel</button>
                    </form>
                  </td>
                } @else {
                  <td data-testid="category-row-name">{{ c.name }}</td>
                  <td data-label="Products" data-testid="category-row-count">{{ c.productCount }}</td>
                  <td>
                    <button mat-button (click)="edit(c)" data-testid="category-rename">Rename</button>
                    <button mat-button [disabled]="c.productCount > 0" (click)="remove(c)"
                      [title]="c.productCount > 0 ? 'Used by products' : ''" data-testid="category-delete">Delete</button>
                  </td>
                }
              </tr>
            }
          </tbody>
        </table>
      }
    }
  `,
})
export class Categories {
  private readonly api = inject(AdminApi);
  protected readonly categories = signal<CategoryDto[] | null>(null);
  protected readonly editing = signal<number | null>(null);
  protected name = '';
  protected newName = '';

  constructor() {
    this.load();
  }

  private load(): void {
    this.api.categories().subscribe((list) => this.categories.set(list));
  }

  protected add(): void {
    const name = this.name.trim();
    if (!name) return;
    this.api.createCategory(name).subscribe(() => {
      this.name = '';
      this.load();
    });
  }

  protected edit(c: CategoryDto): void {
    this.newName = c.name;
    this.editing.set(c.id);
  }

  protected rename(c: CategoryDto): void {
    const name = this.newName.trim();
    if (!name) return;
    this.api.renameCategory(c.id, name).subscribe(() => {
      this.editing.set(null);
      this.load();
    });
  }

  protected remove(c: CategoryDto): void {
    if (!window.confirm(`Delete the category "${c.name}"?`)) return;
    // reload also after an error: a product may use it by now
    this.api.deleteCategory(c.id).subscribe({ next: () => this.load(), error: () => this.load() });
  }
}
