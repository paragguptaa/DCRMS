# DCRMS - Digital Complaint Redressal Management System

A Spring Boot + Thymeleaf web application for citizens to file civic complaints and for
staff/admins to track and resolve them, now extended with AI/Data-Science features:
AI-assisted category prediction, geographic duplicate detection, resolution-proof
enforcement, and an analytics/forecasting dashboard.

## 1. Overview

Citizens file complaints against civic departments (Water Supply, Electricity, Roads,
Sanitation, Health, Education, General). Staff (assigned per-department) work complaints
through a status lifecycle; Admins manage users, assignment, and now analytics.

## 2. Architecture

```
Citizen / Staff / Admin (browser)
        |
   Thymeleaf UI  (server-rendered HTML, shared design system in fragments/layout.html)
        |
   Spring MVC Controllers (@Controller, role-namespaced: /citizen, /staff, /admin, /auth)
        |
   Services (business logic, transactional)
        |
   Spring Data JPA Repositories
        |
   H2 (in-memory) database

   Spring Boot  <---HTTP--->  Python ML/DS microservice (ml-service/, optional)
                                 - image category prediction
                                 - complaint-volume forecasting
```

The Python service is **optional at runtime** - if it's not running, the Java side
falls back to local demo/heuristic logic automatically (see Section 8).

## 3. Technologies

- Java 21, Spring Boot 3.2.3 (Web, Security, Data JPA, Thymeleaf, Validation)
- H2 in-memory database
- Thymeleaf + a hand-built CSS design system (no frontend framework)
- Python 3 + Flask + NumPy/Pandas (+ optional TensorFlow) for `ml-service/`
- JUnit 5 + Mockito + Spring Security Test for tests

## 4. Existing Functionality (preserved as-is)

- Citizen / Staff / Admin roles with Spring Security form login (BCrypt passwords)
- Complaint submission, department-based routing, status lifecycle
  (SUBMITTED -> UNDER_REVIEW -> IN_PROGRESS -> RESOLVED/CLOSED/REJECTED)
- Complaint assignment, timeline/history of updates, citizen feedback/rating
- Admin dashboards, staff dashboards, public ticket tracking
- Demo data seeded on every startup (H2 is `create-drop`)

## 5. New Functionality Added

### Feature 1 - AI Image Category Prediction
Citizens can optionally upload a photo when filing a complaint. It's sent to
`POST /citizen/complaint/predict-category`, which calls the Python ML service (or a
demo fallback) and returns `{category, confidence, demo}`. The citizen sees the
suggestion and can **Accept** it (maps onto the existing department dropdown) or
**ignore it and pick manually** - it is never forced.

### Feature 2 - 50m Duplicate Complaint Detection
Before final submit, `POST /citizen/complaint/check-duplicate` checks active complaints
(SUBMITTED/UNDER_REVIEW/IN_PROGRESS) in the same category within a configurable radius
(Haversine distance) **and** with similar description text (Jaccard word-set similarity).
If a match is found, the citizen sees the existing ticket, distance, and status, and can
either view it or continue filing anyway (`duplicateOf` is recorded either way for
admin visibility).

### Feature 3 - Resolution Proof Required
A complaint can no longer move to `RESOLVED` without an uploaded proof image + a
resolution description. This is enforced in `ComplaintService.updateStatus(...)` itself
(`ResolutionProofRequiredException`), so it can't be bypassed from any controller.

### Feature 4 - Analytics & Forecasting
A new `/admin/analytics` dashboard: KPI cards (total/pending/in-progress/resolved/
duplicates/avg. resolution time/resolution rate), category pie chart, monthly trend bar
chart, and a forecast chart that clearly separates **actual** history from a
**forecast** (from the Python service, or a transparent local linear-trend fallback).
With fewer than 3 months of real complaint activity, it honestly says
*"Insufficient historical data for reliable forecasting"* instead of guessing.

## 6. Database Changes

All additions are new nullable columns on the existing `Complaint` entity (no new
tables, no existing columns touched):

| Field | Type | Purpose |
|---|---|---|
| `latitude`, `longitude` | Double | Geo-coordinates for duplicate detection |
| `imagePath` | String | Citizen's uploaded issue photo (storage key, not a raw path) |
| `predictedCategory`, `predictionConfidence` | String, Double | AI suggestion (advisory only) |
| `duplicateOf` | ManyToOne -> Complaint | Set if citizen continued past a duplicate warning |
| `resolutionProofPath` | String | Staff-uploaded proof photo |
| `resolutionDescription` | String | What was done to resolve it |

## 7. APIs Added

| Method | Endpoint | Auth | Purpose |
|---|---|---|---|
| POST | `/citizen/complaint/predict-category` | CITIZEN, ADMIN | AI category suggestion from an image |
| POST | `/citizen/complaint/check-duplicate` | CITIZEN, ADMIN | Nearby-duplicate check before submit |
| GET | `/files/complaint/{id}/image` | owner/assigned staff/admin | Streams the complaint photo |
| GET | `/files/complaint/{id}/resolution-proof` | owner/assigned staff/admin | Streams the resolution proof |
| GET | `/admin/analytics` | ADMIN | Analytics + forecast dashboard |

All new endpoints sit under the existing `/citizen/**` / `/admin/**` prefixes, so the
existing `SecurityConfig` role matchers already protect them - no security config
changes were needed.

## 8. ML/DS Service Setup

See `ml-service/README.md` for full detail. Quick version:

```bash
cd ml-service
pip install flask numpy pandas
python app.py          # runs on http://localhost:5001, DEMO_MODE=true by default
```

Configured on the Spring Boot side via `application.properties`:
```properties
dcrms.ml.service-url=http://localhost:5001
dcrms.ml.demo-mode=true
```
If the service isn't running, prediction/forecast calls fall back to local logic
automatically - the app still works.

## 9. Running the Application

```bash
mvn spring-boot:run
```
Visit `http://localhost:8080`. Demo accounts (seeded fresh on every restart):

| Role | Username | Password |
|---|---|---|
| Admin | admin | admin123 |
| Staff (Water) | staff_water | staff123 |
| Staff (Electricity) | staff_elec | staff123 |
| Citizen | rahul | citizen123 |
| Citizen | sunita | citizen123 |

H2 console: `http://localhost:8080/h2-console` (JDBC URL `jdbc:h2:mem:dcrmsdb`, user `sa`, no password).

## 10. Demo Flow (5-10 min)

1. **Login as citizen (rahul)** -> "File New Complaint" -> upload a photo named e.g.
   `pothole.jpg` -> AI suggestion appears ("Road Damage", demo-labelled) -> Accept it.
2. Click "Use My Current Location" (or type in lat/lon via browser devtools if geolocation
   is blocked) -> submit. If a similar complaint already exists nearby, the duplicate
   warning appears - show "View Existing Complaint" and "Continue Anyway".
3. **Login as staff (staff_water / staff123)** -> open an assigned complaint -> try
   setting status to RESOLVED without uploading proof -> blocked with a clear message ->
   upload an image + description -> now it resolves.
4. **Login as admin** -> Analytics -> walk through KPI cards, category pie chart, monthly
   trend, and the forecast chart (point out the actual-vs-forecast distinction).

## 11. Testing

```bash
mvn test
```
- `DuplicateComplaintServiceTest` - Haversine distance, text similarity, end-to-end match logic
- `FileStorageServiceTest` - file validation edge cases (size, type, path traversal, empty file)
- `RoleAccessTest` - citizen/staff blocked from admin paths, including the new `/admin/analytics`

## 12. Future Improvements

- Train a real CNN once a labelled image dataset is available (see `ml-service/datasets/README.md`)
- Move `AnalyticsService`'s in-memory aggregation to SQL `COUNT`/`AVG` queries if the
  complaints table grows large
- Support multiple photos per complaint (would need a child `ComplaintAttachment` entity)
- Pagination on complaint list views
