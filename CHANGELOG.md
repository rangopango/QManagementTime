# Changelog

All notable changes to this project. Newest first. Versions follow [Semantic Versioning](https://semver.org).

## [QNow 2.6.0] — 2026-12-08

Run QNow from your phone.

### Added
- QNow Team hub (team accounts): 📊 Overview with shops, customers, tokens, shop takings, bookings and no-shows, plus charts for each day and busy hours, top shops and Cash/UPI split
- 🏪 Shops: every shop's status, rating, tokens and takings; tap to call the owner
- 👥 Customers: everyone who joined, newest first
- 🛡️ Team: who is on the QNow team
- Period chips (today / 7 / 30 / 90 days), bots hide/show and refresh

### Changed
- Firestore rules: team accounts can read profiles, shop owner details and the team list (read-only)

## [QNow 2.5.1] — 2026-12-04

### Added
- QNow Team hub (team accounts): every shop offer with an on/off switch, customers' help requests with replies, ads and sponsored shops
- Notifications on team phones for new help requests and new shop offers

### Changed
- Shop offers go live straight away (no waiting for approval)

## [QNow 2.5.0] — 2026-12-04

One tap and done: built for barbers who don't read.

### Added
- Done = tap your own face (shops with 2+ barbers): finished and counted for that barber in one tap
- Summary: each barber's customers and money; busy-hours graph (red = rush, green = quiet)
- One-tap walk-in token (✎ for name and service if wanted)
- Offer card on the Queue page; offer idea cards send in one tap; offers show on the shop's page (no notifications)
- "Same as last time?" one-tap rebook on the customer's home screen
- "New booking request" said out loud on the shop's phone
- Offers can run from 1 to 30 days

### Changed
- Team tab: barbers and their work photos together (was Staff + Gallery)
- Visible ✗ and ✋ on waiting customers instead of a hidden menu; one-tap ✗ for booking requests
- Gallery photos save in one tap

## [QNow 2.4.0] — 2026-12-04

### Changed
- AI looks: every style is described the way a professional barber would cut it (lengths, where a fade starts, how the top is styled), so the picture matches the name; the free AI follows it more firmly
- Bigger token numbers in the waiting list and on the barber's queue
- Barber: new Bookings tab for requests (approve one by one) and confirmed bookings, with a red ❗ count when requests wait; the Queue page shows only the chair and the line
- Barber: offers, loyalty card and UPI moved from the bottom bar to Profile
- One plain, easy-to-read font everywhere; slightly larger text

## [QNow 2.3.1] — 2026-12-03

### Added
- Look Studio: 📸 Selfie and Photos buttons side by side, so every phone shows both; Selfie opens QNow's own camera, always the front one
- "Your booking here" on a shop's page: date, time, and ✅ confirmed or ⏳ waiting
- 🙋 "I can come earlier": a booked customer tells the barber they're free now; the barber can call them in when a chair is free
- Prototype version 2: henna / mehndi artists, manicure & pedicure, bridal & makeup, artisans

### Changed
- App download almost halved (87 MB → 48 MB)
- Scissors on a shop only snip while it's open

## [QNow 2.3.0] — 2026-12-03

Book ahead, both sides agree.

### Added
- Book for later with a month calendar, up to a year ahead (each shop picks 2 weeks to 1 year); times grouped morning / afternoon / evening
- Booking requests: the customer sends a request, the barber taps Approve or kindly says "Can't make it" (already booked, closed that day, can't make it); the customer is notified either way. Shops can switch on auto-accept
- Reminders for confirmed bookings: the evening before, the morning of the day, an hour before and at the time
- Fair line: bookings show in the real order with everyone's wait; a booked customer more than 10 minutes late doesn't hold up the line, and goes next after tapping ✋ I'm here (or the shop taps Arrived)
- Waits show a clock time ("your turn ≈ 4:50 PM")
- Gallery for shops: photos of their best looks, tagged with the barber; customers see "Our work" and can book that barber
- Shop settings for booking: on/off, how far ahead, chairs for bookings, auto-accept
- "Get token now" and "Book for later" buttons, clear in words and pictures
- The 🔋 bar is one big button with a friendly explanation; missed calls and skipped turns say when the phone wasn't letting QNow run; Profile shows "Keep QNow running"

### Fixed
- Calendar pictures show the real date (the 📅 emoji always showed "July 17")
- A cancelled booking time can be booked again
- Average wait in Summary no longer counts bookings made days ahead

## [QNow 2.2.2] — 2026-12-01

### Added
- Shops get a notification for every new customer booking: 🎟️ a token for now, or 📅 a time for later (walk-ins they add themselves don't ring)
- The shop's call screen shows "Calling…" until the customer's phone really rings, and warns when it doesn't ring (QNow closed, out of date or offline there)
- Customers see a 🔋 Allow card on their token screen, so their phone doesn't close QNow and calls can ring

## [QNow 2.2.1] — 2026-12-01

### Added
- Profile → App version: tap to check for updates any time, with a clear answer (new version, up to date, or no internet)
- When a new version is out, Profile shows "Update available" with a green NEW badge, even after tapping Later

## [QNow 2.2.0] — 2026-12-01

Book ahead.

### Added
- Book for later: pick a day (up to 2 weeks ahead) and a free time from a calendar; confirmed straight away
- Bookings show as 📅 date and time, with an "Upcoming bookings" list in My tokens and a cancel option
- Shops see "Coming bookings" on the queue screen and can cancel one
- At the booked time, the booked customer goes to the next free chair; walk-in wait times count upcoming bookings
- Only about half the chairs can be booked at once, so walk-ins always keep chairs

## [QNow 2.1.2] — 2026-12-01

### Added
- In-app updates: QNow shows a big green Update button when a new version is out, downloads it, checks it, and opens Android's installer
- The token screen tells customers the shop may call them in QNow

### Changed
- During a call, Speaker turns green when on and Mute turns red, so they're clear without reading

## [QNow 2.1.1] — 2026-12-01

### Fixed
- Calls from a shop no longer pile up: only one call rings at a time, a second call while you're already talking is turned away, and the shop can't start a second call by tapping again
- Incoming calls ring whenever the app is running, even when your phone's clock is off

## [QNow 2.1.0] — 2026-12-01

The seller update.

### Added
- Seller tabs: Queue, Summary, Offers & rewards, Staff and Profile
- Summary: today's earnings (cash and UPI), customers served, no-shows, average wait, busiest time, per-barber totals, and history for 7 / 30 / 90 days, 1 year or all time
- Staff: add barbers with photos of their work; customers can pick a barber when booking
- Shop offers on the home screen (checked by QNow before they go live), with views and taps
- Loyalty stamp card (e.g. every 10th visit free) and a "time for your next visit" reminder after 4 weeks
- UPI: customers pay the shop from their own UPI app; the shop marks each visit Cash or UPI
- In-app voice calls from the shop to a customer, without sharing phone numbers
- Token numbers called out loud in the app's language, and a full-screen TV / wall display
- QR door poster and web page so walk-ins can get a token without the app (web page goes live separately)
- "You're next!" alert

### Changed
- Big "You are on a break / You are closed" notice on the shop's queue screen; Closed asks before switching
- Customers can still book while a shop is on a break
- Add chairs straight from the queue screen with + and −
- Tokens from earlier days no longer show as live, send alerts or block a new booking

## [QNow 2.0.0] — 2026-11-25

Version 2.

### Added
- Look Studio: free in-app AI looks (hair, beard, colour) on your own photo; selfie uses the front camera
- Multi-service booking with total time and price
- "How to get there" route card with walk/bike/car times, leave-by time and navigation
- Your own photo pin on the map
- 23 languages (English + 22 official Indian languages), right-to-left for Urdu, Kashmiri and Sindhi
- Targeted promos and sponsorship (audience, area, dates), Ads manager for the QNow team
- Profile, family and helpline screens

### Changed
- My tokens redesigned with a live ticket card and day-grouped history
- Tokens from earlier days now show as expired

## [QNow 1.1.1] — 2026-11-24

### Changed
- Connected to the live QNow Firebase project: sign-in, shops and live queues now work in the published APK.

## [QNow 1.1.0] — 2026-11-24

Runs on free tiers. Phone OTP and Google sign-in are unchanged.

### Changed
- Map: Google Maps replaced by OpenStreetMap (osmdroid). No API key or billing needed.
- Shop photos: stored as compressed JPEGs in Firestore instead of Firebase Storage (max 6 per shop, small thumbnail for lists).
- Alerts: the 15-minute, 5-minute and your-turn alerts now come from the customer's phone, which follows the token live with a silent position notification.

### Removed
- Firebase Storage, Cloud Messaging and Cloud Functions

## [QNow 1.0.0] — 2026-11-23

A complete rebuild of the app as **QNow** (`com.sabil.qnow`).

### Added
- Customer and Business roles chosen at first login and locked afterwards
- Sign-in with phone OTP or Google
- Customer home: promo carousel, live token card, favourites with live queue counts, AI Style Try-On placeholder
- Explore map with nearby businesses, status-coloured pins, category filter and area search
- Business page: photos, services and rates, hours, live queue (token numbers only), estimated wait, favourite toggle, token booking
- My Token screen with position, people ahead and a live countdown
- Queue alerts at about 15 and 5 minutes and on your turn (Cloud Function + in-app fallback)
- Anonymous ratings and reviews after a completed visit
- Business registration wizard and profile editing
- Live business dashboard: Done · Next, Call next, Add walk-in, No-show with grace countdown, Open / On break / Closed, active chairs
- Firestore and Storage security rules separating public and private data
- Encrypted local storage (Android Keystore), backups disabled, EXIF stripped from photos
- Light and dark themes with a new design system

### Removed
- All code and sample data from QManagementTime

## [QManagementTime 1.0.1] — 2026-11-23

### Fixed
- Start-up crash seen in 1.0 (code optimisation turned off)

### Added
- Crash report screen shown on the next launch after a crash

## [QManagementTime 1.0] — 2026-11-23 — withdrawn

- First public demo with sample salons and queues. Crashed on launch on some phones.
