# RailGuard

**Real-Time Rail Disruption Watchdog & Multi-Leg Alternative Route Engine (Kotlin Android + AWS Serverless)**

![Kotlin](https://img.shields.io/badge/Kotlin-Android%20Jetpack%20Compose-7F52FF?logo=kotlin&logoColor=white)
![AWS SAM](https://img.shields.io/badge/AWS%20SAM-Python%203.13%20%7C%20Lambda-FF9900?logo=amazonaws&logoColor=white)
![Amazon DynamoDB](https://img.shields.io/badge/Amazon-DynamoDB%20(TTL%20Cache)-4053D6?logo=amazondynamodb&logoColor=white)
![EventBridge](https://img.shields.io/badge/AWS-EventBridge%20(5m%20Poller)-FF4F8B?logo=amazoncloudwatch&logoColor=white)
![Material 3](https://img.shields.io/badge/UI-Material%203%20Olive%20%2F%20Sage-4B5D3F)

RailGuard eliminates guesswork on multi-leg Indian Railways journeys by validating every train, stop sequence, and boarding weekday against live schedule telemetry with zero fake delays or hardcoded route fallbacks. When a train runs late or threatens a downstream connection, an automated AWS EventBridge watchdog and on-demand recovery engine compute real, connection-safe alternatives ranked strictly by earliest actual arrival time.

---

## Key Features

- **Strict Train & Boarding-Weekday Validation:** Queries live schedules via `GET /trains/{train_number}` (`GET /trains/validate?train_number=...`), verifying train existence, ordered stops (`To` strictly after `From`), and valid boarding weekdays at the passenger's boarding station shifted by `(stop.day - 1)` from the train's `running_days`. Invalid station pairs, stop orderings, or off-day dates are rejected with `400 Bad Request`.
- **Date-Aware Live Polling (No Fake Delays):** Future-dated legs (`journey_date > today (IST)`) remain `SCHEDULED` (`Upcoming`, `0` delay) without triggering false alerts. Every 5 minutes, `WatchdogPollerFunction` on AWS EventBridge polls live RailCore status only for legs running today (`journey_date == today (IST)` and not already `REROUTED`/`COMPLETED`), automatically computing recovery routes when live delay reaches `>= 45` minutes.
- **Boarding-Station Delay & ETA Metrics:** Parses live station-level timings from RailCore to expose both current-station delay (`current_delay_minutes`) and boarding-station projections (`boarding_delay_minutes`, `boarding_delay_estimated`, `estimated_boarding_time`) across trip APIs and the Android dashboard.
- **Dynamic Multi-Leg Alternative Engine (2, 3, 4+ Legs):** On-demand `GET /trips/{trip_id}/legs/{leg_index}/alternatives` calculates `earliest_boarding_time` from the previous leg's real scheduled/live arrival plus a **20-minute transfer buffer** (`leg_index > 0`), discards already-departed, cancelled, short-terminated, or unavailable (`404`) candidates, ranks strictly by earliest live ETA (direct before transfer), and returns an explicit `basis` explanation citing actual departure, delay, and ETA savings.
- **Earthy Olive-Green / Sage Native Android UI:** Built in Kotlin + Jetpack Compose Material 3 (`#F4F6F1` sage-cream background, `#FFFFFF` cards, `#4B5D3F` → `#33412B` olive buttons, `#B5653A` terracotta accents, Plus Jakarta Sans typography) with dynamic multi-leg inspection, inline per-leg refresh, automatic scroll-to-results when checking connecting legs, and non-redundant per-leg action buttons.

---

## System Architecture

```mermaid
flowchart LR
    App["Android App (Kotlin + Jetpack Compose)"] -->|"HTTPS JSON (Retrofit + OkHttp)"| APIGW["API Gateway (/Prod, ap-southeast-2)"]
    APIGW --> ApiFn["RailGuardApiFunction (Python 3.13 Lambda)"]
    ApiFn --> TripsDB["DynamoDB TripsTable (PAY_PER_REQUEST)"]
    ApiFn --> CacheDB["DynamoDB TrainCacheTable (TTL Cache)"]
    ApiFn -->|"X-RailCore-Key"| RailCore["RailCore Live API (ir.railcore.tech/v1)"]

    EB["Amazon EventBridge (rate 5 minutes)"] --> PollerFn["WatchdogPollerFunction (Python 3.13 Lambda)"]
    PollerFn --> TripsDB
    PollerFn --> CacheDB
    PollerFn -->|"Today IST Legs Only"| RailCore
```

---

## API Endpoints Reference

**Live Base URL (`RetrofitClient.BASE_URL`):** `https://stkgwg0rc9.execute-api.ap-southeast-2.amazonaws.com/Prod`

| Method | Path | Purpose |
| :--- | :--- | :--- |
| `GET` | `/health` | Service health check returning `{"status": "ok", "service": "railguard-api"}`. |
| `GET` | `/trains/validate?train_number=...` | Validates train number and returns official name, `running_days`, and ordered stops with shifted `valid_boarding_days`. |
| `GET` | `/trains/{train_number}` | Path-parameter variant returning the validated train schedule and stop list (`404` if unknown). |
| `POST` | `/trips` | Creates a single- or multi-leg trip after strict validation of train existence, ordered stops, and boarding weekday. |
| `GET` | `/trips` | Lists all tracked trips sorted by `updated_at` descending. |
| `GET` | `/trips/{trip_id}` | Fetches trip details, attaches live/cached status and boarding metrics for active legs, and keeps future legs `SCHEDULED`. |
| `GET` | `/trips/{trip_id}/legs/{leg_index}/alternatives` | Computes connection-aware upcoming alternatives for any leg (`0, 1, 2, ...`) timed after the previous leg arrives + 20m buffer. |
| `POST` | `/trips/{trip_id}/select-route` | Persists `selected_route` for `{"route_id": "...", "leg_index": 0}` and marks that leg `REROUTED`. |

*(Internal chaos testing route `POST /trips/{trip_id}/simulate-delay` remains available in `template.yaml` / `app.py` for backend API testing and is intentionally omitted from the passenger UI.)*

---

## Repository Structure

```text
railguard-aws-kotlin/
├── backend/
│   ├── template.yaml                  # AWS SAM blueprint (Python 3.13 Lambdas, API Gateway, DynamoDB, EventBridge)
│   └── hello_world/
│       ├── app.py                     # RailGuardApiFunction HTTP handlers & strict trip/weekday validation
│       ├── poller.py                  # WatchdogPollerFunction (5-minute IST journey-day live status poller)
│       ├── railcore_client.py         # RailCore v1 client, DynamoDB TTL caching & boarding delay metrics
│       ├── routing_engine.py          # Real-data ETA alternative ranker & transfer-buffer cutoff calculator
│       ├── train_catalog.py           # Stop/schedule fallback helpers for train lookup when live cache misses
│       ├── common.py                  # DynamoDB Decimal helpers, IST date utilities & weekday shifting
│       └── requirements.txt           # Python runtime dependencies (requests)
└── android/
    ├── build.gradle.kts
    └── app/
        ├── build.gradle.kts           # Compose BOM, Material 3, Retrofit/OkHttp/Gson, Coroutines, JUnit
        └── src/
            ├── main/
            │   ├── AndroidManifest.xml
            │   └── java/com/railguard/app/
            │       ├── MainActivity.kt
            │       ├── data/
            │       │   ├── model/RailGuardModels.kt
            │       │   ├── remote/RailGuardApiService.kt
            │       │   ├── remote/RetrofitClient.kt
            │       │   └── repository/RailGuardRepository.kt
            │       └── ui/
            │           ├── components/RailGuardComponents.kt
            │           ├── screens/
            │           │   ├── AddTripScreen.kt        # Validated multi-leg trip builder & Saved Trips tab
            │           │   ├── TripStatusScreen.kt     # Timeline, boarding ETA stats, dynamic leg alternatives & auto-scroll
            │           │   └── PlanDetailScreen.kt     # Step-by-step connecting plan breakdown & route selection
            │           ├── state/RailGuardUiState.kt
            │           ├── theme/
            │           │   ├── Color.kt                # Olive-green / sage palette
            │           │   ├── Theme.kt
            │           │   └── Type.kt                 # Plus Jakarta Sans typography
            │           └── viewmodel/RailGuardViewModel.kt
            └── test/java/com/railguard/app/
                └── RailGuardViewModelTest.kt           # JUnit + Coroutines ViewModel, Gson & multi-leg unit tests
```

---

## Setup, Build & Deployment

### Backend (AWS SAM — Python 3.13)

Ensure AWS CLI credentials and SAM CLI are configured, and keep secrets strictly outside version control (`backend/.env` is ignored via `backend/.gitignore`).

```powershell
cd backend
sam validate
sam build
sam deploy --guided --parameter-overrides RailCoreApiKey=<YOUR_KEY>
```

### Android (Kotlin + Jetpack Compose)

Set `JAVA_HOME` (Java 17+) or open `android/` in Android Studio:

```powershell
cd android
$env:JAVA_HOME = "C:\Program Files\Android\Android Studio\jbr"
.\gradlew.bat assembleDebug testDebugUnitTest
```

To install and run on a physical Android device:

1. Open the `android/` directory in Android Studio (or connect a device with USB debugging enabled).
2. Run the `app` configuration on your connected device (`minSdk 26`, `targetSdk 36`), or install the built debug APK at `android/app/build/outputs/apk/debug/app-debug.apk`.

---

## Testing Summary

- **Android Unit Tests (`.\gradlew.bat assembleDebug testDebugUnitTest`):** 5 passing JUnit tests in `RailGuardViewModelTest` (`tests="5" skipped="0" failures="0" errors="0"`, backed by `FakeRailGuardRepository`):
  - `gsonOmittedRunningDaysAndValidBoardingDays_doesNotThrowNpe`: Verifies Gson null-safety when optional schedule arrays omit keys.
  - `boardingWeekdayValidation_rejectsWrongDay_andFutureTripIsScheduled`: Verifies stop-shifted boarding weekday checks and confirms future-dated trips remain `SCHEDULED` with `0` delay.
  - `todayDelayedTrip_showsLiveAlternatives_andSelectsPlan`: Verifies live disruption alternatives loading, plan detail inspection, and `REROUTED` selection.
  - `boardingMetricsAndLeg2Alternatives_loadSelectAndHandleEmptyMessage`: Verifies `currentDelayDisplay` / `boardingDelayDisplay` formatting, `LegAlternativesResponse` null-safety, Leg 2 selection, and empty-state `recoveryMessage` handling.
  - `fourLegJourney_alternativesForLeg3FocusesLeg3HidesDuplicateButtonAndSelectsPlan`: Verifies a 4-leg trip where checking alternatives for Leg 3 immediately focuses Leg 3, hides the redundant Leg 3 button while keeping Leg 2 and Leg 4 available, increments scroll trigger state, and routes `select-route` for `leg_index = 2`.
- **Backend Validation & Live Smoke Checks:** Verified `sam validate` and `sam build` (`Python 3.13`), single-definition handler verification for `_handle_get_leg_alternatives` in `backend/.aws-sam/build/RailGuardApiFunction/app.py`, and live RailCore API / `compute_boarding_metrics` verification filtering out unavailable (`404`), cancelled, short-terminated, and already-departed trains.
