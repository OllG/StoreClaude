export type Role = 'CUSTOMER' | 'EMPLOYEE' | 'MANAGER' | 'ADMIN';
export type ProductStatus = 'ACTIVE' | 'PHASING_OUT' | 'INACTIVE';
export type StockState = 'IN_STOCK' | 'LOW' | 'OUT';
export type ShipmentMethod = 'COURIER' | 'PARCEL_LOCKER' | 'STORE_PICKUP';
export type OrderStatus =
  | 'AWAITING_PAYMENT'
  | 'IN_REALIZATION'
  | 'AWAITING_COURIER'
  | 'SHIPPED'
  | 'DELIVERED'
  | 'CANCELLED_AWAITING_REFUND'
  | 'RETURN_CREATED'
  | 'RETURN_IN_TRANSIT'
  | 'RETURN_RECEIVED'
  | 'REFUNDED'
  | 'CANCELLED';
/** No gateway: staff confirm every payment by hand. */
export type PaymentMethod = 'FAST' | 'BANK_TRANSFER';
export type OrderGroup = 'ACTIVE' | 'CANCELLING' | 'FINISHED';
export type DiscountType = 'PERCENT' | 'PRICE';
export type Granularity = 'DAY' | 'WEEK' | 'MONTH';

export interface ApiError {
  status: number;
  code: string;
  message: string;
  fieldErrors?: Record<string, string>;
}

export interface Page<T> {
  content: T[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
}

export interface UserDto {
  id: number;
  email: string;
  firstName: string;
  lastName: string;
  phone: string;
  role: Role;
  active: boolean;
  preferredShipmentMethod: ShipmentMethod | null;
  lastParcelLockerCode: string | null;
  createdAt: string;
  mustChangePassword: boolean;
}
export interface AuthResponse {
  token: string;
  user: UserDto;
}
/** token and user are null while the email still has to be confirmed. */
export type RegisterResponse =
  | (AuthResponse & { confirmationRequired: false })
  | { token: null; user: null; confirmationRequired: true };
export interface AddressInput {
  street: string;
  city: string;
  postalCode: string;
  country: string;
}
export interface AddressDto extends AddressInput {
  id: number;
  label: string;
  isDefault: boolean;
}
export type AddressRequest = Omit<AddressDto, 'id'>;
export interface ContactDto {
  firstName: string;
  lastName: string;
  email: string;
  phone: string;
}
export interface DiscountInfo {
  id: number;
  type: DiscountType;
  value: number;
  endsAt: string;
}
export interface ProductDto {
  id: number;
  name: string;
  description: string;
  imageUrl: string | null;
  categories: string[];
  regularPrice: number;
  price: number;
  discount: DiscountInfo | null;
  stock: number;
  lowStockThreshold: number;
  stockState: StockState;
  status: ProductStatus;
}
/** One row of the cart stored for an account. */
export interface CartLine {
  product: ProductDto;
  quantity: number;
}
export interface CategoryDto {
  id: number;
  name: string;
  productCount: number;
}
export interface AdminProductDto extends ProductDto {
  costPrice: number;
  soldCount: number;
  createdAt: string;
}
export interface ProductRequest {
  name: string;
  description: string;
  imageUrl?: string | null;
  categories: string[];
  regularPrice: number;
  costPrice: number;
  stock?: number;
  lowStockThreshold?: number;
}
export interface DiscountDto {
  id: number;
  productId: number;
  productName: string;
  type: DiscountType;
  value: number;
  startsAt: string;
  endsAt: string;
  createdBy: string;
  active: boolean;
}
export interface DiscountRequest {
  productId: number;
  type: DiscountType;
  value: number;
  startsAt: string;
  endsAt: string;
}
export interface OrderItemDto {
  id: number;
  productId: number;
  productName: string;
  quantity: number;
  unitPrice: number;
  lineTotal: number;
  returnedQuantity: number;
  restockedQuantity: number;
}
export interface HistoryDto {
  status: OrderStatus;
  changedAt: string;
  changedBy: string | null;
  note: string | null;
}
export interface OrderDto {
  id: number;
  orderNumber: string;
  status: OrderStatus;
  group: OrderGroup;
  createdAt: string;
  userId: number | null;
  contact: ContactDto;
  shippingAddress: AddressInput | null;
  shipmentMethod: ShipmentMethod;
  parcelLockerCode: string | null;
  carrier: string | null;
  trackingNumber: string | null;
  items: OrderItemDto[];
  totalAmount: number;
  paymentMethod: PaymentMethod;
  paymentDueAt: string | null;
  paidAt: string | null;
  cancellationReason: string | null;
  cancelledAt: string | null;
  returnTrackingNumber: string | null;
  /** Set only for delivered orders. */
  returnUntil: string | null;
  returnReceivedAt: string | null;
  refundAmount: number | null;
  refundReference: string | null;
  refundedAt: string | null;
  history: HistoryDto[];
}
/** Public tracking: an order without personal data. */
export type TrackingDto = Omit<
  OrderDto,
  'id' | 'userId' | 'contact' | 'shippingAddress' | 'parcelLockerCode' | 'refundReference'
>;
export interface OrderSummaryDto {
  id: number;
  orderNumber: string;
  status: OrderStatus;
  group: OrderGroup;
  createdAt: string;
  customerName: string;
  email: string;
  guest: boolean;
  totalAmount: number;
  itemCount: number;
}
export interface UserDetailDto {
  user: UserDto;
  addresses: AddressDto[];
  orders: OrderSummaryDto[];
}
export interface StatsBucket {
  period: string;
  orders: number;
  revenue: number;
  income: number;
}
export interface StatsDto {
  granularity: Granularity;
  from: string;
  to: string;
  buckets: StatsBucket[];
  totals: { orders: number; revenue: number; income: number };
}
export interface HomeDto {
  discounted: ProductDto[];
  popular: ProductDto[];
}
export interface CreateOrderRequest {
  items: { productId: number; quantity: number }[];
  contact: ContactDto;
  shipmentMethod: ShipmentMethod;
  parcelLockerCode?: string | null;
  address?: AddressInput | null;
}

/** Limits on unpaid orders, editable by an admin. */
export interface OrderLimits {
  maxUnpaidPerEmail: number;
  maxUnpaidPerUser: number;
  maxUnpaidPerIp: number;
  maxReservedPiecesPerIp: number;
  maxReservedPiecesPerUser: number;
  maxEmailsPerIp: number;
}
