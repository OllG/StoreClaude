import { HttpClient, provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { Router, provideRouter } from '@angular/router';
import { AuthService } from './auth.service';
import { errorInterceptor, jwtInterceptor } from './interceptors';

const user = { id: 1, email: 'a@b.c', firstName: 'A', lastName: 'B', phone: '1', active: true };

describe('errorInterceptor', () => {
  let http: HttpTestingController;
  let auth: AuthService;
  beforeEach(() => {
    localStorage.clear();
    localStorage.setItem('store.token', 'old');
    localStorage.setItem('store.user', JSON.stringify({ ...user, role: 'CUSTOMER', mustChangePassword: false }));
    TestBed.configureTestingModule({
      providers: [
        provideRouter([]),
        provideHttpClient(withInterceptors([jwtInterceptor, errorInterceptor])),
        provideHttpClientTesting(),
      ],
    });
    http = TestBed.inject(HttpTestingController);
    auth = TestBed.inject(AuthService);
  });
  const fail = (status: number, code: string) => {
    TestBed.inject(HttpClient).get('/api/me/orders').subscribe({ error: () => undefined });
    http.expectOne('/api/me/orders').flush({ status, code, message: 'x' }, { status, statusText: 'x' });
  };

  it('reloads the user before opening the forced password change', () => {
    const navigate = vi.spyOn(TestBed.inject(Router), 'navigateByUrl').mockResolvedValue(true);
    fail(403, 'PASSWORD_CHANGE_REQUIRED');
    expect(navigate).not.toHaveBeenCalled();
    http.expectOne('/api/me').flush({ ...user, role: 'EMPLOYEE', mustChangePassword: true });
    expect(auth.role()).toBe('EMPLOYEE');
    expect(navigate).toHaveBeenCalledWith('/change-password');
  });

  it('a 401 logs out and clears the stored session', () => {
    fail(401, 'UNAUTHORIZED');
    expect(auth.isLoggedIn()).toBe(false);
    expect(localStorage.getItem('store.token')).toBeNull();
  });

  it('a 401 keeps a newer session stored by another tab', () => {
    localStorage.setItem('store.token', 'new');
    fail(401, 'UNAUTHORIZED');
    expect(auth.isLoggedIn()).toBe(false);
    expect(localStorage.getItem('store.token')).toBe('new');
  });
});
