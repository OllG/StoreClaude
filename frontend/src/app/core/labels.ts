import { OrderStatus, PaymentMethod, Role, ShipmentMethod } from './models';

export const ORDER_STATUS_LABELS: Record<OrderStatus, string> = {
  AWAITING_PAYMENT: 'Awaiting payment',
  IN_REALIZATION: 'In realization',
  AWAITING_COURIER: 'Awaiting courier',
  SHIPPED: 'Shipped',
  DELIVERED: 'Delivered',
  CANCELLED_AWAITING_REFUND: 'Cancelled – awaiting refund',
  RETURN_CREATED: 'Return created',
  RETURN_IN_TRANSIT: 'Return shipped',
  RETURN_RECEIVED: 'Return received',
  REFUNDED: 'Refund sent',
  CANCELLED: 'Cancelled',
};

export const SHIPMENT_METHOD_LABELS: Record<ShipmentMethod, string> = {
  COURIER: 'Courier',
  PARCEL_LOCKER: 'Parcel locker',
  STORE_PICKUP: 'Store pickup',
};

export const PAYMENT_METHOD_LABELS: Record<PaymentMethod, string> = {
  FAST: 'Fast payment',
  BANK_TRANSFER: 'Bank transfer',
};

export const ROLE_LABELS: Record<Role, string> = {
  CUSTOMER: 'Customer',
  EMPLOYEE: 'Employee',
  MANAGER: 'Manager',
  ADMIN: 'Admin',
};

export const statusLabel = (s: OrderStatus): string => ORDER_STATUS_LABELS[s] ?? s;
export const shipmentLabel = (m: ShipmentMethod): string => SHIPMENT_METHOD_LABELS[m] ?? m;

/** Chip colour class: done | active | warn | bad */
export function statusTone(s: OrderStatus): 'done' | 'active' | 'warn' | 'bad' {
  switch (s) {
    case 'DELIVERED':
    case 'REFUNDED':
      return 'done';
    case 'CANCELLED':
      return 'bad';
    case 'CANCELLED_AWAITING_REFUND':
    case 'RETURN_CREATED':
    case 'RETURN_IN_TRANSIT':
    case 'RETURN_RECEIVED':
      return 'warn';
    default:
      return 'active';
  }
}

/** Buyers can cancel until the order is shipped. */
export const canBuyerCancel = (o: { status: OrderStatus; trackingNumber: string | null }) =>
  !o.trackingNumber && (o.status === 'AWAITING_PAYMENT' || o.status === 'IN_REALIZATION' || o.status === 'AWAITING_COURIER');

export const canBuyerReturn = (o: { returnUntil: string | null }) => !!o.returnUntil && Date.parse(o.returnUntil) > Date.now();

export const RETURN_QUESTION = 'Return this order? You will get a return tracking number; we refund you when the parcel arrives.';

export const cancelQuestion = (s: OrderStatus) =>
  s === 'AWAITING_PAYMENT' ? 'Cancel this order?' : 'Cancel this order? The store will send your money back.';
