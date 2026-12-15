# MMG Signal Lab 2.0

Native Android starter with user-approved MediaProjection capture, a floating overlay,
a cloud analysis API, and server-side signal history.

## Build APK
Push this repository to GitHub. Open Actions → Build MMG Signal Lab APK → Run workflow.
Download the `MMG-Signal-Lab-2-debug` artifact and extract the APK.

## Configure cloud AI
Deploy `backend/` to a Node.js host that supports persistent storage. Set:
- `AI_BASE_URL`: OpenAI-compatible API base URL (without `/chat/completions`)
- `AI_API_KEY`: provider key, stored only as a server secret
- `AI_MODEL`: vision-capable model name
- `DB_PATH`: optional persistent SQLite file path

Then replace `API_BASE_URL` in `app/build.gradle.kts` with your deployed HTTPS URL
and rebuild the APK.

## Current implementation status
- Android project and GitHub Actions APK build workflow included.
- Screen capture requires explicit Android consent each session.
- Capture sends a JPEG every 8 seconds while the service is active.
- Floating assistant currently provides a draggable-ready overlay shell; live signal text
  and authenticated account/session support are follow-on integration tasks.
- Backend persists parsed signal history and exposes `/history`.
- Configure an AI provider before cloud analysis can run.

## Important safety and privacy notes
Screen capture can include private information. Start it only while the intended chart is
visible. Stop monitoring before opening messages, passwords, banking or other sensitive apps.
The app does not execute trades. Signals are estimates and can be wrong.
