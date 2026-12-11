# Recon: LEGEND CLUB (Android → web)

Scope: Paridad funcional y visual entre la aplicación Android Kotlin y el panel web existente.
For: Clientes y peluqueros de LEGEND CLUB que usan navegador en vez de Android.
Date: 2026-12-10

## Sources

| # | source | URL | notes |
| --- | --- | --- | --- |
| 1 | Android Kotlin client and barber screens | local repository | Authoritative behavior, navigation, Supabase operations, and UI states. |
| 2 | Existing Next.js client and barber panels | local repository | Web implementation and existing shared Supabase backend. |
| 3 | Supabase data model and migrations | local repository | Tables, RPCs, publication, and notification behavior. |

## Core loop

The client books a service with any active barber and a free time; the barber handles the appointment, may recommend a product, and sends the visit to checkout, where service and product commissions become visible in the barber's balance.

## Screens

| ID | screen | route / how to reach | purpose | key components | states seen |
| --- | --- | --- | --- | --- | --- |
| S01 | Sign in / account setup | `/login` | Sign in or register with email or Google | auth card, fields, OAuth, recovery | signed out, busy, error, reset, sign-up |
| S02 | Client home | `/mi-cuenta` | Business status, next visit, work gallery | brand, status pill, appointment card, gallery | empty, loaded, loading, error |
| S03 | Booking: services | `/reservar` step 1 | Select services and see combined duration/price | service cards, summary, continue | empty, selected, limit, loading |
| S04 | Booking: barber | `/reservar` step 2 | Select any active barber | barber cards, profile photo, continue | none, selected, loading |
| S05 | Booking: date and time | `/reservar` step 3 | Choose business date and only free time slots | date strip, hours, time buttons | loading, available, occupied, none, error |
| S06 | Booking confirmation | `/reservar` step 4 | Confirm client contact and appointment | summary, phone, confirm | invalid, busy, success, error |
| S07 | Client profile | `/mi-cuenta/perfil` | View account, appearance, history, avisos and sign out | account details, settings, links | incomplete, loaded, error |
| S08 | Edit client profile | `/mi-cuenta/editar-perfil` | Change profile details | form, image/phone controls | loaded, validation, busy, error |
| S09 | Client points | `/mi-cuenta/puntos` | View balances, transactions, referral | balances, history, redemption | empty, loaded, unavailable |
| S10 | Client products | `/mi-cuenta/productos` | Browse and reserve available products | catalog, image viewer, reservations | empty, available, reserved, error |
| S11 | Client gallery | `/mi-cuenta/galeria` | Browse published work | image cards, viewer | empty, loaded |
| S12 | Client history | `/mi-cuenta/historial` | Review visits and sales | collapsible grouped history | empty, loaded |
| S13 | Notifications | `/mi-cuenta/notificaciones`, `/barbero/notificaciones` | Read, select, and delete notices | inbox, long-press selection, bulk actions | empty, unread, read, selected, error |
| S14 | Notification settings | client/barber settings route | Set notice categories and browser delivery | toggles, push subscription | unsupported, permission denied, enabled |
| S15 | Support chat | panel header | Send and receive live support messages | conversation list, messages, composer | empty, loading, connected, offline, typing |
| S16 | Barber home / agenda | `/barbero` | Review today's and upcoming visits | appointment list, status actions | empty, loaded, error |
| S17 | Barber appointment flow | agenda card | Start, finish, recommend product, send to checkout | status actions, product picker, note | confirmed, in progress, busy, error |
| S18 | Barber profile | `/barbero/perfil` | View saved account and public profile data | account card, edit action, theme, notices, logout | incomplete, loaded, error |
| S19 | Barber work catalog | `/barbero/trabajos` | Show only the barber's uploaded work | image cards, add-work form | empty, loaded, uploading, error |
| S20 | Barber balance | `/barbero/balance` | Show lifetime service/sales commissions and recent movements | two totals, today's summary, payouts table dialog, discounts disclosure | empty, loaded, realtime update |

## Flows

```
F01 Client books
    S01 -> S02 -> S03 -> S04 -> S05 -> S06 -> S02
    happy path clicks: 6
    edge: no specialists assigned, occupied slot, stale availability, missing phone, duplicate submit

F02 Barber serves appointment
    S16 -> S17 -> cashier queue -> S20
    happy path clicks: 3
    edge: appointment changes while open, no product recommendation, product stock changed, duplicate finish

F03 Account notices and support
    S13 -> S14 / S15
    happy path clicks: varies
    edge: reconnect, permission denied, selection and bulk deletion, duplicate live event
```

## Components

| component | variants | states | used on |
| --- | --- | --- | --- |
| Account header | expanded, compact-on-scroll | pinned, hidden chrome, theme-aware | client and barber panels |
| Bottom navigation | client, barber | active, pending transition | client and barber panels |
| Surface card | summary, list, image catalog | cascade entrance, empty, loaded | all panels |
| Action button | primary, secondary, danger | default, focus, disabled, loading | booking, agenda, profile |
| Dialog / sheet | glass | open, closed, scrollable | booking, recommendations, payouts |
| Notice item | unread, read, selected | selection, busy, delete | notifications |

## Inferred data model

```
Appointment  client, barber, service snapshots, starts/ends, status, checkout data
             evidence: client booking and barber agenda screens
             confidence: high
Notification user, title, body, type, read_at, created_at
             evidence: native and web inboxes
             confidence: high
Barber earning  barber, kind, amount, status, created_at, sale item
                evidence: native barber balance and cashier settlement flow
                confidence: high
Gallery post  barber, title, description, image_path(s), source, status
              evidence: native barber work catalog and Supabase schema
              confidence: high
```

Relationships: client 1-n appointments/notifications; barber 1-n appointments/earnings/gallery posts; appointment 1-n checkout items.

## Feature matrix

See `features.csv` for the implementation status. The core client and barber flows now use the same Supabase operations as the Kotlin app; browser background push remains partial because this repository has subscription storage but no sender.

## Out of scope

- Administrator-only management screens.
- Cashier's independent sales and settlement workspace; the barber hand-off to checkout remains part of the barber flow.
- Android-only native permissions and system UI. The web uses browser APIs for equivalent capabilities.

## Size

Screens 20, flows 3, entities 4. Hard parts: booking concurrency, Supabase Realtime, browser notifications, role-aware routing, and responsive parity. Size: XL.
