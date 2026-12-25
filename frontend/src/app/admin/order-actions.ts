import { OrderDto, OrderStatus } from '../core/models';

export type CancelPath = 'IMMEDIATE' | 'REFUND' | 'RETURN';

export interface OrderActions {
  markPaid: boolean;
  toAwaitingCourier: boolean;
  shipmentForm: boolean;
  markShipped: boolean;
  /** "Mark shipped" needs a saved tracking number. */
  markShippedEnabled: boolean;
  markDelivered: boolean;
  cancel: boolean;
  cancelPath: CancelPath | null;
  /** The buyer's return parcel is on its way. */
  markReturnShipped: boolean;
  returnTrackingForm: boolean;
  receive: boolean;
  /** The contract allows receiving without a return tracking number; the UI warns instead of blocking. */
  receiveWarning: boolean;
  refund: boolean;
  editContact: boolean;
}

const NONE: OrderActions = {
  markPaid: false,
  toAwaitingCourier: false,
  shipmentForm: false,
  markShipped: false,
  markShippedEnabled: false,
  markDelivered: false,
  cancel: false,
  cancelPath: null,
  markReturnShipped: false,
  returnTrackingForm: false,
  receive: false,
  receiveWarning: false,
  refund: false,
  editContact: false,
};

/** Which buttons the order detail shows for a status (rules 5, 5a, 6). */
export function orderActions(o: Pick<OrderDto, 'status' | 'trackingNumber' | 'returnTrackingNumber'>): OrderActions {
  const s: OrderStatus = o.status;
  switch (s) {
    case 'AWAITING_PAYMENT':
      return { ...NONE, markPaid: true, cancel: true, cancelPath: 'IMMEDIATE', editContact: true };
    case 'IN_REALIZATION':
      return { ...NONE, toAwaitingCourier: true, cancel: true, cancelPath: 'REFUND', editContact: true };
    case 'AWAITING_COURIER':
      return {
        ...NONE,
        shipmentForm: true,
        markShipped: true,
        markShippedEnabled: !!o.trackingNumber,
        cancel: true,
        cancelPath: 'REFUND',
        editContact: true,
      };
    case 'SHIPPED':
      return { ...NONE, markDelivered: true, cancel: true, cancelPath: 'RETURN' };
    case 'RETURN_CREATED':
      return { ...NONE, markReturnShipped: true, returnTrackingForm: true };
    case 'RETURN_IN_TRANSIT':
      return { ...NONE, returnTrackingForm: true, receive: true, receiveWarning: !o.returnTrackingNumber };
    case 'RETURN_RECEIVED':
    case 'CANCELLED_AWAITING_REFUND':
      return { ...NONE, refund: true };
    default:
      return NONE;
  }
}

export const CANCEL_PATH_TEXT: Record<CancelPath, string> = {
  IMMEDIATE: 'The order is not paid yet, so it will be cancelled right away and the stock returned.',
  REFUND:
    'The order is paid but not shipped. The stock is returned now and the order waits for a refund ("Cancelled – awaiting refund").',
  RETURN:
    'The order is already shipped. It moves to "Return shipped"; the stock is returned only after the parcel is received and inspected, then a refund follows.',
};
