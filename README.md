[//]: # (# Fursat Restaurants)

[//]: # ()
[//]: # (Fursat Restaurants is an Android food-ordering application for customers, kitchen staff, and administrators. It provides a complete restaurant ordering journey: customers discover food, customize items, place orders, follow preparation and delivery progress, and share private feedback. Staff work from a shared kitchen queue, while administrators manage the restaurant catalogue and operational data.)

[//]: # ()
[//]: # (The project is intentionally structured as a clean MVP: it works with local sample data when Firebase is not configured, while keeping the data layer ready for Firebase Authentication, Cloud Firestore, and Firebase Storage.)

[//]: # ()
[//]: # (## Progress status)

[//]: # ()
[//]: # (### Completed so far)

[//]: # ()
[//]: # (The Android MVP is implemented and runnable. The following work is already in the codebase:)

[//]: # ()
[//]: # (| Area | Status | What was delivered |)

[//]: # (| --- | --- | --- |)

[//]: # (| Project setup | Done | Kotlin + XML app, Material theme, cream/orange design system, minSdk 24, view binding, Gradle dependencies |)

[//]: # (| Architecture | Done | MVVM layers, `FursatApp` container, repositories, models, local store, Firebase gate |)

[//]: # (| Navigation | Done | Single-activity `nav_graph`, role routing, customer bottom nav &#40;Home, Orders, Cart, Profile&#41; |)

[//]: # (| Authentication | Done | OTP-only sign-in for the current MVP; existing Email/Password code is preserved but hidden; staff/admin require a pre-authorized profile role |)

[//]: # (| Customer menu | Done | Splash, home categories, food cards, text search + category filter, food details, quantity, add-ons |)

[//]: # (| Cart & checkout | Done | Local cart, totals &#40;GST 5%, delivery fee&#41;, checkout, place order, confirmation |)

[//]: # (| Orders | Done | Order history, tracking stepper, status lifecycle, rating + private feedback, profile |)

[//]: # (| Staff panel | Done | Shared kitchen queue, order details, forward status updates |)

[//]: # (| Admin panel | Done | Dashboard, food add/edit/delete, categories, orders, customers, staff, payments view, feedback, publish sample menu |)

[//]: # (| Firebase wiring | Done in code | Auth, Firestore listeners/writes, Storage image upload path, security rules under `firebase/` |)

[//]: # (| Local sample mode | Done | Sample Indian menu, seeded demo orders, demo customer/staff/admin accounts |)

[//]: # (| Crash fixes | Done | Bottom-nav destination crash fixed; Navigation uses `NavOptions.Builder` |)

[//]: # (| Basic tests | Partial | Pricing unit tests pass; broader UI/Firebase tests are still open |)

[//]: # ()
[//]: # (### Still left / not finished)

[//]: # ()
[//]: # (| Item | Notes |)

[//]: # (| --- | --- |)

[//]: # (| Firebase SMS regions | India &#40;+91&#41; must be enabled in Authentication → Settings → SMS region policy before real SMS works |)

[//]: # (| Firebase test phones | Add fictional test numbers and codes in Authentication → Sign-in method → Phone to test OTP without SMS |)

[//]: # (| Staff/admin phone profiles | Pre-authorize STAFF and ADMIN in Firestore `users/{uid}` &#40;or matching phone&#41; before those numbers can open kitchen/admin screens |)

[//]: # (| Publish live menu | After Firebase is connected, admin should publish the sample menu &#40;or add real dishes&#41; |)

[//]: # (| Online payments | Still pay on delivery only |)

[//]: # (| Push notifications | Order-status alerts are not implemented |)

[//]: # (| Live delivery map tracking | Status stepper exists; courier/GPS tracking does not |)

[//]: # (| Offers / coupons / loyalty | Not implemented |)

[//]: # (| Multi-restaurant support | Single-restaurant MVP only |)

[//]: # (| Analytics dashboard | Not implemented |)

[//]: # (| Broader automated testing | Need more unit, UI, and Firebase integration tests |)

[//]: # (| Release packaging | Signed release build, Play Store assets, production config, and launch checklist remain |)

[//]: # ()
[//]: # (### Recommended next steps)

[//]: # ()
[//]: # (1. Finish Firebase console configuration for the target project.)

[//]: # (2. Verify customer OTP signup/login, then staff/admin OTP against pre-authorized Firestore roles.)

[//]: # (3. Publish menu data and place a full customer → staff → delivered → rating test order.)

[//]: # (4. Add automated tests for auth, cart, and order status transitions.)

[//]: # (5. Plan release work and post-MVP features &#40;payments, notifications, offers&#41;.)

[//]: # ()
[//]: # (## Project overview)

[//]: # ()
[//]: # (The application’s purpose is to make restaurant ordering simple for customers and operationally clear for the restaurant team.)

[//]: # ()
[//]: # (- **Customers** browse the menu, place and track orders, view order history, and rate completed orders.)

[//]: # (- **Staff/Kitchen** process orders in one shared queue and advance them through the preparation lifecycle.)

[//]: # (- **Administrators** manage food, categories, order data, people, payment records, and customer feedback.)

[//]: # ()
[//]: # (## Tech stack)

[//]: # ()
[//]: # (- **Language:** Kotlin)

[//]: # (- **UI:** Android XML layouts and Material Design Components)

[//]: # (- **Architecture:** MVVM &#40;Model–View–ViewModel&#41;)

[//]: # (- **Navigation:** Jetpack Navigation Component with a single-activity navigation graph)

[//]: # (- **State:** Jetpack ViewModel, LiveData/StateFlow where appropriate)

[//]: # (- **Authentication:** Firebase Authentication)

[//]: # (- **Database:** Cloud Firestore)

[//]: # (- **Images:** Firebase Storage)

[//]: # (- **Local MVP support:** SharedPreferences with JSON-backed sample data and cart persistence)

[//]: # (- **Image loading:** Coil)

[//]: # (- **Minimum SDK:** API 24 &#40;Android 7.0&#41;)

[//]: # ()
[//]: # (## User roles)

[//]: # ()
[//]: # (### Customer)

[//]: # ()
[//]: # (Customers sign in with a mobile number and OTP. After verification, an existing customer profile is loaded. A new number is asked for a name and is always stored as `CUSTOMER`. Customers cannot choose a staff or admin role.)

[//]: # ()
[//]: # (### Staff / Kitchen)

[//]: # ()
[//]: # (Kitchen access requires a pre-authorized phone number whose Firestore profile already has `role = STAFF`. OTP success alone is not enough. After verification, staff land on the shared kitchen queue, where they can view order details and move an order forward through its status lifecycle.)

[//]: # ()
[//]: # (### Admin)

[//]: # ()
[//]: # (Admin access requires a pre-authorized phone number whose Firestore profile already has `role = ADMIN`. OTP success alone is not enough. Administrators manage food, categories, orders, customers, staff, payment information, and private feedback.)

[//]: # ()
[//]: # (## Customer workflow)

[//]: # ()
[//]: # (```text)

[//]: # (Splash)

[//]: # (→ Mobile number + OTP)

[//]: # (→ Home/Menu)

[//]: # (→ Select Food)

[//]: # (→ Food Details)

[//]: # (→ Customize & Add to Cart)

[//]: # (→ Cart)

[//]: # (→ Checkout)

[//]: # (→ Place Order)

[//]: # (→ Order Confirmation)

[//]: # (→ Order Tracking)

[//]: # (→ Delivered)

[//]: # (→ Rating & Feedback)

[//]: # (```)

[//]: # ()
[//]: # (## Order status workflow)

[//]: # ()
[//]: # (```text)

[//]: # (Received)

[//]: # (→ Preparing)

[//]: # (→ Ready)

[//]: # (→ Out for Delivery)

[//]: # (→ Delivered)

[//]: # (```)

[//]: # ()
[//]: # (Customers can see the active state through a clear progress indicator. Staff advance orders one state at a time; administrators can correct an order status when operationally necessary.)

[//]: # ()
[//]: # (## Authentication)

[//]: # ()
[//]: # (Current MVP: **OTP is the only visible sign-in method.** Email/Password authentication remains in the codebase &#40;`AuthRepository.login`, `LoginViewModel.login`, login XML fields&#41; but is hidden from every user-facing screen so it can be turned on again later.)

[//]: # ()
[//]: # (```text)

[//]: # (CUSTOMER / STAFF / ADMIN)

[//]: # (Mobile number &#40;India +91&#41; + OTP)

[//]: # (        ↓)

[//]: # (Load Firestore users/{Firebase UID} &#40;or matching phone&#41;)

[//]: # (        ↓)

[//]: # (CUSTOMER  → Home)

[//]: # (STAFF     → Kitchen queue   &#40;pre-authorized role only&#41;)

[//]: # (ADMIN     → Admin dashboard &#40;pre-authorized role only&#41;)

[//]: # (```)

[//]: # ()
[//]: # (- OTP values are never written to Firestore, SharedPreferences, or application logs.)

[//]: # (- A successful OTP does not grant staff or admin access by itself. The app reads the role on the user document.)

[//]: # (- New verified numbers may only create a `CUSTOMER` profile after entering a name. Users never select a role.)

[//]: # (- Missing, invalid, or unrecognized roles are rejected.)

[//]: # (- `MainActivity` still enforces role-specific destinations. Logout clears the Firebase session.)

[//]: # (- Email/Password methods still exist for a future release. They are not shown in the current login UI.)

[//]: # ()
[//]: # (### Local demo OTP &#40;Firebase not configured&#41;)

[//]: # ()
[//]: # (When `app/google-services.json` is absent, the app stays in sample-data mode:)

[//]: # ()
[//]: # (- Generate OTP, then enter **`123456`**.)

[//]: # (- Demo phones: customer `9876543210`, kitchen `9876543211`, admin `9876543212`.)

[//]: # (- A new number plus `123456` creates a customer after the name step.)

[//]: # (- This demo code is checked only in local mode. It cannot bypass Firebase when the app is connected to a Firebase project.)

[//]: # ()
[//]: # (### Firebase Phone Authentication)

[//]: # ()
[//]: # (Real SMS is **not assumed to work** until the Firebase project allows the destination country.)

[//]: # ()
[//]: # (1. Enable the **Phone** provider: Authentication → Sign-in method → Phone.)

[//]: # (2. Enable India: Authentication → Settings → SMS region policy → include **India &#40;IN&#41;** / `+91`.)

[//]: # (3. Add this app’s SHA-1 and SHA-256 in Project settings → Your apps &#40;missing hashes cause `INVALID_CERT_HASH`&#41;.)

[//]: # (4. For development without SMS, open Authentication → Sign-in method → Phone → **Phone numbers for testing**. Add a number such as `+91 9000000000` and a 6-digit code of your choice. The app then verifies that test number through Firebase without sending an SMS.)

[//]: # (5. Create staff/admin by signing in once &#40;customer&#41;, then set `role` to `STAFF` or `ADMIN` on `users/{uid}`, or write a pre-authorized document with that phone before first login.)

[//]: # ()
[//]: # (Email/Password can stay enabled in the console for the preserved code path; it is unused in the current UI.)

[//]: # ()
[//]: # (## Customer features)

[//]: # ()
[//]: # (- Browse restaurant food and categories)

[//]: # (- Filter the visible menu by category)

[//]: # (- Search food by name on the home screen)

[//]: # (- Food cards with image, description, price, and rating)

[//]: # (- Food details with quantity controls and optional add-ons)

[//]: # (- Local cart persistence with item quantity updates and removal confirmation)

[//]: # (- Checkout with customer details, delivery address, order summary, GST, delivery charge, and total)

[//]: # (- Pay-on-delivery MVP checkout)

[//]: # (- Order confirmation with an order ID and tracking entry point)

[//]: # (- Active and past order history)

[//]: # (- Order-status tracking)

[//]: # (- One-to-five-star rating and optional private feedback for delivered orders)

[//]: # (- Profile information, saved address, and logout)

[//]: # ()
[//]: # (Advanced filters, favourites, and recommendations remain future enhancements.)

[//]: # ()
[//]: # (## Staff / kitchen workflow)

[//]: # ()
[//]: # (```text)

[//]: # (Staff OTP &#40;pre-authorized STAFF phone&#41;)

[//]: # (→ View Incoming Orders)

[//]: # (→ Open Order)

[//]: # (→ Accept/Prepare)

[//]: # (→ Mark Ready)

[//]: # (→ Out for Delivery)

[//]: # (→ Delivered)

[//]: # (```)

[//]: # ()
[//]: # (The staff queue is shared across the kitchen so that staff members see the same relevant restaurant orders. Each order detail view contains the customer information, delivery address, selected items, quantities, totals, and current status.)

[//]: # ()
[//]: # (## Admin workflow)

[//]: # ()
[//]: # (1. Admin signs in with a pre-authorized ADMIN phone number and OTP.)

[//]: # (2. Admin opens the administration dashboard.)

[//]: # (3. Admin manages food items and categories.)

[//]: # (4. Admin reviews and manages orders.)

[//]: # (5. Admin views customer and staff records.)

[//]: # (6. Admin reviews payment/order information.)

[//]: # (7. Admin reviews ratings and private feedback.)

[//]: # (8. Admin maintains application data, including publishing the sample menu during MVP setup.)

[//]: # ()
[//]: # (## Application screens)

[//]: # ()
[//]: # (### Customer)

[//]: # ()
[//]: # (- Splash)

[//]: # (- Phone OTP &#40;only visible sign-in screen&#41;)

[//]: # (- New-customer name step after first OTP)

[//]: # (- Hidden/legacy login and signup destinations &#40;Email/Password UI is not shown&#41;)

[//]: # (- Home / Food Menu)

[//]: # (- Food Details)

[//]: # (- Cart)

[//]: # (- Checkout)

[//]: # (- Order Confirmation)

[//]: # (- Order Tracking)

[//]: # (- Orders)

[//]: # (- Rating & Private Feedback)

[//]: # (- Profile)

[//]: # ()
[//]: # (### Staff / Kitchen)

[//]: # ()
[//]: # (- Kitchen Orders Queue &#40;opened after STAFF OTP&#41;)

[//]: # (- Staff Order Details)

[//]: # ()
[//]: # (### Admin)

[//]: # ()
[//]: # (- Admin Dashboard &#40;opened after ADMIN OTP&#41;)

[//]: # (- Food Management)

[//]: # (- Add/Edit Food)

[//]: # (- Category Management)

[//]: # (- Order Management)

[//]: # (- Customer Directory)

[//]: # (- Staff Directory)

[//]: # (- Payment / Order Information)

[//]: # (- Ratings & Feedback)

[//]: # ()
[//]: # (## Firebase database structure)

[//]: # ()
[//]: # (Firestore is organized around the following collections. The local MVP mirrors these concepts so that the app remains usable before Firebase is connected.)

[//]: # ()
[//]: # (### `users/{userId}`)

[//]: # ()
[//]: # (Stores each account and its role.)

[//]: # ()
[//]: # (| Field | Description |)

[//]: # (| --- | --- |)

[//]: # (| `name` | Customer or staff display name |)

[//]: # (| `email` | Sign-in email |)

[//]: # (| `phone` | Normalized phone number |)

[//]: # (| `address` | Default delivery address |)

[//]: # (| `role` | `CUSTOMER`, `STAFF`, or `ADMIN` |)

[//]: # ()
[//]: # (Staff and administrator accounts are represented as `users` documents with their respective roles, rather than requiring separate `staff` collections. A role-filtered view can be used wherever a staff directory is needed.)

[//]: # ()
[//]: # (### `categories/{categoryId}`)

[//]: # ()
[//]: # (| Field | Description |)

[//]: # (| --- | --- |)

[//]: # (| `name` | Category label, such as “Biryani” or “Breads” |)

[//]: # ()
[//]: # (### `foods/{foodId}`)

[//]: # ()
[//]: # (| Field | Description |)

[//]: # (| --- | --- |)

[//]: # (| `name` | Food name |)

[//]: # (| `description` | Short customer-facing description |)

[//]: # (| `price` | Unit price in INR |)

[//]: # (| `rating` | Average rating |)

[//]: # (| `ratingCount` | Number of submitted ratings |)

[//]: # (| `categoryId` | Reference to a category |)

[//]: # (| `imageUrl` | Firebase Storage or public image URL |)

[//]: # (| `available` | Availability flag |)

[//]: # (| `addons` | Optional selectable additions with prices |)

[//]: # ()
[//]: # (### `orders/{orderId}`)

[//]: # ()
[//]: # (| Field | Description |)

[//]: # (| --- | --- |)

[//]: # (| `userId` | Customer user ID |)

[//]: # (| `customer` | Customer name snapshot |)

[//]: # (| `phone` | Customer phone snapshot |)

[//]: # (| `address` | Delivery address snapshot |)

[//]: # (| `items` | Ordered item snapshots, quantities, and add-ons |)

[//]: # (| `subtotal` | Sum of item totals |)

[//]: # (| `tax` | GST amount |)

[//]: # (| `deliveryFee` | Delivery charge |)

[//]: # (| `total` | Final order total |)

[//]: # (| `status` | Current order status |)

[//]: # (| `paymentMethod` | MVP value: `Pay on delivery` |)

[//]: # (| `createdAt` / `updatedAt` | Operational timestamps |)

[//]: # (| `rating` | Optional delivered-order rating |)

[//]: # (| `feedback` | Optional private customer feedback |)

[//]: # ()
[//]: # (### Feedback, payments, and staff views)

[//]: # ()
[//]: # (The MVP stores private feedback and payment method information on the related `orders` document. This keeps customer feedback associated with the order it describes and makes it available in the admin feedback and payment screens. Dedicated `feedback`, `payments`, or `staff` collections can be introduced later if reporting, payment-provider reconciliation, or staffing requirements grow.)

[//]: # ()
[//]: # (## Project architecture)

[//]: # ()
[//]: # (The app follows a layered MVVM architecture:)

[//]: # ()
[//]: # (```text)

[//]: # (UI &#40;Activity, Fragments, XML layouts, adapters&#41;)

[//]: # (→ ViewModel)

[//]: # (→ Repository)

[//]: # (→ Local data source / Firebase services)

[//]: # (```)

[//]: # ()
[//]: # (### UI layer)

[//]: # ()
[//]: # (`MainActivity` hosts the navigation container. Fragments render screens, observe UI state, and dispatch user actions. XML layouts, Material components, RecyclerView adapters, and view binding keep presentation concerns in the UI layer.)

[//]: # ()
[//]: # (### ViewModel layer)

[//]: # ()
[//]: # (ViewModels hold screen state and coordinate user actions such as signing in, updating cart quantities, placing orders, rating an order, or changing order status. They survive configuration changes and keep Firebase and storage details out of fragments.)

[//]: # ()
[//]: # (### Repository layer)

[//]: # ()
[//]: # (Repositories provide a focused API for authentication, menu data, cart state, orders, and food images. They select the appropriate source:)

[//]: # ()
[//]: # (- Firebase-backed data when Firebase is configured)

[//]: # (- Local sample data for the standalone MVP experience)

[//]: # ()
[//]: # (### Data and Firebase layer)

[//]: # ()
[//]: # (- `AuthRepository` handles authentication and role profiles.)

[//]: # (- `MenuRepository` handles categories and foods.)

[//]: # (- `CartRepository` handles the local customer cart.)

[//]: # (- `OrderRepository` creates, observes, updates, and rates orders.)

[//]: # (- `ImageStore` stores food images locally in MVP mode or uploads them to Firebase Storage when configured.)

[//]: # ()
[//]: # (## Navigation flow)

[//]: # ()
[//]: # (The app uses one Navigation Component graph and one activity.)

[//]: # ()
[//]: # (- The app starts on **Splash**, which resolves the current session.)

[//]: # (- Signed-out users go to the **phone OTP** screen.)

[//]: # (- After OTP, users are routed by the stored Firestore role: customer to **Home**, staff to the **Kitchen Queue**, and admin to the **Admin Dashboard**.)

[//]: # (- Customer bottom navigation provides direct access to **Home**, **Orders**, **Cart**, and **Profile**.)

[//]: # (- Home opens **Food Details**; adding an item leads back to the menu or into **Cart**.)

[//]: # (- Cart leads to **Checkout**, which creates an order and opens **Order Confirmation**.)

[//]: # (- Confirmation and Orders open **Order Tracking**. Delivered orders can open **Rating & Private Feedback**.)

[//]: # (- Staff and admin screens open their associated order-management details from their lists.)

[//]: # ()
[//]: # (## UI/UX guidelines)

[//]: # ()
[//]: # (Fursat Restaurants follows a warm, contemporary restaurant visual language:)

[//]: # ()
[//]: # (- Warm cream/off-white application background)

[//]: # (- Orange as the primary brand and CTA color)

[//]: # (- Dark navy/near-black text for strong readability)

[//]: # (- Rounded cards, inputs, controls, and image surfaces)

[//]: # (- Large food photography where available)

[//]: # (- Clear primary action buttons for ordering, checkout, and status updates)

[//]: # (- Consistent spacing, hierarchy, and typography across screens)

[//]: # (- Responsive layouts suitable for common Android device sizes)

[//]: # (- Explicit loading, empty, error, and success states)

[//]: # (- Confirmation dialogs for destructive actions, including cart removal and logout)

[//]: # ()
[//]: # (## Firebase setup)

[//]: # ()
[//]: # (The application can run without Firebase using sample menu and account data. To enable Firebase:)

[//]: # ()
[//]: # (1. Create a Firebase project and register the Android application.)

[//]: # (2. Add the downloaded `google-services.json` file to the `app/` directory.)

[//]: # (3. Enable the **Phone** provider. Email/Password may remain enabled for the unused future code path.)

[//]: # (4. Authentication → Settings → SMS region policy: allow **India**. Until this is done, Generate OTP can show a region-blocked error. That error is accurate; the app does not fake SMS delivery.)

[//]: # (5. For immediate testing, add **Phone numbers for testing** &#40;number + 6-digit code&#41;. These use Firebase Auth without SMS.)

[//]: # (6. Add debug/release SHA-1 and SHA-256 in Project settings → Your apps.)

[//]: # (7. Create a Cloud Firestore database and enable Storage.)

[//]: # (8. Deploy `firebase/firestore.rules` and `firebase/storage.rules`.)

[//]: # (9. New OTP users are stored as `CUSTOMER`. Set `role` to `STAFF` or `ADMIN` on the matching `users/{uid}` document for kitchen/admin access.)

[//]: # ()
[//]: # (When `google-services.json` is present, the Gradle configuration applies the Google Services plugin. Firebase remains optional so that local development and sample-data demonstrations do not require a cloud project.)

[//]: # ()
[//]: # (## Development roadmap)

[//]: # ()
[//]: # (```text)

[//]: # ([Done] Project Setup)

[//]: # (→ [Done] UI Screens)

[//]: # (→ [Done] Navigation)

[//]: # (→ [In progress] Firebase Setup &#40;code ready; console config per environment&#41;)

[//]: # (→ [Done] Authentication)

[//]: # (→ [Done] Food/Menu)

[//]: # (→ [Done] Cart)

[//]: # (→ [Done] Checkout)

[//]: # (→ [Done] Orders)

[//]: # (→ [Done] Staff Panel)

[//]: # (→ [Done] Admin Panel)

[//]: # (→ [Partial] Testing)

[//]: # (→ [Left] Release)

[//]: # (```)

[//]: # ()
[//]: # (Milestone status:)

[//]: # ()
[//]: # (1. ~~Establish the Android project, design system, package structure, and local sample data.~~ Done)

[//]: # (2. ~~Build XML layouts and role-aware Navigation Component routes.~~ Done)

[//]: # (3. ~~Implement authentication and profiles.~~ Done &#40;OTP-only UI; Email/Password preserved but hidden; role-checked staff/admin&#41;)

[//]: # (4. ~~Implement the menu, categories, food detail customization, and cart.~~ Done)

[//]: # (5. ~~Implement checkout, order creation, confirmation, and tracking.~~ Done)

[//]: # (6. ~~Implement staff queue and status progression.~~ Done)

[//]: # (7. ~~Implement admin catalogue and operational management screens.~~ Done)

[//]: # (8. Connect Firebase Authentication, Firestore, and Storage in each environment, then validate security rules. In progress)

[//]: # (9. Expand unit, UI, and Firebase integration tests. Left / partial)

[//]: # (10. Prepare release signing, production configuration, store assets, and deployment. Left)

[//]: # ()
[//]: # (## Future improvements)

[//]: # (    )
[//]: # (- Online payments and payment status reconciliation)

[//]: # (- Push notifications for order-status updates)

[//]: # (- Live delivery tracking with courier location sharing)

[//]: # (- Re-enable Email/Password authentication for staff/admin &#40;or a dedicated staff login&#41; in a future release)

[//]: # (- Search, richer filters, favourites, and personalized recommendations)

[//]: # (- Offers, coupons, loyalty points, and referral programs)

[//]: # (- Restaurant and sales analytics)

[//]: # (- Multiple restaurant locations and multi-restaurant ordering)

[//]: # (- Delivery-partner assignment and delivery operations)

[//]: # (- Inventory-aware availability and scheduled ordering)

[//]: # (- Accessibility, localization, and expanded automated test coverage)

[//]: # ()
[//]: # (## MVP notes)

[//]: # ()
[//]: # (- Prices are displayed in INR.)

[//]: # (- The MVP checkout uses **Pay on delivery**.)

[//]: # (- GST is calculated at 5%; a delivery fee is applied to non-empty carts.)

[//]: # (- The cart is device-local.)

[//]: # (- Sample data supplies a usable menu and role-specific demo experience before Firebase data is available.)

[//]: # (- Without `app/google-services.json`, the app runs in local sample mode. Demo OTP is **123456**. Demo phones: `9876543210` &#40;customer&#41;, `9876543211` &#40;staff&#41;, `9876543212` &#40;admin&#41;.)

[//]: # (- With Firebase connected, local `123456` is ignored. Use a Firebase test phone number, or real SMS after India is enabled.)

[//]: # (- Email/Password login is implemented but hidden in this MVP. Do not treat it as an available sign-in option.)

[//]: # (- Real SMS has not been marked as verified in this project; enable the SMS region and/or test numbers in the Firebase Console before expecting codes.)

[//]: # ()

# Fursat Restaurants

Fursat Restaurants is an Android food-ordering application for customers, kitchen staff, and administrators. It provides a complete restaurant ordering journey: customers discover food, customize items, place orders, follow preparation and delivery progress, and share private feedback. Staff work from a shared kitchen queue, while administrators manage the restaurant catalogue and operational data.

The project is structured as an MVP using Kotlin, XML, MVVM, Firebase Authentication, Cloud Firestore, and Firebase Storage. It also supports local sample data when Firebase is not configured.

## Progress Status

### Completed So Far

| Area | Status | What was delivered |
|---|---|---|
| Project Setup | Done | Kotlin + XML app, Material theme, cream/orange design system, minSdk 24, view binding, Gradle dependencies |
| Architecture | Done | MVVM layers, FursatApp container, repositories, models, local store, Firebase gate |
| Navigation | Done | Single-activity navigation graph, role routing, customer bottom navigation |
| Customer Authentication | Partially verified | Firebase Phone Authentication, OTP verification, new-customer name-entry screen |
| Admin Authentication | Implemented in code | Email/password authentication for administrators |
| Staff Authentication | Implemented in code | Email/password authentication for staff |
| Customer Menu | Done | Home categories, food cards, text search, category filter, food details, quantity and add-ons |
| Cart & Checkout | Done | Local cart, totals, GST, delivery fee, checkout, order placement and confirmation |
| Orders | Done | Order history, tracking stepper, status lifecycle, rating, private feedback and profile |
| Staff Panel | Done | Shared kitchen queue, order details and status updates |
| Admin Panel | Done | Dashboard, food management, categories, orders, customers, staff, payments and feedback |
| Firebase Wiring | Implemented | Authentication, Firestore listeners/writes, Storage image upload path and security rules |
| Local Sample Mode | Done | Sample Indian menu, demo orders and demo accounts |
| Basic Tests | Partial | Pricing unit tests; broader UI and Firebase integration tests remain |

### Authentication Testing Status

The following customer authentication steps have been verified:

1. Firebase Phone Authentication is enabled.
2. India (+91) is allowed in the Firebase SMS region policy.
3. SHA-1 has been added to Firebase Project Settings.
4. Updated `google-services.json` has been added to the Android app.
5. Firebase test phone number and verification code have been configured.
6. OTP verification successfully reaches the new-customer name-entry screen.

**Still pending verification:**
- Completing the new-customer form.
- Saving the customer profile successfully to Firestore.
- Navigating to the customer Home screen after profile creation.
- Testing existing customer login.
- Testing Admin and Staff email/password login.
- Testing role-based access and logout.

### Remaining Work

| Item | Status |
|---|---|
| Customer profile creation | Pending final verification |
| Existing customer login | Pending testing |
| Admin email/password login | Pending end-to-end testing |
| Staff email/password login | Pending end-to-end testing |
| Firestore security rules | Requires final validation |
| Publish live menu | Pending |
| Online payments | Not implemented |
| Push notifications | Not implemented |
| Live delivery map tracking | Not implemented |
| Offers, coupons and loyalty | Not implemented |
| Multi-restaurant support | Not implemented |
| Analytics dashboard | Not implemented |
| Broader automated testing | Pending |
| Release packaging | Pending |

## Project Overview

The application's purpose is to make restaurant ordering simple for customers and operationally clear for the restaurant team.

- **Customers:** Browse the menu, place and track orders, view order history, and rate completed orders.
- **Staff/Kitchen:** Process orders in one shared queue and advance them through the preparation lifecycle.
- **Administrators:** Manage food, categories, order data, people, payment records, and customer feedback.

## Tech Stack

- **Language:** Kotlin
- **UI:** Android XML layouts and Material Design Components
- **Architecture:** MVVM (Model–View–ViewModel)
- **Navigation:** Jetpack Navigation Component
- **State Management:** Jetpack ViewModel, LiveData/StateFlow
- **Authentication:** Firebase Authentication
- **Database:** Cloud Firestore
- **Image Storage:** Firebase Storage
- **Local MVP Support:** SharedPreferences with JSON-backed sample data and cart persistence
- **Image Loading:** Coil
- **Minimum SDK:** API 24 (Android 7.0)

## User Roles

### Customer

Customers authenticate using their mobile number and a one-time password (OTP).

For a new customer:

1. Enter a mobile number.
2. Request an OTP.
3. Verify the OTP.
4. Enter the required profile information, including name.
5. Create the customer profile.
6. Continue to the customer Home screen.

The customer role is assigned automatically as `CUSTOMER`. Customers cannot select or assign themselves staff or administrator permissions.

Existing customers should be identified through their Firebase Authentication UID and their corresponding Firestore profile.

### Staff / Kitchen

Staff members use email/password authentication.

Their Firestore profile must have:

`role = STAFF`

After successful authentication and role verification, staff members can access the shared kitchen queue, view order details, and update order statuses.

### Admin

Administrators use email/password authentication.

Their Firestore profile must have:

`role = ADMIN`

After successful authentication and role verification, administrators can access the admin dashboard and manage food items, categories, orders, customers, staff, payment information, and feedback.

## Customer Workflow

```text
Splash
→ Mobile Number
→ Request OTP
→ Verify OTP
→ Existing Customer / New Customer
→ New Customer Name Entry (if required)
→ Home / Menu
→ Select Food
→ Food Details
→ Customize & Add to Cart
→ Cart
→ Checkout
→ Place Order
→ Order Confirmation
→ Order Tracking
→ Delivered
→ Rating & Feedback
```

## Order Status Workflow

```text
Received
→ Preparing
→ Ready
→ Out for Delivery
→ Delivered
```

Customers can see the active state through a progress indicator. Staff advance orders one state at a time; administrators can correct an order status when operationally necessary.

## Authentication

Fursat Restaurants uses separate authentication methods for customers and restaurant personnel.

| User Type | Authentication Method |
|---|---|
| Customer | Mobile number + OTP |
| Staff | Email + Password |
| Admin | Email + Password |

### Customer Phone Authentication

Customer authentication uses Firebase Phone Authentication.

```text
Customer enters mobile number
          ↓
Firebase sends OTP
          ↓
Customer enters OTP
          ↓
Firebase verifies OTP
          ↓
Get Firebase Authentication UID
          ↓
Check users/{UID} in Firestore
          ↓
       Profile exists?
        /        \
      Yes         No
       |           |
  Load profile   Enter name
       |           |
       |       Create CUSTOMER profile
       |           |
       └─────┬─────┘
             ↓
          Home
```

Important rules:

- OTP verification is handled by Firebase Authentication.
- OTP values must never be stored in Firestore, SharedPreferences, or application logs.
- The Firebase Authentication UID is used as the customer profile document ID.
- New verified customers can only create a `CUSTOMER` profile.
- Customers cannot select `STAFF` or `ADMIN` roles.
- Existing customer profiles should be loaded using their Firebase UID.
- Missing or invalid customer profiles must be handled safely.

### Admin and Staff Email Authentication

Admin and Staff use email/password authentication.

```text
Enter Email and Password
          ↓
Firebase Authentication
          ↓
Authentication Successful
          ↓
Load users/{UID} from Firestore
          ↓
Verify Role
       /       \
    STAFF      ADMIN
      |          |
 Kitchen       Admin
  Queue      Dashboard
```

Important rules:

- Email/password authentication is reserved for Staff and Admin.
- Customer-facing screens must not display email/password login.
- Staff accounts must have `role = STAFF`.
- Admin accounts must have `role = ADMIN`.
- Successful authentication alone must not grant access to protected screens.
- The app must validate the Firestore role before navigation.
- Logout must clear the Firebase Authentication session.

### Firebase Phone Authentication Setup

1. Open Firebase Console.
2. Select the `fursat-restaurants` project.
3. Navigate to Authentication → Sign-in method.
4. Enable the Phone provider.
5. Navigate to Authentication → Settings → SMS region policy.
6. Allow India (`IN`, `+91`).
7. Add the application's SHA-1 and SHA-256 fingerprints in Project Settings → Your Apps.
8. For development, configure Firebase Phone Numbers for Testing.
9. Test OTP verification using the configured test number and code.

**Development testing note:** Firebase test phone numbers bypass real SMS delivery. They should only be used for development and testing.

### Firestore User Profile Structure

Collection:

`users/{Firebase_UID}`

Example:

```json
{
  "name": "Customer Name",
  "email": "",
  "phone": "+91XXXXXXXXXX",
  "address": "",
  "role": "CUSTOMER"
}
```

For staff and admin accounts, use the appropriate role:

```json
{
  "name": "Staff Name",
  "email": "staff@example.com",
  "phone": "+91XXXXXXXXXX",
  "address": "",
  "role": "STAFF"
}
```

```json
{
  "name": "Admin Name",
  "email": "admin@example.com",
  "phone": "+91XXXXXXXXXX",
  "address": "",
  "role": "ADMIN"
}
```

The Firestore document ID should match the corresponding Firebase Authentication UID.

## Customer Features

- Mobile number and OTP authentication.
- New-customer profile creation.
- Browse restaurant food and categories.
- Filter the visible menu by category.
- Search food by name.
- Food cards with image, description, price, and rating.
- Food details with quantity controls and optional add-ons.
- Local cart persistence.
- Item quantity updates and removal confirmation.
- Checkout with customer details and delivery address.
- Order summary, GST, delivery charge, and total.
- Pay-on-delivery checkout.
- Order confirmation with an order ID.
- Active and past order history.
- Order-status tracking.
- One-to-five-star rating.
- Optional private feedback for delivered orders.
- Profile information and saved address.
- Logout.

Advanced filters, favourites, and recommendations remain future enhancements.

## Staff / Kitchen Workflow

```text
Staff Email and Password
          ↓
Firebase Authentication
          ↓
Verify STAFF Role
          ↓
View Incoming Orders
          ↓
Open Order
          ↓
Accept / Prepare
          ↓
Mark Ready
          ↓
Out for Delivery
          ↓
Delivered
```

The staff queue is shared across the kitchen so staff members see the relevant restaurant orders. Each order detail view contains customer information, delivery address, selected items, quantities, totals, and current status.

## Admin Workflow

1. Admin enters email and password.
2. Firebase Authentication verifies the credentials.
3. The application loads the administrator's Firestore profile.
4. The application verifies `role = ADMIN`.
5. Admin opens the administration dashboard.
6. Admin manages food items and categories.
7. Admin reviews and manages orders.
8. Admin views customer and staff records.
9. Admin reviews payment/order information.
10. Admin reviews ratings and private feedback.
11. Admin maintains application data, including publishing the sample menu during MVP setup.

## Application Screens

### Customer

- Splash
- Phone Number Login
- OTP Verification
- New Customer Name Entry
- Home / Food Menu
- Food Details
- Cart
- Checkout
- Order Confirmation
- Order Tracking
- Orders
- Rating & Private Feedback
- Profile

### Staff / Kitchen

- Staff Email/Password Login
- Kitchen Orders Queue
- Staff Order Details

### Admin

- Admin Email/Password Login
- Admin Dashboard
- Food Management
- Add/Edit Food
- Category Management
- Order Management
- Customer Directory
- Staff Directory
- Payment / Order Information
- Ratings & Feedback

## Firebase Database Structure

### `users/{userId}`

Stores each account and its role.

| Field | Description |
|---|---|
| `name` | Customer or staff display name |
| `email` | Email address; required for Staff/Admin |
| `phone` | Normalized phone number |
| `address` | Default delivery address |
| `role` | `CUSTOMER`, `STAFF`, or `ADMIN` |

The Firebase Authentication UID is used as the Firestore document ID.

Staff and administrator accounts are represented as `users` documents with their respective roles.

### `categories/{categoryId}`

| Field | Description |
|---|---|
| `name` | Category label, such as Biryani or Breads |

### `foods/{foodId}`

| Field | Description |
|---|---|
| `name` | Food name |
| `description` | Short customer-facing description |
| `price` | Unit price in INR |
| `rating` | Average rating |
| `ratingCount` | Number of submitted ratings |
| `categoryId` | Reference to a category |
| `imageUrl` | Firebase Storage or public image URL |
| `available` | Availability flag |
| `addons` | Optional selectable additions with prices |

### `orders/{orderId}`

| Field | Description |
|---|---|
| `userId` | Customer user ID |
| `customer` | Customer name snapshot |
| `phone` | Customer phone snapshot |
| `address` | Delivery address snapshot |
| `items` | Ordered item snapshots, quantities, and add-ons |
| `subtotal` | Sum of item totals |
| `tax` | GST amount |
| `deliveryFee` | Delivery charge |
| `total` | Final order total |
| `status` | Current order status |
| `paymentMethod` | MVP value: `Pay on delivery` |
| `createdAt` / `updatedAt` | Operational timestamps |
| `rating` | Optional delivered-order rating |
| `feedback` | Optional private customer feedback |

### Feedback, Payments, and Staff Views

The MVP stores private feedback and payment method information on the related `orders` document. Dedicated `feedback`, `payments`, or `staff` collections can be introduced later if reporting, payment-provider reconciliation, or staffing requirements grow.

## Project Architecture

The app follows a layered MVVM architecture:

```text
UI (Activity, Fragments, XML layouts, adapters)
          ↓
       ViewModel
          ↓
      Repository
          ↓
Local Data Source / Firebase Services
```

### UI Layer

`MainActivity` hosts the navigation container. Fragments render screens, observe UI state, and dispatch user actions. XML layouts, Material components, RecyclerView adapters, and view binding keep presentation concerns in the UI layer.

### ViewModel Layer

ViewModels hold screen state and coordinate user actions such as signing in, updating cart quantities, placing orders, rating an order, or changing order status. They keep Firebase and storage details out of fragments.

### Repository Layer

Repositories provide a focused API for authentication, menu data, cart state, orders, and food images. They select the appropriate source:

- Firebase-backed data when Firebase is configured.
- Local sample data for standalone MVP usage.

### Data and Firebase Layer

- `AuthRepository` handles authentication and role profiles.
- `MenuRepository` handles categories and foods.
- `CartRepository` handles the local customer cart.
- `OrderRepository` creates, observes, updates, and rates orders.
- `ImageStore` stores food images locally in MVP mode or uploads them to Firebase Storage when configured.

## Navigation Flow

The app uses one Navigation Component graph and one activity.

- The app starts on Splash, which resolves the current session.
- Signed-out customers go to the phone OTP screen.
- Signed-out Staff and Admin users go to their email/password login screens.
- After customer OTP verification, the app loads `users/{UID}` from Firestore.
- Existing customers continue to Home.
- New customers are asked to enter their name and complete profile creation.
- Staff and Admin users are routed according to their verified Firestore roles.
- Customer bottom navigation provides access to Home, Orders, Cart, and Profile.
- Home opens Food Details.
- Cart leads to Checkout.
- Checkout creates an order and opens Order Confirmation.
- Confirmation and Orders open Order Tracking.
- Delivered orders can open Rating & Private Feedback.
- Staff and Admin screens open their associated order-management details.

## UI/UX Guidelines

Fursat Restaurants follows a warm, contemporary restaurant visual language:

- Warm cream/off-white application background.
- Orange as the primary brand and CTA color.
- Dark navy/near-black text for readability.
- Rounded cards, inputs, controls, and image surfaces.
- Large food photography where available.
- Clear primary action buttons.
- Consistent spacing, hierarchy, and typography.
- Responsive layouts for common Android device sizes.
- Explicit loading, empty, error, and success states.
- Confirmation dialogs for destructive actions.

## Firebase Setup

1. Create or select the Firebase project.
2. Register the Android application using package name `com.example.fursatrestaurants`.
3. Download `google-services.json`.
4. Place it inside the `app/` directory.
5. Enable Phone Authentication for customer login.
6. Enable Email/Password Authentication for Staff and Admin login.
7. Allow India in the SMS region policy.
8. Add debug and release SHA-1/SHA-256 fingerprints.
9. Create a Cloud Firestore database.
10. Enable Firebase Storage.
11. Configure Firestore and Storage security rules.
12. Create Staff and Admin Firebase Authentication accounts.
13. Create matching `users/{UID}` documents with the correct roles.
14. Test customer signup, customer login, Staff login, and Admin login separately.

When `google-services.json` is present, the Gradle configuration applies the Google Services plugin. Firebase remains optional so local development and sample-data demonstrations can run without a cloud project.

## Development Roadmap

```text
[Done] Project Setup
       ↓
[Done] UI Screens
       ↓
[Done] Navigation
       ↓
[In Progress] Firebase Configuration and Validation
       ↓
[In Progress] Customer OTP Authentication Testing
       ↓
[In Progress] Staff/Admin Email Authentication Testing
       ↓
[Done] Food/Menu
       ↓
[Done] Cart
       ↓
[Done] Checkout
       ↓
[Done] Orders
       ↓
[Done] Staff Panel
       ↓
[Done] Admin Panel
       ↓
[Partial] Automated Testing
       ↓
[Pending] Release
```

### Milestones

1. Establish the Android project, design system, package structure, and local sample data.
2. Build XML layouts and role-aware Navigation Component routes.
3. Implement customer OTP authentication and Staff/Admin email/password authentication.
4. Implement the menu, categories, food detail customization, and cart.
5. Implement checkout, order creation, confirmation, and tracking.
6. Implement staff queue and status progression.
7. Implement admin catalogue and operational management screens.
8. Complete Firebase Authentication, Firestore, and Storage integration and validate security rules.
9. Expand unit, UI, and Firebase integration tests.
10. Prepare release signing, production configuration, store assets, and deployment.

## Future Improvements

- Online payments and payment status reconciliation.
- Push notifications for order-status updates.
- Live delivery tracking with courier location sharing.
- Advanced search and richer filters.
- Favourites and personalized recommendations.
- Offers, coupons, loyalty points, and referral programs.
- Restaurant and sales analytics.
- Multiple restaurant locations and multi-restaurant ordering.
- Delivery-partner assignment and delivery operations.
- Inventory-aware availability and scheduled ordering.
- Accessibility and localization.
- Expanded automated test coverage.

## MVP Notes

- Prices are displayed in INR.
- The MVP checkout uses Pay on delivery.
- GST is calculated at 5%.
- A delivery fee is applied to non-empty carts.
- The cart is device-local.
- Sample data supplies a usable menu and role-specific demo experience before Firebase data is available.
- Without `app/google-services.json`, the app runs in local sample mode.
- Local demo OTP is `123456`.
- Demo phones: `9876543210` (customer), `9876543211` (staff), `9876543212` (admin).
- With Firebase connected, local demo OTP is ignored.
- Customer authentication uses mobile number and OTP.
- Staff and Admin authentication use email and password.
- Firebase test phone numbers are intended only for development.
- Customer profile creation must be verified by checking the Firestore `users` document.
- Real SMS delivery depends on Firebase Phone Authentication configuration and the SMS region policy.
- Do not consider profile creation, role routing, or production authentication fully verified until end-to-end tests pass.
