# RoamingIQ 2.5.0 — Stage 1 Visual Gap Audit (User App)

**Authoritative Visual References Used:**
1. `RoamingIQ_Fresh_Start_Implementation_Blueprint` (19-page PDF, Pages 1, 3, 10, & Page 11 Concept Board — 12-screen dark navy + electric orange + teal system).
2. `file_000000000c1c81f99d6d0d0821f9a749_3f348e07.png` — Final Selected Branding & UI Design Board (Mountain Peak + Sun Logo Option 2, Heritage Archway Splash Option 4, Hiker Panorama + Cream Card Login Option 4, Midnight Travel Palette).
3. `RoamingIQ_2.0_Complete_UI_UX_Design_Prompt_ec371e0b.txt` & `Paste_November_20__2026_-_3_53AM_4d3fa873` (approved 5-tab navigation: `Home • Explore • Plan • My Trips • Profile`, Coming Soon preservation for UGC/Buses/Stays, and fresh-start empty catalogue rules).

---

## 0. Shared Design System, Typography & Navigation Chrome

- **Files:** `Color.kt`, `Type.kt`, `Theme.kt`, `CommonComponents.kt`, `RoamingIqLogoComponent.kt`
- **What Currently Exists:**
  - `Color.kt` defines Midnight Travel tokens (`RoamingNavy #172B3A`, `RoamingCard #1E3547`, `RoamingCardSurface #132330`, `RoamingBorder #2A485E`, `RoamingOrange #F28C28`, `VerifiedTeal #2DD4BF`, `RoamingCream #FFF6E9`), plus many legacy color aliases.
  - `Type.kt` defines only a bare `bodyLarge` slot using `FontFamily.Default`.
  - `Theme.kt` dynamically reads `brandingFlow` colors (`primary`, `secondary`, `background`, `surface`), but hardcodes `onSecondary = Color.Black`, `onBackground = Color.White`, `onSurface = Color.White` without wiring `surfaceVariant`, `outline`, `onSurfaceVariant`, or `Shapes`.
  - `CommonComponents.kt` implements `RoamingBottomNavigationBar` (5 tabs: `nav_tab_home`, `nav_tab_explore`, `nav_tab_plan`, `nav_tab_trips`, `nav_tab_profile`) and `EnvironmentStatusBanner` (`environment_indicator_badge`).
- **What Is Missing / Differs Visually:**
  - Missing bundled Google Fonts (`Plus Jakarta Sans` for display/headings/CTAs, `Inter` for body/data/labels) and complete Material 3 `Typography` + `Shapes` scale.
  - `RoamingBottomNavigationBar` uses heavy `BorderStroke(1.dp, BorderMidnight)` all around instead of a subtle top divider, lacks explicit `WindowInsets.navigationBars` padding protection, and shows purple/muddy indicator pills (`0xFF0F3647` / `0xFF3E2313`) rather than clean Midnight Navy + RoamingIQ Orange active pill/highlight matching the PDF board.
  - `EnvironmentStatusBanner` renders as a tall multi-line developer debug card (`~72dp`) at the top of `LoginScreen`, `HomeFeedScreen`, `BookingsScreen`, and `ProfileScreen`, hurting visual polish.
- **Redesign Target:**
  - Install `Plus Jakarta Sans` & `Inter` `.ttf` fonts locally via `font-util` into `res/font/`.
  - Upgrade `Theme.kt` with full M3 color roles & `Shapes`, and add reusable UI primitives (`RoamingCardContainer`, `SectionHeader`, `MoodChipRow`, `SegmentedPillBar`, `CompactEnvironmentPill` preserving all `environment_*` testTags).
  - Polish `RoamingBottomNavigationBar` with top hairline border, safe `navigationBarsPadding()`, and crisp active states while preserving all 5 `nav_tab_*` tags and omitting `Community`.

---

## 1. Splash (`SplashAdventureScreen.kt`)

- **What Currently Exists:**
  - Centered `RoamingIqLogo` + `"RoamingIQ"` / `"Plan Less. Explore More."` text + indeterminate `LinearProgressIndicator` on a solid `MidnightBg` canvas (or optional remote admin image URL).
- **What Is Missing / Differs Visually:**
  - Does not match **Splash Option 4** (Warm India Heritage arch/landscape silhouette with atmospheric gradient depth, crisp Mountain Peak + Sun emblem, tagline pill, and sleek orange/white rounded progress capsule) or Page 11 Screen #1 (`RoamingIQ` centered mountain icon + orange `Plan. Book. Explore.` pill indicator).
- **Redesign Plan:**
  - Bundle a lightweight Heritage Sunrise / Archway WebP background drawable (`< 120 KB`), apply radial/vertical Midnight Navy scrim + Mountain Sun emblem (`RoamingIqLogo`), crisp typographic lockup, and animated determinate orange progress pill.
- **Preserved Backend & Auth Logic:**
  - Keep `RoamingRepository.fetchBrandingConfigFromBackend()`, auto-session validation/refresh, and role-based routing (`ADMIN -> Screen.ADMIN`, `OPERATOR -> Screen.OPERATOR`, `USER -> Screen.HOME` or first-launch Onboarding, else `Screen.LOGIN`).

---

## 2. Onboarding (NEW — Missing Screen)

- **What Currently Exists:**
  - No onboarding flow exists; `SplashAdventureScreen` routes straight to `LoginScreen` when signed out.
- **What Is Missing:**
  - First-launch 3-slide visual Onboarding experience (*1. Discover Curated Destinations • 2. Plan with Grounded AI • 3. Book Packages & Track Trip Expenses*) with Skip / Next / Get Started pill CTA and dot indicators matching Midnight Travel styling.
- **Redesign Plan:**
  - Add `Screen.ONBOARDING` + `OnboardingScreen.kt` shown once when `OnboardingPreferences` flag is unset (without breaking existing test flows that render `LoginScreen` directly or mock splash routing; allow instant Skip to `Screen.LOGIN`).
- **Preserved Logic:**
  - Non-blocking for returning signed-in users and automated Robolectric tests.

---

## 3. Login / Register / Forgot Password (`LoginScreen.kt`, `RegisterScreen.kt`, `ForgotPasswordScreen.kt`)

- **What Currently Exists:**
  - `LoginScreen.kt`: Large `EnvironmentStatusBanner`, optional `Preview/Demo` chips (hidden in Production), `RoamingCream` card with email/password fields, orange `"Sign In"` button, `"Forgot Password?"`, `"Create Account"`, and a heavy bordered `"Staff & Partner Portals"` container with `admin_portal_button` & `operator_portal_button`.
  - `RegisterScreen.kt`: Uses a completely inconsistent *dark navy card + teal border* styling instead of unified auth styling, and declares `confirmPassword` state without an input field.
  - `ForgotPasswordScreen.kt`: Functional reset-request + token-confirmation card on plain navy background.
- **What Is Missing / Differs Visually:**
  - `LoginScreen.kt` lacks **Login Option 4**'s scenic Illustrated Hiker Panorama top banner seamlessly curving into the rounded `RoamingCream` auth sheet, pill-shaped rounded inputs with clean leading icons, and cleaner compact `"Staff & Partner Access"` links at the footer.
  - `RegisterScreen.kt` & `ForgotPasswordScreen.kt` visually clash with `LoginScreen.kt`.
- **Redesign Plan:**
  - Add a compact scenic Hiker/Mountain header illustration (`< 120 KB` WebP) at the top of the auth flow curving into a unified elevated auth card (`RoamingCream` or matching high-contrast surface for Login/Register/Forgot), add `confirmPassword` input on Register, convert developer banner into a sleek compact top status pill (retaining all `environment_*` testTags and Production isolation rules — no demo/preview/gateway UI in Production).
- **Preserved Backend & Tags:**
  - Preserve `RoamingRepository.loginWithBackend`, `registerWithBackend`, `requestPasswordResetDetailed`, `confirmPasswordResetBackend`, Google/Firebase Auth hooks, plus all tags (`login_email_input`, `login_password_input`, `login_submit_button`, `admin_portal_button`, `operator_portal_button`, `register_name_input`, `register_email_input`, `register_mobile_input`, `register_password_input`, `terms_checkbox`, `register_submit_button`, `"Create Account"` text).

---

## 4. Home (`HomeFeedScreen.kt`)

- **What Currently Exists:**
  - Overcrowded Top Bar with `RoamingIqLogo` + **5 circular icon buttons** (`Notifications`, `Saved`, `home_ai_assistant_button`, `Chat`, `home_support_button`), tall `EnvironmentStatusBanner`, heavy `OutlinedTextField` search box, 4-tile quick row (`category_packages`, `Activities`, `Group Trips`, `Custom Trips`), large promo banner, horizontal destination/package/activity carousels (empty-looking headers when DB lists are empty), and a cluttered 3-button `"Launching Soon"` card at bottom.
- **What Is Missing / Differs Visually:**
  - Differs sharply from **Page 11 Screen #2 (Home Quick Access)**:
    - Greeting header (`"Hi, <FirstName>"` + `"Where do you want to go next?"`) with clean top-right icons (keeping `home_ai_assistant_button`, `home_support_button`, notifications & saved cleanly arranged without squishing brand title).
    - Sleek pill search bar (`"Search destinations, packages..."`).
    - **3x2 Quick Access Grid** (`Plan Trip AI`, `Packages` [`category_packages`], `Itineraries`, `Destinations`, `Transport`, `Stays`).
    - Compact **Featured Trip Horizontal Card** (thumbnail + title + price + circular orange `>` button) that cleanly adapts or shows a curated Fresh-Start CTA card when Packages/Activities in PostgreSQL are 0.
    - **"Picked for your mood ✨"** interactive mood filter chips (`Beach`, `Adventure`, `Nature`, `Relax`) filtering displayed destinations live!
- **Preserved Backend & Tags:**
  - Preserve `fetchDestinationsFromBackend()`, `fetchPackagesFromBackend()`, `fetchActivitiesFromBackend()`, `fetchBookingsFromBackend()`, `fetchBrandingConfigFromBackend()`, and required tags (`category_packages`, `home_ai_assistant_button`, `home_support_button`, and 5 `nav_tab_*`).

---

## 5. Explore (`ExploreScreen.kt`)

- **What Currently Exists:**
  - Plain `TopAppBar("Explore India")` + inline `OutlinedTextField` + filter chips (`All`, `Beach`, `Forts`, `Hill`, `Spiritual`) at `36.dp` height (`< 48.dp` touch target) + vertical destination cards packed with 3 rows of metadata and a top-right star chip.
- **What Is Missing / Differs Visually:**
  - Differs from **Page 11 Screen #3 (Explore Destinations)**:
    - Pill category chips (`48.dp` min touch height) with vibrant `RoamingOrange` active state and subtle `RoamingCard` + border inactive state.
    - Cleaner 16:10 photo hero cards with subtle bottom gradient scrim, minimalist 2-line hierarchy (Title + concise `"State • From ₹X"` meta), circular **Heart/Wishlist toggle** (`>= 48.dp` tap target) pinned bottom-right, and a styled Fresh-Start / Filter Empty State card.
- **Preserved Backend & Tags:**
  - Preserve `fetchDestinationsFromBackend()`, `toggleSavedItemWithBackend()`, `"Explore India"` heading, and `explore_filter_summary` tag.

---

## 6. Destination Details (`DestinationDetailScreen.kt`)

- **What Currently Exists:**
  - Long vertical scroll mixing default `ScrollableTabRow`, `surfaceVariant.copy(alpha = 0.5f)` boxes, `OutlinedCard`, and multi-button bottom bar.
- **What Is Missing / Differs Visually:**
  - Differs from **Page 11 Screen #5 & PDF Spec**:
    - Needs full-bleed Hero gallery header with translucent back & bookmark pills, title + state + rating + cost-per-day badge.
    - Sleek `SegmentedPillBar` (`Overview`, `Highlights`, `Itinerary`, `Stays & Food`) using Midnight Navy / Orange pill styling.
    - Empty catalogue sections (when e.g. packages/stays in DB are 0) should degrade gracefully with a clean prompt to customize or browse instead of awkward empty gaps.
    - Pinned bottom bar with crisp price summary + single bold orange primary CTA (`View Full Itinerary` / `Plan This Trip`) meeting `48.dp+` touch standards.
- **Preserved Backend & Logic:**
  - Keep `fetchPackagesFromBackend()`, `fetchStaysFromBackend()`, `fetchActivitiesFromBackend()`, `toggleSavedItemWithBackend()`, itinerary access check, and navigation callbacks.

---

## 7. AI Trip Planner & Itinerary View (`ItineraryPlannerScreen.kt`, `TravelAssistantChatView.kt`, `PlannedItineraryScreen.kt`)

- **What Currently Exists:**
  - `ItineraryPlannerScreen.kt` defaults straight into `TravelAssistantChatView` (`currentViewMode = 0`) — looking like a standard chat feed — while manual form fields sit inside a secondary mode.
  - `PlannedItineraryScreen.kt` uses flat `Day 1` / `Day 2` chips and boxed lock card without timeline connectors.
- **What Is Missing / Differs Visually:**
  - Missing **Page 11 Screen #6 (AI Trip Planner)** centerpiece:
    - Glowing purple/teal AI emblem + *"Tell us your travel plan and we'll create a personalized itinerary"* header.
    - Mode switcher pill at top: **`Plan Builder`** (structured form default) vs **`AI Concierge`** (`TravelAssistantChatView` RAG chat).
    - Stacked raised-navy icon rows inside the Plan Builder: **Destination**, **Travel Dates / Duration**, **Travelers**, **Budget**, plus 3-column **Travel Mood** selector (`Relax`, `Adventure`, `Party`) and full-width orange `+ Generate Itinerary` CTA triggering the grounded itinerary/chat flow.
  - `PlannedItineraryScreen.kt` should adopt **Page 11 Screen #5**: segmented pills (`Overview`, `Itinerary`, `Inclusions`), stacked raised-navy Day Cards with vertical timeline nodes (`TimelineStep` pattern), and clean ₹99 Direct UPI unlock / Membership upgrade prompt.
- **Preserved Backend & Logic:**
  - Keep live `/api/v1/ai/...` knowledge-grounded itinerary & chat API, `saveItineraryWithBackend()`, `checkItineraryAccess()`, `DirectUpiPaymentDialog`, and all existing testTags.

---

## 8. My Trips & Booking Details (`BookingsScreen.kt`, `BookingDetailsScreen.kt`)

- **What Currently Exists:**
  - `BookingsScreen.kt` uses top tabs filtering by *category* (`"All"`, `"Packages"`, `"Activities"`), displays `EnvironmentStatusBanner` at top, buries Trip Expenses in a tiny TopAppBar text action, and uses `36.dp` card icon buttons (`< 48.dp`).
  - `BookingDetailsScreen.kt` has a solid timeline & price breakdown, using plain `Divider` and generic spacing.
- **What Is Missing / Differs Visually:**
  - Differs from **Page 11 Screen #11 (My Trips)**:
    - Status-based top segmented tabs (`Upcoming`, `Ongoing`, `Completed`, `All`).
    - Active/Featured Trip Hero Card showing destination thumbnail, dates, and live status badge (`Confirmed` in Teal / `Awaiting Reconciliation` in Amber).
    - **4 crisp full-width raised-navy navigation rows** matching Screen #11:
      1. `Trip Details & Voucher >`
      2. `Manage Booking & Invoice >`
      3. `Trip Expenses & Split >` (elevated directly into the core flow!)
      4. `Support & Travel Help >`
    - Styled Fresh-Start empty state when a newly registered user has 0 bookings.
- **Preserved Backend & Tags:**
  - Preserve `fetchBookingsFromBackend()`, `"My Trips"` heading, `DirectUpiPaymentDialog`, `BookingDetailsScreen` timeline + `PdfReportHelper` invoice download + cancellation APIs.

---

## 9. Trip Expenses (`TripExpensesScreen.kt`)

- **What Currently Exists:**
  - Displays 3 summary stat boxes (`Total Spent`, `My Share`, `Owed`) and a plain list of expense cards + add dialog.
- **What Is Missing / Differs Visually:**
  - Completely missing **Page 11 Screen #7 (Trip Detail Expense Tracking)**:
    - Trip Header + `Overview • Expenses • Participants` segmented pills (viewing Overview/Donut summary, itemized Expenses list, and per-person split Participants breakdown).
    - **Custom Jetpack Compose `Canvas` Donut Chart** breaking down real backend expenses by category (`Stay`, `Travel`, `Food`, `Activities`, `Others`) with color-coded legend pills and center total readout.
    - 3-metric budget header (`Total Budget`, `Total Spent`, `Remaining`).
    - Pinned bottom dual action bar: **`+ Add Expense`** (Orange) + **`Share Report`** (Teal, wired to existing safe CSV/PDF share helper).
- **Preserved Backend & Logic:**
  - Preserve all `RoamingRepository` backend expense CRUD & split calculation endpoints (`fetchTripExpensesFromBackend`, `addTripExpenseWithBackend`, `deleteTripExpenseWithBackend`).

---

## 10. Supporting User App Screens (Part of Page 11 Concept Board)

- **Packages (`PackagesScreen.kt`) — Screen #4:** Redesign top filter pills into `All • Group Trips • Custom Trips • Solo` segmented tabs; card layout with bold duration pill, organizer verified badge, group capacity bar, and `48.dp` orange `"Book Now"` CTA; clean Fresh-Start empty state with CTA to `CustomTripRequestScreen` when PostgreSQL packages = 0.
- **Membership & Credits (`MembershipPlansScreen.kt`) — Screen #9:** Replace stacked vertical plan boxes with Reference Screen #9's **3-column compact tier selector** (`Monthly`, `6 Months` *"Save 17%"*, `Lifetime` *"Best value"*) + comparison perks panel + **`My Credits`** balance card + orange `Upgrade Now` CTA, retaining `membership_plans_screen` and `"RoamingIQ Memberships"` title.
- **Profile & Settings (`ProfileScreen.kt`) — Screen #12:** Centered avatar emblem (keeping `profile_avatar_display` with **no click action** per UGC policy test!), user name + email + Verified/Membership pill, sleek **4-row main menu list** (`Saved Trips`, `Trip Credits` with green count badge, `Membership`, `Help & Support`), compact environment/gateway status row in Settings, and `"RoamingIQ v2.5.0 (Build 4)"` footer.
- **Custom Trip / Saved / Notifications / Support / Coming Soon:** Apply unified Midnight Card + `RoamingBorder` styling, `Plus Jakarta Sans`/`Inter` typography, and `48.dp` minimum touch targets while keeping all existing `*_coming_soon_screen`, `*_coming_soon_badge`, and support/notification testTags untouched.

---

## Stage 1 Sign-Off Summary

- **Screens Audited:** All 19 User App files & shared theme system inspected (`Color.kt`, `Theme.kt`, `Type.kt`, `CommonComponents.kt`, `RoamingIqLogoComponent.kt`, `SplashAdventureScreen`, `LoginScreen`, `RegisterScreen`, `ForgotPasswordScreen`, `HomeFeedScreen`, `ExploreScreen`, `DestinationDetailScreen`, `ItineraryPlannerScreen`, `TravelAssistantChatView`, `PlannedItineraryScreen`, `PackagesScreen`, `BookingsScreen`, `BookingDetailsScreen`, `TripExpensesScreen`, `MembershipPlansScreen`, `ProfileScreen`, `CustomTripRequestScreen`, `SavedItemsScreen`, `NotificationsScreen`, `SupportCenterScreen`, `ComingSoonScreen`, plus `MainActivity.kt` & `RoamingIQ250FrontendAcceptanceTest.kt`).
- **Remaining Stages:**
  - **Stage 2:** Redesign User App + Build + Test + Screenshot Verification
  - **Stage 3:** Redesign Admin CMS (10+ views) + Build + Test + Verification
  - **Stage 4:** Redesign Operator App (10 views) + Build + Test + Verification
  - **Stage 5:** Cross-app consistency, adaptive insets/layouts & final APK (`< 32 MiB`) verification
