import { HttpClient } from '@angular/common/http';
import { Injectable, computed, inject, signal } from '@angular/core';
import { Router } from '@angular/router';
import { tap } from 'rxjs';
import { API_BASE_URL } from './api';
import { AuthResponse, RegisterResponse, Role, UserDto } from './models';

export const ROLE_RANK: Record<Role, number> = { CUSTOMER: 0, EMPLOYEE: 1, MANAGER: 2, ADMIN: 3 };
const TOKEN_KEY = 'store.token';
const USER_KEY = 'store.user';

export interface RegisterRequest {
  firstName: string;
  lastName: string;
  email: string;
  phone: string;
  password: string;
}

@Injectable({ providedIn: 'root' })
export class AuthService {
  private readonly http = inject(HttpClient);
  private readonly router = inject(Router);

  private readonly _token = signal<string | null>(localStorage.getItem(TOKEN_KEY));
  private readonly _user = signal<UserDto | null>(this.readUser());

  readonly token = this._token.asReadonly();
  readonly user = this._user.asReadonly();
  readonly isLoggedIn = computed(() => !!this._token());
  readonly role = computed<Role | null>(() => this._user()?.role ?? null);

  /** Someone else chose the password; the server refuses everything else until it is changed. */
  readonly mustChangePassword = computed(() => !!this._user()?.mustChangePassword);

  /** True when the current role is at least `min` (ADMIN > MANAGER > EMPLOYEE > CUSTOMER). */
  hasRole(min: Role): boolean {
    const r = this.role();
    return r !== null && ROLE_RANK[r] >= ROLE_RANK[min];
  }

  login(email: string, password: string) {
    return this.http
      .post<AuthResponse>(`${API_BASE_URL}/auth/login`, { email, password })
      .pipe(tap((res) => this.setSession(res)));
  }

  register(req: RegisterRequest) {
    return this.http
      .post<RegisterResponse>(`${API_BASE_URL}/auth/register`, req)
      .pipe(tap((res) => !res.confirmationRequired && this.setSession(res)));
  }

  /** The four calls below show their result on the page, so no snackbar. */
  confirmEmail(token: string) {
    return this.post('confirm-email', { token });
  }
  resendConfirmation(email: string) {
    return this.post('resend-confirmation', { email });
  }
  forgotPassword(email: string) {
    return this.post('forgot-password', { email });
  }
  resetPassword(token: string, password: string) {
    return this.post('reset-password', { token, password });
  }
  private post(path: string, body: object) {
    return this.http.post<void>(`${API_BASE_URL}/auth/${path}`, body, { headers: { 'X-Silent': '1' } });
  }

  /** Ends all other sessions; this one continues with the new token. */
  changePassword(currentPassword: string, newPassword: string) {
    return this.http
      .put<AuthResponse>(`${API_BASE_URL}/me/password`, { currentPassword, newPassword }, { headers: { 'X-Silent': '1' } })
      .pipe(tap((res) => this.setSession(res)));
  }

  logout(redirect = true): void {
    this._token.set(null);
    this._user.set(null);
    localStorage.removeItem(TOKEN_KEY);
    localStorage.removeItem(USER_KEY);
    if (redirect) this.router.navigateByUrl('/');
  }

  /** The server rejected this tab's token. Another tab may have stored a newer one, which must survive. */
  sessionExpired(): void {
    if (localStorage.getItem(TOKEN_KEY) === this._token()) return this.logout();
    this._token.set(null);
    this._user.set(null);
    this.router.navigateByUrl('/');
  }

  /** Reload the user from GET /me (called at startup and after profile edits). */
  refresh() {
    return this.http.get<UserDto>(`${API_BASE_URL}/me`).pipe(tap((u) => this.setUser(u)));
  }

  /** Called at app startup. A 401 is handled by the error interceptor (logout). */
  init(): void {
    if (this._token()) this.refresh().subscribe({ error: () => undefined });
  }

  setUser(u: UserDto): void {
    this._user.set(u);
    localStorage.setItem(USER_KEY, JSON.stringify(u));
  }

  private setSession(res: AuthResponse): void {
    this._token.set(res.token);
    localStorage.setItem(TOKEN_KEY, res.token);
    this.setUser(res.user);
  }

  private readUser(): UserDto | null {
    try {
      const raw = localStorage.getItem(USER_KEY);
      return raw ? (JSON.parse(raw) as UserDto) : null;
    } catch {
      return null;
    }
  }
}
