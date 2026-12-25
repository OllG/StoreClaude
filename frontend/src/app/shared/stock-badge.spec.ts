import { TestBed } from '@angular/core/testing';
import { StockBadge } from './stock-badge';

function render(stock: number, state: 'IN_STOCK' | 'LOW' | 'OUT') {
  const f = TestBed.createComponent(StockBadge);
  f.componentRef.setInput('stock', stock);
  f.componentRef.setInput('stockState', state);
  f.detectChanges();
  return (f.nativeElement as HTMLElement).querySelector('[data-testid="stock-badge"]');
}

describe('StockBadge', () => {
  it('shows "Only N left" for low stock', () => expect(render(3, 'LOW')?.textContent?.trim()).toBe('Only 3 left'));
  it('shows "Out of stock"', () => expect(render(0, 'OUT')?.textContent?.trim()).toBe('Out of stock'));
  it('shows nothing when in stock', () => expect(render(50, 'IN_STOCK')).toBeNull());
});
