package com.store.order;

/** How the customer says they will pay. There is no gateway: an employee confirms every payment by hand. */
/* New orders are always FAST. BANK_TRANSFER is kept for orders placed while it was offered. */
public enum PaymentMethod { FAST, BANK_TRANSFER }
