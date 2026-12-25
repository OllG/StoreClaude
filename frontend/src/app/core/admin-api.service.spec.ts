import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { AdminApi } from './admin-api.service';

describe('AdminApi', () => {
  let api: AdminApi;
  let http: HttpTestingController;
  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    api = TestBed.inject(AdminApi);
    http = TestBed.inject(HttpTestingController);
  });
  afterEach(() => http.verify());

  it('lists orders with group, status and paging params', () => {
    api.orders({ group: 'ACTIVE', status: '', q: 'ST-1', page: 1, size: 10 }).subscribe();
    const r = http.expectOne((x) => x.url === '/api/admin/orders');
    expect(r.request.method).toBe('GET');
    expect(r.request.params.get('group')).toBe('ACTIVE');
    expect(r.request.params.get('q')).toBe('ST-1');
    expect(r.request.params.has('status')).toBe(false);
    r.flush({});
  });
  it('PATCHes status', () => {
    api.setStatus(5, 'SHIPPED').subscribe();
    const r = http.expectOne('/api/admin/orders/5/status');
    expect(r.request.method).toBe('PATCH');
    expect(r.request.body.status).toBe('SHIPPED');
    r.flush({});
  });
  it('POSTs cancel and refund', () => {
    api.cancel(5, 'why').subscribe();
    expect(http.expectOne('/api/admin/orders/5/cancel').request.body).toEqual({ reason: 'why' });
    api.refund(5, 'REF', 10).subscribe();
    const r = http.expectOne('/api/admin/orders/5/refund');
    expect(r.request.method).toBe('POST');
    expect(r.request.body).toEqual({ amount: 10, reference: 'REF' });
  });
  it('marks inline-error calls as silent', () => {
    api.createDiscount({ productId: 1, type: 'PERCENT', value: 10, startsAt: 'a', endsAt: 'b' }).subscribe();
    const r = http.expectOne('/api/admin/discounts');
    expect(r.request.method).toBe('POST');
    expect(r.request.headers.has('X-Silent')).toBe(true);
  });
  it('DELETEs a discount and PATCHes the user role', () => {
    api.deleteDiscount(3).subscribe();
    expect(http.expectOne('/api/admin/discounts/3').request.method).toBe('DELETE');
    api.setRole(2, 'MANAGER').subscribe();
    const r = http.expectOne('/api/admin/users/2/role');
    expect(r.request.method).toBe('PATCH');
    expect(r.request.body).toEqual({ role: 'MANAGER' });
  });
});
