# Evidence index

Repository-relative paths are authoritative. Stage validation reports are local ignored evidence, and historical acceptance applies to the cited stage and environment. Current source includes uncommitted deployment preparation.

| Claim | Evidence |
|---|---|
| Stage 9.2 closure and remaining work | Git 92b541e18ebf69d16e3b5af2c4cfffa6a57fe8af, docs/validation/STAGE_9_2_COMPLETION_REPORT.md and acceptance ledger |
| Architecture and product scope | docs/PRD.md, docs/FRD.md, docs/SYSTEM_ARCHITECTURE.md |
| Schema and migration authority | backend/src/main/resources/db/migration, JPA mappings linked in database reference |
| Build, platform and dependencies | backend/pom.xml, .github/workflows/backend-verify.yml, frontend/index.html, frontend/vendor/stompjs/7.5.0/NOTICE.md |
| Route- and object-level authority | backend/src/main/java/com/estatevista/config/SecurityConfig.java and authorization/ResourceAuthorizationService.java |
| Login, password and server-side session | backend/src/main/java/com/estatevista/auth/AuthController.java, AuthenticatedSessionIssuer.java, AuthenticatedSessionPolicy.java, auth/security/PasswordConfig.java, config/SessionConfig.java, V1, docs/STAGE_8_6_SESSION_CONTRACT.md |
| Catalog, image lifecycle and retry | backend/src/main/java/com/estatevista/property/PropertyController.java, PropertyService.java and image/PropertyImageService.java, V4–V7/V16/V17, docs/STAGE_4_IMAGE_DELETION_OUTBOX_ADR.md |
| Favorites and inquiry rules | backend/src/main/java/com/estatevista/favorite/service/FavoriteService.java and inquiry/service/InquiryService.java, V8/V9/V18, docs/STAGE_6_DECISION_REGISTER.md |
| Chat transport authority and durability | backend/src/main/java/com/estatevista/config/WebSocketConfig.java, chat/controller/ChatSendController.java, chat/service/ChatMessageService.java and websocket/AuthoritativeSessionValidator.java, V10–V11/V19, docs/STAGE_7_DECISION_REGISTER.md |
| Notification persistence and realtime | backend/src/main/java/com/estatevista/notification/service/NotificationService.java, NotificationRealtimePublisher.java, V12, Stage 8 decision register |
| Admin/owner activation and audit | backend/src/main/java/com/estatevista/admin/service/ManagedAccountService.java, AccountActivationService.java, OwnerAuthorizationService.java and audit/AuditEventService.java, V13/V20 |
| Current pages and route integration | frontend/dashboard, frontend/assets/js/core and feature modules, current page inventory |
| Current release preparation | backend/Dockerfile, render.yaml, backend/pom.xml, frontend/assets/js/core/config.js, frontend/DEPLOYMENT.md, docs/STAGE_9_HANDOFF.md |
| Historical tests and unresolved hosted obligations | testing evidence reference, docs/STAGE_9_PRODUCTION_SECURITY_CHECKLIST.md |

Short class paths in a row share the stated package root. API and schema companion documents preserve precise implementation file paths.

## Contradictions and evolution

- backend/README.md opens with the dated Stage 2.8 foundation status and 83-test baseline. Later source implements authentication, business endpoints and WebSocket handlers. Stage 9.2 records a later scoped regression.
- backend/pom.xml comments say that entities and WebSocket handlers are absent. Persistence entities and ChatSendController are present.
- frontend/README.md retains early catalog dataset descriptions. Current public feature code uses the backend property API. Verify page-specific static and remote data separately.
- Stage 9.1 architecture described a separated Vercel/Render/Neon/Cloudinary baseline. The working-tree Stage 9.3 handoff, packaging and deployment files describe same-origin Render plus Neon and Cloudinary. Treat these as successive states requiring exact release verification.
- Stage 9.2 states Stage 9.3 had not started at closure. The worktree now has Stage 9.3 preparation outside that validated commit.
- V4 states that it seeds the category values without subtypes, while V16 later seeds subtype and amenity vocabulary. V9 initially omits a status check; V18 supplies it. Read migration history in order.
- Help copy and contact form behavior should be described as public informational and browser-side functionality unless an external contact integration is separately evidenced.

## Working-tree provenance

The tracked changes at inspection included backend/.env.example, backend/README.md, backend/pom.xml, backend SecurityConfig, frontend endpoint/deployment files and two Stage 9 docs. Dockerfile, render.yaml and design/brand assets were untracked. Their presence is evidence of local work, independent of final hosted status.
