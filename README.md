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
| Customer Menu | Implemented; latest UI build pending | Home categories, food cards, text search, category filter, food details, add-ons, and inline Home-card quantity controls that show − / quantity / + after adding |
| Cart & Checkout | Implemented; latest build/device check pending | Local cart, totals, GST, delivery fee, order placement, saved-address selection and CRUD, default selection, and optional map pins; Checkout no longer has a current-location refresh button |
| Orders | Manually verified | Customer order placement, Staff kitchen queue visibility, status updates, and customer tracking tested |
| Staff Panel | Manually verified | Staff login and Kitchen queue tested; test order appeared and could be progressed |
| Admin Panel | Manually verified | Admin login and food editing tested; food update synced to Firestore after rules were published |
| Firebase Wiring | Partially verified | Customer/Auth profiles, menu writes, order flow, and published Firestore rules exercised; image upload and broader rule coverage still need verification |
| Staff New-Order Alert | Accept/Reject implemented; device test pending | Staff FCM token registration, high-priority order-created push function, looping alarm, and Accept/Reject actions are implemented; `notifyStaffOfNewOrder` is deployed to Firebase |
| Delivery Location | Implemented; physical-device test pending | Address editor supports current-location capture and an in-app map picker with a fixed center pin, current-location dot, and recenter control. Coordinates are saved with the address and order; Staff can open Google Maps directions when an order is Ready |
| Saved Delivery Addresses | Implemented; physical-device test pending | Customer can view, add, edit, delete, select, and set a default Home/Work/Hotel/Other address; addresses are stored on the customer's profile |
| Local Sample Mode | Implemented | Sample Indian menu, demo orders and sample profiles |
| Build Artifacts | Rebuild pending | A previous debug APK exists, but it predates the latest Checkout, menu-card quantity, and Android-test source edits; the release APK is not current |
| Automated Tests | Source fixes made; compile pending | Android UI/repository test code was updated for saved-address checkout and required first-customer address creation; latest Android test compilation has not yet been verified |

### Manual Verification Completed

The customer flow was exercised with Firebase Phone Authentication: OTP sign-in, profile save, Home access, and another customer sign-in. Staff and Admin email/password accounts were created with matching `users/{UID}` profiles and the expected roles, and both role-specific screens opened successfully.

The Admin edited a food item and confirmed the update appeared in Firestore after publishing rules that allow Admin writes to `foods`. A customer test order appeared in the Staff Kitchen queue; Staff advanced its status and the customer tracking view reflected the change. The new-order Cloud Function is deployed and visible in Firebase. Earlier app builds included Staff Accept/Reject, saved address management, Google Maps pin selection, and a Staff directions action available from Ready onward. Recent Checkout, inline menu quantity, and Android-test updates have not yet been rebuilt or verified. The Maps key and map flow, address deletion, and directions still need physical-device verification. Staff can accept or reject an incoming order from its detail screen or the ongoing ringing notification; alarm behavior still needs device testing. The earlier unsigned release APK predates these changes.

These are manual happy-path checks, not a full QA or security audit. Real SMS delivery can depend on Firebase configuration, phone number, device, and carrier. The unsigned release APK is not ready for direct installation or Play Store upload.

### Remaining Work

| Item | Status |
|---|---|
| Broader unit, UI, and Firebase integration testing | Not completed; only manual MVP flows were checked in this session |
| Latest Android test compilation and debug APK | Pending; recent stale test references and a required delivery-address argument were corrected in test sources, but compilation has not been rerun |
| Home-card quantity control | Implemented in source; rebuild and device check pending |
| Firebase Storage food-image upload | Not verified end to end |
| Local/deployed Firestore rules consistency | Review and synchronize before deploying rules from the repository |
| Staff Accept/Reject and background order alert | Install the updated APK on a Staff phone, allow notifications, and verify that Accept changes the order to Preparing, Reject changes it to Rejected, and the alarm stops after a successful response while the app is foregrounded and backgrounded |
| Delivery coordinates and route | Pin an address, place a test order, confirm latitude/longitude were saved, mark the order Ready, and verify **Get me to the location** opens the correct Google Maps route |
| Saved addresses | Add several addresses, view each card, edit one, delete one, set/change the default, select addresses for orders, and confirm persistence after signing out and back in |
| Signed release APK | Optional for now; only needed if a formal release build is wanted. The latest source changes do not yet have a rebuilt APK |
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
4. Enter the customer's name and required delivery address, including area, city, and state.
5. Save the address as the default Home address and create the customer profile.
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
→ New Customer Profile (name + required delivery address, if first sign-in)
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
- Home food cards switch from **Add** to inline **− / quantity / +** controls after adding; Food Details also supports quantity controls and optional add-ons.
- Home-card quantity changes update the visible count without a success toast; unavailable-item and other critical errors remain visible.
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

The staff queue is shared across the kitchen so staff members see the relevant restaurant orders. Each order detail view contains customer information, delivery address, selected items, quantities, totals, and current status. Successful stage changes do not show routine toast messages; errors that prevent an update are still surfaced.

### New-Order Sound Alert

The Android client registers a Staff device's FCM token in `users/{UID}.staffFcmTokens` after notification permission is granted. The `firebase/functions` Cloud Function watches for new `orders/{orderId}` documents and sends a high-priority data message to users whose role is `STAFF`. The Android app starts a foreground media-playback service that loops the device's default alarm tone. The ongoing notification and Staff order detail screen both provide **Accept** and **Reject** actions while an order is still `RECEIVED`. Accept changes the order to `PREPARING`; Reject changes it to `REJECTED`, which is shown to the customer. The alarm continues until the response succeeds, then stops when no other incoming orders are pending.

### Customer Delivery Location

Customers can save multiple addresses labelled **Home**, **Work**, **Hotel**, or **Other**, select one for an order, edit it, and choose a default. The list is stored in `users/{UID}.savedAddresses` as address maps with label, recipient, phone, street, area, apartment, postal code, city, state, delivery instructions, default flag, and optional latitude/longitude. A legacy `users/{UID}.address` is offered as a temporary Home address; saving it into the address book migrates it into the saved-address list. In the full-page address editor, customers can use **Use current location** to capture GPS and attempt reverse geocoding, or open **Pin address on map**. The map shows the device location as a blue dot and keeps a fixed pin at the map center; panning moves the selected point, and the recenter control returns to the device location. Checkout uses the selected saved address and no longer offers a separate location-refresh action that could replace its saved pin. The app saves `deliveryLatitude` and `deliveryLongitude` on both the address and the order. This is a one-time location capture, not continuous tracking. Staff can open the order's saved coordinates in Google Maps directions. This MVP has no separate Driver role or driver app yet, so navigation is currently available from the Staff order screen. Physical-phone verification of permission, reverse geocoding, saved coordinates, and routing remains pending.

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
- New Customer Profile and required delivery address
- My Addresses and full-page Address Editor
- In-app Map Pin Picker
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
- New customers must enter their name and a complete delivery address before profile creation; the address is saved as the default Home address.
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

The core customer, Staff, Admin, cloud menu update, and order-status happy paths have been manually exercised. The Staff new-order alert function is deployed, and the app includes Accept/Reject actions and a ringing notification; this response flow and alarm behavior still need a device test with notification permission enabled. Checkout supports saved addresses with recipient choice, Home/Work/Hotel/Other labels, area/locality, full address, optional Google Maps link, and contact details. Customers can manage saved addresses from Profile or Checkout. Current-location lookup attempts reverse geocoding so the address text can be reviewed and corrected; Android geocoding depends on the device/network and can return no result, while map coordinates remain available. New customer signup requires city, area, and a complete delivery address and saves it as the default Home address. Latest source changes include inline Home-card quantity controls and updated Android test calls, but the latest sources have not been rebuilt; address-management and route flows still need physical-device/Firebase verification. Play Store publishing is currently deferred.

The customer Profile screen groups order shortcuts, address book, payment settings, and account information. A dedicated My Addresses screen is shared between Profile and Checkout. Add/edit opens a full-page address editor with separate City and State fields, address details, recipient information, current-location capture, and manual pin selection in an in-app Google map. Customers can add or edit addresses in either flow, set a default, and select one for the current order; placed orders retain an address snapshot. Checkout shows the selected address card and leaves its saved map pin unchanged. Add a Google Maps key to the ignored root `maps-secrets.properties` file (`MAPS_API_KEY=...`) and enable Maps SDK for Android in Google Cloud before using the map picker. Restrict the key to the Android app package `com.example.fursatrestaurants` and the signing certificate SHA-1 used for the build. Address lookup/autocomplete is not configured. Payment settings accurately show Pay on Delivery as the available method; notification preferences open Android's app notification settings. About, privacy, help, and appearance currently show concise in-app information; a dedicated customer support channel and additional appearance modes are not configured.

### Remaining Milestones

1. Install the updated APK on a Staff device, allow notifications, and test `notifyStaffOfNewOrder` with the app in foreground, background, and screen-off states; verify Accept/Reject updates and that sound stops only after a successful response.
2. Verify first-time customer signup blocks continuation until city, area, and complete address are entered, and confirms the default Home address is stored.
3. Install the rebuilt APK and verify tap-to-place pin selection, current-location results, and reverse-geocoded fields on a physical phone.
4. Add, view, edit, and delete multiple addresses, including recipient choice and Google Maps link; verify persistence after sign-out/sign-in and check that marking an order Ready reveals **Get me to the location** and opens directions to its pin/address.
5. Rebuild and compile the updated Android test sources; then verify inline menu quantity controls, Checkout address selection, address CRUD, and order routing on a physical device.
6. Expand unit and UI coverage for authentication, checkout, order status, and role access; verify Firebase Storage image upload on another device.
7. Keep the repository's Firestore rules synchronized with the rules currently published in Firebase Console; validate access for each role before any future rules deployment.
8. Continue testing the debug APK on target phones. Create a signed release only if broader distribution is needed; Play Store publishing is deferred.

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
    
