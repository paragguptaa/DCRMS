# DCRMS Viva Questions

Concise answers for examiner questions, grouped by topic. Written for the actual DCRMS
codebase (real class/method names), not generic textbook answers.

## Spring Boot / MVC

**1. What is Spring Boot and why use it here?**
An opinionated framework on top of Spring that auto-configures a web app (embedded
Tomcat, sensible defaults) so you write business logic instead of boilerplate config.
DCRMS uses `@SpringBootApplication` on `DcrmsApplication` as its single entry point.

**2. Explain the MVC flow for filing a complaint.**
`GET /citizen/complaint/new` (CitizenController) → Model gets departments/priorities →
Thymeleaf renders `new-complaint.html`. On submit, `POST /citizen/complaint/new` binds
form fields to method parameters, calls `ComplaintService.submitComplaint(...)`, which
saves via `ComplaintRepository` and redirects to the dashboard (Post-Redirect-Get).

**3. Why `@Controller` for some classes and `@RestController` for others?**
`@Controller` methods return view names (Thymeleaf templates) - used for all the
existing page flows. `@RestController` (new `CitizenComplaintApiController`) returns
data directly as JSON, for the AJAX calls the new-complaint page makes for AI
prediction and duplicate checking.

**4. What does `@RequestParam(required = false)` do, and where did you use it?**
Makes a request parameter optional instead of throwing if missing. Used for the new
optional fields: `image`, `latitude`, `longitude`, `resolutionProof`, etc., since not
every complaint has a photo or GPS coordinates.

## JPA / Hibernate

**5. How is the `Complaint`-`User` relationship modelled?**
Two `@ManyToOne(fetch = FetchType.LAZY)` fields on `Complaint`: `complainant` and
`assignedTo`, both pointing at `User`. Lazy fetch avoids loading the full user graph
unless it's actually accessed.

**6. What did you add for the "duplicate" feature at the entity level?**
A self-referencing `@ManyToOne` field, `duplicateOf`, on `Complaint` - a complaint can
point at another complaint it was filed alongside.

**7. Why `ddl-auto=create-drop`? What's the trade-off?**
It recreates the schema from the entities on every startup - convenient for a student
project/demo (no migration scripts needed), but means data doesn't persist across
restarts. `DataInitializer` re-seeds demo data every time to compensate.

**8. How do you avoid N+1 queries here?**
Lazy associations are only walked when needed. The new `AnalyticsService.getKpis()`
calls `findAll()` once and does all counting/averaging in memory over that single list,
rather than issuing a separate query per statistic.

**9. What's `@PreUpdate` doing on `Complaint`?**
Hibernate lifecycle callback - automatically stamps `updatedAt = now()` just before any
UPDATE, so it doesn't need to be set manually in every service method.

## Security

**10. How does Spring Security know a user's role?**
`CustomUserDetailsService` loads a `User` by username and wraps it as a
`UserDetails`/`GrantedAuthority` with `ROLE_<role>`. `SecurityConfig` then restricts
paths with `hasRole(...)`/`hasAnyRole(...)`.

**11. Why do the new AI/duplicate endpoints need no security config changes?**
They're defined under the existing `/citizen/**` prefix
(`CitizenComplaintApiController` is `@RequestMapping("/citizen/complaint")`), which
`SecurityConfig` already restricts to `hasAnyRole("CITIZEN","ADMIN")`.

**12. How is file access secured (not just anyone can view any complaint's photo)?**
`FileServeController` doesn't serve files from `/static` (which would be world
readable). It streams them through an authenticated endpoint that checks: admin sees
everything, staff only complaints assigned to them, citizens only their own complaints
- checked in `assertCanView()` before any file is read.

**13. What is CSRF and how do the new AJAX calls handle it?**
Cross-Site Request Forgery protection - Spring Security requires a token on
state-changing requests. Thymeleaf forms get it automatically; the new fetch() calls
for prediction/duplicate-check read the token from a `<meta>` tag (added to
`fragments/layout.html`) and send it as a header.

**14. How do you prevent a citizen from marking their own complaint RESOLVED?**
Role-based path restriction: the status-update endpoint lives under `/staff/**` and
`/admin/**`, both blocked to citizens by `SecurityConfig`. Citizens have no update
endpoint at all.

## Image Classification / CNN (Feature 1)

**15. What architecture did you use for image category prediction?**
Java Spring Boot → HTTP call (multipart) → Python Flask service → (real mode) a CNN
built with `tf.keras.Sequential`, or (demo mode) a simple rule/random mock - the two
are clearly separated and labelled with a `demo: true/false` flag in the response.

**16. Why CNN for images rather than a traditional ML classifier?**
CNNs learn spatial hierarchies of features (edges → shapes → objects) directly from
pixels via convolution + pooling layers, which suits image classification far better
than flattening pixels into a traditional feature vector.

**17. What does the "demo mode" actually do, and why have it?**
When `DEMO_MODE=true` (default) or no trained model file exists, the Python service
returns a rule-based guess from the filename plus a random modest confidence, always
flagged `demo: true`. This lets the whole feature be demoed/graded without requiring a
real trained model, without ever claiming a fake result is real.

**18. Why is the AI prediction never forced onto the complaint?**
Because it's an unverified suggestion. The citizen must click "Accept Prediction" to
apply it to the category dropdown; otherwise they choose manually. This is a product
requirement, not just good practice - false predictions must never silently misroute
a complaint to the wrong department.

## Duplicate Detection / Haversine (Feature 2)

**19. Explain the Haversine formula and why it's used here.**
It computes great-circle distance between two lat/lon points on a sphere, accounting
for Earth's curvature - simple trig (`haversineMeters()` in `DuplicateComplaintService`)
that's accurate enough at city scale without needing a full geospatial library.

**20. Why not use distance alone to flag a duplicate?**
Two unrelated complaints (e.g. a pothole and a garbage pile) could occur at the same
spot. The service AND-combines: distance ≤ 50m, same category, active status, AND
description text similarity ≥ threshold - so it's only flagged when everything lines up.

**21. What text similarity method did you use, and why not something like BERT/LLMs?**
Jaccard similarity over lower-cased word sets (`textSimilarity()`): intersection size /
union size. It's fast, dependency-free, and explainable - appropriate for a student
project where a heavyweight embedding model would be overkill for the actual gain.

**22. What happens if the citizen's complaint really is different despite the warning?**
Nothing is blocked or deleted - the citizen can click "Continue Anyway", and the new
complaint is still saved (with `duplicateOf` set for admin visibility), never silently
rejected.

## Analytics & Forecasting (Feature 4)

**23. How is "average resolution time" computed?**
Over all complaints with a non-null `resolvedAt`, `Duration.between(createdAt,
resolvedAt)` in minutes, averaged, then converted to hours - see
`AnalyticsService.getKpis()`.

**24. What forecasting method did you use, and why?**
Ordinary least-squares linear regression over recent monthly complaint counts
(`np.polyfit` in Python, an equivalent hand-rolled version in
`ForecastClient.linearTrendFallback` for when Python is unreachable). It's simple,
transparent, and appropriate given limited historical data - not a black-box model
that would be hard to justify or explain.

**25. Why show "insufficient data" instead of always producing a forecast?**
Extrapolating a trend from 1-2 data points is statistically meaningless and misleading.
`AnalyticsService.getForecast()` requires at least 3 months of actual complaint
activity before attempting a forecast at all.

**26. How does the dashboard distinguish "actual" from "forecast" data?**
`ForecastView` keeps `actual` and `forecast` as separate lists; the Chart.js line chart
renders them as two datasets - solid line for actual, dashed line (`borderDash`) for
forecast - so nothing is presented as more certain than it is.

## REST API / Java-Python Integration

**27. How does Java call the Python service, and what if it's down?**
Via Spring's `RestClient` (`MlPredictionClient`, `ForecastClient`), calling
`http://localhost:5001/predict-category` and `/forecast`. Both wrap the call in a
try/catch: any failure (timeout, connection refused, bad response) falls back to a
local Java equivalent (demo prediction / linear-trend), so the main app never breaks
because the Python service isn't running.

**28. Why Flask instead of Django or FastAPI for the ML service?**
It's a two-endpoint microservice with no need for an ORM, admin panel, or heavy
framework features - Flask keeps it minimal and easy to read for a student project.

## Validation / Exception Handling

**29. How is file upload validated, and why does it matter?**
`FileStorageService.store()` checks: not empty, under the size limit, extension in an
allow-list (jpg/jpeg/png/webp), MIME type matches an image type, and the filename has
no path-traversal characters (`..`, `/`, `\`). The original filename is never trusted
for storage - a random UUID filename is generated instead. This prevents someone
uploading an executable disguised as an image, or writing outside the upload directory.

**30. How are the new errors surfaced to the user without leaking internals?**
`GlobalExceptionHandler` (`@ControllerAdvice`) catches each custom exception
(`InvalidFileException`, `ResolutionProofRequiredException`, etc.) and returns either a
friendly flash message (redirecting back to the form) for normal page flows, or a small
JSON `{error: "..."}` body for the AJAX endpoints - stack traces are logged server-side
only, never sent to the client.
