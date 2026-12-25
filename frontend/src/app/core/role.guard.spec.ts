import { provideHttpClient } from '@angular/common/http';
import { provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { ActivatedRouteSnapshot, Router, RouterStateSnapshot, UrlTree, provideRouter } from '@angular/router';
import { AuthService } from './auth.service';
import { Role, UserDto } from './models';
import { roleGuard } from './role.guard';

describe('roleGuard', () => {
  const run = (min: Role) =>
    TestBed.runInInjectionContext(() => roleGuard(min)({} as ActivatedRouteSnapshot, {} as RouterStateSnapshot));
  const login = (role: Role | null) => {
    localStorage.clear();
    if (role) {
      localStorage.setItem('store.token', 't');
      localStorage.setItem('store.user', JSON.stringify({ role }));
    }
    TestBed.configureTestingModule({ providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()] });
    TestBed.inject(AuthService);
  };

  it('redirects anonymous users to /login', () => {
    login(null);
    expect(TestBed.inject(Router).serializeUrl(run('EMPLOYEE') as UrlTree)).toBe('/login');
  });
  it('redirects insufficient roles to /', () => {
    login('CUSTOMER');
    expect(TestBed.inject(Router).serializeUrl(run('EMPLOYEE') as UrlTree)).toBe('/');
  });
  it('sends users who must change their password to that page', () => {
    login('MANAGER');
    TestBed.inject(AuthService).setUser({ role: 'MANAGER', mustChangePassword: true } as UserDto);
    expect(TestBed.inject(Router).serializeUrl(run('EMPLOYEE') as UrlTree)).toBe('/change-password');
  });
  it('allows sufficient roles', () => {
    login('MANAGER');
    expect(run('EMPLOYEE')).toBe(true);
  });
});
