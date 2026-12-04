# Full Data Seeder

`seed-full` populates a fully migrated, disposable EstateVista V2 database with
the larger deterministic data set used for full-flow and performance testing.
It is independent of `seed-demo`, but deliberately reuses the same three
accounts and the same deterministic property prefix so that a demo run can be
expanded into a full run without duplication.

Flyway remains the only schema owner. The seeder never creates, drops,
truncates, or repairs schema objects or migration history.

## What it creates

| Item | Default full target |
| --- | --- |
| Seeded accounts | 3 (`ADMIN`, `AGENT`, `BUYER`) |
| Properties | 100 (65 residential, 35 commercial) |
| Published / draft | 90 / 10 (requires images; see below) |
| Favorites | 20 |
| Inquiries | 15 |
| Conversations | 3 (maximum valid for one buyer) |
| Messages | 80 |
| Notifications | 30 |

Residential distribution: 25 Apartments, 15 Villas, 15 Independent Houses,
10 Penthouses. Commercial distribution: 15 Office Spaces, 10 Retail Shops,
5 Showrooms, 3 Warehouses, 2 Commercial Plots.

The approved subtype catalogue has no **Row house** subtype. The requested
row-house volume is mapped to **Independent House**. No schema or business rule
is changed for this adjustment.

The conversation target is **8** in the mode definition, but the database
enforces `UNIQUE (buyer_id, property_id)`. With one seeded buyer the maximum
valid count is **3**, so the seeder caps the count and reports the adjustment.
It does not add buyer accounts to force a higher number.

## Relationship to the demo seeder

`seed-full` builds on the exact demo property prefix:

- `seed-demo` creates property indexes `0..39`.
- `seed-full` reuses `0..39` and adds `40..99`.
- Accounts are the same in both modes.
- Rerunning either command never duplicates a seed-owned row.
- Running `seed-demo` after `seed-full` is non-destructive: the extra full rows
  remain. It is not a reset or a downgrade command.

The full plan still satisfies its own subtype totals because the additional
rows are distributed to reach the approved 65/35 split.

## Prerequisites

1. PostgreSQL is running and the target catalog is disposable.
2. The catalog has been migrated to **V20** (Stage 9). Required tables include
   `owner_authorizations` and `account_action_tokens`.
3. The backend artifact is built:

   ```powershell
   cd backend
   mvn -q -DskipTests package
   ```

4. The target catalog is **not** production. The command rejects the `prod`
   Spring profile and catalog names containing `prod`.

### Known current database state

The `estatevista` catalog in this environment is migrated only through **V17**
and intentionally has a V17 checksum mismatch. It is missing V18–V20, including
`owner_authorizations` and `account_action_tokens`. The full seeder therefore
refuses to write to it and reports the missing schema. Do **not** repair Flyway
history or apply unreviewed migrations as part of seeding. The catalog owner
must apply the approved migrations first, then rerun the seeder.

For repeatable verification, use a disposable catalog such as
`estatevista_demo` (migrated through V20) and pass
`--confirm-database=estatevista_demo`.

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

Flyway migration and validation are disabled for the seeding command itself so
that the command can operate on a database whose history is intentionally not
repaired. The read-only schema validator is authoritative for the seed run. The
command does not modify `flyway_schema_history`.

## Idempotency

- Stable deterministic UUIDs are used for every seed-owned row.
- Inserts use `ON CONFLICT DO NOTHING`, so reruns never duplicate rows.
- Existing seed rows are reused, not recreated.
- Existing images are not uploaded again.
- Unrelated accounts and business rows are never updated or deleted.
- Demo-to-full is an expansion; full-to-demo is non-destructive.

## Verification queries

```sql
select count(*) from properties where slug like 'seed-%';
select status, count(*) from properties where slug like 'seed-%' group by status;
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
360 images, 20 favorites, 15 inquiries, 3 conversations, 80 messages,
30 notifications, 6 read states (buyer + agent per conversation).

Without images, expect 100 draft properties and zero interactions.

## Troubleshooting

| Symptom | Cause / action |
| --- | --- |
| `missing required tables: [owner_authorizations, account_action_tokens]` | The catalog is behind V20. Apply approved migrations; never repair Flyway history as part of seeding. |
| `Flyway ... checksum mismatch` during normal startup | The seed command disables Flyway; this is expected on the current `estatevista` catalog. Do not repair without owner approval. |
| `Database confirmation does not match` | `--confirm-database` must exactly match `select current_database()`. |
| `Seeding is refused under the prod profile` | Unset `SPRING_PROFILES_ACTIVE=prod`; use a disposable catalog. |
| `Missing licensed seed image directories` | Add images for every published subtype, or omit `--images`. |
| `already exists without an active owner grant` | Grant owner explicitly with `owner-operator`; the seeder will not silently grant it. |
| Fewer conversations than requested | Expected: one buyer can have at most one conversation per property (maximum 3 in this data set). |
| Fewer favorites/inquiries than requested | Duplicate pairs are suppressed by database uniqueness; publish more properties or lower the request. |

## Limitations

- The full seeder cannot publish without an image adapter and licensed images.
- It cannot create the Stage 9 schema. A catalog behind V17/V20 must be migrated
  by its owner first.
- It does not delete data on downgrade or rerun.
- It does not seed audit logs, sessions, rate-limit events, or Flyway history.
