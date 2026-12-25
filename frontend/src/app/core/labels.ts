import { OrderStatus, PaymentMethod, Role, ShipmentMethod } from './models';

export const ORDER_STATUS_LABELS: Record<OrderStatus, string> = {
  AWAITING_PAYMENT: 'Awaiting payment',
  IN_REALIZATION: 'In realization',
  AWAITING_COURIER: 'Awaiting courier',
  SHIPPED: 'Shipped',
  DELIVERED: 'Delivered',
  CANCELLED_AWAITING_REFUND: 'Cancelled – awaiting refund',
  RETURN_IN_TRANSIT: 'Return in transit',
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
      return 'done';
    case 'CANCELLED':
      return 'bad';
    case 'CANCELLED_AWAITING_REFUND':
    case 'RETURN_IN_TRANSIT':
      return 'warn';
    default:
      return 'active';
  }
}
