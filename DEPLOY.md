# Deploying DCRMS to Render

1. Push this folder (the one containing `pom.xml`, `Dockerfile`, `render.yaml`) to a GitHub repo.
   Do not commit `target/` or `uploads/`.
2. In Render: **New > Blueprint**, pick the repo. It reads `render.yaml` and creates the
   web service plus a Postgres database.
3. Wait for the first build (several minutes). Open the `onrender.com` URL.

## Things to know
- Demo logins are seeded on first start only (admin / admin123, staff_water / staff123,
  rahul / citizen123). Change the admin password after first login, or edit DataInitializer
  before deploying anything public.
- Free web services sleep when idle, so the first request after a pause is slow.
- Free-tier disk is ephemeral: uploaded images are lost on redeploy/restart. For permanent
  storage, attach a Render persistent disk (paid) mounted at /app/uploads, or move uploads
  to S3/Cloudinary.
- Free Postgres on Render has had an expiry limit; check current plan terms.
- The Python ML service is not deployed. The app uses demo-mode predictions and the built-in
  linear forecast. Real CLIP predictions need a separate service with ~2 GB+ RAM; deploy
  ml-service separately, then set DCRMS_ML_SERVICE_URL and DCRMS_ML_DEMO_MODE=false.
