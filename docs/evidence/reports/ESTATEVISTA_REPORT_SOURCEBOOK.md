# EstateVista V2 academic report sourcebook

**EstateVista — Full Stack Real Estate Platform**. Technical material for the Department of Computer Applications, Faculty of Science, The Maharaja Sayajirao University of Baroda.

**Inspected branch:** stage-9-testing-deployment. **HEAD:** 92b541e18ebf69d16e3b5af2c4cfffa6a57fe8af. Source inspection includes the dirty working tree. Stage 9.2 report results apply to its recorded closure snapshot. Uncommitted packaging, endpoint configuration and release documents, plus untracked Docker and Render manifests, constitute locally prepared deployment changes. No current runtime, hosted environment or production outcome was reproduced during extraction.

| Companion | Report use |
|---|---|
| [Database schema](DATABASE_SCHEMA_REFERENCE.md) | Physical definition, relationships, indexes and migrations |
| [API reference](API_REFERENCE.md) | 60 controller REST operations, DTOs and STOMP contracts |
| [Diagram sourcebook](DIAGRAM_SOURCEBOOK.md) | 18 diagram specifications including split physical ER |
| [Screenshot checklist](SCREENSHOT_CHECKLIST.md) | 32 HTML page inventory and figure slots |
| [Testing evidence](TESTING_EVIDENCE_REFERENCE.md) | Historical checks and pending academic acceptance cases |
| [Evidence index](EVIDENCE_INDEX.md) | Claim traceability and document discrepancies |

## Chapter 1 — Introduction
A real-estate listing system brings structured information about residential and commercial properties together with the interactions that follow discovery. The design addresses fragmented catalog information and follow-up by connecting public discovery with account-scoped favorites, property inquiries and participant messaging. These are design problems identified from the project requirements, without making claims about market share or actual adoption.

The proposed and implemented application lets visitors browse eligible listings and register as buyers. Buyers retain favorites and communicate about a property. Agents work on assigned listings, inquiries and conversations. Administrators manage catalog state and operations, with additional privileges supplied by an owner capability. The workflow covers discovery and communication. Transactions outside the platform, such as payment, contracts and title transfer, are outside the evidenced implementation.

The report proceeds from objectives and requirements through stack, architecture, development stages and features, then describes controls, screenshots, historical verification, challenges, remaining work, conclusion material and references. Evidence: docs/PRD.md, docs/FRD.md, docs/SYSTEM_ARCHITECTURE.md, frontend/index.html.

## Chapter 2 — Objectives of the project

- Primary objective: implement an integrated real-estate catalog and buyer-to-agent follow-up workflow with role-specific management.
- Functional objectives: establish accounts, provide discovery, maintain assigned inventory, save favorites, track inquiries, persist private chat and surface role-specific summaries and notifications.
- Technical objectives: version PostgreSQL schema changes, centralize server-side authorization, keep state across HTTP and STOMP, protect media boundaries and create a repeatable verification process.
- Learning objectives inferred from the work: model SQL constraints and JPA relations, integrate browser modules with REST, implement stateful Spring Security, coordinate transactional changes and socket activity, and use staged commits and test evidence.
- Demonstration criteria: show a draft becoming a discoverable listing, a buyer finding and saving it, an inquiry progressing, a private conversation surviving reload, a notification being read and privileged activation operating under owner authorization. Verify the corresponding role restrictions and show a local reproducible setup. Final academic sign-off remains pending.

## Chapter 3 — System overview and requirements

| Capability | Guest | Buyer | Agent | Admin | Owner-enabled admin |
|---|---|---|---|---|---|
| Published catalog, query and details | Yes | Yes | Yes | Yes | Yes |
| Public registration | Buyer signup | — | — | — | — |
| Own profile, inbox and role dashboard | — | Yes | Yes | Yes | Yes |
| Favorite and submit inquiry | — | Own | — | — | — |
| View inquiries and progress status | — | Own view | Assigned | Administrative scope | Administrative scope |
| Read/send conversation and mark read | — | Participant | Participant | — | — |
| Edit eligible property fields/images | — | — | Assigned | Yes | Yes |
| Create draft, assign agents, administrative lifecycle | — | — | — | Yes | Yes |
| User management | — | — | — | Role and target-limited | Additional privileged operations |
| Administrator/owner lifecycle | — | — | — | Restricted | Capability and invariant checks |

Exact actions, state transitions and scoped records are governed by SecurityConfig, ResourceAuthorizationService, AccountAuthorizationService, ManagedAccountService and the relevant domain service. A capability is attached to an ADMIN account. The database roles remain BUYER, AGENT and ADMIN.

Functional modules cover catalog and media, account identity, favorites and inquiries, chat, dashboard and notifications, privileged lifecycle and operational health. Guest-to-buyer path: browse, register, sign in, explore a property, save or inquire, start eligible chat, read notifications and sign out. Agent path: sign in, inspect dashboard and assigned properties, apply permitted edits, review inquiries, progress allowed state, reply in chat. Admin path: sign in, create a draft and assign agent, manage images and publishing, oversee inquiries and accounts. An owner-enabled operator provisions eligible privileged accounts and delivers activation links through a trusted channel.

Non-functional goals include reproducible migrations, private payloads and server-side enforcement, deterministic paging and message history, transaction consistency, recoverable media deletion, responsive interface and repeatable verification. The evidence supports local behavior for archived snapshots. Accessibility, production capacity and availability require acceptance evidence. Benefits include a searchable catalog, centralized assignment, persisted interactions and traceable authorization.

**Documented software baseline:** Java 21 target, Maven 3.9+, PostgreSQL 18.x in the quick start, modern browser with JavaScript and WebSocket support. Optional split-origin development uses the dependency-free Node static server. Exact historical environment in Chapter 10. Build tooling, local PostgreSQL and browser may run on one workstation. No measured CPU/RAM/disk minimum or verified capacity is documented. A development recommendation is enough memory to run JVM, PostgreSQL and browser together and enough disk for Maven cache, database, media fixtures and evidence. Docker is optional for the prepared container path. Cloudinary is needed to demonstrate real provider upload/deletion, Google Fonts and jsDelivr are frontend dependencies, and Maven/plugin artifacts must be cached for offline builds.

Excluded or unverified scope: financial transactions, contract handling, automated privileged email delivery, contact-form backend integration, distributed deployment, completed visual redesign and production operations. See docs/FRD.md, docs/STAGE_9_HANDOFF.md, frontend/assets/js/contact.js and the testing evidence.

## Chapter 4 — Technology stack

| Technology/version | Project application and selection rationale | Evidence |
|---|---|---|
| HTML, CSS, JavaScript browser standards | Static documents, custom theme/layout and ES modules/classic scripts. Direct browser execution keeps the frontend build simple. | frontend/*.html, frontend/assets/css, frontend/assets/js |
| Bootstrap 5.3.3 | CDN CSS and bundle for layout and responsive components. Existing toolkit supports consistent spacing and navigation. | frontend/index.html |
| Java 21 | Compilation target and runtime baseline for backend and CI. Historical packaged run used 21.0.13.1. | backend/pom.xml, .github/workflows/backend-verify.yml, Stage 9.2 |
| Spring Boot 4.1.2 | Boot-managed application, MVC, embedded server, configuration and dependency management. | backend/pom.xml |
| Spring Security 7.1.2 | HTTP security, authentication context and CSRF. Uses the framework boundary alongside domain policies. | config/SecurityConfig.java |
| Spring Session JDBC 4.1.1 | Durable server session and immediate invalidation semantics. V1 cites Spring Session 4.1.1 schema provenance. | config/SessionConfig.java, V1 |
| Spring Data JPA 4.1.2 and Hibernate ORM 7.4.13.Final | Entity mappings, repositories and query generation. Hibernate validates the Flyway-managed model. | backend/pom.xml, application.yml, entity/repository packages |
| PostgreSQL 18 baseline, local evidence 18.3 | Relational data, SQL constraints, partial/expression indexes, transactional locking and session storage. PostgreSQL JDBC driver 42.7.14. | migrations, CI postgres:18, Stage 9.2 |
| Flyway 12.4.0 | Reproducible schema and additive database evolution through V20, with PostgreSQL extension dependency. | backend/pom.xml, db/migration |
| REST/JSON and Jakarta validation, Boot-managed runtime | Browser interoperability, explicit request/response DTOs and validation. | controllers, DTOs, common response/exception packages |
| Native WebSocket, STOMP and @stomp/stompjs 7.5.0 | Full-duplex updates, user-scoped destinations and reconnect without a frontend package build. | config/WebSocketConfig.java, frontend/vendor/stompjs/7.5.0 |
| Cloudinary Java SDK 2.6.0 | Object storage and delivery for processed images, leaving metadata in PostgreSQL. | backend/pom.xml, property/image |
| Java ImageIO and webp-imageio 0.11.0 | Image decoding and WebP conversion using standard APIs and plugin codec. POM notes libwebp 1.6.0. | backend/pom.xml, property/image |
| Maven 3.9+ documented; 3.9.14 in historical evidence | Dependency resolution, tests, executable JAR and verification. Working-tree resources plugin 3.3.1 packages static frontend. | backend/README.md, backend/pom.xml, Stage 9.2 canonical log |
| JUnit Jupiter 6.0.3, Mockito 5.23.0, Spring Test 7.0.10, Spring Security Test 7.1.2; JaCoCo 0.8.13 | Unit, MVC, security and database-backed evidence plus coverage report. | backend/pom.xml, backend/src/test |
| Node built-in test runner | JavaScript tests with low setup overhead. Static dev server runs on Node. | frontend/tests, frontend/dev-server.mjs |
| Git, GitHub, Actions | Incremental branch and commit history, hosted repository and CI pipeline. Git tool version is environment-specific. | Git log, .github/workflows/backend-verify.yml |
| Docker, Java 21 build/runtime images | Prepared multi-stage Dockerfile with Java 21 runtime, Maven 3.9 build image and packaged static frontend; deployment evidence pending. | backend/Dockerfile, render.yaml, docs/STAGE_9_HANDOFF.md |
| Actuator, HikariCP 7.0.2 and Logback | Dependency health, pooled DB connections, and operational logs/correlation. | application.yml, logback-spring.xml, common/logging |

Boot-managed runtime versions above were read from the archived Stage 9.2 JAR at backend/target/stage92-closure/target/estatevista-backend-0.1.0-SNAPSHOT.jar. Its SHA-256 matched the recorded 0c0bca2188ebf7f2b3715632d3c5ea7a05bb4d8d075de5057abd9f3a6805f. That package also contains Tomcat 11.0.27 and Jackson Databind 3.1.7. Test dependency versions appear in the Stage 9.2 Surefire XML classpath. The versions shown on current public documentation landing pages are independent of the inspected runtime.

## Chapter 5 — System architecture and design

The browser frontend is static HTML, CSS and JavaScript. Public scripts call listing APIs and render cards and state feedback. Dashboard-specific modules use shared session APIs, role navigation and domain services. The core client handles base URL, credentials, CSRF, error response handling and session cleanup. Feature entry points live in frontend/assets/js/auth, chat, dashboard, favorites, inquiries and management. Dashboard shell HTML is distinct from the private API data, including in the prepared same-origin packaging path.

The backend is a modular monolith. Spring MVC controllers bind JSON, path/query parameters and multipart bodies to typed inputs, then delegate to domain services. Services coordinate validation, authorization, transaction boundaries and event delivery. JPA repositories and SQL/JDBC handle database access. Entities represent persistence while DTOs shape API exposure. Flyway owns physical change history. See docs/SYSTEM_ARCHITECTURE.md, backend/src/main/java/com/estatevista and application.yml.

A REST request flows from page to endpoint with cookies when applicable. Security applies CORS/origin, session, CSRF and access rules, and MVC validates and binds inputs. Services enforce resource policies and persist or query through repositories. JSON envelopes, pagination DTOs and exception handlers carry the result. Correlation IDs enable log tracing. Actuator health and the public app health probe have different semantics. The app probe is liveness-oriented and can remain available during a database failure so readiness needs independent proof.

A STOMP client upgrades at /ws, authenticates via server session, supplies CSRF on CONNECT and subscribes to approved user queues. Controllers validate send payload and derive sender from server authority. Database history is recoverable via REST after an interrupted connection; recipient dispatch requires a still-valid transport/session. PostgreSQL stores sessions, while the JVM owns connection registry and broker routing. See WebSocketConfig, WebSocketSecurityInterceptor and the REST/STOMP reference.

Media flow: accept multipart data at PropertyImageController, validate content and limits, decode and process to WebP, upload to provider and persist media metadata under property rules. Deletion atomically records provider cleanup work alongside metadata changes. The durable retry outbox survives restart. Coordinate SQL writes with transaction-scoped service rules and defer realtime/provider follow-up appropriately. See PropertyImageService, V17 and docs/STAGE_4_IMAGE_DELETION_OUTBOX_ADR.md.

Configuration: shared application.yml plus dev/test/prod overlays, environment-injected credentials, datasource and pool configuration, migration and Hibernate validation, session cookie and allowed-origin settings, media provider settings and Logback. Local split origin uses the Node frontend and JVM API with explicit origins. The working tree prepares bundled frontend and API/STOMP on one Render HTTPS origin, Neon and Cloudinary external, single Java process, manual promotion. Stage 9.1 evaluated static hosting and API separately. Stage 9.3 working-tree handoff describes the changed direction. Exact hosted configuration remains unverified.

### 5.1 Database design

24 migration-owned tables through V20 include two framework session tables. Users have one platform role and optional agent profile, property subtype membership is enforced by a composite FK, property details use keyed one-to-one extensions, and properties and amenities are joined through a separate relation. Favorites and active inquiries enforce their respective uniqueness rules; chat stores messages and read pointers, and notifications store per-recipient records. V20 separates owner grants and token digests from identity. [Physical schema and migration chronology](DATABASE_SCHEMA_REFERENCE.md).

### 5.2 REST and WebSocket documentation

The [API reference](API_REFERENCE.md) includes 60 explicit application REST operations, additional framework/error routes, controller signatures and payloads, and four logical STOMP destinations. Grouped routes cover authentication, user profile, property catalog and images, favorites, inquiries, chat, notifications, dashboards, administration and health.

### 5.3 Diagram material

The [diagram sourcebook](DIAGRAM_SOURCEBOOK.md) provides editable architecture views, full and simplified ER diagrams, UML use cases and class model, Level 0 and Level 1 DFDs, security and domain workflows, sequence diagrams and the overall UML activity view.

## Chapter 6 — Development methodology

Stage labels below use the project branch/merge subjects where available and the named local approvals for the remaining stages. The requested academic chapter wording groups the foundation and quality work; the repository documents individual substage titles.

| Stage | Actual development and integration | Evidence and status |
|---|---|---|
| 1 — Requirements, architecture and setup | PRD, FRD and architecture/specification decisions followed by environment and session-schema baseline. Setup checks and audit validated the foundation. | docs/PRD.md, docs/FRD.md, stage-1.9-audit-report.md; baseline with inherited conditional/formal approvals. |
| 2 — Backend foundation | Maven/Spring profiles, PostgreSQL, Flyway baseline business structures, entity/repository layers, validation and backend workflow. | stage-2-backend-foundation, stage-2.7-2.8-completion-report.md; internally verified foundation. |
| 3 — Authentication | Buyer signup, password policy, login/logout, session, backend RBAC and browser auth integration, with corrective review. | stage-3-authentication and STAGE_3_8_TESTING_AND_CLOSURE_REPORT.md; implemented and historically verified. |
| 4 — Property management | Administrative and assigned-agent listings, property state, specs, amenities and managed images; durability via deletion outbox. | 1dc2e24, STAGE_4_FINAL_COMPLETION_REPORT.md; implemented with closure evidence. |
| 5 — Property discovery and frontend integration | Public queries, filters, sorting, pagination and same-page interactions; resilience and responsive corrections. | b853989, STAGE_5_FINAL_COMPLETION_REPORT.md; implemented with scoped browser/API evidence. |
| 6 — Favorites and inquiries | Buyer bookmarks with uniqueness; inquiry workflow with assignment and one active record; role-specific UI and concurrency checks. | f894488, STAGE_6_FINAL_COMPLETION_REPORT.md; implemented with documented remediation. |
| 7 — Real-time property-specific chat | Persistent conversations and read state, private STOMP routing, client reconnect and transport/session security. | a8ab0af, STAGE_7_COMPLETION_REPORT.md; implemented with local closure evidence. |
| 8 — Dashboards, notifications and account security | Dashboard aggregates, durable/realtime notifications, owner capability, activation and session enforcement. | 59abffc, STAGE_8_FINAL_COMPLETION_REPORT.md; merged and scoped local acceptance recorded. |
| 9 — Testing and deployment preparation | Integration/CI reconciliation in 9.1, configuration-aware logout and local security closure in 9.2. Local single-origin packaging and Docker/Render preparation present in worktree. | 59abffc, 92b541e, docs/STAGE_9_HANDOFF.md. Production gates remain open. |

History shows feature branches, merge commits, numbered decision records, remediation commits and retests. Backend contracts preceded or were integrated alongside corresponding browser modules; automated backend and module tests were supplemented by live integration checks and acceptance ledgers. AI assistance is evidenced by the Stage 9.1 execution prompt and checkpoint-shaped refs in Git history. Exact tool contribution and authorship proportions require owner confirmation.

## Chapter 7 — Features and functionalities

Source shorthand below resolves under frontend/assets/js and backend/src/main/java/com/estatevista. Page paths and scripts are indexed in the screenshot checklist; controller paths and signatures are in the API reference.

| Feature/status | Actors and flow | Implementation and data |
|---|---|---|
| Home and navigation, implemented | Public entry, catalog links and recent listings. Role navigation adapts after authentication. | index.html, home.js, main.js, dashboard/navigation.js, PropertyController, properties/images |
| Registration, implemented | Guest registers as buyer, server validates inputs and normalized unique email, then buyer may log in. | register.html, auth modules, AuthController/AuthService, users/roles |
| Login/logout, implemented | Bootstrap CSRF, authenticate active account, land in role UI, sign out and clear protected state. | login.html, core/api.js, auth modules, AuthController/AuthenticatedSessionIssuer, users/SPRING_SESSION |
| Own profile, implemented | Authenticated user reads and edits permitted profile fields. | dashboard/profile.html, dashboard/profile-page.js, UserController/UserService, users/agent_profiles |
| Password setup, scoped | Owner-delivered activation flow sets initial password. Keep ordinary self-service change/reset/email recovery pending unless demonstrated by separate implementation evidence. | activate.html, dashboard/activation-page.js, AccountActivationController/Service, account_action_tokens/users |
| Listing create, edit and assignment, implemented | Administrator creates assigned draft and can reassign. Assigned agents edit permitted fields. Structured details and amenity choices apply. | dashboard/admin/property-create.html, property-edit and property-assignments pages, management modules, PropertyController/PropertyService, properties/details/amenities/property_amenities |
| Publishing and lifecycle, implemented | Eligible draft publication and permitted state changes control public visibility. Administrative delete endpoint archives under business policy. | management/property-list-page.js, PropertyService, properties and dependent inquiry/chat records |
| Property images, implemented with hosted provider proof pending | Add images, update metadata, choose primary, remove; restrictions and outbox cleanup apply. | role property-images pages, management/property-images-page.js, PropertyImageController/Service, property_images and deletion outbox |
| Discovery, implemented | Public list, recent, related, property detail, category/subtype/amenity lookups. Query filters, server sorting and pagination. | properties.html, property-details.html, properties.js, property-details.js, public/property-public-api.js, PropertyController, properties and associated references |
| Favorites, implemented | Buyer toggles saved listing and checks status across pages and own favorites view. | favorites.html, favorites modules, FavoriteController/Service, favorites/properties |
| Inquiries, implemented | Buyer submits and views own requests, agent manages assigned requests, administrator oversees and may transition where permitted. One active inquiry per buyer/property. | dashboard inquiry pages, inquiries modules, InquiryController/Service, inquiries/properties/users |
| Private chat, history and unread, implemented | Buyer starts an eligible property conversation, buyer and agent exchange live messages, resume history and progress read state. | dashboard conversation pages, chat modules, ConversationController/ChatSendController, conversations/messages/conversation_read_states |
| Inbox and notification badges, implemented | Authenticated recipient reads inbox, individual/all acknowledgement updates badge and permitted realtime clients. | dashboard/notifications.html, dashboard/notification-page.js, NotificationController/Service, notifications |
| Role dashboards, implemented | Buyer sees personal activity, agent sees assigned workload, admin sees administrative aggregates. | dashboard role index pages, dashboard/dashboard-page.js, DashboardController/Service, scoped projections over properties/inquiries/users/chat/favorites/notifications/audit |
| Agent and administrator management, implemented | Administrative account list, creation/edit/role/status actions with target and owner policy. Owner-specific operations govern privileged changes. | dashboard/admin/users.html, dashboard/owner-page.js, AdminUserController/ManagedAccountService, users/roles/agent_profiles/owner_authorizations |
| Account activation, implemented with operational handoff pending | Privileged actor issues credentials, recipient activates with one-time token, separate regular login follows. | activate.html, dashboard/activation-page.js, AccountActivationService/AccountActionTokenService, account_action_tokens/users/audit_logs |
| Responsive, loading, error and empty states, implemented in existing UI | Navigation, skeletons, empty results and failure feedback in feature views. Final redesign and wider device evidence pending. | main.js, ui-skeletons.js, CSS and per-page modules |
| About and contact, informational/local | Public content and browser-side contact validation. | about.html, contact.html, contact.js; no contact persistence/API evidenced |

## Chapter 8 — Security and access control

| Mechanism and threat | Actual approach | Boundary/limitation |
|---|---|---|
| Password theft and guessing | BCrypt cost 12 via DelegatingPasswordEncoder, registration and activation policy with UTF-8 length validation and common-password checks. | BCrypt slows offline guessing and passwords remain sensitive. PasswordConfig and PasswordConstraintValidator; no MFA evidence. |
| Session theft and fixation | Login creates a fresh session context and identifier, rotates CSRF state, and persistence is authoritative. Cookie policy controls HttpOnly, SameSite and secure attributes by configuration. | Cookie transport and proxy behavior require P-12 hosted validation. SessionConfig, AuthenticatedSessionIssuer and application profiles. |
| Session persistence and invalidation | JDBC stores server authority. Buyer/agent idle 30m, administrator 15m, absolute 12h and five concurrent sessions, with deterministic oldest-session eviction. Qualifying HTTP activity can renew idle expiry. | Passive activity including STOMP leaves the idle clock unchanged. Session contract and AuthenticatedSessionPolicy. |
| Forged browser requests | Server CSRF token and explicit origin policy, with configurable allowlists and credentialed CORS when needed. | Authorization still applies independently. Cross-origin and cookie behavior depend on actual origin and browser. SecureCsrfTokenRepository, CorsConfig, AuthOriginValidationFilter and security chain. |
| Excessive privileges and insecure object access | Route-level roles plus resource predicates and scoped reads/mutations. Owner is a separately persisted grant, with account ability checked against status and role. | UI hiding is convenience; server policies govern each action. ResourceAuthorizationService and AccountAuthorizationService. |
| Stale account/session authority | Lifecycle actions revoke affected JDBC sessions and active sockets, with current authority revalidated. Session logout relies on configured cookie serialization at Stage 9.2. | Transport coordination presently assumes one JVM. AuthController, WebSocketSessionRevocationService, AuthoritativeSessionValidator. |
| Activation replay or unauthorized provisioning | One-time hashed action tokens, expiry, managed issuance/reissue and transactional consumption. Owner bootstrap is an operator-controlled workflow. | Trusted delivery and production operator rehearsal remain pending. V20 and admin services. |
| Abuse and repetitive requests | Auth rate events persist in PostgreSQL. Feature-level filters and socket limiting protect selected surfaces. | Distributed equivalence and production proxy identity policy require hosted proof. RateLimitService, rate filters, WebSocketRateLimitService and V15. |
| Invalid inputs, data overexposure and injection | DTO allowlisting/validation, parameterized JPA/repository queries and controlled query options. Frontend renders through safe text insertion in relevant UI implementations. | Encoding and SQL safety depend on each sink/query. See UnknownFieldGuard, controllers, DTOs, repository specs and frontend management/dom.js and chat/chat-view.js. |
| Unauthorized socket subscriptions or sends | Handshake requires session authority, CONNECT requires CSRF and inbound/outbound routes are constrained, with participant and current-session checks. | STOMP is private but uses server-readable message content. WebSocketConfig, websocket and authorization packages. |
| Operational visibility and audit | AuditEventService records security events with scoped exposure and revision dependencies; private responses are no-store where applicable. | Retention decisions must preserve revision-bearing audit records. See audit package, PrivateResponseNoStoreFilter and Stage 9 handoff. |
| Unsafe media upload | Validate input and metadata, decode actual image content and process images before provider storage. Keep provider identifiers and links separate from sensitive config. | Provider and Linux WebP behavior must be rehearsed, alongside cleanup/retry and limits. PropertyImageService and image package. |

Security Architecture SD-03 chooses JDBC-backed sessions to centralize authority and revocation, preserve server-controlled lifetime and integrate cookie HTTP authentication with the WebSocket boundary. JWT is out of the approved MVP design. Controls are evaluated within the historical scope and remain subject to deployment, provider and browser verification.

## Chapter 9 — System implementation and screenshots

The [screenshot checklist](SCREENSHOT_CHECKLIST.md) enumerates public and role pages, scripts, titles and figure placeholders. Capture only the final approved frontend using demonstration accounts and non-sensitive data. Main interface elements include responsive nav and dashboard shell, search and filter controls, cards and gallery, property forms, inbox and unread badge, chat list and composer, state and assignment controls, and account administration.

## Chapter 10 — Testing, results and findings

The [testing reference](TESTING_EVIDENCE_REFERENCE.md) includes exact historical Stage 9 evidence, representative test areas, CI source and an academic acceptance table. Existing evidence supports isolated unit/web layers, real PostgreSQL schema and concurrency, REST boundary checks, private socket checks and selected browser behavior. The Stage 9.2 closure is local security verification of its exact historical artifact. The dirty workspace has different packaging and deployment settings. Record final totals, current exact SHA/artifact, browsers/devices, manual observations, performance and release results separately.

## Chapter 11 — Discussion and challenges

| Confirmed issue and cause | Implemented response and bounded outcome | Evidence |
|---|---|---|
| Logout cookie name could diverge from configured Spring Session cookie | Delegate configured expiry to the serializer on invalidation; local alternate-name retest recorded. | AuthController.logout, 92b541e, Stage 9.2 report |
| Existing sockets could outlive an invalidated HTTP session | Bind transport to authoritative session, revalidate and close revoked connections, and guard outbound dispatch. | WebSocketSessionRevocationService, AuthoritativeSessionValidator, Stage 7 and Stage 8 reports |
| Concurrent/repeated chat sends may duplicate persistence | Idempotency key mandatory after migration/backfill, unique conversation/sender/key and deterministic ordering index. | ChatMessageService, V19, Stage 7 report |
| External media deletion and database commits have different failure boundaries | Persist a durable deletion work item alongside row removal, then retry provider cleanup. | V17, PropertyImageService, STAGE_4_IMAGE_DELETION_OUTBOX_ADR.md |
| Duplicate saved state and parallel active inquiries | Unique bookmark key; partial uniqueness for active statuses plus explicit lifecycle enforcement. | V8, V18, FavoriteService, InquiryService, Stage 6 report |
| Session cap races and stale passive activity | Account-row serialization for issuance/eviction and role-based qualifying activity policy with absolute lifetime. | AuthenticatedSessionIssuer and Stage 8.6 contract |
| Privileged lifecycle needs safe bootstrap, issuance and revocation | Owner authority separated from role; token digest and single-use transaction; audited operator paths. | V20 and STAGE_8_DECISION_REGISTER.md |
| Browser reconnect needs consistent local and durable state | Reload history/read state from REST and use private events for live updates. | chat-connection.js, chat-thread-page.js and Stage 7 browser evidence |
| Real-time inbox must reconcile after interruptions | Persist notifications and read status, with user-scoped delivery and REST catch-up. | NotificationService, NotificationRealtimePublisher, Stage 8.3 report |
| External releases must avoid overlap | Single-instance constraint, proposed manual promotion and hosted verification obligations. | docs/STAGE_9_HANDOFF.md and production security checklist |

## Chapter 12 — Limitations and future enhancements

Current constraints: one serving JVM, external media/CDN dependencies, Node needed only for split local server or frontend tests, approved privileged activation delivery via operator channel, no production evidence for proxy/TLS/WSS/cookies/Neon recovery/Cloudinary/Linux WebP, no final acceptance across Firefox/WebKit/Safari, assistive tech and devices, and no performance measurements. Java/PostgreSQL and cached build dependencies support a locally prepared demonstration. Fully offline parity would need local frontend dependencies and a locally verified media strategy; live Cloudinary is unavailable offline. Final redesigned UI and accessibility evidence are separate deliverables.

Proposals: add approved email delivery and token recovery operations, package offline-friendly static dependencies, define notification retention/deduplication, improve restoration and accessibility coverage, add controlled load testing, and design cross-instance coordination for session, broker and media work before approving multi-instance deployments. These are future scope.

## Chapter 13 — Conclusion source material

Local implementation covers listing operations and public discovery, role-aware accounts, buyer favorites and inquiries, private real-time communication, dashboards, notifications and privileged activation. Technical achievements include the V1–V20 schema, relational constraints, database-backed sessions, additive migrations, transactional media cleanup and recorded historical PostgreSQL and browser verification. Development supports discussion of integration and iterative correction. Readiness is historical local closure plus working-tree deployment preparation. Leave final conclusion, hosted results, performance measurements and manual sign-off for the owner.

## Chapter 14 — Reference inventory

The technical references below are suggested primary sources for academic citation. Confirm which were personally consulted during development and add owner-confirmed access dates only if required. Stage 9.1's production architecture assessment explicitly links Vercel, Render, Neon and operational references. V1 explicitly credits Spring Session JDBC schema. Frontend NOTICE records the STOMP vendor provenance.
| Official source | Project use |
|---|---|
| [Oracle JDK 21](https://docs.oracle.com/en/java/javase/21/) | Runtime and Java API |
| [Spring Boot](https://docs.spring.io/spring-boot/) | Profiles, MVC, Actuator, packaging and dependency management |
| [Spring Security](https://docs.spring.io/spring-security/reference/) | Authentication, CSRF, access control |
| [Spring Session](https://docs.spring.io/spring-session/reference/) | JDBC session lifecycle |
| [Spring Data JPA](https://docs.spring.io/spring-data/jpa/reference/) | Repository abstraction |
| [PostgreSQL 18](https://www.postgresql.org/docs/18/) | Constraints, indexes, locking and SQL |
| [Flyway](https://documentation.red-gate.com/flyway) | Versioned migrations |
| [MDN Web Docs](https://developer.mozilla.org/en-US/docs/Web) | HTML, CSS, Fetch and browser APIs |
| [Bootstrap 5.3](https://getbootstrap.com/docs/5.3/) | Responsive UI and interaction components |
| [RFC 6455](https://www.rfc-editor.org/rfc/rfc6455) and [STOMP 1.2](https://stomp.github.io/stomp-specification-1.2.html) | WebSocket framing and messaging |
| [Cloudinary Java SDK](https://cloudinary.com/documentation/java_integration) | Media storage and delivery |
| [Apache Maven](https://maven.apache.org/guides/) | Build configuration and lifecycle |
| [Git](https://git-scm.com/docs) and [GitHub Actions](https://docs.github.com/en/actions) | Source change tracking and CI |
| [JUnit](https://docs.junit.org/6.0.3/user-guide/) and [Node test runner](https://nodejs.org/api/test.html) | Backend and frontend test runners |

## Local startup and repository map

1. Use a development PostgreSQL instance and create an EstateVista database/user through the documented local setup. Configure DB_URL, DB_USERNAME, DB_PASSWORD and profile dev in the shell running the backend. Use private configuration appropriate for the selected media adapter.
2. From backend/, run `mvn spring-boot:run`; Flyway applies migrations on the configured database. Verify `/api/v1/health` and the appropriate Actuator health response. Use the disposable DB test-cluster script when intentionally running full verification.
3. For separate frontend development, run `node frontend/dev-server.mjs` from the repository root and open the URL it prints, by default http://localhost:5500. Verify browser API base and approved local origins in frontend/assets/js/core/config.js and backend profile settings. For the working-tree bundled path, Maven packages the frontend into static resources and the executable JAR can serve the application from its own origin. Validate against the exact chosen snapshot before using it as academic evidence.
4. Keep local database data, credentials, media keys, bootstrap output and packaged test fixtures private. See backend/.env.example for variable names, backend/README.md and docs/DEVELOPMENT_SETUP.md for setup.

| Directory | Responsibility |
|---|---|
| backend/src/main/java/com/estatevista | MVC, services, policy, repositories, persistence and WebSocket |
| backend/src/main/resources | profiles, logging, password rules and migrations |
| backend/src/test and backend/scripts | durable tests, disposable PostgreSQL tooling |
| frontend, frontend/dashboard | public and role pages |
| frontend/assets and frontend/vendor | CSS, page scripts, images and vendored STOMP |
| frontend/tests | Node tests |
| docs and docs/validation | requirements, decisions, approvals and local validation evidence |
| .github/workflows | backend CI |

**Glossary.** API: application programming interface. RBAC: role-based access control. DTO: data transfer object. ORM: object-relational mapping. JDBC: Java Database Connectivity. CSRF: cross-site request forgery. CORS: cross-origin resource sharing. STOMP: Simple Text Oriented Messaging Protocol. WSS: WebSocket over TLS. FK/PK: foreign/primary key. ERD: entity–relationship diagram. DFD: data flow diagram. BFCache: back/forward cache. Outbox: durable record of work to complete after a state change. Idempotency: controlled reconciliation of repeated operations using the same identity.

**Owner-supplied information pending:** student name/PRN, supervisor/mentor, internship organization, submission date, semester/year, course credits, internship hours and signatures. Also pending final screenshots, exact final frontend revision, final testing/manual sign-off, performance and hosted results, and the final conclusion.
