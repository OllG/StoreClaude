import { inject } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';
import { AuthService } from './auth.service';
import { Role } from './models';

/** Redirects anonymous users to /login and users with an insufficient role to /. */
export const roleGuard =
  (min: Role): CanActivateFn =>
  () => {
    const auth = inject(AuthService);
    const router = inject(Router);
    if (!auth.isLoggedIn()) return router.parseUrl('/login');
    if (auth.mustChangePassword()) return router.parseUrl('/change-password');
    return auth.hasRole(min) ? true : router.parseUrl('/');
  };

/** For the password page itself, which roleGuard redirects to. */
export const loggedInGuard: CanActivateFn = () =>
  inject(AuthService).isLoggedIn() || inject(Router).parseUrl('/login');

/** Only for logged-in users of any role. */
export const authGuard: CanActivateFn = roleGuard('CUSTOMER');
