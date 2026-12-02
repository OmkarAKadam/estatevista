# Stage 8.5 frontend contracts and acceptance ledger

S8-D15 governs this integration. The existing static HTML, Bootstrap and JavaScript modules remain the application architecture. S8-D08 and S8-D09 remain pending. S8-D13 timeout and concurrent-session policies remain Stage 8.6.

## Pages and API map

| Pages | Audience | Server contract |
|---|---|---|
| `/dashboard/buyer/`, `/dashboard/agent/`, `/dashboard/admin/` | Corresponding active role | GET matching `/dashboard/{role}`; render the fixed fields in the Stage 8 register |
| `/dashboard/notifications.html` | Active accounts | GET notification page and unread count; PATCH individual read and read-all |
| `/dashboard/admin/users.html` | Active owner-authorized administrators | GET bounded directory and details; POST provisioning and token reissue; PATCH profile, status, role and owner capability |
| `/activate.html` | Token recipient | CSRF bootstrap and body-only POST `/auth/reset-password` |
| `/dashboard/profile.html` | Active accounts | GET/PATCH `/users/me` for approved names and phone |

The admin shell uses a successful bounded GET `/admin/users?page=0&size=1` as evidence of owner access and discards the directory response. The owner page independently authorizes its actual directory read before displaying owner controls. There is no new capability field or endpoint.

## Shared components

The existing management shell, API wrapper, auth state, DOM helpers and Bootstrap styles support the new pages. Shared request states, announcements and pagination support dashboard, notifications and directory. One STOMP connection per document serves chat and notification listeners. Notification events schedule REST reconciliation. Administrators use bounded visible-document polling. Native dialogs support owner actions and one-time results. Lifecycle cleanup clears credentials and privileged DOM.

## Acceptance ledger prepared before implementation

| Gate | Required evidence |
|---|---|
| Dashboards | Authenticated navigation, role isolation, accurate and zero metrics, safe activity and retry states |
| Notifications | Real list/count/read/bulk, filtering, pagination, buyer and agent realtime, admin REST, duplicate/reconnect handling and read-state independence |
| Owner interface | Direct-page guards, provisioning, edits, status/role/owner transitions, reissue, password confirmation, duplicate suppression and safe conflicts |
| Activation | Valid, invalid, consumed, expired and revoked tokens, mismatch and policy rejection, CSRF, initialized login and no retained credentials |
| Profile and accessibility | Approved fields, keyboard access, focus, announcements and ten requested viewport widths |
| Stage 7 carry-forward | Visible document with message outside viewport, genuine server expiry and private-state cleanup |
| Regression and closure | Baseline inventories, durable tests, full PostgreSQL suite, scope and credential scans, local commits |
