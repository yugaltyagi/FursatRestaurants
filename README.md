# Fursat Restaurants

Fursat Restaurants is an Android food-ordering application for customers, kitchen staff, and administrators. It provides a complete restaurant ordering journey: customers discover food, customize items, place orders, follow preparation and delivery progress, and share private feedback. Staff work from a shared kitchen queue, while administrators manage the restaurant catalogue and operational data.

The project is structured as an MVP using Kotlin, XML, MVVM, Firebase Authentication, Cloud Firestore, and Firebase Storage. It also supports local sample data when Firebase is not configured.

## Progress Status

### Implemented Scope

| Area | Status | What was delivered |
|---|---|---|
| Project Setup | Implemented | Kotlin + XML app, Material theme, cream/orange design system, minSdk 24, view binding, Gradle dependencies |
| Architecture | Implemented | MVVM, FursatApp container, repositories, models, local store, Firebase gate |
| Navigation | Implemented | Single-activity navigation graph, role routing, customer bottom navigation |
| Customer Authentication | Manually verified | Phone OTP sign-in, customer profile creation in Firestore, returning-customer sign-in, and navigation to Home tested |
| Staff Authentication | Manually verified | Staff email/password sign-in and Staff role routing tested |
| Admin Authentication | Manually verified | Admin email/password sign-in and Admin role routing tested |
| Customer Menu | Implemented | Home categories, food cards, text search, category filter, food details, quantity and add-ons |
| Cart & Checkout | Implemented; location test pending | Local cart, totals, GST, delivery fee, checkout, order placement, confirmation, and optional customer GPS coordinates attached to orders |
| Orders | Manually verified | Customer order placement, Staff kitchen queue visibility, status updates, and customer tracking tested |
| Staff Panel | Manually verified | Staff login and Kitchen queue tested; test order appeared and could be progressed |
| Admin Panel | Manually verified | Admin login and food editing tested; food update synced to Firestore after rules were published |
| Firebase Wiring | Partially verified | Customer/Auth profiles, menu writes, order flow, and published Firestore rules exercised; image upload and broader rule coverage still need verification |
| Staff New-Order Alert | Accept/Reject implemented; device test pending | Staff FCM token registration, high-priority order-created push function, looping alarm, and Accept/Reject actions are implemented; `notifyStaffOfNewOrder` is deployed to Firebase |
| Delivery Location | Implemented; device test pending | Customer can explicitly attach current GPS coordinates during checkout; staff order details can open navigation to the saved pin |
| Local Sample Mode | Implemented | Sample Indian menu, demo orders and sample profiles |
| Build Artifacts | Built | Updated signed debug APK built with Staff Accept/Reject and customer location navigation; an earlier release build is unsigned and predates these changes |
| Automated Tests | Partial | Pricing unit-test coverage is documented; broader UI and Firebase integration coverage remains |

### Manual Verification Completed

The customer flow was exercised with Firebase Phone Authentication: OTP sign-in, profile save, Home access, and another customer sign-in. Staff and Admin email/password accounts were created with matching `users/{UID}` profiles and the expected roles, and both role-specific screens opened successfully.

The Admin edited a food item and confirmed the update appeared in Firestore after publishing rules that allow Admin writes to `foods`. A customer test order appeared in the Staff Kitchen queue; Staff advanced its status and the customer tracking view reflected the change. The new-order Cloud Function is deployed and visible in Firebase. The updated debug APK compiled successfully with Staff Accept/Reject actions and customer delivery coordinates. Staff can accept or reject an incoming order from its detail screen or the ongoing ringing notification; the alarm should stop after the response succeeds. This response flow and the new location feature still need end-to-end device tests. The earlier unsigned release APK predates these changes.

These are manual happy-path checks, not a full QA or security audit. Real SMS delivery can depend on Firebase configuration, phone number, device, and carrier. The unsigned release APK is not ready for direct installation or Play Store upload.

### Remaining Work

| Item | Status |
|---|---|
| Broader unit, UI, and Firebase integration testing | Not completed; only manual MVP flows were checked in this session |
| Firebase Storage food-image upload | Not verified end to end |
| Local/deployed Firestore rules consistency | Review and synchronize before deploying rules from the repository |
| Staff Accept/Reject and background order alert | Install the updated APK on a Staff phone, allow notifications, and verify that Accept changes the order to Preparing, Reject changes it to Rejected, and the alarm stops after a successful response while the app is foregrounded and backgrounded |
| Delivery coordinates | Place a test order after granting precise location permission; confirm latitude/longitude were saved in Firestore and the Staff navigation button opens the correct map pin |
| Signed release APK | Optional for now; only needed if a formal release build is wanted. Current testing uses the signed debug APK |
| Play Store publishing | Deferred; not planned for now |
| Online payments, push notifications, live delivery map, offers/coupons/loyalty, multi-restaurant support and analytics | Not implemented |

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

### New-Order Sound Alert

The Android client registers a Staff device's FCM token in `users/{UID}.staffFcmTokens` after notification permission is granted. The `firebase/functions` Cloud Function watches for new `orders/{orderId}` documents and sends a high-priority data message to users whose role is `STAFF`. The Android app starts a foreground media-playback service that loops the device's default alarm tone. The ongoing notification and Staff order detail screen both provide **Accept** and **Reject** actions while an order is still `RECEIVED`. Accept changes the order to `PREPARING`; Reject changes it to `REJECTED`, which is shown to the customer. The alarm continues until the response succeeds, then stops when no other incoming orders are pending.

### Customer Delivery Location

At checkout, the customer can tap **Use current location** and grant foreground location permission. The app adds the captured `deliveryLatitude` and `deliveryLongitude` to that order in Firestore. This is a one-time location capture for the order, not continuous tracking. The customer must still enter a delivery address, which remains available if location permission is declined or GPS cannot get a fix. Staff can open the saved coordinates from the order details using a maps app. This MVP has no separate Driver role or driver app yet, so navigation is currently available from the Staff order screen. Location permission and map routing still need testing on a physical phone.

The `notifyStaffOfNewOrder` Cloud Function is deployed to the `fursat-restaurants` project in `asia-south2` using Node.js 22. Each Staff device must install the updated app, sign in, allow notifications, and keep its alarm volume audible. Android force-stop, device-specific battery controls, Do Not Disturb, or a muted alarm volume can prevent or silence alerts. Cloud Functions requires the Blaze plan; a one-day Artifact Registry cleanup policy is configured to remove old function images.

From the project root, install the Firebase CLI if needed, sign in, and deploy only this function:

```powershell
firebase deploy --only functions:notifyStaffOfNewOrder --project fursat-restaurants
```

Cloud Functions deployment requires the Firebase project to be on the Blaze plan, which links a Cloud Billing account. Review Firebase pricing and set a budget alert before enabling billing.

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
- Signed-out users first reach the phone OTP screen; Staff/Admin can open the email/password screen from its Staff/Admin entry point.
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

The core customer, Staff, Admin, cloud menu update, and order-status happy paths have been manually exercised. The Staff new-order alert function is deployed, and the app now includes Accept/Reject actions in the order screen and ringing notification; this response flow and alarm behavior still need a device test with notification permission enabled. Checkout now supports one-time GPS location capture and Staff navigation; permission handling, Firestore coordinate persistence, and map routing still need a physical device test. Remaining work is focused on broader automated/device coverage, verifying image uploads, keeping deployed Firestore rules aligned with the repository, and creating a signed release only if needed. Play Store publishing is currently deferred.

### Remaining Milestones

1. Install the updated APK on a Staff device, allow notifications, and test `notifyStaffOfNewOrder` with the app in foreground, background, and screen-off states; verify Accept/Reject updates and that sound stops only after a successful response.
2. Place a customer order with location permission granted; confirm the coordinates appear on the Firestore order and Staff can open its pin in Maps.
3. Expand unit and UI coverage for authentication, checkout, order status, and role access; verify Firebase Storage image upload on another device.
4. Keep the repository's Firestore rules synchronized with the rules currently published in Firebase Console; validate access for each role before any future rules deployment.
5. Continue testing the signed debug APK on target phones. Create a signed release only if broader distribution is needed; Play Store publishing is deferred.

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
- Sample data supplies a menu and sample role profiles before Firebase data is available. Authentication behavior in local mode may differ from Firebase-backed authentication.
- Without `app/google-services.json`, the app runs in local sample mode.
- Local demo OTP is `123456`.
- Local sample mode may provide sample profiles; Staff and Admin sign-in remains email/password. Do not treat sample phone numbers as Staff/Admin authentication credentials.
- With Firebase connected, local demo OTP is ignored.
- Customer authentication uses mobile number and OTP.
- Staff and Admin authentication use email and password.
- Firebase test phone numbers are intended only for development.
- Customer profile creation was manually checked in Firestore for the tested account; this does not replace broader account and security testing.
- Real SMS delivery depends on Firebase Phone Authentication configuration and the SMS region policy.
- The published console rules were exercised for the tested Admin menu update and customer/Staff order flow; review local-versus-console rules before a future rules deployment.
- The current debug APK is for testing. The release APK is unsigned; Play Store publishing is not part of the current plan.
