import { TestBed } from '@angular/core/testing';
import { MAT_DIALOG_DATA } from '@angular/material/dialog';
import { ReceiveDialog } from './order-dialogs';

describe('ReceiveDialog', () => {
  it('rejects a blank restock quantity but accepts 0', async () => {
    const order = { items: [{ id: 7, productName: 'Lamp', quantity: 2 }] };
    TestBed.configureTestingModule({ providers: [{ provide: MAT_DIALOG_DATA, useValue: { order, warning: false } }] });
    const fixture = TestBed.createComponent(ReceiveDialog);
    await fixture.whenStable();
    const input: HTMLInputElement = fixture.nativeElement.querySelector('[data-testid="receive-qty-7"]');
    const confirm: HTMLButtonElement = fixture.nativeElement.querySelector('[data-testid="receive-confirm"]');
    const type = async (value: string) => {
      input.value = value;
      input.dispatchEvent(new Event('input'));
      await fixture.whenStable();
    };

    expect(confirm.disabled).toBe(false);
    await type('');
    expect(confirm.disabled).toBe(true);
    await type('0');
    expect(confirm.disabled).toBe(false);
    await type('3');
    expect(confirm.disabled).toBe(true);
  });
});
