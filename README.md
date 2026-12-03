# Fursat Restaurants

Fursat Restaurants is an Android food-ordering application for customers, kitchen staff, and administrators. It provides a complete restaurant ordering journey: customers discover food, customize items, place orders, follow preparation and delivery progress, and share private feedback. Staff work from a shared kitchen queue, while administrators manage the restaurant catalogue and operational data.

The project is structured as an MVP using Kotlin, XML, MVVM, Firebase Authentication, Cloud Firestore, and Firebase Storage. It also supports local sample data when Firebase is not configured.

## Progress Status

### Implemented Scope

| Area | Status | Current implementation |
|---|---|---|
| Android app and navigation | Implemented | Kotlin/XML, Material 3 styling, MVVM repositories, single activity, role-based screens, and customer tabs |
| Customer menu | Source implemented; latest device check pending | Nearby outlet menu, category sections, name/description/category search, veg/non-veg and rating/availability/price filters, price/rating/popularity sorting, quick filters, and order-history recommendations |
| Outlet menus and photos | Source implemented; Firebase publish/device check pending | Separate vegetarian menus for New Ashok Nagar and Siddharth Vihar, Half/Full options, branch availability, compressed/cached dish images |
| Combined Cart & Checkout | Source implemented; device check pending | One screen with selected address/type, estimated delivery, editable cart items, payment choices, bill details, and a fixed proceed button |
| Offers and billing | Source implemented; deploy/device check pending | Above ₹299 free delivery; above ₹399 10% off; above ₹999 20% off. Percentage offers are exclusive, free delivery stacks, savings and progress are shown, and discounted totals are saved with orders |
| Cashfree | Earlier sandbox flow manually completed; payment verification and kitchen-queue fixes deployed; current end-to-end recheck pending | UPI Intent, hosted card checkout, server-side amount/method verification, signed webhook reconciliation, and retryable payment status |
| Customer order flow | Source implemented; latest device check pending | Confirmation, kitchen status timeline, customer order-status notifications, staff rejection reason, estimated arrival, and order history |
| Order security | Source hardened; deploy and cloud check pending | Firebase sign-in is required for all orders. The authenticated callable validates prices, branch availability, stock, delivery range, and totals; App Check is required for online payment orders but not COD. Firestore blocks direct client order creation and constrains staff status transitions |
| Staff and Admin | Implemented; device checks pending | Kitchen queue, accept/reject and status actions; food/category/branch/inventory/people/payment/feedback management. Admin Orders is read-only |
| Web portal order handling and KOT printing | Planned; not implemented in this Android project | Web kitchen staff should accept/reject orders for their assigned outlet and print a KOT from the same Firebase order records. Rejecting must require a reason; status and reason should sync to Android order tracking. Print fields: order/bill number, customer name/contact, delivery address, items and quantities, bill total, and payment status. |
| Delivery and addresses | Source implemented; physical-device check pending | Saved Home/Office/Hotel/Other addresses, map pins, 5 km outlet radius, 12-minute average prep plus approximate distance-based travel time |
| Responsive system bars | Source implemented; device check pending | Edge-to-edge layout reserves display cutouts, status/navigation bars, gesture areas, three-button navigation, and IME space for screen actions |
| Firebase scaling | Source configured; deploy and traffic tuning pending | Functions v2 auto-scaling with concurrency 40 and up to 20 instances per function; Firestore and Cloud Functions distribute service requests |
| Inventory | User-confirmed working | Branch stock, low-stock warnings, stock deduction on order acceptance |
| Play Store release | Not ready | Release Kotlin compilation succeeds. Release packaging is gated until the permanent package ID, matching Firebase/Maps configuration, and upload signing key are configured; Play Console declarations and testing track remain |

### Previously Manually Verified

Firebase customer OTP/profile flow, Staff/Admin role routing, menu publishing, a customer order appearing in the kitchen queue, order status updates, Cashfree sandbox payment and order confirmation, and the Admin inventory flow have been exercised in earlier sessions. These checks predate the latest offer, checkout, layout-inset, and scaling edits. They do not verify the current build, live Firebase configuration, production payment readiness, or device compatibility.

### Remaining Work

| Item | Next action |
|---|---|
| Current app build and device check | Rebuild/install and inspect Home, combined checkout, offer thresholds, order tracking, Staff and Admin screens |
| Navigation compatibility | Check a small phone, a larger phone, gesture navigation and three-button navigation; verify bottom actions and keyboard do not cover controls |
| Online payment with offers | Recheck sandbox UPI/card at totals below/above each threshold; the latest pricing/session callable still needs deployment if its source changed |
| Firebase scaling | Deploy functions, watch Cloud Functions/Run concurrency, instance counts, errors and 429s during real traffic; tune the 20-instance cap to observed demand and budget |
| Web portal order/KOT integration | Implement in the separate Fursat Restaurants web portal using the shared Firebase order data; restrict accept/reject to authorized kitchen staff assigned to the order's outlet, keep Admin Orders read-only, and provide a printer-friendly KOT using the fields listed above |
| Branch/menu rollout | Publish both outlet menus and verify live branch pins, assignments, availability, stock, and alerts |
| Broader quality checks | Compile/run UI and repository tests; verify Storage uploads, saved-address CRUD, notification/alert behavior, delivery radius, and map directions |
| Cashfree production | Complete merchant approval and configure live credentials only after Cashfree onboarding is approved |
| Play Store | Choose the permanent application ID, register it in Firebase and restrict the Maps key to that ID and signing certificate, configure the upload key, generate a signed AAB, and complete Play Console setup and required testing |

## Project Overview

The application's purpose is to make restaurant ordering simple for customers and operationally clear for the restaurant team.

- **Customers:** Browse the menu, place and track orders, view order history, and rate completed orders.
- **Staff/Kitchen:** Process orders in one shared queue and advance them through the preparation lifecycle.
- **Administrators:** Manage food, categories, branches, inventory, people, payment records, and customer feedback; view orders without changing their status.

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

After successful authentication and role verification, administrators can access the admin dashboard and manage food items, categories, customers, staff, payment information, and feedback. Admin Orders is a read-only list; kitchen staff control order status from the kitchen queue.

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
→ Combined Cart & Checkout
→ Select saved address and payment method
→ Review offers and bill total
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

Customers can see the active state through a progress indicator. Staff advance orders one state at a time. Admins can review orders but do not have a Change Status action.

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
- After Firebase successfully sends a code, the app enforces a 30-second resend cooldown.
- If Firebase reports too many OTP requests or quota exceeded, the app disables another request for 60 seconds and shows a countdown. This prevents rapid repeat taps; Firebase can continue rate-limiting the number, device, or project after the app countdown ends, so wait before retrying if the same error persists.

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
8. For Android Studio debug builds, add that build's debug SHA-1 and SHA-256 fingerprints. Add the release signing fingerprints separately when preparing a signed release.
9. For development, configure a Firebase Phone Number for Testing with its fixed test code.
10. Test OTP verification using that configured test number and code; the test number bypasses real SMS delivery and does not consume SMS quota.

**Rate-limit and troubleshooting note:** Use Firebase test phone numbers for repeated development sign-in. For real phone numbers, Firebase applies server-side SMS and abuse limits; the app's 60-second countdown prevents rapid retries but cannot clear Firebase's limit. If the error continues after waiting, verify the Phone provider, India SMS region policy, package name, and the debug build's SHA-1/SHA-256 in Firebase Console. Do not repeatedly tap Generate OTP while Firebase is reporting a rate limit.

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
- See only the nearest outlet's menu, grouped by category with horizontal/vertical previews and View all.
- Search food by name.
- Food cards with image, description, price, and rating.
- Home food cards switch from **Add** to inline **− / quantity / +** controls after adding; Food Details also supports quantity controls and optional add-ons.
- Home-card quantity changes update the visible count without a success toast; unavailable-item and other critical errors remain visible.
- Local cart persistence.
- Item quantity updates and removal confirmation.
- Combined cart and checkout screen with editable dishes, selected address and address type, delivery estimate, payment selection, offer progress, and bill total.
- Checkout requires a saved map pin and checks the selected outlet's configured delivery radius.
- Automatic offers: free delivery above ₹299; 10% off above ₹399; 20% off above ₹999. Only the highest eligible percentage offer applies; free delivery stacks with it.
- Order bill shows subtotal, discount, GST, delivery charge/savings, and final total. GST is calculated on the discounted subtotal.
- Cash on delivery and Cashfree UPI/card checkout.
- Order confirmation with an order ID.
- Active and past order history.
- Order-status tracking.
- Arrival estimate uses a fixed 12-minute average preparation time plus approximate distance-based travel time; live traffic is not included.
- One-to-five-star rating.
- Optional private feedback for delivered orders.
- Profile information and saved address.
- Logout.

Promo codes and loyalty points remain future enhancements.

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

The Android client registers a Staff device's FCM token in `users/{UID}.orderAlertFcmTokens` after notification permission is granted. The `firebase/functions` Cloud Function watches for new `orders/{orderId}` documents and sends a high-priority data message to users whose role is `STAFF`. The Android app starts a foreground media-playback service that loops the device's default alarm tone. The ongoing notification and Staff order detail screen both provide **Accept** and **Reject** actions while an order is still `RECEIVED`. Accept changes the order to `PREPARING`; Reject changes it to `REJECTED`, which is shown to the customer. The alarm continues until the response succeeds, then stops when no other incoming orders are pending.

Customers with Android app notifications enabled can receive order-status notifications that open the relevant tracking screen. The app registers a customer notification token only while Android notifications are enabled and removes it when the customer turns notifications off in system settings.

### Customer Delivery Location

Customers can save multiple addresses labelled **Home**, **Work**, **Hotel**, or **Other**, select one for an order, edit it, and choose a default. The list is stored in `users/{UID}.savedAddresses` as address maps with label, recipient, phone, street, area, apartment, postal code, city, state, delivery instructions, default flag, and optional latitude/longitude. A legacy `users/{UID}.address` is offered as a temporary Home address; saving it into the address book migrates it into the saved-address list. In the full-page address editor, customers can use **Use current location** to capture GPS and attempt reverse geocoding, or open **Pin address on map**. The map shows the device location as a blue dot and keeps a fixed pin at the map center; panning moves the selected point, and the recenter control returns to the device location. Checkout uses the selected saved address and no longer offers a separate location-refresh action that could replace its saved pin. The app saves `deliveryLatitude` and `deliveryLongitude` on both the address and the order. This is a one-time location capture, not continuous tracking. Staff can open the order's saved coordinates in Google Maps directions. This MVP has no separate Driver role or driver app yet, so navigation is currently available from the Staff order screen. Physical-phone verification of permission, reverse geocoding, saved coordinates, and routing remains pending.

The `notifyStaffOfNewOrder` Cloud Function is deployed to the `fursat-restaurants` project in `asia-south2` using Node.js 22. Each Staff device must install the updated app, sign in, allow notifications, and keep its alarm volume audible. Android force-stop, device-specific battery controls, Do Not Disturb, or a muted alarm volume can prevent or silence alerts. Cloud Functions requires the Blaze plan; a one-day Artifact Registry cleanup policy is configured to remove old function images.

### Delivery Radius and Arrival Estimate

The New Ashok Nagar kitchen is configured at **Fursat Restaurant, D-223/11, Block D, New Ashok Nagar, New Delhi** (map point `28.595757, 77.309802`). Siddharth Vihar is configured at **PLOT NO.16 SECTOR 7, Makanpur, Siddharth Vihar, Indirapuram, Ghaziabad, Uttar Pradesh 201009** (map point `28.6556975, 77.4005398`). Each active branch has its own 5 km delivery radius. When Home opens, the app requests the device's current location and shows only the nearest outlet's menu; this one-time location is used on-device and is not saved to the profile. If permission is denied or location is unavailable, the menu falls back to the nearest branch for the saved default delivery address. Checkout independently uses the selected delivery address pin and checks that branch's delivery radius.

The checkout estimate uses a fixed 12-minute average preparation time for every order, plus approximate travel time from the selected outlet to the address. Travel uses a road-distance multiplier and average urban speed; it does not use live traffic or Google route duration. The tracking screen shows an expected arrival time and countdown. When Staff marks an order Ready, arrival is recalculated from that time using the travel estimate.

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
7. Admin reviews the read-only order list; Staff manage kitchen order statuses.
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
- Combined Cart / Checkout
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
| `cookTimeMinutes` | Optional dish preparation estimate retained for menu data; customer delivery estimates currently use a fixed 12-minute preparation allowance |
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
| `deliveryLatitude` / `deliveryLongitude` | Customer's saved delivery map pin |
| `estimatedPrepMinutes` | Cooking estimate snapshot for the order |
| `distanceKm` | Straight-line distance from the configured kitchen |
| `estimatedDeliveryMinutes` | Approximate travel duration based on distance and configured assumptions |
| `estimatedArrivalAt` | Estimated arrival timestamp, recalculated when Staff marks the order Ready |
| `paymentMethod` | `Pay on delivery` or Cashfree online payment |
| `paymentStatus` | Cashfree order payment state, such as `PAID` |
| `createdAt` / `updatedAt` | Operational timestamps |
| `rating` | Optional delivered-order rating |
| `feedback` | Optional private customer feedback |

### Feedback, Payments, and Staff Views

The app stores private feedback and payment method/status information on the related `orders` document. Dedicated `feedback`, `payments`, or `staff` collections can be introduced later if reporting, payment-provider reconciliation, or staffing requirements grow.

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

### Scaling and Traffic Distribution

Cloud Firestore and Cloud Functions for Firebase are managed services. Firestore distributes database traffic; Functions v2 automatically scales instances and routes requests. `firebase/functions/index.js` sets a starting cap of 20 instances per function and concurrency of 40 requests per instance, with no minimum warm instances. This is a cost-conscious starting configuration, not a load test or a capacity guarantee. Each Function now writes a structured `function_execution` log with its name, outcome, and duration; HTTP handlers also include the response status. In Cloud Logging, filter on `jsonPayload.message="function_execution"` to review these events, then create log-based metrics and alerts for errors and elevated duration. Also watch Cloud Run instance counts, 429 responses, and Firebase/Google Cloud billing. Tune the cap to observed demand and budget. Source settings and telemetry take effect only after deploying the Functions.

## Navigation Flow

The app uses one Navigation Component graph and one activity.

- The app starts on Splash, which resolves the current session.
- Signed-out users first reach the phone OTP screen; Staff/Admin can open the email/password screen from its Staff/Admin entry point.
- After customer OTP verification, the app loads `users/{UID}` from Firestore.
- Existing customers continue to Home.
- New customers must enter their name and a complete delivery address before profile creation; the address is saved as the default Home address.
- Staff and Admin users are routed according to their verified Firestore roles.
- Customers open Profile from the top-right button on Home; the Profile screen's **Your orders** shortcut opens order history.
- A floating **View cart** button appears at the bottom of Home when the cart contains items. It opens the combined cart/checkout flow; customers can edit quantities and remove dishes before ordering. It is hidden on Profile and other screens.
- Home opens Food Details.
- Checkout creates an order and opens Order Confirmation.
- Confirmation and Orders open Order Tracking.
- Delivered orders can open Rating & Private Feedback.
- Staff screens open kitchen order details and status controls; Admin Orders opens a read-only order list.

## UI/UX Guidelines

Fursat Restaurants follows a warm, contemporary restaurant visual language inspired by its burgundy-and-cream design reference:

- Warm cream/off-white application background.
- Deep burgundy for the primary brand and calls to action, with soft blush surfaces and restrained gold accents.
- Dark navy/near-black text for readability.
- Rounded cards, inputs, controls, and image surfaces.
- Short fade/slide screen transitions and a subtle press response on Home cards and category chips.
- The customer Home header uses a Profile button and omits the Fursat wordmark and F logo; the fixed bottom navigation bar is replaced by the conditional floating cart button.
- Large food photography where available.
- Clear primary action buttons.
- Consistent spacing, hierarchy, and typography.
- Scrollable layouts adapt to small and large phones, landscape cutouts, gesture navigation, three-button navigation, and the on-screen keyboard.
- System-bar and display-cutout insets keep fixed bottom actions above gesture and navigation bars.
- Explicit loading, empty, error, and success states.
- Confirmation dialogs for destructive actions.

## Firebase Setup

1. Create or select the Firebase project.
2. For development, the current package name is `com.example.fursatrestaurants`. Choose the permanent Play Store application ID before release and register that exact ID as a separate Firebase Android app.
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

## Release signing

Release Kotlin compilation can be checked with `gradlew :app:compileReleaseKotlin`. Creating a release APK or App Bundle is intentionally blocked until the package ID is no longer the sample `com.example.*` ID and Firebase, Maps, and signing configuration are present.

After choosing the permanent application ID and creating an Android upload key, copy `release-signing.properties.example` to the ignored root file `release-signing.properties`. Set `storeFile` to the upload keystore path and fill in `storePassword`, `keyAlias`, and `keyPassword`. Keep both the properties file and keystore out of version control, and back up the upload key securely. Configure the Maps key restriction for the final package ID and upload certificate SHA-1, and download a matching `app/google-services.json` before building.

Then generate the Play upload bundle with `gradlew :app:bundleRelease`. The resulting bundle must still be reviewed and uploaded through Play Console; a successful local build does not complete policy declarations, testing requirements, or store review. New apps and updates currently need to target API 36 or higher for Google Play submission; this project targets API 37. [Google Play target API requirements](https://support.google.com/googleplay/android-developer/answer/11926878?hl=en-en). Personal developer accounts created after November 13, 2023 may also need a closed test with at least 12 opted-in testers for 14 continuous days before production access. [Google Play testing requirements](https://support.google.com/googleplay/android-developer/answer/14151465?hl=en-en).

## Development Roadmap

The core customer, Staff, Admin, cloud menu update, and order-status happy paths have been manually exercised in earlier app versions; these checks predate some latest checkout, offer, layout-inset, and scaling changes. The Staff new-order alert function is deployed, and the app includes Accept/Reject actions and a ringing notification; this response flow and alarm behavior still need a device test with notification permission enabled. Checkout supports saved addresses with recipient choice, Home/Work/Hotel/Other labels, area/locality, full address, optional Google Maps link, and contact details. Customers can manage saved addresses from Profile or combined Cart/Checkout. Current-location lookup attempts reverse geocoding so the address text can be reviewed and corrected; Android geocoding depends on the device/network and can return no result, while map coordinates remain available. New customer signup requires city, area, and a complete delivery address and saves it as the default Home address. Android test sources have not been compiled or run, and the newest APK has not yet been installed for physical-device verification. Play Store publishing is currently deferred.

The customer Profile screen groups order shortcuts, address book, payment settings, and account information. The bottom of the Profile screen displays the app version name from Gradle (`1.1.0`; version code `2`). Update `versionName` in `app/build.gradle.kts` for a new displayed version. A dedicated My Addresses screen is shared between Profile and combined Cart/Checkout. Add/edit opens a full-page address editor with separate City and State fields, address details, recipient information, current-location capture, and manual pin selection in an in-app Google map. Customers can add or edit addresses, set a default, and select one for the current order; placed orders retain an address snapshot. Checkout shows only the selected address and its Home/Office/Hotel/Other tag. Add a Google Maps key to the ignored root `maps-secrets.properties` file (`MAPS_API_KEY=...`) and enable Maps SDK for Android before using the map picker. Restrict the key to the Android app package `com.example.fursatrestaurants` and the signing certificate SHA-1 used for the build. Address lookup/autocomplete is not configured. Payment settings include Cashfree online payment and Pay on Delivery; notification preferences open Android's app notification settings. About, privacy, help, and appearance currently show concise in-app information; a dedicated customer support channel and additional appearance modes are not configured.

## Cashfree Payment Integration (Sandbox)

- The Android checkout sends the proposed order to the authenticated `createOrder` callable in `asia-south2`. Firebase sign-in and a customer profile are required for every order. The backend checks current menu prices, branch availability, stock, delivery range, and totals, then writes a sanitized order with its payment state. App Check is optional for Pay on Delivery so customers do not need per-device debug tokens; it remains required for Cashfree order creation and payment callables. Firestore rules block direct client order creation. Cashfree API credentials stay in Firebase Secrets and are not stored in the Android app.
- Online checkout creates a `PAYMENT_PENDING` order record so Cashfree can verify the exact order and recover from an interrupted app return. Staff queues and alerts exclude it until the backend confirms a successful payment. A fully failed attempt is marked `paymentStatus = FAILED` and remains retryable; it is never sent to the kitchen. Pay on Delivery orders enter the queue as `RECEIVED` with `paymentStatus = UNPAID`.
- `createCashfreePaymentSession` creates or reuses the Cashfree payment session. The app opens UPI Intent checkout for UPI or Cashfree hosted Web Checkout for cards.
- After the Cashfree screen returns, the SDK callback and checkout resume path verify payment with the backend. The backend also accepts signed Cashfree webhooks and reads Cashfree's payment record to save the actual method (`UPI`, `Card`, etc.). Only a verified `PAID` order transitions to `RECEIVED` and triggers the kitchen alert. COD remains `UNPAID`; online orders show `PAID` after verification.
- A confirmed payment opens Order Confirmation and tracking. Pending payment remains pending and can be checked again; failed/cancelled payment does not become a confirmed kitchen order. Staff rejection is shown in the tracking timeline with its rejection reason.
- Firebase secret names are `CASHFREE_APP_ID` and `CASHFREE_CLIENT_SECRET`; values must never be committed or pasted into documentation. `CASHFREE_ENVIRONMENT` defaults to `SANDBOX`. Keep it there until Cashfree approves production activation.
- Current checkout totals include automatic offers. Deploy both `firebase/functions/index.js` and `firebase/firestore.rules` before testing cloud order placement or online payments so the server validation, order permissions, and app totals use the same rules.
- App Check by payment method: Pay on Delivery order creation does not require an App Check token, but Firebase sign-in and a customer profile are still required. Cashfree order creation and payment callables require App Check.
- Before live release, register `com.fursatrestaurants.app` in Firebase App Check with Play Integrity and add the SHA-256 fingerprint for the certificate that signs the Play-distributed app (the Play App Signing certificate). Confirm the provider settings and live backend enforcement before launch. Debug builds use a local debug token for App Check-protected online payment calls; keep that token private and never include it in a release build.
- Sandbox payment was manually tested. Emulator UPI Intent requires a compatible UPI app; when none is installed, use hosted card checkout for sandbox testing or test intent on a supported physical device.
- Production is deferred. Cashfree onboarding/merchant approval and live API credentials are not complete. The selected Cashfree App onboarding flow asked for a live HTTPS app-store listing. Do not use fake listing links or production keys before approval.

### Remaining Milestones

See **Progress Status → Remaining Work** above for the current device checks, offer/payment deployment, scaling monitoring, outlet rollout, and Play Store preparation tasks.

### Branches, Menus, and Inventory (Implemented; Cloud Rules Verification Pending)

- The customer app resolves the nearest outlet once when Home is first opened for the current app session. Returning from Cart reuses that outlet and keeps the menu ready; reopening the app starts a fresh location lookup.
- The customer Home menu shows only dishes assigned to the outlet nearest the current phone location. If location permission is denied/unavailable, it falls back to the saved default address pin. Checkout selects the order branch from the delivery address pin, checks only that branch's configured radius, and does not fall back to a farther branch.
- New Ashok Nagar and Siddharth Vihar are configured as active branches with separate 5 km delivery radii. If the Siddharth Vihar Firestore record already existed as paused, update and save it in Admin → Branches; local defaults do not overwrite existing cloud records.
- Admins can assign Staff accounts to a branch. Staff order queues and new-order alerts are scoped to that branch. Update/deploy the Firebase Function in `firebase/functions/index.js` for branch-specific background alerts.
- Web portal order acceptance/rejection and KOT printing have been requested but are not implemented in this Android repository. The web portal should use the same Firebase orders as Android so kitchen status and rejection reasons appear in Android tracking. Admin Orders stays read-only; only authorized kitchen staff assigned to the order's branch can accept or reject it. KOT print content should include order/bill number, customer name/contact, delivery address, items with quantities, bill total, and payment status. Use a printer-friendly layout and the browser print dialog; web source and deployment are tracked separately from this Android repository.
- Admins can select which branches carry each dish. The customer menu shows dishes for the branch serving the default saved address.
- Admins and assigned Staff can maintain branch-level portions and low-stock thresholds in Inventory. Admin can use **Set random starting stock** to replace the counts for all dishes assigned to active branches with random values from 6–20 and set their low-stock threshold to 5; the action also marks those branch dishes available on the customer menu. Existing counts are replaced only after confirming the dialog. Inventory highlights items at or below the threshold. A tracked dish is hidden from that branch's customer menu at zero stock, and tracked portions are deducted when Staff accepts an order. Dishes without a stock record remain untracked/unlimited.
- The latest local `firebase/firestore.rules` allows assigned Staff to read a missing stock document only when its ID belongs to their branch. Publish the current rules before testing staff Accept/Reject and cloud inventory updates. Assign existing Staff accounts to a branch; an unassigned account has no branch queue. Confirm each branch's saved pin and radius in Admin → Branches before testing delivery boundaries.
- Inventory currently tracks sellable portions per dish, not raw ingredient quantities or recipes. Live Firebase rule deployment, Function deployment, two-branch device verification, and broader automated tests remain pending.

## Future Improvements

- Production Cashfree activation after merchant approval and live credential setup.
- Rich customer notification preferences and notification-delivery analytics.
- Live delivery tracking with courier location sharing.
- Promo codes, loyalty points, and referral programs (automatic threshold offers are implemented in source).
- Sales analytics and scale testing under measured traffic.
- Restaurant and sales analytics.
- Multi-restaurant ordering across separate restaurant brands.
- Delivery-partner assignment and delivery operations.
- Ingredient-level inventory and scheduled ordering.
- Accessibility and localization.
- Expanded automated test coverage.

## MVP Notes

- Prices are displayed in INR.
- Checkout supports Pay on Delivery and Cashfree sandbox online payments; real customer charges are not enabled.
- GST is calculated at 5%.
- Delivery costs ₹30 at food subtotals up to ₹299; delivery is free above ₹299.
- Flat 10% off applies above ₹399 and flat 20% off above ₹999; only the highest eligible percentage discount applies. Free delivery stacks with the discount.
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
- Debug builds are for testing. A signed release App Bundle has not been prepared; Play Store release remains deferred.
    
