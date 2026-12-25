import { HttpErrorResponse, HttpInterceptorFn } from '@angular/common/http';
import { inject } from '@angular/core';
import { MatSnackBar } from '@angular/material/snack-bar';
import { catchError, throwError } from 'rxjs';
import { AuthService } from './auth.service';
import { ApiError } from './models';

export const jwtInterceptor: HttpInterceptorFn = (req, next) => {
  const token = inject(AuthService).token();
  if (token && req.url.startsWith('/api')) {
    req = req.clone({ setHeaders: { Authorization: `Bearer ${token}` } });
  }
  return next(req);
};

export function toApiError(err: HttpErrorResponse): ApiError {
  const body = err.error as Partial<ApiError> | null;
  if (body && typeof body === 'object' && body.message) {
    return { status: err.status, code: body.code ?? 'ERROR', message: body.message, fieldErrors: body.fieldErrors };
  }
  return {
    status: err.status,
    code: err.status === 0 ? 'NETWORK' : 'ERROR',
    message: err.status === 0 ? 'Cannot reach the server' : 'Unexpected error',
  };
}

/**
 * Shows the backend message in a snackbar. Skipped for 401 on /auth/login (the form shows it inline).
 * A 401 elsewhere logs the user out. Set the `X-Silent` header on a request to skip the snackbar.
 */
export const errorInterceptor: HttpInterceptorFn = (req, next) => {
  const snack = inject(MatSnackBar);
  const auth = inject(AuthService);
  const silent = req.headers.has('X-Silent');
  if (silent) req = req.clone({ headers: req.headers.delete('X-Silent') });
  return next(req).pipe(
    catchError((err: HttpErrorResponse) => {
      const api = toApiError(err);
      const isLogin = req.url.endsWith('/auth/login');
      if (err.status === 401 && !isLogin && auth.isLoggedIn()) auth.logout();
      if (!silent && !(err.status === 401 && isLogin)) {
        snack.open(api.message, 'OK', { duration: 6000 });
      }
      return throwError(() => err);
    }),
  );
};
