import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, TestRequest, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { MatSelect } from '@angular/material/select';
import { By } from '@angular/platform-browser';
import { provideRouter } from '@angular/router';
import { ProductList } from './product-list';

describe('ProductList', () => {
  async function setup() {
    TestBed.configureTestingModule({ providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()] });
    const fixture = TestBed.createComponent(ProductList);
    const ctrl = TestBed.inject(HttpTestingController);
    const products = (): TestRequest[] => ctrl.match((r) => r.url === '/api/products');
    await fixture.whenStable();
    ctrl.expectOne('/api/products/categories').flush(['Lamps']);
    await fixture.whenStable();
    expect(products()).toHaveLength(1);
    const input: HTMLInputElement = fixture.nativeElement.querySelector('[data-testid="product-search"]');
    return { fixture, products, input };
  }

  it('keeps the typed search and does not reload while typing', async () => {
    const { fixture, products, input } = await setup();
    input.value = 'lam';
    input.dispatchEvent(new Event('input'));
    await fixture.whenStable();
    expect(input.value).toBe('lam');
    expect(products()).toHaveLength(0);
  });

  it('reloads exactly once on category and on sort change, keeping the search', async () => {
    const { fixture, products, input } = await setup();
    input.value = 'lam';
    input.dispatchEvent(new Event('input'));
    const sort = fixture.debugElement.query(By.directive(MatSelect));

    fixture.nativeElement.querySelector('[data-testid="category-option-Lamps"]').click();
    await fixture.whenStable();
    let requests = products();
    expect(requests).toHaveLength(1);
    expect(requests[0].request.params.get('category')).toBe('Lamps');
    expect(requests[0].request.params.get('q')).toBe('lam');

    sort.triggerEventHandler('selectionChange', { value: 'newest' });
    await fixture.whenStable();
    requests = products();
    expect(requests).toHaveLength(1);
    expect(requests[0].request.params.get('sort')).toBe('newest');
  });

  it('reloads once when q changes', async () => {
    const { fixture, products, input } = await setup();
    fixture.componentRef.setInput('q', 'desk');
    await fixture.whenStable();
    const requests = products();
    expect(requests).toHaveLength(1);
    expect(requests[0].request.params.get('q')).toBe('desk');
    expect(input.value).toBe('desk');
  });
});
