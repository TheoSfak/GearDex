# GearDex Play Store Listing

## App Details

App name: GearDex

Short description:
Vehicle management for fuel logs, service reminders, expenses, documents, trips, and parking.

Category: Auto & Vehicles

Contact email: theodore.sfakianakis@gmail.com

Ads: No ads

App type: App

Price: Free

## Full Description

GearDex helps you manage your vehicles in one organized garage. Track cars, motorcycles, and ATVs with odometer history, maintenance records, fuel logs, service plans, expenses, documents, and reminders.

Keep your garage up to date with fuel economy calculations, service history, cost analytics, and vehicle health insights. Store important vehicle documents such as insurance, KTEO, road tax, and service receipts in the digital glovebox. Use camera-based receipt scanning to speed up data entry, with OCR handled on device.

GearDex also includes trip logging, parking spot saving, drive sessions, service shop notes, route discovery, local route reviews, and marketplace-style part tracking. The app is designed for everyday vehicle ownership: simple enough for quick fuel logs, detailed enough for long-term maintenance planning.

Key features:
- Vehicle garage for cars, motorcycles, and ATVs
- Fuel, service, expense, and trip logs
- Maintenance reminders and service plans
- Digital glovebox for vehicle documents
- On-device OCR receipt scanning
- Parking saver with optional location support
- Vehicle health score and cost analytics
- Route discovery and local route notes
- Home screen widget
- English and Greek support, with additional app languages included

GearDex can be used offline. Optional cloud sync is available only when configured and enabled by the user.

## Release Notes

Per-locale text lives in `app/src/playstore/play/release-notes/<locale>/production.txt`,
where Gradle Play Publisher reads it. Play caps each language at 500 characters.
See `play-publishing-setup.md` for uploading from the command line.

### 1.6.19 (versionCode 34)

Removed the Ekdromes (Excursions) feature entirely — UI, routes/reviews data, navigation,
and bottom nav entry — to focus on core vehicle-management features.

### 1.6.18 (versionCode 33)

Fix service and fuel log saving during onboarding and when opened without pre-selected vehicle.
Updated onboarding checklist navigation and reactive logs filter.

### 1.6.17 (versionCode 32)

Onboarding checklist on the Garage screen, plus display-cutout handling in
landscape. See the six locale files under `app/src/playstore/play/release-notes/`.

### 1.6.16 (versionCode 31)

Stability update: offline/local-only Firebase handling, safer background
notification permission checks, removal of the destructive migration
fallback, and save/delete navigation stability.

### 1.0 - Initial release

Initial GearDex release.

- Manage cars, motorcycles, and ATVs
- Track fuel, service, expense, and trip history
- Save documents in a digital glovebox
- Scan receipts with on-device OCR
- Create reminders and service plans
- Save parking spots and meter alerts
- View vehicle health and cost insights
- Explore routes and local notes

## Data Safety Draft

Data collection:
Declare data collection if Firebase cloud sync/sign-in is enabled in the Play build. If Firebase is disabled for the submitted build, local-only data generally does not count as collected by the developer, but permissions still need accurate disclosure.

Data types used by app features:
- Personal info: email address, only if optional sign-in/cloud sync is enabled.
- App activity or user-generated records: vehicle logs, service records, expenses, trips, documents metadata, routes, reviews, marketplace listings, only if optional cloud sync is enabled.
- Photos/files: selected by the user for vehicle photos, receipts, or glovebox documents; stored locally unless cloud sync is implemented for those records.
- Location: used for parking and map/navigation features when the user grants permission.

Sharing:
No selling or advertising data sharing.

Security:
Data is stored locally on device. Firebase traffic, if enabled, is encrypted in transit.

Deletion:
Users can delete local app records. Cloud deletion requests can be sent to the developer contact email.

## Content Rating Notes

No violence, gambling, explicit content, or ads. The app is not directed at children.

## Permissions Explanation

Camera:
Used to take vehicle/document photos and scan receipts with on-device OCR.

Location:
Used to save parking spots and support route/navigation workflows.

Notifications:
Used for maintenance reminders and parking meter alerts.

Internet:
Used for optional cloud sync, sign-in, map/navigation intents, or online/community features when configured.
