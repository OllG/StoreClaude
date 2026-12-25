import { Component, computed, inject } from '@angular/core';
import { MatIconModule } from '@angular/material/icon';
import { MatListModule } from '@angular/material/list';
import { MatSidenavModule } from '@angular/material/sidenav';
import { RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
import { AuthService } from '../core/auth.service';
import { menuFor } from './admin-menu';

@Component({
  selector: 'app-admin-layout',
  imports: [MatSidenavModule, MatListModule, MatIconModule, RouterLink, RouterLinkActive, RouterOutlet],
  template: `
    <mat-sidenav-container class="container">
      <mat-sidenav mode="side" opened class="side" data-testid="admin-menu">
        <mat-nav-list>
          @for (m of menu(); track m.path) {
            <a mat-list-item [routerLink]="m.path" routerLinkActive="active" [attr.data-testid]="m.testid">
              <mat-icon matListItemIcon>{{ m.icon }}</mat-icon>
              <span matListItemTitle>{{ m.label }}</span>
            </a>
          }
        </mat-nav-list>
      </mat-sidenav>
      <mat-sidenav-content class="content"><router-outlet /></mat-sidenav-content>
    </mat-sidenav-container>
  `,
  styles: `
    .container { min-height: calc(100vh - 64px); }
    .side { width: 220px; }
    .content { padding: 16px 24px; }
    .active { background: var(--mat-sys-secondary-container); }
  `,
})
export class AdminLayout {
  private readonly auth = inject(AuthService);
  protected readonly menu = computed(() => menuFor(this.auth.role()));
}
