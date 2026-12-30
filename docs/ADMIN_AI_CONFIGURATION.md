# Admin AI Configuration

The Admin Portal exposes **AI & Platform → AI Configuration**. The authenticated backend API is:

- `GET /api/v1/admin/ai/config`
- `PUT /api/v1/admin/ai/config`

Non-secret settings are stored in the existing `platform_settings` row `ai_assistant_config`. The API returns only whether a provider key is configured; it never accepts or returns secret values.

## Provider secrets

Configure provider credentials in the backend runtime environment / Cloud Secret Manager, not in the Android app or database:

- `OPENAI_API_KEY` — enables OpenAI Chat Completions.
- `OPENAI_MODEL` — optional server default (defaults to `gpt-6-luna`).
- `GEMINI_API_KEY` — enables Gemini fallback.
- `GEMINI_MODEL` — server default when no model is saved in Admin AI Configuration.

After adding or rotating a secret, restart/redeploy the backend service and confirm the provider status in the Admin screen. Do not commit real keys to GitHub, APK resources, remote config, or platform settings.

## Routing

The customer AI chat and itinerary endpoints use the saved primary provider, then the configured fallback provider, then the existing deterministic itinerary/concierge fallback. Provider calls are server-side. The master AI switch disables provider calls. The daily user limit is read from the saved configuration.

## Safety boundaries

- The model receives travel-planning instructions and is not authoritative for package price, availability, booking state, or payment state.
- Booking and payment confirmation must continue to come from existing backend booking/payment records.
- AI package drafting is only a draft capability; publishing requires an administrator review.
- Provider credentials are never editable or viewable through the public settings response.
- This feature does not enable live payment processing or change existing payment gateway settings.

## Deployment checklist

1. Merge the pull request after CI and Android build pass.
2. Add `OPENAI_API_KEY` to the production backend Secret Manager binding (and retain Gemini key for fallback).
3. Deploy the backend.
4. Install the Android release containing the Admin AI Configuration screen.
5. Open Admin Portal → AI & Platform → AI Configuration, verify provider readiness, save settings, and test a customer chat and itinerary.
6. Confirm deterministic fallback by temporarily selecting Local or using a staging environment with provider secrets absent.

OpenAI requests use bounded `max_completion_tokens`, low reasoning effort for current GPT-6 models, and `store: false`. Verify an existing project key and model entitlement before live rollout. ChatGPT subscriptions do not automatically fund API usage. No billing or paid web-search tool is provisioned by this release.
