import { BreakpointObserver } from '@angular/cdk/layout';
import { Component, computed, inject } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { MatListModule } from '@angular/material/list';
import { MatSidenavModule } from '@angular/material/sidenav';
import { RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
import { map } from 'rxjs';
import { AuthService } from '../core/auth.service';
import { menuFor } from './admin-menu';

@Component({
  selector: 'app-admin-layout',
  imports: [MatButtonModule, MatSidenavModule, MatListModule, MatIconModule, RouterLink, RouterLinkActive, RouterOutlet],
  template: `
    <mat-sidenav-container class="container">
      <mat-sidenav #side [mode]="narrow() ? 'over' : 'side'" [opened]="!narrow()" class="side" data-testid="admin-menu">
        <mat-nav-list>
          @for (m of menu(); track m.path) {
            <a mat-list-item [routerLink]="m.path" routerLinkActive="active" (click)="narrow() && side.close()" [attr.data-testid]="m.testid">
              <mat-icon matListItemIcon>{{ m.icon }}</mat-icon>
              <span matListItemTitle>{{ m.label }}</span>
            </a>
          }
        </mat-nav-list>
      </mat-sidenav>
      <mat-sidenav-content class="content">
        @if (narrow()) {
          <button mat-stroked-button (click)="side.open()" data-testid="admin-menu-open"><mat-icon>menu</mat-icon> Menu</button>
        }
        <router-outlet />
      </mat-sidenav-content>
    </mat-sidenav-container>
  `,
  styles: `
    .container { min-height: calc(100vh - 4rem); }
    .side { width: 13.75rem; }
    .content { padding: 1rem 1.5rem; }
    @media (max-width: 900px) { .content { padding: 4px 0; } }
    .active { background: var(--mat-sys-secondary-container); }
  `,
})
export class AdminLayout {
  private readonly auth = inject(AuthService);
  /** Same width as the phone styles in styles.scss. */
  protected readonly narrow = toSignal(
    inject(BreakpointObserver).observe('(max-width: 900px)').pipe(map((b) => b.matches)),
    { requireSync: true },
  );
  protected readonly menu = computed(() => menuFor(this.auth.role()));
}
