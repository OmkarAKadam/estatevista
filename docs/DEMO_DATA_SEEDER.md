# Demo Data Seeder

`seed-demo` populates a disposable demonstration database with a deterministic,
repeatable data set for EstateVista V2. It is intentionally a command, not a
Flyway migration: Flyway remains the only schema owner and the seeder never
creates, drops, truncates, or repairs schema objects or migration history.

## What it creates

| Item | Default demo target |
| --- | --- |
| Seeded accounts | 3 (`ADMIN`, `AGENT`, `BUYER`) |
| Properties | 40 (25 residential, 15 commercial) |
| Published / draft | 35 / 5 (requires images; see below) |
| Favorites | 8 |
| Inquiries | 6 |
| Conversations | 3 |
| Messages | 25 |
| Notifications | 15 |

Residential distribution: 10 Apartments, 6 Villas, 5 Independent Houses,
4 Penthouses. Commercial distribution: 6 Office Spaces, 5 Retail Shops,
2 Showrooms, 1 Warehouse, 1 Commercial Plot.

The approved subtype catalogue has no **Row house** subtype. The requested
row-house volume is mapped to **Independent House**. No schema or business rule
is changed for this adjustment.

The default is three conversations. A custom target can use one conversation per
eligible published property for the seeded buyer.

## Refresh the existing demonstration database

From the repository root, build the backend jar and use the database credentials
already configured for the demo server. With the default local PostgreSQL host
and port, run the following in PowerShell.

```powershell
Set-Location .ackend
mvn -B -DskipTests package
$env:DB_URL = 'jdbc:postgresql://localhost:5432/estatevista_demo'
java -jar .	arget\estatevista-backend-0.1.0-SNAPSHOT.jar seed-demo --refresh --dry-run --confirm-database=estatevista_demo
```

After reviewing the preview and approving the changes, apply the same scope.

```powershell
java -jar .	arget\estatevista-backend-0.1.0-SNAPSHOT.jar seed-demo --refresh --confirm-database=estatevista_demo
```

The preview reports changes by table and shows sample title replacements. The
refresh uses deterministic IDs and checks the property creator and subtype,
account role and email, message idempotency keys, and relevant relationships.
It updates listing content and seeded image captions in one transaction. It
preserves property and interaction IDs, image URLs and public IDs, account
credentials, publication status, and read state. Messages added through the app
and seeded messages explicitly edited or deleted through the app are preserved.
The original three amenity assignments are recognized by the legacy property
slug and the deterministic property and amenity keys. A manually recreated amenity with the same property and amenity keys has
the same database identity as the original assignment. Review the amenity
changes in the preview if those assignments were edited manually.

For a dataset seeded with custom counts, supply the original
`--count`, `--inquiries`, `--messages`, and `--notifications` where they exceed
the selected mode's defaults. Use the same scope for preview and apply. A
refresh only changes existing records. A normal Full run can add conversation
rows to a legacy Full dataset. To give those additional threads messages, set
`--messages` above the previous count, since the original messages stay in
their original threads.

## Accounts

The seeder creates or reuses these deterministic accounts:

| Role | Fictional name | Email |
| --- | --- | --- |
| Admin / platform owner | Vikram Desai | `seed.admin@estatevista.local` |
| Agent (with profile) | Rohan Shah | `seed.agent@estatevista.local` |
| Buyer | Aarav Mehta | `seed.buyer@estatevista.local` |

Passwords are read only from environment variables and hashed with the
application's existing `PasswordEncoder` (BCrypt). Plaintext passwords are
never logged, stored, or written to the console. The admin owner capability is
granted through the existing owner authorization mechanism.

If a seeded admin already exists **without** an active owner grant, the seeder
stops instead of silently granting owner. Use the existing `owner-operator`
command for an explicit grant:

```powershell
java -jar target/estatevista-backend-0.1.0-SNAPSHOT.jar owner-operator recover
```

## Prerequisites

1. PostgreSQL is running and the target catalog is disposable.
2. The catalog has been migrated to **V20** (the Stage 9 schema, including
   `owner_authorizations` and `account_action_tokens`).
3. The backend artifact is built:

   ```powershell
   cd backend
   mvn -q -DskipTests package
   ```

4. The target catalog is **not** production. The command rejects the `prod`
   Spring profile and catalog names containing `prod`.

## Environment variables

| Variable | Required | Purpose |
| --- | --- | --- |
| `DB_URL` | Real run | JDBC URL of the disposable catalog |
| `DB_USERNAME` | Real run | Database user |
| `DB_PASSWORD` | Real run | Database password |
| `SEED_ADMIN_PASSWORD` | Real run | Admin password |
| `SEED_AGENT_PASSWORD` | Real run | Agent password |
| `SEED_BUYER_PASSWORD` | Real run | Buyer password |
| `SEED_IMAGE_DIR` | Image mode | Licensed image root |
| `CLOUDINARY_ENABLED` | Image mode | Must be `true` |
| `CLOUDINARY_CLOUD_NAME` | Image mode | Cloudinary cloud name |
| `CLOUDINARY_API_KEY` | Image mode | Cloudinary API key |
| `CLOUDINARY_API_SECRET` | Image mode | Cloudinary API secret |

Use a disposable database, for example `estatevista_demo`.

## Commands

### Dry run (recommended first step)

A dry run validates the schema, counts existing seed rows, and prints projected
counts without writing anything. It does not require passwords or database
confirmation.

```powershell
$env:DB_URL = "jdbc:postgresql://localhost:5432/estatevista_demo"
$env:DB_USERNAME = "estatevista"
$env:DB_PASSWORD = "..."

java -jar target/estatevista-backend-0.1.0-SNAPSHOT.jar seed-demo --dry-run
```

### Real run

A real run requires the operator to repeat the exact connected catalog name and
to provide all three account passwords.

```powershell
$env:DB_URL = "jdbc:postgresql://localhost:5432/estatevista_demo"
$env:DB_USERNAME = "estatevista"
$env:DB_PASSWORD = "..."
$env:SEED_ADMIN_PASSWORD = "..."
$env:SEED_AGENT_PASSWORD = "..."
$env:SEED_BUYER_PASSWORD = "..."

java -jar target/estatevista-backend-0.1.0-SNAPSHOT.jar `
  seed-demo --confirm-database=estatevista_demo
```

### Custom volume

```powershell
java -jar target/estatevista-backend-0.1.0-SNAPSHOT.jar `
  seed-demo --count=20 --favorites=4 --inquiries=3 `
  --conversations=2 --messages=10 --notifications=6 `
  --confirm-database=estatevista_demo
```

Counts are clamped to what the schema can represent. For example, the
conversation count is bounded by the published property count, and duplicate favorites or
active inquiries are ignored by database uniqueness rules.

### Images and publication

Publication requires at least one image and exactly one primary image. Provide
licensed images in one of these layouts:

```text
SEED_IMAGE_DIR/
  Apartment/       *.jpg|*.jpeg|*.png|*.webp
  Villa/
  Independent House/
  Penthouse/
  Office Space/
  Retail Shop/
  Showroom/
  Warehouse/
  Commercial Plot/
```

or:

```text
SEED_IMAGE_DIR/
  RESIDENTIAL/Apartment/
  RESIDENTIAL/Villa/
  ...
  COMMERCIAL/Office Space/
  ...
```

Each published property receives 3–5 images, ordered with exactly one primary
image. Images pass through the existing sanitizer (5 MB, 200–6000 px, 40 MP,
JPG/JPEG/PNG/WebP) and the existing `ImageStorage` boundary. Public IDs are
deterministic, so reruns do not upload duplicate Cloudinary assets. If any
upload fails, assets uploaded during that attempt are deleted and the
transaction rolls back.

```powershell
$env:CLOUDINARY_ENABLED = "true"
$env:CLOUDINARY_CLOUD_NAME = "..."
$env:CLOUDINARY_API_KEY = "..."
$env:CLOUDINARY_API_SECRET = "..."
$env:SEED_IMAGE_DIR = "D:\licensed-estate-images"

java -jar target/estatevista-backend-0.1.0-SNAPSHOT.jar `
  seed-demo --images --confirm-database=estatevista_demo
```

If Cloudinary credentials or properly licensed images are unavailable, run
without `--images`. The seeder reports a prominent warning that the published
target was not met and skips interactions because favorites, inquiries,
conversations, and notifications require published properties. Properties
remain `DRAFT`. The seeder never fabricates image URLs or uploads.

## Idempotency

- Every seeded account, property, detail row, image, favorite, inquiry,
  conversation, message, and notification has a stable UUID derived from a
  fixed namespace and a logical key.
- Rerunning the same command creates zero duplicates.
- Running `seed-full` after `seed-demo` reuses the demo rows and adds the
  remaining properties.
- Running `seed-demo` after `seed-full` does not delete or downgrade the extra
  full rows. It is non-destructive.
- Unrelated accounts and business rows are never selected for update or
  deletion.

## Verification queries

Run these counts on a disposable database containing only seeded data.

```sql
select count(*) from properties;
select count(*) from users where lower(email) like 'seed.%@estatevista.local';
select status, count(*) from properties group by status;
select count(*) from property_images;
select count(*) from favorites;
select count(*) from inquiries;
select count(*) from conversations;
select count(*) from messages;
select count(*) from notifications;
```

## Troubleshooting

| Symptom | Cause / action |
| --- | --- |
| `Flyway ... checksum mismatch` during normal startup | The seed command also rejects checksum mismatches during read-only Flyway validation. Investigate the migration history with the database owner. |
| `missing required tables` | The target catalog is not migrated to V20. Apply approved migrations first; the seeder never migrates. |
| `Database confirmation does not match` | `--confirm-database` must exactly match `select current_database()`. |
| `Seeding is refused under the prod profile` | Unset `SPRING_PROFILES_ACTIVE=prod`; use a disposable catalog. |
| `Missing licensed seed image directories` | Add images for every published subtype, or omit `--images`. |
| `no ImageStorage adapter is configured` | Set `CLOUDINARY_ENABLED=true` and credentials, or omit `--images`. |
| `already exists without an active owner grant` | Grant owner explicitly with `owner-operator`. |
| Requested conversations were fewer than requested | Expected: one buyer can have at most one conversation per property. |

## Limitations

- Without a configured image adapter and licensed images, the demo cannot
  publish properties or seed interactions.
- Published and draft targets are targets, not guaranteed outcomes when the
  prerequisite guard rejects a row.
- The seeder does not delete data during downgrade or reruns.
- The seeder does not create Flyway history, schema objects, roles, categories,
  subtypes, or amenities. Those are reference/schema responsibilities.
