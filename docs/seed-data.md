# Seed data (dev profile)

Created by `com.store.seed.DataSeeder` when the app starts with the `dev` profile and the `users` table is empty. Orders go through the real services with the clock set back in time, so dates, payment times and status history are spread over the last ~60 days. The database stores only BCrypt hashes; the plaintext passwords below are for testing.

## Accounts

| Login | Role | Password |
|---|---|---|
| owner@store.local | ADMIN | (owner123) |
| manager@store.local | MANAGER | (manager123) |
| anna.employee@store.local | EMPLOYEE | (anna123) |
| piotr.employee@store.local | EMPLOYEE | (piotr123) |
| jan.kowalski@example.com | CUSTOMER (customer 1, parcel locker KRA01M, 1 address) | (jan123) |
| katarzyna.wisniewska@example.com | CUSTOMER (customer 2, courier, 2 addresses: Home default, Work) | (katarzyna123) |
| michal.zielinski@example.com | CUSTOMER (customer 3, courier, 1 address) | (michal123) |

## Orders

Seeded orders have fixed numbers, `000001` to `000017`, oldest first; all other orders get random ones. All seeded orders use BANK_TRANSFER, so #17 (unpaid) is cancelled automatically 72 hours after its order time, about 2 to 3 days after seeding. The year part is the year of the order date, so it can differ from 2026 when the seed runs on another date. The tracking number of every shipped or delivered order is `6200000000NNPL`, where NN is the sequence number. Guest orders (no account) use a different email each. The "extra" guest orders only add data for the charts.

| # | Order number | Customer / guest email | Status | Tracking number | Shipment | Days ago |
|---|---|---|---|---|---|---|
| 1 | ST-2026-000001 | marek.kaminski@example.pl (guest, extra) | DELIVERED | 620000000001PL | COURIER | 58 |
| 2 | ST-2026-000002 | agnieszka.krol@example.pl (guest, extra) | DELIVERED | 620000000002PL | COURIER | 52 |
| 3 | ST-2026-000003 | jan.kowalski@example.com | DELIVERED | 620000000003PL | PARCEL_LOCKER KRA05M | 50 |
| 4 | ST-2026-000004 | bartosz.mazur@example.pl (guest, extra) | DELIVERED | 620000000004PL | COURIER | 47 |
| 5 | ST-2026-000005 | katarzyna.wisniewska@example.com | DELIVERED | 620000000005PL | COURIER (Home) | 44 |
| 6 | ST-2026-000006 | zofia.wrobel@example.pl (guest, extra) | DELIVERED | 620000000006PL | COURIER | 41 |
| 7 | ST-2026-000007 | tomasz.lewandowski@example.pl (guest) | DELIVERED | 620000000007PL | COURIER | 38 |
| 8 | ST-2026-000008 | lukasz.pawlak@example.pl (guest, extra) | DELIVERED | 620000000008PL | COURIER | 34 |
| 9 | ST-2026-000009 | jan.kowalski@example.com | DELIVERED | 620000000009PL | PARCEL_LOCKER KRA01M | 28 |
| 10 | ST-2026-000010 | magdalena.sikora@example.pl (guest, extra) | DELIVERED | 620000000010PL | COURIER | 27 |
| 11 | ST-2026-000011 | robert.baran@example.pl (guest, extra) | DELIVERED | 620000000011PL | COURIER | 21 |
| 12 | ST-2026-000012 | joanna.duda@example.pl (guest, extra) | DELIVERED | 620000000012PL | COURIER | 15 |
| 13 | ST-2026-000013 | katarzyna.wisniewska@example.com | DELIVERED | 620000000013PL | COURIER (Work) | 11 |
| 14 | ST-2026-000014 | ewa.dabrowska@example.pl (guest) | SHIPPED | 620000000014PL | COURIER | 4 |
| 15 | ST-2026-000015 | jan.kowalski@example.com | SHIPPED | 620000000015PL | PARCEL_LOCKER KRA01M | 3 |
| 16 | ST-2026-000016 | michal.zielinski@example.com | IN_REALIZATION | none | COURIER | 2 |
| 17 | ST-2026-000017 | pawel.wojcik@example.pl (guest) | AWAITING_PAYMENT | none | COURIER | 1 |

Required orders: customer 1 has 2 DELIVERED + 1 SHIPPED (#3, #9, #15), customer 2 has 2 DELIVERED (#5, #13), customer 3 has 1 IN_REALIZATION (#16), and the guests are 1 DELIVERED (#7), 1 SHIPPED (#14), 1 AWAITING_PAYMENT (#17). The other 8 are extra DELIVERED guest orders.
Delivered customer orders were confirmed by the customer; delivered guest orders by an employee. Payment and status changes alternate between Anna and Piotr.
Order #17 (unpaid) and #16 (in realization) have not shipped, so they hold stock but are not finished.

## Products (16)

Categories: Kitchen, Home, Office, Outdoor. Prices are in PLN, images are `https://picsum.photos/seed/<slug>/600/400`.

| Case | Product |
|---|---|
| Low stock (3, threshold 5) | Camping Headlamp |
| Out of stock (0) | Folding Camp Stool |
| PHASING_OUT (stock 4) | Glass Pitcher 1.5 L |
| INACTIVE (hidden from the shop) | Vintage Desk Clock |
| Active discount | Cast Iron Skillet 26 cm (20%), Ergonomic Desk Lamp (89.00 PLN), Insulated Bottle 750 ml (15%); active from 2 days ago for 21 days |
| Other | Ceramic Coffee Mug, Chef's Knife 20 cm, Linen Tea Towel Set, Wool Blanket Karpaty, Scented Soy Candle, Oak Wall Shelf, A5 Dotted Notebook, Standing Desk Mat, Trekking Backpack 35L |
