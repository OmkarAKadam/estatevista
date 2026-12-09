# Testing evidence reference

This extraction performed static inspection only. The completed runs below are historical, scope-specific evidence. Leave final academic totals, final manual sign-off, measurement results and the release outcome pending. Local ignored evidence may need to be retained separately by the owner.

| Evidence | Commit/environment | Scope and disposition |
|---|---|---|
| docs/validation/STAGE_9_2_COMPLETION_REPORT.md and STAGE_9_2_ACCEPTANCE_LEDGER.md | Closure 92b541e18ebf69d16e3b5af2c4cfffa6a57fe8af, Java 21.0.13.1, disposable PostgreSQL 18.3, local browser and packaged JAR runs | Historical 688 backend and 76 frontend tests recorded green. Exact artifact migration, auth/REST/STOMP smoke and graceful shutdown recorded. Default and alternate cookie browser checks and security audit gates are in ledger. Hosted F-6/F-8 and P-12 remain pending, F-7 accepts single-instance only. |
| docs/validation/STAGE_9_1_COMPLETION_REPORT.md | 59abffc17036e0bdaf8fbce7a36a677440413371, GitHub Ubuntu, Java 21 and PostgreSQL 18 | Historical backend Actions run 47042831985, test/coverage artifacts. The workflow is a backend verification gate. Local frontend integration is separate. |
| docs/validation/STAGE_8_FINAL_COMPLETION_REPORT.md and STAGE_8_7_ACCEPTANCE_LEDGER.md | Stage 8 closure 23a34e7, local PostgreSQL, browser and package evidence | Dashboard, notification, privileged lifecycle, session expiry, revocation, concurrency and protected UI cleanup. Consult the ledger for exact snapshot/variant before citing a test. |
| docs/validation/STAGE_7_COMPLETION_REPORT.md and STAGE_7_77_ACCEPTANCE_LEDGER.md | Stage 7 closure e3ce75b, local PostgreSQL and live browser transport | Conversation and chat security, reconnect and frontend checks. |
| docs/validation/STAGE_6_FINAL_COMPLETION_REPORT.md | Stage 6 remediation f894488, local database/API/browser | Favorites and inquiry closure evidence, including responsive and retry/consistency coverage. |
| docs/validation/STAGE_5_FINAL_COMPLETION_REPORT.md, STAGE_5_7_COMPLETION_REPORT.md and STAGE_5_8_CLOSURE_REPORT.md | Stage 5 closure 4027998153cb9543f6854e9cf7bc65a6c33ec57e, local API/Chromium-oriented harness and checked widths | Search, filtering, sorting, paging, resilience and accessibility checks. Obtain exact tested SHA from the cited report/checkpoint when presenting individual results. |
| docs/validation/STAGE_4_FINAL_COMPLETION_REPORT.md and STAGE_4_FINAL_CLOSURE_DECISION.md | Stage 4 closure evidence, local browser/API/PostgreSQL | Property management, lifecycle and image workflows. Confirm which storage adapter was active per run. |
| docs/validation/STAGE_3_8_TESTING_AND_CLOSURE_REPORT.md, stage-2.7-2.8-completion-report.md and stage-1.9-audit-report.md | Historical local stage evidence, exact commit attribution requires individual report review | Registration, password and session authorization, foundation schema and persistence, baseline project audit. |

Unit tests exercise policy and service branches with JUnit and Mockito. MVC slices and Spring Security Test check mappings, JSON behavior and authorization filters. Full context suites use real PostgreSQL for Flyway, Hibernate validation, session and concurrent persistence behavior. The test-cluster PowerShell script provisions a disposable local cluster. CI uses Maven verify and uploads Surefire and JaCoCo results. Frontend Node tests exercise session and module contracts. Historical browser harnesses cover navigation, UI and live HTTP/STOMP cases. Browser engines and assistive technology beyond verified runs are outstanding.

## Automated source inventory

- `backend/src/test/java/com/estatevista/ApplicationIntegrationTest.java`
- `backend/src/test/java/com/estatevista/audit/AuditEventServiceFailureTest.java`
- `backend/src/test/java/com/estatevista/audit/SecurityAuditIntegrationTest.java`
- `backend/src/test/java/com/estatevista/auth/AlternateSessionCookieIntegrationTest.java`
- `backend/src/test/java/com/estatevista/auth/AuthControllerTest.java`
- `backend/src/test/java/com/estatevista/auth/AuthServiceTest.java`
- `backend/src/test/java/com/estatevista/auth/AuthSessionControllerTest.java`
- `backend/src/test/java/com/estatevista/auth/RbacSessionIntegrationTest.java`
- `backend/src/test/java/com/estatevista/auth/RegistrationIntegrationTest.java`
- `backend/src/test/java/com/estatevista/auth/security/CredentialVerificationServiceTest.java`
- `backend/src/test/java/com/estatevista/auth/security/PasswordConfigTest.java`
- `backend/src/test/java/com/estatevista/auth/SessionAuthenticationIntegrationTest.java`
- `backend/src/test/java/com/estatevista/auth/validation/PasswordConstraintValidatorTest.java`
- `backend/src/test/java/com/estatevista/auth/validation/PasswordPolicyTest.java`
- `backend/src/test/java/com/estatevista/authorization/AccountAuthorizationServiceTest.java`
- `backend/src/test/java/com/estatevista/authorization/PlatformRoleTest.java`
- `backend/src/test/java/com/estatevista/authorization/ResourceAuthorizationIntegrationTest.java`
- `backend/src/test/java/com/estatevista/authorization/StompAuthorizationInterceptorTest.java`
- `backend/src/test/java/com/estatevista/chat/ChatPersistenceIntegrationTest.java`
- `backend/src/test/java/com/estatevista/chat/ChatRestIntegrationTest.java`
- `backend/src/test/java/com/estatevista/chat/ChatWebSocketIntegrationTest.java`
- `backend/src/test/java/com/estatevista/chat/ConversationEligibilityRaceIntegrationTest.java`
- `backend/src/test/java/com/estatevista/chat/entity/ConversationReadStateIdTest.java`
- `backend/src/test/java/com/estatevista/chat/V19MigrationIntegrationTest.java`
- `backend/src/test/java/com/estatevista/common/exception/ApiErrorControllerTest.java`
- `backend/src/test/java/com/estatevista/common/exception/ErrorCodeTest.java`
- `backend/src/test/java/com/estatevista/common/exception/GlobalExceptionHandlerTest.java`
- `backend/src/test/java/com/estatevista/common/health/HealthControllerTest.java`
- `backend/src/test/java/com/estatevista/common/logging/CorrelationIdFilterTest.java`
- `backend/src/test/java/com/estatevista/common/response/ApiErrorResponseTest.java`
- `backend/src/test/java/com/estatevista/config/AllowedOriginsTest.java`
- `backend/src/test/java/com/estatevista/config/ApplicationConfigurationTest.java`
- `backend/src/test/java/com/estatevista/config/CorsConfigTest.java`
- `backend/src/test/java/com/estatevista/config/EndpointAuthorizationTest.java`
- `backend/src/test/java/com/estatevista/config/SecureCsrfTokenRepositoryTest.java`
- `backend/src/test/java/com/estatevista/config/SecurityFilterChainTest.java`
- `backend/src/test/java/com/estatevista/dashboard/DashboardApiIntegrationTest.java`
- `backend/src/test/java/com/estatevista/dashboard/DashboardControllerTest.java`
- `backend/src/test/java/com/estatevista/favorite/FavoriteApiIntegrationTest.java`
- `backend/src/test/java/com/estatevista/favorite/FavoriteConcurrencyIntegrationTest.java`
- `backend/src/test/java/com/estatevista/favorite/FavoriteControllerTest.java`
- `backend/src/test/java/com/estatevista/favorite/FavoriteRateLimitFilterTest.java`
- `backend/src/test/java/com/estatevista/favorite/FavoriteRateLimitIntegrationTest.java`
- `backend/src/test/java/com/estatevista/favorite/FavoriteRepositoryIntegrationTest.java`
- `backend/src/test/java/com/estatevista/favorite/FavoriteServiceTest.java`
- `backend/src/test/java/com/estatevista/inquiry/InquiryApiIntegrationTest.java`
- `backend/src/test/java/com/estatevista/inquiry/InquiryAuditRollbackIntegrationTest.java`
- `backend/src/test/java/com/estatevista/inquiry/InquiryConcurrencyIntegrationTest.java`
- `backend/src/test/java/com/estatevista/inquiry/InquiryControllerTest.java`
- `backend/src/test/java/com/estatevista/inquiry/InquiryLifecycleIntegrationTest.java`
- `backend/src/test/java/com/estatevista/inquiry/InquiryManagementControllerTest.java`
- `backend/src/test/java/com/estatevista/inquiry/InquiryRateLimitFilterTest.java`
- `backend/src/test/java/com/estatevista/inquiry/InquiryStatusConcurrencyIntegrationTest.java`
- `backend/src/test/java/com/estatevista/inquiry/InquirySubmissionHttpConcurrencyIntegrationTest.java`
- `backend/src/test/java/com/estatevista/notification/NotificationApiIntegrationTest.java`
- `backend/src/test/java/com/estatevista/notification/NotificationRealtimePublisherTest.java`
- `backend/src/test/java/com/estatevista/persistence/AuditEventIntegrationTest.java`
- `backend/src/test/java/com/estatevista/persistence/BusinessSchemaIntegrationTest.java`
- `backend/src/test/java/com/estatevista/persistence/RateLimitIntegrationTest.java`
- `backend/src/test/java/com/estatevista/property/entity/PropertyAmenityIdTest.java`
- `backend/src/test/java/com/estatevista/property/image/CloudinaryImageStorageTest.java`
- `backend/src/test/java/com/estatevista/property/image/PropertyImageProcessorTest.java`
- `backend/src/test/java/com/estatevista/property/PropertyAssignmentIntegrationTest.java`
- `backend/src/test/java/com/estatevista/property/PropertyCrudIntegrationTest.java`
- `backend/src/test/java/com/estatevista/property/PropertyImageManagementIntegrationTest.java`
- `backend/src/test/java/com/estatevista/property/PropertyLifecycleAndModerationIntegrationTest.java`
- `backend/src/test/java/com/estatevista/property/PropertySpecificationsAndAmenitiesIntegrationTest.java`
- `backend/src/test/java/com/estatevista/property/PublicDiscoveryRateLimitIntegrationTest.java`
- `backend/src/test/java/com/estatevista/property/PublicPropertyDiscoveryIntegrationTest.java`
- `backend/src/test/java/com/estatevista/security/PropertyRateLimitFilterTest.java`
- `backend/src/test/java/com/estatevista/user/UserControllerTest.java`
- `backend/src/test/java/com/estatevista/user/UserServiceTest.java`
- `backend/src/test/java/com/estatevista/websocket/WebSocketBoundaryUnitTest.java`
- `backend/src/test/java/com/estatevista/websocket/WebSocketSecurityIntegrationTest.java`
- `frontend/tests/chat-connection.test.mjs`
- `frontend/tests/chat-service.test.mjs`
- `frontend/tests/chat-view.test.mjs`
- `frontend/tests/dashboard-integration.test.mjs`
- `frontend/tests/favorites-service.test.mjs`
- `frontend/tests/inquiry-service.test.mjs`
- `frontend/tests/session-lifecycle.test.mjs`
- `.github/workflows/backend-verify.yml`

## Academic acceptance cases

| ID | Module | Objective | Preconditions | Steps | Expected | Actual | Status |
|---|---|---|---|---|---|---|---|
| A01 | Authentication | Register buyer | Clean demo email | Submit valid registration and open login | Buyer created, login available | Pending | Pending |
| A02 | Login/session | Open and end session | Active demo buyer | Log in, open dashboard, sign out and revisit | Private data clears and protected API requires a fresh session | Pending | Pending |
| A03 | Profile | Edit own profile | Signed-in demo account | Change permitted contact data, reload | Persisted data appears only for signed-in account | Pending | Pending |
| A04 | Property | Draft, upload, publish | Admin and active agent, approved media adapter | Create draft, assign agent, add image, publish | Published listing appears in public query | Pending | Pending |
| A05 | Discovery | Verify filters and pagination | Varied published fixtures | Apply category and price filters, sort and change page | Results meet query and retain selection | Pending | Pending |
| A06 | Favorites | Verify consistent toggles | Buyer and published listing | Add from details, refresh favorites, remove | One entry, then none | Pending | Pending |
| A07 | Inquiries | Verify business lifecycle | Buyer, assigned agent and eligible property | Submit request, inspect as agent, advance state | Both roles see permitted lifecycle view and one active inquiry | Pending | Pending |
| A08 | Chat | Verify private persistence | One buyer and assigned agent, separate browsers | Open conversation, send reply, reload thread, mark read | Delivery, history and read state agree | Pending | Pending |
| A09 | Notifications | Verify inbox reconciliation | Recipient session and relevant demo event | Trigger event, open inbox, mark selected and all read | Recipient inbox and counts reconcile | Pending | Pending |
| A10 | Privileged account | Verify owner-assisted activation | Owner-enabled admin and test account | Provision, deliver demo link privately, activate, sign in | One-time activation changes account eligibility | Pending | Pending |
| A11 | Authorization | Verify ownership rules | Unrelated demo account | Attempt to view another account's private record via normal UI and authorized test suite | No private record is disclosed | Pending | Pending |
| A12 | Responsive | Verify core journeys across screens | Supported browsers and device widths | Navigate search, detail and dashboards using keyboard/mobile input | Menus, focus and forms remain usable | Pending | Pending |
| A13 | Hosted readiness | Validate planned environment | Approved staging and exact artifact | Run release checklist with isolated data | TLS, cookies, persistence, WSS, restore, media and operations evidence captured | Pending | Pending |
