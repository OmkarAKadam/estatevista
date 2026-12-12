# EstateVista Data Seeding Guide

Both seed commands populate a migrated, disposable catalog. Flyway owns the schema. The seeder refuses the production profile and production-looking catalogs. Use a verified disposable target and review the dry-run counts before applying a real run. Follow [development setup](DEVELOPMENT_SETUP.md) to create the catalog and apply V1–V25 before seeding.

| Target | `seed-demo` | `seed-full` |
|---|---:|---:|
| Shared seed accounts | 3 | 3 |
| Properties (residential / commercial) | 40 (25 / 15) | 100 (65 / 35) |
| Published / draft in image mode | 35 / 5 | 90 / 10 |
| Favorites | 8 | 20 |
| Inquiries | 6 | 15 |
| Conversations | 3 | 8 |
| Messages | 25 | 80 |
| Notifications | 15 | 30 |

Demo residential targets are 10 apartments, 6 villas, 5 independent houses and 4 penthouses. Demo commercial targets are 6 offices, 5 retail shops, 2 showrooms, 1 warehouse and 1 plot. Full targets are 25 apartments, 15 villas, 15 independent houses, 10 penthouses, 15 offices, 10 shops, 5 showrooms, 3 warehouses and 2 plots. Requested row-house volume uses the existing independent-house subtype.

Full reuses Demo property indexes 0–39 and adds 40–99. Both reuse the same accounts and preserve existing message IDs. Rerunning Demo leaves additional Full records in place. PostgreSQL enforces one conversation per buyer and property.

### Deterministic property coordinates

Every seeded property receives a realistic, deterministic paired `latitude` / `longitude` for its existing fictional city/locality. **Curated locality anchors** are shipped in code; no geocoding, address autocomplete, external API, paid service, or network lookup is used. Coordinates are approximate locality anchors for fictional listings, **not verified addresses of real properties**. Locality-appropriate anchors are reused for multiple listings in one locality, unrelated cities are not assigned one shared point, ranges are `-90..90` / `-180..180`, and both values are present. Values are deterministic across equivalent fresh runs; reused rows are not overwritten merely to regenerate coordinates. Dataset counts, published/draft totals, titles, classifications, prices, account relationships, images, inquiries, conversations, notifications, favorites, reset/idempotency and Flyway checksum checks are unchanged. Published seeded properties are usable with viewport discovery; drafts remain excluded.

Demo: 40 properties (25 residential / 15 commercial; 35 published / 5 draft). Full: 100 properties (65 residential / 35 commercial; 90 published / 10 draft).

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


## Commands

Run the commands from `backend/` after building the JAR with `mvn -q -DskipTests package`. Replace `seed-full` with `seed-demo` for the smaller dataset and use the exact name of your catalog.

### Dry run

A dry run validates the schema and prints projected counts without writing. It
does not require passwords or confirmation.

```powershell
$env:DB_URL = "jdbc:postgresql://localhost:5432/estatevista_demo"
$env:DB_USERNAME = "estatevista"
$env:DB_PASSWORD = "..."

java -jar target/estatevista-backend-0.1.0-SNAPSHOT.jar seed-full --dry-run
```

### Real run

```powershell
$env:DB_URL = "jdbc:postgresql://localhost:5432/estatevista_demo"
$env:DB_USERNAME = "estatevista"
$env:DB_PASSWORD = "..."
$env:SEED_ADMIN_PASSWORD = "..."
$env:SEED_AGENT_PASSWORD = "..."
$env:SEED_BUYER_PASSWORD = "..."

java -jar target/estatevista-backend-0.1.0-SNAPSHOT.jar `
  seed-full --confirm-database=estatevista_demo
```

To target the documented full catalog after it is migrated and authorized:

```powershell
$env:DB_URL = "jdbc:postgresql://localhost:5432/estatevista"
java -jar target/estatevista-backend-0.1.0-SNAPSHOT.jar `
  seed-full --confirm-database=estatevista
```

### Custom volume

```powershell
java -jar target/estatevista-backend-0.1.0-SNAPSHOT.jar `
  seed-full --count=120 --favorites=24 --inquiries=18 `
  --conversations=3 --messages=90 --notifications=36 `
  --confirm-database=estatevista_demo
```

A custom count above 100 repeats the approved slot pattern. Slugs and UUIDs
remain unique because they include the property index.

### Images and publication

Publication requires at least one image and exactly one primary image. Provide
licensed images under `SEED_IMAGE_DIR` using either
`SEED_IMAGE_DIR/<subtype>/` or `SEED_IMAGE_DIR/<category>/<subtype>/`. Each
published property receives 3–5 images with one primary image.

```powershell
$env:CLOUDINARY_ENABLED = "true"
$env:CLOUDINARY_CLOUD_NAME = "..."
$env:CLOUDINARY_API_KEY = "..."
$env:CLOUDINARY_API_SECRET = "..."
$env:SEED_IMAGE_DIR = "D:\licensed-estate-images"

java -jar target/estatevista-backend-0.1.0-SNAPSHOT.jar `
  seed-full --images --confirm-database=estatevista_demo
```

Images pass through the existing sanitizer and `ImageStorage` adapter. Public
IDs are deterministic, so reruns do not duplicate Cloudinary uploads. If any
step fails, assets uploaded during that attempt are deleted and the database
transaction rolls back.

If Cloudinary credentials or licensed images are unavailable, omit `--images`.
The seeder reports a prominent warning that the 90/10 publication target was
not met and skips interactions because they require published properties.
Properties remain `DRAFT`. The seeder never fabricates image URLs or uploads.

## Validation and safety

Before writing, the command:

1. Rejects the `prod` profile and production-looking catalog names.
2. Requires `--confirm-database` to exactly match the connected catalog.
3. Requires all three account passwords for a real run.
4. Verifies required Stage 9 tables and columns, the approved roles, categories,
   subtypes, and amenities.
5. Refuses to run when `flyway_schema_history` contains a failed migration.
6. Refuses publication unless the property has a positive price, a valid
   currency, location and coordinates, one category detail row, an active agent,
   at least one image, and exactly one primary image.

Both modes validate the existing schema and Flyway history, including
checksums, in read-only preflight. Database migrations remain a separate operation.

## Idempotency

- Stable deterministic UUIDs are used for every seed-owned row.
- Inserts use `ON CONFLICT DO NOTHING`, so reruns never duplicate rows.
- Existing seed rows are reused, not recreated.
- Existing images are not uploaded again.
- Unrelated accounts and business rows are never updated or deleted.
- Demo-to-full is an expansion; full-to-demo is non-destructive.

## Verification queries

Run these counts on a disposable database containing only seeded data.

```sql
select count(*) from properties;
select status, count(*) from properties group by status;
select count(*) from property_images;
select count(*) from favorites;
select count(*) from inquiries;
select count(*) from conversations;
select count(*) from messages;
select count(*) from notifications;
select count(*) from conversation_read_states;
select count(*) from owner_authorizations
 where user_id = (select id from users where email = 'seed.admin@estatevista.local');
```

Expected defaults with images enabled: 100 properties, 90 published, 10 draft,
360 images, 20 favorites, 15 inquiries, 8 conversations, 80 messages,
30 notifications, 16 read states (buyer + agent per conversation).

Without images, expect 100 draft properties and zero interactions.

## Troubleshooting

| Symptom | Cause / action |
| --- | --- |
| `missing required tables: [owner_authorizations, account_action_tokens]` | The catalog is behind V20. Apply approved migrations; never repair Flyway history as part of seeding. |
| `Flyway ... checksum mismatch` during normal startup | The seed command also rejects checksum mismatches during read-only Flyway validation. Investigate the migration history with the database owner. |
| `Database confirmation does not match` | `--confirm-database` must exactly match `select current_database()`. |
| `Seeding is refused under the prod profile` | Unset `SPRING_PROFILES_ACTIVE=prod`; use a disposable catalog. |
| `Missing licensed seed image directories` | Add images for every published subtype, or omit `--images`. |
| `already exists without an active owner grant` | Grant owner explicitly with `owner-operator`; the seeder will not silently grant it. |
| Fewer conversations than requested | One buyer can have one conversation per published property. Existing manually created or closed conversations can limit the available targets. |
| Fewer favorites/inquiries than requested | Duplicate pairs are suppressed by database uniqueness; publish more properties or lower the request. |

## Limitations

- New uploads require an image adapter and licensed images. An already attached
  primary image can be reused when publication prerequisites are satisfied.
- It cannot create the Stage 9 schema. A catalog behind V17/V20 must be migrated
  by its owner first.
- It does not delete data on downgrade or rerun.
- It does not seed audit logs, sessions, rate-limit events, or Flyway history.

## Refresh the existing demonstration database

Run this explicitly scoped refresh only on an approved seeded demonstration catalog. Start from the repository root and use the existing database settings for that catalog. Choose `seed-demo` or `seed-full` to match the intended scope.

```powershell
Set-Location ./backend
mvn -B -DskipTests package
$env:DB_URL = 'jdbc:postgresql://localhost:5432/estatevista_demo'
java -jar ./target/estatevista-backend-0.1.0-SNAPSHOT.jar seed-demo --refresh --dry-run --confirm-database=estatevista_demo
```

After reviewing the preview and approving the changes, apply the same scope.

```powershell
java -jar ./target/estatevista-backend-0.1.0-SNAPSHOT.jar seed-demo --refresh --confirm-database=estatevista_demo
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

## Stage 5 workflow fixtures

Demo and Full runs with interactions populate up to four published seed properties with pending, confirmed, reschedule-proposed and completed visits. Up to four properties receive pending, under-review, dismissed and resolved reports. Fixtures use stable IDs and preserve existing rows on reruns. Future visit times are relative to the first run, so an older local seed may show elapsed requests. New seeded agent profiles include fictional experience, service area and specialization, with business contact publishing disabled. The seeder writes fixture state directly without emitting workflow notifications or recording administrative activity.
