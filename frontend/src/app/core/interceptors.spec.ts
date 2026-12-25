import { HttpClient, provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { MatSnackBar } from '@angular/material/snack-bar';
import { provideRouter } from '@angular/router';
import { AuthService } from './auth.service';
import { errorInterceptor, jwtInterceptor } from './interceptors';

describe('interceptors', () => {
  let http: HttpClient;
  let ctrl: HttpTestingController;
  const open = vi.fn();

  beforeEach(() => {
    localStorage.clear();
    open.mockClear();
    localStorage.setItem('store.token', 'abc');
    TestBed.configureTestingModule({
      providers: [
        provideRouter([]),
        provideHttpClient(withInterceptors([jwtInterceptor, errorInterceptor])),
        provideHttpClientTesting(),
        { provide: MatSnackBar, useValue: { open } },
      ],
    });
    http = TestBed.inject(HttpClient);
    ctrl = TestBed.inject(HttpTestingController);
  });

  it('adds the bearer token to API calls', () => {
    http.get('/api/x').subscribe();
    expect(ctrl.expectOne('/api/x').request.headers.get('Authorization')).toBe('Bearer abc');
  });

  it('shows the backend message in a snackbar', () => {
    http.get('/api/x').subscribe({ error: () => undefined });
    ctrl.expectOne('/api/x').flush({ status: 409, code: 'INSUFFICIENT_STOCK', message: 'Only 0 left' }, { status: 409, statusText: 'Conflict' });
    expect(open).toHaveBeenCalledWith('Only 0 left', 'OK', expect.anything());
  });

  it('does not show a snackbar for 401 on login', () => {
    http.post('/api/auth/login', {}).subscribe({ error: () => undefined });
    ctrl.expectOne('/api/auth/login').flush({ status: 401, code: 'BAD_CREDENTIALS', message: 'Bad' }, { status: 401, statusText: 'Unauthorized' });
    expect(open).not.toHaveBeenCalled();
  });

  it('logs out on 401', () => {
    const auth = TestBed.inject(AuthService);
    http.get('/api/me').subscribe({ error: () => undefined });
    ctrl.expectOne('/api/me').flush({ status: 401, code: 'UNAUTHORIZED', message: 'Expired' }, { status: 401, statusText: 'Unauthorized' });
    expect(auth.isLoggedIn()).toBe(false);
  });
});
