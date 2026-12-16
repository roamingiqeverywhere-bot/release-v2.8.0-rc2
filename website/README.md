# RoamingIQ premium web platform

Static Bootstrap 5.3 website intended for Cloudflare Pages. No build step is required; set the Pages build output directory to `website`.

## Runtime configuration

`assets/js/config.js` defaults to the existing RoamingIQ Worker Gateway at `https://roamingiq-worker-gateway.roamingiqindia.workers.dev/api/v1`. After the API custom domain is configured, change this to `https://api.roamingiq.in/api/v1` if desired. The current repository `cloudflare/wrangler.toml` has an empty `UPSTREAM_API_BASE`; the Worker will deliberately return 503 for API forwarding until the deployed Worker environment variable is set to the actual public HTTPS FastAPI origin. Do not guess or commit that origin.

## Existing API integrations

- Public branding: `GET /admin/branding/public`
- Package catalogue: `GET /packages`
- Customer registration/login: `POST /auth/register`, `POST /auth/login`
- Admin login: `POST /auth/admin/login`
- Current user: `GET /auth/me`
- Customer bookings: `GET /bookings`, `POST /bookings`
- Admin reporting and operations: `/admin/reports`, `/admin/bookings`, `/admin/users`, `/admin/operators`
- Admin CMS: `GET/PUT /admin/branding`, `GET/PUT /admin/settings`
- Package management: `GET /packages?include_all_status=true`, `POST /packages`, `PUT /packages/{id}`

The admin portal uses the existing administrator login and bearer token. It does not contain a hardcoded administrator credential.

## Branding and advertisements

The Brand Studio edits the backend's shared app branding configuration (logo URLs, hero content, primary/secondary colours, app background and card colours). Google AdSense configuration is stored in the same platform branding document. Ad rendering requires a valid approved AdSense publisher account, publisher client ID, ad slot IDs and the visitor consent choice where required. The Google-supplied `ads.txt` publisher record must be published at the site root after approval; it is not fabricated by the app.

## Deployment

Cloudflare Pages:
- Framework preset: None
- Build command: leave empty
- Build output directory: `website`
- Root directory: repository root

Configure the custom domain after confirming existing DNS records. Do not replace existing Worker routes or change the production database as part of static-site deployment.

## Known integration boundaries

The current backend exposes platform branding, admin policies, package management and operational endpoints. The UI only invokes APIs that exist in the repository. Direct newsletter persistence, CRM integrations, AdSense account approval, file upload/signing, and any app feature without an existing remote branding hook require separate integration/configuration; the UI does not simulate success for these.


## Validation

The pull request runs the repository's existing backend, Cloudflare Worker and Android CI workflow. The static website is served directly by Cloudflare Pages with no Node build step.
