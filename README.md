<div align="center">

<img src="docs/assets/qnow-banner.svg" alt="QNow — Your place in line, live." width="100%" />

<h3>Live queue management for barbers, salons and parlours.<br/>Built to grow into car washes, clinics and any business with a line.</h3>

<p>
  <a href="https://github.com/rangopango/QManagementTime/raw/main/downloads/QNow-2.6.0.apk"><img src="https://img.shields.io/badge/Download-QNow%202.6.0-5B3DF5?style=for-the-badge&logo=android&logoColor=white" alt="Download QNow 2.6.0" /></a>
</p>

<p>
  <a href="https://github.com/rangopango/QManagementTime/stargazers"><img src="https://img.shields.io/github/stars/rangopango/QManagementTime?style=social" alt="Star QNow on GitHub" /></a>
</p>

<p><b>⭐ Like QNow? Tap the Star button at the top of this page. It helps more shops find it.</b></p>

<p>
  <img src="https://img.shields.io/badge/version-2.6.0-5B3DF5" alt="Version 2.6.0" />
  <img src="https://img.shields.io/badge/Android-8.0%2B-3DDC84?logo=android&logoColor=white" alt="Android 8.0+" />
  <img src="https://img.shields.io/badge/Kotlin-2.4-7F52FF?logo=kotlin&logoColor=white" alt="Kotlin" />
  <img src="https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4?logo=jetpackcompose&logoColor=white" alt="Jetpack Compose" />
  <img src="https://img.shields.io/badge/Firebase-Auth%20%C2%B7%20Firestore-FFCA28?logo=firebase&logoColor=black" alt="Firebase" />
  <img src="https://img.shields.io/badge/Maps-OpenStreetMap-7EBC6F?logo=openstreetmap&logoColor=white" alt="OpenStreetMap" />
  <img src="https://img.shields.io/badge/DI-Hilt-FF7A59" alt="Hilt" />
</p>

<p>
  <a href="#-download">Download</a> ·
  <a href="#-features">Features</a> ·
  <a href="#-how-the-queue-works">How the queue works</a> ·
  <a href="#-privacy--security">Privacy</a> ·
  <a href="#-architecture">Architecture</a> ·
  <a href="#-build-it-yourself">Build</a> ·
  <a href="#-version-history">Versions</a>
</p>

</div>

---

## ✨ Why QNow

Waiting rooms waste everyone's time. With QNow, customers book a token from their phone, watch the queue move in real time, and get a nudge when it's time to head over. Businesses run the whole line from one screen — including walk-ins who don't have the app.

> [!NOTE]
> **Early release.** The download connects to the live QNow service. To run your own copy, see [Build it yourself](#-build-it-yourself).

## 📥 Download

| | |
|---|---|
| **Latest** | [**QNow 2.1.0**](https://github.com/rangopango/QManagementTime/raw/main/downloads/QNow-2.1.0.apk) |
| **Size** | 67.9 MB |
| **Requires** | Android 8.0 (Oreo) or newer |
| **SHA-256** | `DEFC9D6A6E56D0C688E166B291801F37A5F54D1D0AAD7287929CE8C5FE4BA845` |

1. On your Android phone, tap the download link above.
2. Open the downloaded file. If Android asks, allow your browser to **install unknown apps**.
3. Tap **Install**, then open **QNow**.

QNow isn't on Google Play yet, so Android may warn you before installing. Older versions are in the [version history](#-version-history).

## 🚀 Features

<table>
<tr>
<th width="50%">👤 For customers</th>
<th width="50%">🏪 For businesses</th>
</tr>
<tr valign="top">
<td>

- **Home** with a promo banner carousel (managed from Firestore), your live token, and starred favourites with their live queue counts
- **Explore map** of nearby shops with colour-coded open / break / closed pins, plus search for any other area
- **Shop page** with photos, services and rates, opening hours, the live queue (token numbers only) and an estimated wait
- **Book a token** in one tap
- **My Token**: your number, position, people ahead and a live countdown
- **Alerts** at about 15 minutes, about 5 minutes, and when it's your turn, plus a live position notification
- **Anonymous ratings and reviews** after a completed visit
- **AI Style Try-On** entry point *(coming soon)*

</td>
<td>

- **Guided registration**: owner details, shop, map pin, photos, services with rates and times, opening hours, chairs and a no-show grace period
- **Live dashboard** showing who's in each chair and who's waiting
- Big **Done · Next** button that completes a customer and calls the next in one tap
- **Add walk-in** for customers without the app
- **No-show** with a grace countdown, then an automatic skip
- **Open / On break / Closed** switch, and active-chair control
- **Edit** profile, services, rates and hours at any time

</td>
</tr>
</table>

**Design.** A violet brand colour with a warm coral accent and mint for "go", in light and dark themes, with a consistent spacing scale, rounded cards, animated token numbers, shimmer loading and friendly empty states.

## ⏱ How the queue works

- **Sequential tokens.** Each business numbers its tokens 1, 2, 3… and restarts every day at its own local midnight.
- **No duplicates, ever.** A token is issued in a Firestore transaction, and its document ID is `{day}-{number}`. The security rules only allow a token when the business's counter moves forward by exactly one in the same write, so two people can never hold the same number, even with a modified app.
- **Wait estimates.** QNow simulates the chairs: each chair is busy for the remaining time of whoever is in it, and each waiting customer takes the chair that frees up first, using the average time of the service they booked. With one chair this is simply the sum of the services ahead; with more, it's spread across the active chairs. Estimates update live whenever the queue changes, and count down between changes.
- **Real time.** Every screen listens to Firestore directly, so a tap on the business dashboard shows on every customer's phone within a moment.
- **Alerts without a server.** While a customer holds a token, the phone itself follows the queue live and shows a silent notification with their position. It raises the 15-minute, 5-minute and your-turn alerts, and stops by itself when the token is done.

## 💸 Runs on free tiers

QNow is designed to cost nothing to run at small scale:

| Need | How | Cost |
|---|---|---|
| Live database | Cloud Firestore | Free tier: 50k reads and 20k writes a day |
| Sign-in | Google sign-in + phone OTP | Google is free. OTP: first 10 texts a day free, then about $0.07 each in India (needs a billing account) |
| Map | OpenStreetMap | Free, no key |
| Shop photos | Compressed JPEGs stored in Firestore | Inside the Firestore free tier |
| Alerts | On the customer's phone | Free, no server |

## 🔒 Privacy & security

Privacy was the first design constraint, not an afterthought.

| Data | Who can read it |
|---|---|
| Token numbers and status | Any signed-in user, **with no customer details** attached |
| Who holds a token | Only the business owner and that customer |
| Business owner name and phone | Only the owner. The phone goes public only if the owner turns it on |
| Your role, favourites, tokens | Only you |
| Reviews | Public, but **no name** is stored |

- Public and private data live in **separate collections**, enforced by strict [Firestore rules](firebase/firestore.rules).
- The role you choose is **locked** after first login.
- Local data is encrypted with **AES-256-GCM** using a key held in the **Android Keystore**, and app backup is turned off.
- Shop photos are re-encoded before saving, which **removes GPS and camera EXIF data**.
- No personal data is written to logs.

## 🧱 Architecture

```
app/src/main/java/com/sabil/qnow
├── domain/          Pure Kotlin: models, repository interfaces, WaitEstimator, day keys
├── data/            Firebase implementations, encrypted SecureStore, location, live token tracker
├── di/              Hilt modules
└── ui/              Compose screens + ViewModels (auth, customer, business), theme, components
firebase/            Firestore security rules and indexes
```

**MVVM with clean architecture:** screens observe `StateFlow`s from Hilt-injected ViewModels, which depend only on domain interfaces. The domain uses generic terms (`Business`, `Service`, `QueueToken`), so new business types are a new `BusinessCategory` rather than a rewrite.

| Layer | Technology |
|---|---|
| UI | Jetpack Compose, Material 3, Navigation (type-safe routes), Coil |
| State | ViewModel, Kotlin Coroutines & Flow |
| DI | Hilt |
| Backend | Firebase Auth (phone OTP + Google), Cloud Firestore |
| Maps | OpenStreetMap (osmdroid), Fused Location, Android Geocoder, GeoFire geohash queries |

## 🛠 Build it yourself

**Requirements:** Android Studio (with its bundled JDK), Android SDK 37 and a Firebase project. No map key is needed.

1. **Firebase.** Create a project at the [Firebase console](https://console.firebase.google.com) and add an Android app with package name `com.sabil.qnow`. Add your debug and release SHA-1/SHA-256 fingerprints (needed for phone auth and Google sign-in).
2. Enable **Authentication → Google** (free) and **Phone** (needs the Blaze billing plan; the first 10 texts a day are free). Then create a **Firestore** database.
3. Download `google-services.json` into `app/`. It's git-ignored and never committed.
4. **Deploy rules and indexes** with the [Firebase CLI](https://firebase.google.com/docs/cli):
   ```bash
   firebase deploy --only firestore
   ```
5. Build: `./gradlew assembleDebug`. Run tests: `./gradlew testDebugUnitTest`.

**Promo banners** are documents in the `promos` collection with `title`, `subtitle`, `ctaLabel`, optional `imageUrl` and `targetBusinessId`, `priority` and `active: true`. Until there are any, the home screen shows built-in placeholder banners.

## 🗺 Roadmap

- [x] AI Style Try-On: preview styles on your own photo (Look Studio, 2.0.0)
- [x] Sponsored banners from businesses (2.0.0)
- [ ] Car washes, clinics and other business types
- [ ] Google Play release

## 📦 Version history

The newest version is always first. Tap a version to see what changed and download it. Every older version stays here, so you can always go back.

<details open>
<summary><b>QNow 2.6.0</b> · latest · December 2026</summary>

<br/>

- **Run QNow from your phone**: the QNow Team hub now has 📊 Overview (shops, customers, tokens, shop takings, charts), 🏪 Shops (tap to call the owner), 👥 Customers and 🛡️ Team
- **Today / 7 / 30 / 90 days**, bots hide/show, refresh

**[⬇ Download QNow 2.6.0](https://github.com/rangopango/QManagementTime/raw/main/downloads/QNow-2.6.0.apk)** · Android 8.0+ · SHA-256 `1F8E1A7CF43FE8603698BFE1F023ED2CCE6518FF95CAA3FAB2EDA9A51520D540`

</details>

<details>
<summary><b>QNow 2.5.1</b> · December 2026</summary>

<br/>

- **Shop offers go live straight away**
- **QNow Team hub**: offers on/off, help requests with replies, ads and sponsored shops
- **Team alerts** for new help requests and new offers

**[⬇ Download QNow 2.5.1](https://github.com/rangopango/QManagementTime/raw/main/downloads/QNow-2.5.1.apk)** · Android 8.0+ · SHA-256 `347B226B8870B37A27A334CD51A1513BFCA8BE59BA2808839243586E5413A033`

</details>

<details>
<summary><b>QNow 2.5.0</b> · December 2026</summary>

<br/>

- **One tap and done** for barbers: tap your face to finish a customer, one-tap walk-in, visible ✗ and ✋
- **Each barber's own count and money**, plus a busy-hours graph
- **Offers**: one-tap idea cards, shown on the shop's page, 1–30 days
- **Same as last time?** one-tap rebook for customers
- **Team tab**: barbers and their work together

**[⬇ Download QNow 2.5.0](https://github.com/rangopango/QManagementTime/raw/main/downloads/QNow-2.5.0.apk)** · Android 8.0+ · SHA-256 `BD96BA840A8F0DE6C148960F629493325F13CC0660A660041DFF9FDC18C78959`

</details>

<details>
<summary><b>QNow 2.4.0</b> · December 2026</summary>

<br/>

- **AI looks match their names**: each style described like a pro barber would cut it
- **Bigger token numbers** in the waiting list
- **Bookings tab for barbers**: approve requests one by one, red ❗ when some wait
- **Cleaner Queue page**; offers and loyalty moved to Profile
- **Plain, easy font** everywhere

**[⬇ Download QNow 2.4.0](https://github.com/rangopango/QManagementTime/raw/main/downloads/QNow-2.4.0.apk)** · Android 8.0+ · SHA-256 `66A9B525AF4DB8CEA0E9DC03B624A51ACFC3439774F6ED4D7A1EF44C11775A02`

</details>

<details>
<summary><b>QNow 2.3.1</b> · December 2026</summary>

<br/>

- **Selfie + Photos** in Look Studio on every phone; selfie always uses the front camera
- **Your booking here** shown on the shop's page
- **🙋 I can come earlier**: fill a free chair before your booked time
- **Smaller app**: about 48 MB (was 87 MB)
- **Prototype 2**: henna artists, nails, bridal & makeup, artisans

**[⬇ Download QNow 2.3.1](https://github.com/rangopango/QManagementTime/raw/main/downloads/QNow-2.3.1.apk)** · Android 8.0+ · SHA-256 `DA97BB4E2E78FE448AC3BE6FA1CD01DE250FB15D3D91092F93C8E27EE2B7AB24`

</details>

<details>
<summary><b>QNow 2.3.0</b> · December 2026</summary>

<br/>

- **Book for later**: a month calendar, up to a year ahead
- **Both sides agree**: the customer sends a request, the barber approves or kindly says "Can't make it"; notifications both ways
- **Reminders**: the evening before, that morning, an hour before
- **Fair line**: bookings show in the real order; late bookings don't hold up walk-ins; ✋ I'm here
- **Gallery**: barbers show their best looks; customers book the barber they like
- **Clear buttons**: 🎟️ Get token now · 🗓️ Book for later

**[⬇ Download QNow 2.3.0](https://github.com/rangopango/QManagementTime/raw/main/downloads/QNow-2.3.0.apk)** · Android 8.0+ · SHA-256 `9B1BD4BDB121B4117BE3062282C37CFB41169C31146E998C3A79BCC22EB5C99C`

</details>

<details>
<summary><b>QNow 2.2.2</b> · December 2026</summary>

<br/>

- **New booking alerts for shops**: a notification for every new token 🎟️ or booking for later 📅
- **Clearer calls**: the shop sees "Ringing…" only when the customer's phone really rings, and a 📵 warning if it doesn't
- **Keep QNow running**: customers get a 🔋 Allow button so their phone doesn't close QNow and miss the shop's call

**[⬇ Download QNow 2.2.2](https://github.com/rangopango/QManagementTime/raw/main/downloads/QNow-2.2.2.apk)** · Android 8.0+ · SHA-256 `ABFE5DA6AE228F7406AF2AF8C85767835DD247DFFA37F69007847E210F7265E8`

</details>

<details>
<summary><b>QNow 2.2.1</b> · December 2026</summary>

<br/>

- **Check for updates yourself**: in Profile, tap **App version**. QNow tells you if there's a new version, if you're up to date, or if there's no internet.
- When a new version is out, Profile shows **Update available** with a green **NEW** badge until you update

**[⬇ Download QNow 2.2.1](https://github.com/rangopango/QManagementTime/raw/main/downloads/QNow-2.2.1.apk)** · Android 8.0+ · SHA-256 `76592536B70AF5755EBABC1FC00989D5BF9BB5C48AB590BA65BB64F8FF994ABF`

</details>

<details>
<summary><b>QNow 2.2.0</b> · December 2026</summary>

<br/>

Book ahead.

- **📅 Book for later**: pick a day and a free time from a calendar, up to two weeks ahead. Confirmed straight away.
- Your booking shows as a date and time, with an **Upcoming bookings** list in My tokens
- **Shops** see coming bookings on the queue screen. At the booked time, the booked customer goes to the next free chair.
- Walk-ins always keep chairs: only about half the chairs can be booked at once
- Already on 2.1.2? QNow offers this update by itself

**[⬇ Download QNow 2.2.0](https://github.com/rangopango/QManagementTime/raw/main/downloads/QNow-2.2.0.apk)** · Android 8.0+ · SHA-256 `1E09207FBE61FEE281C9240A83CFC045C67049D4BB9F528296EF00568019735B`

</details>

<details>
<summary><b>QNow 2.1.2</b> · December 2026</summary>

<br/>

QNow now updates itself.

- **In-app updates**: when a new version is out, QNow shows a big green **Update** button. One tap downloads it, then tap **Install**. No need to come back to this page.
- **Easier calls**: Speaker turns green when on and Mute turns red, so they're clear without reading
- The token screen tells customers the shop may call them in QNow

**[⬇ Download QNow 2.1.2](https://github.com/rangopango/QManagementTime/raw/main/downloads/QNow-2.1.2.apk)** · Android 8.0+ · SHA-256 `0AA4DDD2B94558C9F39330C3BEB034B432EE2A78558F2E7334713AEA4CE323FE`

</details>

<details>
<summary><b>QNow 2.1.1</b> · December 2026</summary>

<br/>

A fix for in-app calls.

- Only one call rings at a time, so you no longer have to decline the same shop several times
- A shop can't ring you again while you're already talking

**[⬇ Download QNow 2.1.1](https://github.com/rangopango/QManagementTime/raw/main/downloads/QNow-2.1.1.apk)** · Android 8.0+ · SHA-256 `EAB48CCA65947B6CC6539632813B07A2E8B47F486FAB771D4E87335C6A11AB60`

</details>

<details>
<summary><b>QNow 2.1.0</b> · December 2026</summary>

<br/>

The seller update: everything a shop needs in one app.

- **Seller tabs**: Queue, Summary, Offers & rewards, Staff and Profile
- **Earnings summary**: today's cash and UPI totals, customers served, no-shows, busiest time, per-barber totals, and history up to all time
- **Staff**: add barbers with photos of their work; customers can choose who cuts their hair
- **Loyalty card**: stamps for every visit (for example, every 10th haircut free) and a "time for your next visit" reminder
- **Pay by UPI** from the customer's own UPI app, straight to the shop
- **In-app calls**: the shop can call a customer without either side seeing a phone number
- **Voice calling and TV screen**: numbers are called out loud, and a big "Now serving" board for the shop wall
- **QR door poster** so walk-ins can get a token
- **Shop offers** on the home screen, plus a big, clear Break / Closed notice for busy staff

**[⬇ Download QNow 2.1.0](https://github.com/rangopango/QManagementTime/raw/main/downloads/QNow-2.1.0.apk)** · Android 8.0+ · SHA-256 `183A7D2DF0F1D5CF6795E2280D9058C7FD1E901D0F5A8EEA6D30E3104F1361B4`

</details>

<details>
<summary><b>QNow 2.0.0</b> · November 2026</summary>

<br/>

Version 2: a big update for customers, shops and the QNow team.

- **Look Studio**: pick hair, beard and colour styles and see a realistic AI look on your own photo, free and in the app (selfie opens the front camera)
- **Book several services at once**, with total time and price
- **How to get there**: road route on a map, travel time by walk, bike or car, when to leave, and one-tap navigation
- **My tokens** redesigned: live ticket card and a day-by-day history; old tokens now show as expired
- **You on the map**: your photo pin shows where you are among nearby shops
- **23 languages**: English plus all 22 official Indian languages (Hindi, Bengali, Assamese and more)
- **Targeted ads and sponsorship** for men, women or everyone, by area and dates; targeting happens on your phone only
- Profile, family members and helpline screens

**[⬇ Download QNow 2.0.0](https://github.com/rangopango/QManagementTime/raw/main/downloads/QNow-2.0.0.apk)** · Android 8.0+ · SHA-256 `DEFC9D6A6E56D0C688E166B291801F37A5F54D1D0AAD7287929CE8C5FE4BA845`

</details>

<details>
<summary><b>QNow 1.1.1</b> · November 2026</summary>

<br/>

First build connected to the live QNow service: sign-in, shops and live queues now work.

**[⬇ Download QNow 1.1.1](https://github.com/rangopango/QManagementTime/raw/main/downloads/QNow-1.1.1.apk)** · Android 8.0+ · SHA-256 `E2CD480C54DC83378096BEA9887DCD817293E510280E982CB25B42FD0E3F4520`

</details>

<details>
<summary><b>QNow 1.1.0</b> · November 2026</summary>

<br/>

Runs on free tiers: no map key, no paid storage and no server needed.

- Map switched to **OpenStreetMap**: free, no API key
- Shop photos stored as compressed images in Firestore (up to 6 per shop)
- Queue alerts now come from the customer's own phone, with a live position notification
- Phone OTP and Google sign-in kept

**[⬇ Download QNow 1.1.0](https://github.com/rangopango/QManagementTime/raw/main/downloads/QNow-1.1.0.apk)** · Android 8.0+ · SHA-256 `C4E4EBBF1DA85FAA7CC4EA42A7391108172A2766E452DCE9FE4CA0E1CC98A56C`

</details>

<details>
<summary><b>QNow 1.0.0</b> · November 2026</summary>

<br/>

A complete rebuild under a new name and package (`com.sabil.qnow`). It installs as a new app alongside the old QManagementTime.

- Customer and business roles, phone OTP and Google sign-in
- Live queues on Firestore with transaction-safe token numbers
- Map with nearby shops and area search, favourites, promo carousel
- Business registration, live dashboard, walk-ins, no-show grace period
- 15-minute, 5-minute and your-turn alerts
- Anonymous ratings and reviews
- Strict security rules separating public and private data
- New design system with light and dark themes

**[⬇ Download QNow 1.0.0](https://github.com/rangopango/QManagementTime/raw/main/downloads/QNow-1.0.0.apk)** · Android 8.0+ · SHA-256 `530AA8EA9EBB29BE9669682DF32505802DD8C8B18489436F91C64828F0584A85`

</details>

<details>
<summary><b>QManagementTime 1.0.1</b> · legacy · November 2026</summary>

<br/>

The earlier offline demo app (sample salons and queues, no accounts or server).

- Fixed a start-up crash seen in 1.0
- Added an on-screen crash report

**[⬇ Download QManagementTime 1.0.1](https://github.com/rangopango/QManagementTime/raw/main/downloads/QManagementTime-1.0.1.apk)** · Android 8.0+ · SHA-256 `65A0595A5608E99DE8B7BF6A24C8A1473E303761354F709AB7201E667B7D1F76`

</details>

<details>
<summary><b>QManagementTime 1.0</b> · withdrawn</summary>

<br/>

First public demo. Withdrawn because it crashed on launch on some phones; use 1.0.1 or later instead. No download is offered.

</details>

See [CHANGELOG.md](CHANGELOG.md) for the full history.

## ⭐ Support QNow

QNow is free. If it saves you time in a queue, or helps your shop:

- **Star** this project (the ⭐ button at the top of the page)
- **Share** it with a barber, salon or parlour you visit
- **Tell us** what to add next by opening an [issue](https://github.com/rangopango/QManagementTime/issues)

---

<div align="center">
<sub>Made with Kotlin and Jetpack Compose · © 2026 QNow</sub>
</div>
