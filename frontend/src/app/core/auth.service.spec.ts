import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { AuthService } from './auth.service';
import { Role, UserDto } from './models';

const user = (role: Role): UserDto => ({
  id: 1, email: 'a@b.c', firstName: 'A', lastName: 'B', phone: '1', role, active: true,
  preferredShipmentMethod: null, lastParcelLockerCode: null, createdAt: '2026-01-01T00:00:00Z', mustChangePassword: false,
});

describe('AuthService', () => {
  let http: HttpTestingController;
  const setup = () => {
    TestBed.configureTestingModule({ providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()] });
    http = TestBed.inject(HttpTestingController);
    return TestBed.inject(AuthService);
  };
  beforeEach(() => localStorage.clear());

  it('login stores token and user', () => {
    const auth = setup();
    auth.login('a@b.c', 'x').subscribe();
    const req = http.expectOne('/api/auth/login');
    expect(req.request.body).toEqual({ email: 'a@b.c', password: 'x' });
    req.flush({ token: 'tok', user: user('MANAGER') });
    expect(auth.isLoggedIn()).toBe(true);
    expect(auth.role()).toBe('MANAGER');
    expect(localStorage.getItem('store.token')).toBe('tok');
  });

  it('hasRole honours the hierarchy', () => {
    const auth = setup();
    auth.login('a', 'b').subscribe();
    http.expectOne('/api/auth/login').flush({ token: 't', user: user('MANAGER') });
    expect(auth.hasRole('CUSTOMER')).toBe(true);
    expect(auth.hasRole('EMPLOYEE')).toBe(true);
    expect(auth.hasRole('MANAGER')).toBe(true);
    expect(auth.hasRole('ADMIN')).toBe(false);
  });

  it('anonymous has no role', () => {
    const auth = setup();
    expect(auth.hasRole('CUSTOMER')).toBe(false);
  });

  it('logout clears the session; init refreshes user from /me', () => {
    localStorage.setItem('store.token', 'tok');
    const auth = setup();
    auth.init();
    http.expectOne('/api/me').flush(user('ADMIN'));
    expect(auth.role()).toBe('ADMIN');
    auth.logout(false);
    expect(auth.isLoggedIn()).toBe(false);
    expect(localStorage.getItem('store.token')).toBeNull();
  });
});
