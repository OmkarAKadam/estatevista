# EstateVista V2 inquiry response and unified navigation

Follow-up to the [authenticated workspace redesign](ESTATEVISTA_AUTHENTICATED_REDESIGN.md), worked on `stage-9-testing-deployment`.

## Inquiry response

The agent’s inquiry detail has a **Reply to inquiry** button above the lifecycle controls. It opens the matching thread or creates it before navigating directly to the existing composer. It gives the agent distinct feedback when the property or accounts are ineligible, when the request can be retried, or when the thread belongs to a different historical agent. Authorized inquiry list and detail views show buyer and assigned-agent display names while retaining stable IDs for existing internal actions.

`POST /api/v1/inquiries/{inquiryId}/conversation` accepts the inquiry as its only context. The server resolves the participants and property, verifies that the requesting agent is recorded on that inquiry, and checks the accounts under lock. The recorded agent can reopen their thread after the property changes status or assignment if both participants are eligible. A new thread requires a published property whose current primary agent matches the inquiry. A different historical conversation returns a conflict without exposing its identifier or content.

Both creation routes lock the property before the participants, and both use the existing buyer/property uniqueness constraint. New threads initialize both read positions and record the initiating actor. Creation and message sending leave the inquiry’s lifecycle independent. Existing session, CSRF, WebSocket membership, message persistence, and buyer notification behavior remain in use. The controller and service exclude unrelated agents and administrators from participant operations. There is no migration.

## Unified navigation

The site navbar uses one shared authentication-aware component across public and workspace pages. The wordmark links to the homepage. Guests retain public navigation and sign-in and registration controls. Signed-in users have Home, Browse Properties, Dashboard, Notifications, Profile, and Log out. Buyers and agents also have Messages.

The secondary desktop rail contains only workspace destinations such as saved properties, inquiries, inventory and assignments. Account management follows the existing owner authorization check. On mobile, the same links appear in the primary menu as a Workspace section. Escape dismisses the menu and returns focus to its button. The established Verdant Atelier styling and public page content remain in place. Bootstrap and the existing public font families are served locally, so the shared header works under the existing CSP.

The component observes the existing auth state. Concurrent and later page initializers reuse the initial session result. Session revalidation and WebSocket teardown remain in the existing lifecycle. The workspace notification badge uses the existing STOMP hub for participants and REST polling for administrators. Canonical dashboard links end in `index.html` and work with Spring Boot and the frontend development server.

## Verification

- **Frontend regression** 79 tests passed, including the agent request with an inquiry ID alone and session initialization shared across module entry points. JavaScript syntax and HTML checks passed across the 30 pages that use the common header.
- **Backend regression** 718/718 tests passed in the previous inquiry and navigation verification at `839f8d2`.
- **Inquiry acceptance** Chromium submitted an inquiry through the buyer’s listing form. The agent saw the buyer’s name, used Reply to inquiry, opened a new thread, and sent the first message. The buyer received the matching notification, marked it read, opened the thread and replied. The agent reopened the same thread with HTTP 200 and saw the reply. The inquiry remained New throughout.
- **Authorization and concurrency** REST tests covered CSRF, unknown body fields, unrelated agents, administrators, existing historical ownership, a replacement agent’s conflict, and unpublished or reassigned properties. A PostgreSQL lock-race test started buyer and agent creation concurrently and verified a single thread with one creation result.
- **Navigation acceptance** Chromium exercised all 26 role and page combinations on the Spring Boot origin at 320, 375, 390, 480, 576, 768, 1024, 1280, 1440 and 1920 CSS pixels. It checked direct loads, refresh, homepage and property listing transitions, browser back and forward, role-specific links, active navigation, mobile keyboard dismissal and workspace link selection, profiles, notifications and logout. It observed one initial session request per tested homepage load. Script, CSP and network checks found no unexpected failures in the completed run.
- **Development origin and visual review** The sign-in, wordmark, dashboard path and refresh passed for all three roles on the frontend development server. Temporary screenshots were reviewed for the desktop rail, mobile menu, inquiry dialog, and conversation layout.

All mutation tests used disposable PostgreSQL databases. The prepared demonstration database, its credentials, the Cloudinary assets, and the existing security policies and migrations stayed in place. Browser fixtures used local property images. The isolated browser server used a higher WebSocket connection-attempt limit for rapid page traversal. Backend security tests exercised the rate-limiting and authorization policies separately. Production Cloudinary rendering, physical-device and cross-browser review, and a confirmed persisted back-forward cache restore remain unverified.

## Changed files and Git

- **Implementation** `839f8d2` updates the conversation and inquiry services, controller, repository, DTOs, route authorization and rate limiter. It also updates the frontend inquiry view, shared navbar, workspace rail, local assets, API specification and regression tests.
- **File inventory** Run `git show --name-status 839f8d2`. The report and cross-reference are in the following documentation commit. The pre-existing untracked reference and brand files stay outside these commits.
