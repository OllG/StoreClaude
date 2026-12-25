import { OrderStatus } from '../core/models';
import { orderActions } from './order-actions';

const o = (status: OrderStatus, trackingNumber: string | null = null, returnTrackingNumber: string | null = null) =>
  orderActions({ status, trackingNumber, returnTrackingNumber });

describe('orderActions', () => {
  it('AWAITING_PAYMENT: mark paid, cancel immediately', () => {
    const a = o('AWAITING_PAYMENT');
    expect(a.markPaid).toBe(true);
    expect(a.cancel).toBe(true);
    expect(a.cancelPath).toBe('IMMEDIATE');
    expect(a.editContact).toBe(true);
    expect(a.markShipped).toBe(false);
  });
  it('IN_REALIZATION: move to awaiting courier, cancel with refund', () => {
    const a = o('IN_REALIZATION');
    expect(a.toAwaitingCourier).toBe(true);
    expect(a.cancelPath).toBe('REFUND');
    expect(a.markPaid).toBe(false);
  });
  it('AWAITING_COURIER: shipped only with tracking number', () => {
    expect(o('AWAITING_COURIER').shipmentForm).toBe(true);
    expect(o('AWAITING_COURIER').markShipped).toBe(true);
    expect(o('AWAITING_COURIER').markShippedEnabled).toBe(false);
    expect(o('AWAITING_COURIER', 'TRK1').markShippedEnabled).toBe(true);
    expect(o('AWAITING_COURIER').cancelPath).toBe('REFUND');
  });
  it('SHIPPED: deliver or cancel via return, no contact edit', () => {
    const a = o('SHIPPED', 'T');
    expect(a.markDelivered).toBe(true);
    expect(a.cancelPath).toBe('RETURN');
    expect(a.editContact).toBe(false);
    expect(a.shipmentForm).toBe(false);
  });
  it('RETURN_IN_TRANSIT: return form and receive, warns without return tracking', () => {
    const a = o('RETURN_IN_TRANSIT');
    expect(a.returnTrackingForm).toBe(true);
    expect(a.receive).toBe(true);
    expect(a.receiveWarning).toBe(true);
    expect(a.cancel).toBe(false);
    expect(o('RETURN_IN_TRANSIT', 'T', 'R1').receiveWarning).toBe(false);
  });
  it('RETURN_CREATED: mark the return shipped, not received yet', () => {
    const a = o('RETURN_CREATED', 'T', 'R1');
    expect(a.markReturnShipped).toBe(true);
    expect(a.receive).toBe(false);
    expect(a.refund).toBe(false);
  });
  it.each(['CANCELLED_AWAITING_REFUND', 'RETURN_RECEIVED'] as OrderStatus[])('%s: refund only', (s) => {
    const a = o(s);
    expect(a.refund).toBe(true);
    expect(a.cancel).toBe(false);
    expect(a.receive).toBe(false);
  });
  it.each(['DELIVERED', 'CANCELLED', 'REFUNDED'] as OrderStatus[])('%s: no actions', (s) => {
    expect(Object.values(o(s)).some((v) => v === true)).toBe(false);
    expect(o(s).cancelPath).toBeNull();
  });
});
