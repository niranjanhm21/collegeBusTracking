# UI/UX Guide — CollegeBusTracker 2.0

## Design Language
- **Material 3** with cohesive **Light & Dark themes** (`ui/theme/Color.kt`, `Type.kt`, `Theme.kt`).
- **Palette:** Restrained **Navy (`#0F2942`) / Mobility Blue (`#1A64B8`) / Neutral Background (`#F3F6FA`)** in Light Mode and **Slate Navy (`#0B1320` / `#131E2E`)** in Dark Mode.
- **Components (`ui/components/CommonComponents.kt`):**
  - `AppScreenContainer` (edge-to-edge safe, optional back/badge/sign-out header)
  - `InfoCard`, `ActionRowCard`, `SummaryStatCard`, `StatusPill`, `PrimaryActionButton`
  - `FeedbackBanner`, `LoadingCard`, `EmptyStateCard`, `SectionHeader`
- **Status Language:** `FRESH`, `DELAYED`, `STALE LOCATION`, `UNAVAILABLE`, `STOPPED`, `ACTIVE`, `WAITING`, `BOARDED`, `ABSENT`, `RESOLVED`.
- **Safety & Accessibility:**
  - Confirmation dialogs on **End Trip**, **Emergency Dialer (112)**, and **Reset Day**.
  - Color is always paired with explicit text labels.
  - Touch targets meet `>= 48dp` minimum height.
  - No fake live stats on production screens.
