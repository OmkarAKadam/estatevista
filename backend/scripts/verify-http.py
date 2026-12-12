import http.cookiejar
import json
import os
from pathlib import Path
import secrets
import shutil
import re
import subprocess
import time
import urllib.error
import urllib.request
from datetime import datetime, timedelta, timezone
from urllib.parse import urlencode


ROOT = Path(__file__).resolve().parent
REPO_ROOT = ROOT.parents[1]

# Only an explicitly owned, empty disposable database is accepted. The name
# check is an additional safeguard, never a reason to reset or truncate data.
DB = os.environ.get("ESTATEVISTA_TEST_DATABASE", "estatevista_test")
PSQL = os.environ.get("ESTATEVISTA_PSQL") or shutil.which("psql")
if not PSQL:
    raise SystemExit("psql was not found; set ESTATEVISTA_PSQL or add PostgreSQL bin to PATH")

PG_HOST = os.environ.get("ESTATEVISTA_PG_HOST", "localhost")
PG_PORT = os.environ.get("ESTATEVISTA_PG_PORT", "55433")
PG_USER = os.environ.get("ESTATEVISTA_PG_USER", "postgres")
PG_PASSWORD = os.environ.get("ESTATEVISTA_PG_PASSWORD", "")
DISPOSABLE = os.environ.get("ESTATEVISTA_DISPOSABLE", "").lower() in {"1", "true", "yes"}
SENTINEL_NAME = ".estatevista-disposable-test"
SENTINEL_MAGIC = "EstateVista disposable PostgreSQL test cluster v1"
EXPECTED_DATA_DIRECTORY = os.environ.get("ESTATEVISTA_EXPECTED_DATA_DIRECTORY")

PORT = int(os.environ.get("ESTATEVISTA_APP_PORT", "53921"))
ORIGIN = os.environ.get("ESTATEVISTA_ORIGIN", "http://localhost:5500")
LAUNCH_APP = os.environ.get("ESTATEVISTA_LAUNCH_APP", "1").lower() in {"1", "true", "yes"}
BASE = os.environ.get("ESTATEVISTA_BASE_URL", f"http://127.0.0.1:{PORT}")
PASSWORD = "Ev9-" + secrets.token_urlsafe(25)
EMAIL_DOMAIN = os.environ.get("ESTATEVISTA_TEST_EMAIL_DOMAIN", "stage2.example.invalid")
VERIFICATION_DIR = Path(os.environ.get(
    "ESTATEVISTA_VERIFICATION_DIR",
    REPO_ROOT / "docs" / "validation" / "v3" / "stage-2"))
rows = []


def sql(statement):
    command = [PSQL, "-X", "-w", "-h", PG_HOST, "-p", PG_PORT,
               "-U", PG_USER, "-d", DB, "-Atq", "-v", "ON_ERROR_STOP=1", "-c", statement]
    environment = {**os.environ, "PGPASSWORD": PG_PASSWORD}
    return subprocess.check_output(command, text=True, env=environment).strip()


def verify_disposable_database(require_empty_schema=False):
    """Verify identity, directory, explicit ownership and optional empty schema."""
    if not DISPOSABLE:
        raise SystemExit("Set ESTATEVISTA_DISPOSABLE=1 only for a disposable verification cluster")
    if DB == "postgres" or DB.startswith("template") or DB in {"estatevista", "estatevista_dev",
            "estatevista_development", "estatevista_prod", "estatevista_production", "production", "prod", "development", "dev"}:
        raise SystemExit("Refusing protected database target")
    if not re.fullmatch(r"estatevista_test(?:_[A-Za-z0-9_]+)?", DB):
        raise SystemExit("Database must be estatevista_test or begin estatevista_test_")

    identity = sql("select current_database(), current_setting('data_directory'), "
                   "(select count(*) from pg_tables where schemaname='public')")
    try:
        current_database, data_directory, table_count = identity.split("|", 2)
    except ValueError as error:
        raise SystemExit("Could not verify disposable database identity") from error
    if current_database != DB:
        raise SystemExit("Actual database name does not match requested disposable database")

    actual_data_directory = Path(data_directory).resolve()
    if EXPECTED_DATA_DIRECTORY and actual_data_directory != Path(EXPECTED_DATA_DIRECTORY).resolve():
        raise SystemExit("Actual PostgreSQL data_directory does not match ESTATEVISTA_EXPECTED_DATA_DIRECTORY")

    sentinel_path = actual_data_directory / SENTINEL_NAME
    if not sentinel_path.is_file():
        raise SystemExit("Disposable cluster ownership sentinel is missing")
    try:
        sentinel = json.loads(sentinel_path.read_text(encoding="utf-8-sig"))
    except (OSError, json.JSONDecodeError) as error:
        raise SystemExit("Disposable cluster ownership sentinel is unreadable") from error
    if sentinel.get("magic") != SENTINEL_MAGIC or sentinel.get("disposable") is not True:
        raise SystemExit("Disposable cluster is not explicitly owned by EstateVista verification")
    if Path(str(sentinel.get("clusterDir", ""))).resolve() != actual_data_directory:
        raise SystemExit("Disposable cluster ownership directory does not match actual data_directory")

    if require_empty_schema and table_count.strip() != "0":
        raise SystemExit("Expected an empty disposable schema; no data will be reset")
    return actual_data_directory


def client():
    return urllib.request.build_opener(urllib.request.HTTPCookieProcessor(http.cookiejar.CookieJar()))


def request(http, method, path, body=None, csrf=None, media="application/json"):
    headers = {"Origin": ORIGIN}
    if csrf:
        headers["X-CSRF-TOKEN"] = csrf
    if body is not None:
        headers["Content-Type"] = media
        if isinstance(body, dict):
            body = json.dumps(body).encode()
        elif isinstance(body, str):
            body = body.encode()
    outgoing = urllib.request.Request(BASE + path, method=method, data=body, headers=headers)
    try:
        response = http.open(outgoing, timeout=20)
    except urllib.error.HTTPError as error:
        response = error
    with response:
        return response.status, response.headers, json.loads(response.read())


def verify(http, method, path, label, expected, code=None, *, body=None, csrf=None,
           field=None, check=None, check_label="", media="application/json"):
    status, headers, response = request(http, method, path, body, csrf, media)
    actual_code = response.get("error", {}).get("code")
    actual_fields = [field["field"] for field in response.get("error", {}).get("details", [])]
    behavior = actual_code or ("success" if response.get("success") else "health")
    expected_behavior = code or ("success" if path != "/api/v1/health" else "health")
    if field:
        expected_behavior += f", field `{field}`"
        behavior += f", field `{field}`" if field in actual_fields else ", expected field absent"
    checked = check(response, headers) if check else True
    passed = status == expected and actual_code == code and (not field or field in actual_fields) and checked
    result = "Pass" if passed else "FAIL"
    print(f"{method} {path} | {label} | {status} {behavior} | {result}", flush=True)
    parts = path.split("/")
    normalized_path = "/".join("{id}" if len(part) == 36 and part.count("-") == 4 else part
                               for part in parts)
    detail = f"{check_label} ({'verified' if checked else 'failed'})" if check else "Read-only or no business mutation"
    rows.append(f"| {method} `{normalized_path}` | {label} | {expected} {expected_behavior} | "
                f"{status} {behavior} | {detail} | {result} |")
    return response, headers


def email(label):
    return f"{label}@{EMAIL_DOMAIN}"


def registration(label, **fields):
    return {"firstName": "Stage", "lastName": "Verification", "email": email(label),
            "password": PASSWORD, **fields}


def users(label):
    return sql(f"select count(*) from users where email = '{email(label)}'")


def sign_in(label):
    http = client()
    _, headers = verify(http, "GET", "/api/v1/auth/csrf", "Session-bound CSRF bootstrap", 200,
                        check=lambda data, headers: bool(headers["X-CSRF-TOKEN"]), check_label="CSRF header emitted")
    _, headers = verify(http, "POST", "/api/v1/auth/login", f"Valid {label} credentials", 200,
                        body={"email": email(label), "password": PASSWORD},
                        csrf=headers["X-CSRF-TOKEN"],
                        check=lambda data, headers: bool(headers["X-CSRF-TOKEN"]), check_label="CSRF rotated")
    return http, headers["X-CSRF-TOKEN"]


def run():
    anonymous = client()
    verify(anonymous, "GET", "/api/v1/health", "Application health and policy header", 200,
           check=lambda data, headers: data["status"] == "UP" and
           headers["Permissions-Policy"] == "camera=(), microphone=(), geolocation=(self)",
           check_label="UP and exact Permissions-Policy header")
    verify(anonymous, "GET", "/api/v1/users/me", "No session", 401, "UNAUTHORIZED")
    verify(anonymous, "POST", "/api/v1/auth/register", "Alphabetic phone", 400, "VALIDATION_ERROR",
           field="phone", body=registration("invalid-phone", phone="1-800-FLOWERS"),
           check=lambda data, headers: users("invalid-phone") == "0", check_label="No user row")
    verify(anonymous, "POST", "/api/v1/auth/register", "Numeric JSON phone", 400, "BAD_REQUEST",
           body=registration("wrong-type", phone=123456),
           check=lambda data, headers: users("wrong-type") == "0", check_label="No user row")
    verify(anonymous, "POST", "/api/v1/auth/register", "Unexpected null role", 400, "VALIDATION_ERROR",
           field="role", body=registration("unknown-role", role=None),
           check=lambda data, headers: users("unknown-role") == "0", check_label="No user row")
    missing = registration("missing-password")
    del missing["password"]
    verify(anonymous, "POST", "/api/v1/auth/register", "Missing password", 400, "VALIDATION_ERROR",
           field="password", body=missing,
           check=lambda data, headers: users("missing-password") == "0", check_label="No user row")
    verify(anonymous, "POST", "/api/v1/auth/register", "Whitespace-only password", 400, "VALIDATION_ERROR",
           field="password", body=registration("blank-password", password=" " * 12),
           check=lambda data, headers: users("blank-password") == "0", check_label="No user row")
    verify(anonymous, "POST", "/api/v1/auth/register", "Malformed JSON", 400, "BAD_REQUEST",
           body='{"firstName":', check=lambda data, headers: sql("select count(*) from users") == "0",
           check_label="No user rows")
    formatted = "+1 (202) 555-0123"
    verify(anonymous, "POST", "/api/v1/auth/register", "Valid international formatting", 201,
           body=registration("buyer", phone=f" {formatted} "),
           check=lambda data, headers: sql(f"select phone from users where email = '{email('buyer')}'") == formatted,
           check_label="Phone persisted with outer whitespace removed")
    for label, options in [("admin", {}), ("agent", {"phone": ""})]:
        verify(anonymous, "POST", "/api/v1/auth/register", f"Optional phone {label} fixture", 201,
               body=registration(label, **options),
               check=lambda data, headers: sql(f"select phone is null from users where email = '{email(label)}'") == "t",
               check_label="SQL NULL")

    sql(f"""update users set role_id = (select id from roles where name = 'ADMIN') where email = '{email('admin')}';
            update users set role_id = (select id from roles where name = 'AGENT') where email = '{email('agent')}';
            insert into owner_authorizations (id, user_id) select gen_random_uuid(), id from users
            where email = '{email('admin')}';""")
    buyer, buyer_csrf = sign_in("buyer")
    admin, admin_csrf = sign_in("admin")
    agent, agent_csrf = sign_in("agent")
    activation = client()
    _, headers, _ = request(activation, "GET", "/api/v1/auth/csrf")
    email_csrf = headers["X-CSRF-TOKEN"]
    for action in ("activation/resend", "recovery/request"):
        verify(activation, "POST", f"/api/v1/auth/{action}", "Email feature disabled", 503,
               "SERVICE_UNAVAILABLE", body={"email": email("buyer")}, csrf=email_csrf)
    verify(activation, "POST", "/api/v1/auth/activation/confirm", "Invalid buyer activation code", 400,
           "VALIDATION_ERROR", body={"token": "invalid"}, csrf=email_csrf)
    verify(activation, "POST", "/api/v1/auth/recovery/complete", "Unknown recovery code", 400,
           "BAD_REQUEST", body={"token": "a" * 43, "newPassword": PASSWORD}, csrf=email_csrf)
    contact = {"name": "Stage Verification", "email": email("buyer"), "subject": "general",
               "message": "Disposable verification of the Contact endpoint."}
    verify(activation, "POST", "/api/v1/contact", "Contact requires CSRF", 403, "FORBIDDEN", body=contact)
    verify(activation, "POST", "/api/v1/contact", "Contact feature disabled", 503, "SERVICE_UNAVAILABLE",
           body=contact, csrf=email_csrf)
    verify(activation, "POST", "/api/v1/auth/reset-password", "Whitespace-only activation password", 400,
           "VALIDATION_ERROR", field="newPassword", csrf=headers["X-CSRF-TOKEN"],
           body={"token": "unused-fixture-token", "newPassword": " " * 12},
           check=lambda data, headers: sql("select count(*) from account_action_tokens") == "0",
           check_label="No account token or password workflow started")
    verify(buyer, "PATCH", "/api/v1/users/me", "Missing CSRF", 403, "FORBIDDEN",
           body={"phone": "123456"})
    verify(buyer, "PATCH", "/api/v1/users/me", "Overlong phone", 400, "VALIDATION_ERROR",
           field="phone", body={"phone": "1" * 21}, csrf=buyer_csrf,
           check=lambda data, headers: sql(f"select phone from users where email = '{email('buyer')}'") == formatted,
           check_label="Phone unchanged")
    verify(buyer, "PATCH", "/api/v1/users/me", "Whitespace-only Unicode name", 400, "VALIDATION_ERROR",
           field="firstName", body={"firstName": " \u2003 "}, csrf=buyer_csrf,
           check=lambda data, headers: sql(f"select first_name from users where email = '{email('buyer')}'") == "Stage",
           check_label="Name unchanged")
    verify(buyer, "PATCH", "/api/v1/users/me", "Explicit null clears optional phone", 200,
           body={"phone": None}, csrf=buyer_csrf,
           check=lambda data, headers: sql(f"select phone is null from users where email = '{email('buyer')}'") == "t",
           check_label="SQL NULL")
    verify(buyer, "GET", "/api/v1/admin/users", "Buyer lacks privileged access", 403, "FORBIDDEN")
    managed = {"firstName": "Managed", "lastName": "Agent", "email": email("managed"),
               "role": "AGENT", "currentPassword": PASSWORD}
    verify(admin, "POST", "/api/v1/admin/users", "Missing agency for managed agent", 400, "VALIDATION_ERROR",
           field="agencyName", body=managed, csrf=admin_csrf,
           check=lambda data, headers: users("managed") == "0", check_label="No managed user row")
    managed["agencyName"] = "Test Agency"
    verify(admin, "POST", "/api/v1/admin/users", "Invalid managed phone", 400, "VALIDATION_ERROR",
           field="phone", body={**managed, "phone": "12/34"}, csrf=admin_csrf,
           check=lambda data, headers: users("managed") == "0", check_label="No managed user row")
    result, _ = verify(admin, "POST", "/api/v1/admin/users", "Valid local managed phone", 201,
                       body={**managed, "phone": "020 1234-5678"}, csrf=admin_csrf,
                       check=lambda data, headers: users("managed") == "1", check_label="One managed user row")
    managed_id = sql(f"select id from users where email = '{email('managed')}'")
    verify(admin, "PATCH", f"/api/v1/admin/users/{managed_id}", "Invalid managed phone update", 400,
           "VALIDATION_ERROR", field="phone", csrf=admin_csrf,
           body={"currentPassword": PASSWORD, "phone": "123ABC"},
           check=lambda data, headers: sql(f"select phone from users where id = '{managed_id}'") == "020 1234-5678",
           check_label="Phone unchanged")
    verify(admin, "PATCH", f"/api/v1/admin/users/{managed_id}", "Whitespace-only managed name", 400,
           "VALIDATION_ERROR", field="lastName", csrf=admin_csrf,
           body={"currentPassword": PASSWORD, "lastName": " \u2003 "},
           check=lambda data, headers: sql(f"select last_name from users where id = '{managed_id}'") == "Agent",
           check_label="Name unchanged")

    for query, expectation, code, field in [
        ("page=2147483647&size=100", "JPA offset exceeds integer range", "VALIDATION_ERROR", "page"),
        ("minPrice=10&maxPrice=1", "Inverted price bounds", "VALIDATION_ERROR", "minPrice"),
        ("minPrice=-1", "Negative price bound", "VALIDATION_ERROR", "minPrice"),
        ("minPrice=", "Explicit blank decimal", "BAD_REQUEST", None),
        ("categoryId=1-1-1-1-1", "Noncanonical UUID", "BAD_REQUEST", None),
    ]:
        verify(anonymous, "GET", "/api/v1/properties?" + query, expectation, 400, code, field=field)
    verify(anonymous, "GET", "/api/v1/properties?minPrice=0&maxPrice=100&size=1", "Valid numeric filters", 200)
    verify(anonymous, "GET", "/api/v1/properties/1-1-1-1-1", "Noncanonical path UUID", 400, "BAD_REQUEST")

    category, subtype = sql("""select c.id, s.id from property_categories c join property_subtypes s
                               on s.category_id = c.id where c.name = 'RESIDENTIAL' order by s.id limit 1""").split("|")
    agent_id = sql(f"select id from users where email = '{email('agent')}'")
    property_body = {"title": "Stage 2.1 test listing", "description": "A disposable verification fixture.",
                     "categoryId": category, "subtypeId": subtype, "listingType": "SALE",
                     "primaryAgentId": agent_id, "price": 325000.50, "currencyCode": "USD",
                     "location": {"city": "Test City", "locality": "Test Locality",
                                 "state": "Test State", "country": "Test Country",
                                 "latitude": 22.3, "longitude": 73.2},
                     "residentialDetails": {"bedrooms": 2}}
    result, _ = verify(admin, "POST", "/api/v1/properties", "Valid listing and typed nested fields", 201,
                       csrf=admin_csrf, body=property_body,
                       check=lambda data, headers: sql("select count(*) from properties") == "1",
                       check_label="One DRAFT listing row")
    property_id = result["data"]["id"]
    route = f"/api/v1/properties/{property_id}"
    for patch, label, code, field in [
        ({"price": None}, "Explicit null price", "VALIDATION_ERROR", "price"),
        ({"location": {"city": None}}, "Explicit null nested city", "VALIDATION_ERROR", "location.city"),
        ({"location": {"unexpected": None}}, "Unknown null nested field", "VALIDATION_ERROR", "unexpected"),
        ({"residentialDetails": {"bedrooms": -1}}, "Negative nested bedrooms", "VALIDATION_ERROR", "residentialDetails.bedrooms"),
        ({"residentialDetails": {"bedrooms": 1.5}}, "Fractional integer", "BAD_REQUEST", None),
        ({"amenityIds": ["1-1-1-1-1"]}, "Noncanonical UUID in JSON array", "BAD_REQUEST", None),
    ]:
        verify(agent, "PATCH", route, label, 400, code, field=field, csrf=agent_csrf, body=patch,
               check=lambda data, headers: sql(f"select price, city, updated_by is null from properties where id = '{property_id}'")
               == "325000.50|Test City|t", check_label="Listing unchanged")
    verify(agent, "PATCH", route, "Valid partial update", 200, body={"price": 345000.50}, csrf=agent_csrf,
           check=lambda data, headers: sql(f"select price from properties where id = '{property_id}'") == "345000.50",
           check_label="Price persisted")

    # Stage 4.1 paired optional coordinates: validate + clearing + preservation.
    verify(agent, "PATCH", route, "Valid paired coordinate update", 200, csrf=agent_csrf,
           body={"location": {"latitude": 22.3072, "longitude": 73.1812}},
           check=lambda data, headers: sql(
               f"select latitude = 22.3072 and longitude = 73.1812 from properties where id = '{property_id}'") == "t",
           check_label="Paired coordinates persisted")
    verify(agent, "PATCH", route, "Unrelated edit preserves coordinates", 200, csrf=agent_csrf,
           body={"title": "Stage 2.1 test listing with coordinates"},
           check=lambda data, headers: sql(
               f"select latitude = 22.3072 and longitude = 73.1812 from properties where id = '{property_id}'") == "t",
           check_label="Coordinates unchanged")
    for patch, label, field in [
        ({"location": {"latitude": -90.0000001, "longitude": 73.1812}}, "Invalid latitude", "location.latitude"),
        ({"location": {"latitude": 22.3072, "longitude": -180.0000001}}, "Invalid longitude", "location.longitude"),
        ({"location": {"latitude": 90.0000001, "longitude": 73.1812}}, "Latitude above range", "location.latitude"),
        ({"location": {"latitude": 22.3072, "longitude": 180.0000001}}, "Longitude above range", "location.longitude"),
    ]:
        verify(agent, "PATCH", route, label, 400, "VALIDATION_ERROR", field=field, csrf=agent_csrf, body=patch,
               check=lambda data, headers: sql(
                   f"select latitude = 22.3072 and longitude = 73.1812 from properties where id = '{property_id}'") == "t",
               check_label="Coordinates unchanged")
    verify(agent, "PATCH", route, "Malformed latitude", 400, "BAD_REQUEST", csrf=agent_csrf,
           body={"location": {"latitude": "not-a-number", "longitude": 73.1812}},
           check=lambda data, headers: sql(
               f"select latitude = 22.3072 and longitude = 73.1812 from properties where id = '{property_id}'") == "t",
           check_label="Coordinates unchanged")
    verify(agent, "PATCH", route, "String latitude", 400, "BAD_REQUEST", csrf=agent_csrf,
           body={"location": {"latitude": "22.3072", "longitude": 73.1812}},
           check=lambda data, headers: sql(
               f"select latitude = 22.3072 and longitude = 73.1812 from properties where id = '{property_id}'") == "t",
           check_label="Coordinates unchanged")

    # Partial-pair rejection starts from an explicitly cleared pair.
    verify(agent, "PATCH", route, "Coordinate clearing", 200, csrf=agent_csrf,
           body={"location": {"latitude": None, "longitude": None}},
           check=lambda data, headers: sql(
               f"select latitude is null, longitude is null from properties where id = '{property_id}'") == "t|t",
           check_label="Both coordinates cleared")
    verify(agent, "PATCH", route, "Reject latitude-only partial pair", 400, "VALIDATION_ERROR", csrf=agent_csrf,
           body={"location": {"latitude": 22.3072}},
           check=lambda data, headers: sql(
               f"select latitude is null, longitude is null from properties where id = '{property_id}'") == "t|t",
           check_label="No half-set coordinate")
    verify(agent, "PATCH", route, "Reject longitude-only partial pair", 400, "VALIDATION_ERROR", csrf=agent_csrf,
           body={"location": {"longitude": 73.1812}},
           check=lambda data, headers: sql(
               f"select latitude is null, longitude is null from properties where id = '{property_id}'") == "t|t",
           check_label="No half-set coordinate")
    verify(agent, "PATCH", route, "Restore paired coordinates", 200, csrf=agent_csrf,
           body={"location": {"latitude": 22.3072, "longitude": 73.1812}},
           check=lambda data, headers: sql(
               f"select latitude = 22.3072 and longitude = 73.1812 from properties where id = '{property_id}'") == "t",
           check_label="Coordinates restored")

    verify(anonymous, "GET", route, "Draft coordinate property hidden from public", 404, "NOT_FOUND")
    verify(buyer, "PATCH", route, "Unauthorized property mutation", 403, "FORBIDDEN", csrf=buyer_csrf,
           body={"location": {"latitude": 23.0, "longitude": 74.0}},
           check=lambda data, headers: sql(
               f"select latitude = 22.3072 and longitude = 73.1812 from properties where id = '{property_id}'") == "t",
           check_label="Coordinates unchanged")
    verify(admin, "PATCH", route + "/status", "Illegal DRAFT to SOLD transition", 409, "CONFLICT",
           body={"status": "SOLD"}, csrf=admin_csrf,
           check=lambda data, headers: sql(f"select status from properties where id = '{property_id}'") == "DRAFT",
           check_label="Status unchanged")

    multipart = b"".join(
        b'--evstage21\r\nContent-Disposition: form-data; name="file"; filename="fixture.png"\r\n'
        b"Content-Type: image/png\r\n\r\nfixture\r\n" for _ in range(2)
    ) + b"--evstage21--\r\n"
    verify(agent, "POST", route + "/images", "Duplicate file parts", 400, "VALIDATION_ERROR", field="file",
           csrf=agent_csrf, body=multipart, media="multipart/form-data; boundary=evstage21",
           check=lambda data, headers: sql("select count(*) from property_images") == "0",
           check_label="No image row")

    sql(f"update properties set status = 'PUBLISHED', published_at = now() where id = '{property_id}'")
    verify(anonymous, "GET", route, "Published coordinate property visible", 200,
           check=lambda data, headers: data["data"]["location"]["latitude"] == 22.3072
           and data["data"]["location"]["longitude"] == 73.1812, check_label="Public paired coordinates")

    viewport = {
        "minLatitude": 22.25, "maxLatitude": 22.35,
        "minLongitude": 73.15, "maxLongitude": 73.25, "size": 1,
    }
    verify(anonymous, "GET", "/api/v1/properties?" + urlencode(viewport), "Valid geographic search", 200,
           check=lambda data, headers: bool(data["data"]) and data["meta"]["size"] == 1
           and isinstance(data["meta"]["hasNext"], bool), check_label="Bounded page metadata")
    combined_query = {
        **{key: value for key, value in viewport.items() if key != "size"},
        "keyword": "Stage", "categoryId": category, "subtypeId": subtype, "listingType": "SALE",
        "minPrice": 300000, "maxPrice": 400000, "city": "Test City", "locality": "Test Locality",
        "minBedrooms": 1, "maxBedrooms": 3, "sort": "price_asc", "size": 100,
    }
    verify(anonymous, "GET", "/api/v1/properties?" + urlencode(combined_query),
           "Geographic search combined with existing filters", 200,
           check=lambda data, headers: any(item["id"] == property_id for item in data["data"]),
           check_label="Property inside viewport with matching filters")
    invalid_geographic_queries = [
        {"minLatitude": 22.3},  # incomplete
        {"minLatitude": 22.4, "maxLatitude": 22.3, "minLongitude": 73.1, "maxLongitude": 73.3},
        {"minLatitude": -91, "maxLatitude": 90, "minLongitude": -180, "maxLongitude": 180},
        {"minLatitude": -90, "maxLatitude": 90, "minLongitude": -180, "maxLongitude": 180.1},
        {"minLatitude": -90, "maxLatitude": 90, "minLongitude": 170, "maxLongitude": -170},
        {"minLatitude": "abc", "maxLatitude": 90, "minLongitude": -180, "maxLongitude": 180},
    ]
    for invalid_query in invalid_geographic_queries:
        verify(anonymous, "GET", "/api/v1/properties?" + urlencode(invalid_query),
               "Invalid geographic search bounds", 400, "VALIDATION_ERROR" if
               invalid_query.get("minLatitude") != "abc" else "BAD_REQUEST")

    verify(buyer, "POST", route + "/conversations", "Client-supplied participant", 400, "VALIDATION_ERROR",
           field="buyerId", csrf=buyer_csrf, body={"buyerId": None},
           check=lambda data, headers: sql("select count(*) from conversations") == "0",
           check_label="No conversation row")
    details, _ = verify(buyer, "POST", route + "/conversations", "Eligible buyer and published listing", 201,
                        csrf=buyer_csrf, check=lambda data, headers: sql("select count(*) from conversation_read_states") == "2",
                        check_label="Exactly two participant read states")
    conversation_id = details["data"]["conversationId"]
    verify(buyer, "POST", route + "/conversations", "Repeat creation", 200, csrf=buyer_csrf,
           check=lambda data, headers: sql("select count(*) from conversations") == "1",
           check_label="One permanent conversation")
    verify(admin, "GET", f"/api/v1/conversations/{conversation_id}", "Administrator is outside conversation roles",
           403, "FORBIDDEN")

    # Stage 2.2 notification recipient isolation and read-state verification.
    verify(anonymous, "POST", "/api/v1/auth/register", "Other recipient fixture", 201,
           body=registration("other-recipient"))
    other_recipient, other_recipient_csrf = sign_in("other-recipient")
    buyer_id = sql(f"select id from users where email = '{email('buyer')}'")
    other_recipient_id = sql(f"select id from users where email = '{email('other-recipient')}'")
    notification_id = sql(f"""insert into notifications
        (id, recipient_id, type, title, body, resource_type, resource_id, is_read, event_key, created_at)
        values (gen_random_uuid(), '{buyer_id}', 'NEW_MESSAGE', 'New message', 'Generic', 'CONVERSATION',
                gen_random_uuid(), false, 'verify-http:buyer:' || gen_random_uuid(), now())
        returning id""")
    other_notification_id = sql(f"""insert into notifications
        (id, recipient_id, type, title, body, resource_type, resource_id, is_read, event_key, created_at)
        values (gen_random_uuid(), '{other_recipient_id}', 'NEW_MESSAGE', 'New message', 'Generic', 'CONVERSATION',
                gen_random_uuid(), false, 'verify-http:other:' || gen_random_uuid(), now())
        returning id""")
    verify(buyer, "GET", "/api/v1/notifications/unread-count", "Own unread count", 200,
           check=lambda data, headers: data["data"]["count"] == 1, check_label="One own unread")
    verify(other_recipient, "GET", "/api/v1/notifications/unread-count", "Recipient isolation count", 200,
           check=lambda data, headers: data["data"]["count"] == 1, check_label="Only own recipient counted")
    verify(other_recipient, "PATCH", f"/api/v1/notifications/{notification_id}/read", "Foreign recipient cannot read", 403,
           "FORBIDDEN", csrf=other_recipient_csrf,
           check=lambda data, headers: sql(f"select is_read = false from notifications where id = '{notification_id}'") == "t",
           check_label="Foreign notification unchanged")
    verify(buyer, "PATCH", f"/api/v1/notifications/{notification_id}/read", "Mark own notification read", 200,
           csrf=buyer_csrf,
           check=lambda data, headers: data["data"]["isRead"] is True and data["data"]["readAt"],
           check_label="Read state and readAt")
    first_read_at = sql(f"select read_at from notifications where id = '{notification_id}'")
    verify(buyer, "PATCH", f"/api/v1/notifications/{notification_id}/read", "Repeated read preserves readAt", 200,
           csrf=buyer_csrf,
           check=lambda data, headers: sql(f"select read_at from notifications where id = '{notification_id}'") == first_read_at,
           check_label="First read timestamp retained")
    verify(buyer, "GET", "/api/v1/notifications?isRead=true", "Read filter", 200,
           check=lambda data, headers: any(item["id"] == notification_id and item["isRead"] is True
                                           for item in data["data"]), check_label="Read notification listed")
    verify(buyer, "GET", "/api/v1/notifications?isRead=false", "Unread filter", 200,
           check=lambda data, headers: notification_id not in {item["id"] for item in data["data"]},
           check_label="Read notification excluded")

    # Separate unread rows prove read-all is recipient-scoped and idempotent.
    sql(f"""insert into notifications
        (id, recipient_id, type, title, body, resource_type, resource_id, is_read, event_key, created_at)
        values (gen_random_uuid(), '{buyer_id}', 'NEW_MESSAGE', 'New message', 'Generic', 'CONVERSATION',
                gen_random_uuid(), false, 'verify-http:buyer-extra:' || gen_random_uuid(), now())""")
    verify(buyer, "PATCH", "/api/v1/notifications/read-all", "Mark all own read", 200, csrf=buyer_csrf,
           check=lambda data, headers: data["data"]["updatedCount"] == 1, check_label="Only one remaining own unread")
    verify(buyer, "GET", "/api/v1/notifications/unread-count", "Own unread count after read-all", 200,
           check=lambda data, headers: data["data"]["count"] == 0, check_label="Zero own unread")
    verify(other_recipient, "GET", "/api/v1/notifications/unread-count", "Other recipient still unread", 200,
           check=lambda data, headers: data["data"]["count"] == 1, check_label="Recipient isolation retained")
    verify(buyer, "PATCH", "/api/v1/notifications/read-all", "Repeated read-all", 200, csrf=buyer_csrf,
           check=lambda data, headers: data["data"]["updatedCount"] == 0, check_label="No second update")
    verify(other_recipient, "PATCH", "/api/v1/notifications/read-all", "Other recipient read-all", 200,
           csrf=other_recipient_csrf,
           check=lambda data, headers: data["data"]["updatedCount"] == 1, check_label="Own recipient update only")
    verify(other_recipient, "GET", "/api/v1/notifications/unread-count", "Other recipient read-all result", 200,
           check=lambda data, headers: data["data"]["count"] == 0, check_label="Zero other recipient unread")
    _ = other_notification_id
    verify_stage_51(anonymous, buyer, buyer_csrf, agent, agent_csrf, admin, admin_csrf,
                    other_recipient, other_recipient_csrf, route, property_id, agent_id)
    verify_stage_52(anonymous, property_id)


def verify_stage_51(guest, buyer, buyer_csrf, agent, agent_csrf, admin, admin_csrf,
                    other_buyer, other_buyer_csrf, property_route, property_id, agent_id):
    visit_route = property_route + "/visits"
    report_route = property_route + "/reports"
    profiles = f"/api/v1/agents/{agent_id}"
    tomorrow = datetime.now(timezone(timedelta(hours=5, minutes=30))).date() + timedelta(days=1)
    schedule = {"date": tomorrow.isoformat(), "time": "10:00", "message": "Visit fixture"}

    verify(guest, "GET", profiles, "Stage 5.1 guest agent profile", 200,
           check=lambda data, _: data["data"]["publishedPropertyCount"] == 1 and
           not {"email", "phone", "passwordHash", "oauthId"} & data["data"].keys(),
           check_label="Published count and safe fields")
    own_profile = "/api/v1/agents/me/professional-profile"
    edit = {"biography": "Disposable profile", "experienceYears": 4, "specialization": "BOTH",
            "businessEmail": "example-business@example.invalid", "publishBusinessContacts": False}
    verify(agent, "PUT", own_profile, "Stage 5.1 agent saves private business contact", 200, body=edit, csrf=agent_csrf)
    verify(guest, "GET", profiles, "Stage 5.1 contact opt-out", 200,
           check=lambda data, _: not data["data"].get("businessEmail"), check_label="Business email hidden")
    verify(agent, "PUT", own_profile, "Stage 5.1 publish contact", 200,
           csrf=agent_csrf, body={**edit, "publishBusinessContacts": True})
    verify(guest, "GET", profiles, "Stage 5.1 contact opt-in", 200,
           check=lambda data, _: data["data"]["businessEmail"] == edit["businessEmail"], check_label="Business email visible")
    verify(agent, "PUT", own_profile, "Stage 5.1 invalid experience", 400, "VALIDATION_ERROR",
           csrf=agent_csrf, body={**edit, "experienceYears": -1})
    for patch in [{"biography": "x" * 1001}, {"businessEmail": "invalid"},
                  {"businessPhone": "1---("}]:
        verify(agent, "PUT", own_profile, "Stage 5.1 invalid professional profile field", 400, "VALIDATION_ERROR",
               csrf=agent_csrf, body={**edit, **patch})
    verify(agent, "PUT", own_profile, "Stage 5.1 clear public contact", 200,
           csrf=agent_csrf, body={**edit, "publishBusinessContacts": True, "businessEmail": None})

    verify(guest, "GET", "/api/v1/visits", "Stage 5.1 guest has no visit history", 401, "UNAUTHORIZED")
    verify(agent, "POST", visit_route, "Stage 5.1 agent cannot request a visit", 403, "FORBIDDEN",
           body=schedule, csrf=agent_csrf)
    verify(buyer, "POST", visit_route, "Stage 5.1 buyer needs CSRF", 403, "FORBIDDEN", body=schedule)
    for invalid in [{**schedule, "time": "18:31"}, {**schedule, "date": "2000-01-01"},
                    {**schedule, "date": (tomorrow + timedelta(days=31)).isoformat()}]:
        verify(buyer, "POST", visit_route, "Stage 5.1 visit schedule bounds", 400, "BAD_REQUEST",
               body=invalid, csrf=buyer_csrf)
    verify(buyer, "POST", visit_route, "Stage 5.1 reject oversized visit message", 400, "VALIDATION_ERROR",
           body={**schedule, "message": "x" * 501}, csrf=buyer_csrf)
    verify(buyer, "POST", visit_route, "Stage 5.1 reject malformed visit time", 400, "BAD_REQUEST",
           body={**schedule, "time": "99:99"}, csrf=buyer_csrf)
    for action, reviewer, reviewer_csrf in [("DECLINE", agent, agent_csrf),
                                             ("CANCEL", buyer, buyer_csrf), ("CANCEL", agent, agent_csrf)]:
        interim, _ = verify(buyer, "POST", visit_route, "Stage 5.1 submit replacement visit", 201,
                            body=schedule, csrf=buyer_csrf)
        interim_route = "/api/v1/visits/" + interim["data"]["id"]
        if action == "DECLINE":
            verify(agent, "PATCH", interim_route, "Stage 5.1 decline requires reason", 400, "BAD_REQUEST",
                   body={"action": action}, csrf=agent_csrf)
        verify(reviewer, "PATCH", interim_route, "Stage 5.1 visit " + action.lower(), 200,
               body={"action": action, "reason": "Requested time unavailable"}, csrf=reviewer_csrf)
    result, _ = verify(buyer, "POST", visit_route, "Stage 5.1 buyer requests visit", 201,
                       body=schedule, csrf=buyer_csrf)
    visit = "/api/v1/visits/" + result["data"]["id"]
    verify(buyer, "POST", visit_route, "Stage 5.1 active visit duplicate", 409, "CONFLICT", body=schedule, csrf=buyer_csrf)
    verify(other_buyer, "GET", visit, "Stage 5.1 cross-buyer visit hidden", 404, "NOT_FOUND")
    verify(agent, "GET", visit, "Stage 5.1 responsible agent sees visit", 200)
    verify(admin, "PATCH", visit, "Stage 5.1 administrator cannot confirm", 409, "CONFLICT",
           body={"action": "CONFIRM"}, csrf=admin_csrf)
    proposed, _ = verify(agent, "PATCH", visit, "Stage 5.1 alternative awaits buyer", 200, csrf=agent_csrf,
           body={"action": "PROPOSE", "date": schedule["date"], "time": "11:00"},
           check=lambda data, _: data["data"]["status"] == "RESCHEDULE_PROPOSED" and not data["data"].get("scheduledAt"),
           check_label="Proposed time is not confirmed")
    verify(buyer, "PATCH", visit, "Stage 5.1 buyer accepts alternative", 200, csrf=buyer_csrf,
           body={"action": "ACCEPT", "expectedProposedAt": proposed["data"]["proposedAt"]},
           check=lambda data, _: data["data"]["status"] == "CONFIRMED", check_label="Confirmed sale appointment")

    verify(agent, "POST", report_route, "Stage 5.1 agent cannot report", 403, "FORBIDDEN",
           csrf=agent_csrf, body={"category": "DUPLICATE_LISTING"})
    verify(buyer, "POST", report_route, "Stage 5.1 Other requires description", 400, "BAD_REQUEST",
           csrf=buyer_csrf, body={"category": "OTHER"})
    verify(buyer, "POST", report_route, "Stage 5.1 unknown category rejected", 400, "BAD_REQUEST",
           csrf=buyer_csrf, body={"category": "UNKNOWN"})
    verify(buyer, "POST", report_route, "Stage 5.1 oversized report rejected", 400, "VALIDATION_ERROR",
           csrf=buyer_csrf, body={"category": "OTHER", "description": "x" * 1001})
    unrelated, _ = verify(other_buyer, "POST", report_route, "Stage 5.1 independent reporter", 201,
                          csrf=other_buyer_csrf, body={"category": "DUPLICATE_LISTING"})
    verify(admin, "PATCH", "/api/v1/admin/reports/" + unrelated["data"]["id"],
           "Stage 5.1 dismissal", 200, csrf=admin_csrf, body={"action": "DISMISS", "reason": "Separate listing"})
    result, _ = verify(buyer, "POST", report_route, "Stage 5.1 submits a property report", 201,
                       csrf=buyer_csrf, body={"category": "INCORRECT_LOCATION", "description": "Check locality"})
    report_id = result["data"]["id"]
    reports = "/api/v1/admin/reports/" + report_id
    verify(other_buyer, "GET", "/api/v1/reports/" + report_id, "Stage 5.1 cross-buyer report hidden", 404, "NOT_FOUND")
    verify(agent, "GET", reports, "Stage 5.1 report details restricted", 403, "FORBIDDEN")
    verify(admin, "PATCH", reports, "Stage 5.1 administrator reviews report", 200, csrf=admin_csrf,
           body={"action": "REVIEW"}, check=lambda data, _: data["data"]["status"] == "UNDER_REVIEW",
           check_label="Review recorded")
    verify(admin, "PATCH", reports, "Stage 5.1 unpublication needs reason", 400, "BAD_REQUEST",
           csrf=admin_csrf, body={"action": "UNPUBLISH"})
    verify(admin, "PATCH", reports, "Stage 5.1 unpublish through moderation", 200, csrf=admin_csrf,
           body={"action": "UNPUBLISH", "reason": "Listing location could not be verified"},
           check=lambda data, _: data["data"]["outcome"] == "UNPUBLISHED", check_label="Unpublication outcome")
    verify(buyer, "GET", visit, "Stage 5.1 unavailable property cancels visit", 200,
           check=lambda data, _: data["data"]["status"] == "CANCELLED", check_label="Cancelled visit is retained")
    verify(buyer, "POST", visit_route, "Stage 5.1 hidden property cannot accept visits", 404, "NOT_FOUND",
           csrf=buyer_csrf, body=schedule)
    verify(buyer, "POST", report_route, "Stage 5.1 hidden property cannot accept reports", 404, "NOT_FOUND",
           csrf=buyer_csrf, body={"category": "DUPLICATE_LISTING"})
    verify(guest, "GET", profiles + "/properties", "Stage 5.1 unpublished listing hidden from profile", 200,
           check=lambda data, _: data["meta"]["totalElements"] == 0, check_label="No public listings")
    audit = "/api/v1/admin/audit-history"
    verify(agent, "GET", audit, "Stage 5.1 agent cannot read history", 403, "FORBIDDEN")
    verify(admin, "GET", audit + "?action=REPORT_UNPUBLISH&entityType=PROPERTY_REPORT",
           "Stage 5.1 moderation audit appears in history", 200,
           check=lambda data, _: any(item["entityId"] == report_id and item["context"]["propertyId"] == property_id
                                    and "reason" not in item["context"] for item in data["data"]),
           check_label="Safe moderation metadata")
    verify(admin, "GET", audit + "?scope=SECURITY&size=1", "Stage 5.1 owner security history", 200)
    verify(admin, "GET", audit + "?size=101", "Stage 5.1 audit pagination cap", 400, "BAD_REQUEST")


def verify_stage_52(guest, base_id):
    # Created only after the existing regression so its fixture expectations remain stable.
    sql(f"""insert into properties
        (id, title, slug, description, category_id, subtype_id, listing_type, price,
         currency_code, area_value, area_unit, city, locality, state, country, status,
         primary_agent_id, created_by, published_at)
        select gen_random_uuid(), 'Discovery fixture ' || fixture, 'discovery-fixture-' || fixture,
               p.description, p.category_id, p.subtype_id,
               case when fixture = 9 then 'RENT' else 'SALE' end,
               case when fixture in (0, 1, 9, 10) then 5000000 else 9000000 + fixture end,
               'INR', 1000, 'SQ_FT', p.city,
               case when fixture in (0, 1) then p.locality else 'Outer locality' end,
               p.state, p.country, case when fixture = 10 then 'DRAFT' else 'PUBLISHED' end,
               p.primary_agent_id, p.created_by, case when fixture <> 10 then now() end
        from properties p cross join generate_series(0, 10) as s(fixture)
        where p.id = '{base_id}'""")
    fixture = dict(line.split("|") for line in sql(
        "select slug, id from properties where slug like 'discovery-fixture-%'").splitlines())
    source = fixture["discovery-fixture-0"]
    match = fixture["discovery-fixture-1"]
    rental = fixture["discovery-fixture-9"]
    hidden = fixture["discovery-fixture-10"]
    endpoint = f"/api/v1/properties/{source}/related"
    first, _ = verify(guest, "GET", endpoint + "?size=100", "Stage 5.2 maximum and ranking", 200,
                      check=lambda payload, _: len(payload.get("data", [])) == 6
                      and payload["data"][0]["id"] == match
                      and {source, rental, hidden}.isdisjoint({item["id"] for item in payload["data"]}),
                      check_label="Six compatible public results with best match first")
    verify(guest, "GET", endpoint + "?size=100", "Stage 5.2 stable ordering", 200,
           check=lambda payload, _: payload.get("data") == first.get("data"),
           check_label="Identical order across reads")
    verify(guest, "GET", endpoint + "?size=101", "Stage 5.2 excessive page size", 400, "VALIDATION_ERROR")
    verify(guest, "GET", f"/api/v1/properties/{hidden}/related",
           "Stage 5.2 unpublished reference", 404, "NOT_FOUND")
    verify(guest, "GET", f"/api/v1/properties/{rental}/related",
           "Stage 5.2 no compatible alternatives", 200,
           check=lambda payload, _: payload.get("data") == [], check_label="Empty compatible results")


if __name__ == "__main__":
    data_directory = verify_disposable_database(require_empty_schema=LAUNCH_APP)
    results_path = VERIFICATION_DIR / "http-results.txt"
    results_path.parent.mkdir(parents=True, exist_ok=True)

    def write_results():
        head = ("| Method and endpoint | Request condition | Expected | Actual | Side effect or response check | Result |\n"
                "|---|---|---|---|---|\n")
        results_path.write_text(head + "\n".join(rows) + "\n", encoding="utf-8")

    if LAUNCH_APP:
        java_home = os.environ.get("JAVA_HOME")
        java_on_path = shutil.which("java")
        java_candidate = Path(java_home) / "bin" / ("java.exe" if os.name == "nt" else "java") if java_home else None
        java = os.environ.get("ESTATEVISTA_JAVA") or java_on_path or (str(java_candidate) if java_candidate else None)
        if not java:
            raise SystemExit("java was not found; set ESTATEVISTA_JAVA, JAVA_HOME, or add java to PATH")
        jar = Path(os.environ.get(
            "ESTATEVISTA_JAR",
            REPO_ROOT / "backend" / "target" / "estatevista-backend-0.1.0-SNAPSHOT.jar"))
        if not jar.is_file():
            raise SystemExit(f"Application jar not found; run mvn package first: {jar}")

        jdbc_url = f"jdbc:postgresql://{PG_HOST}:{PG_PORT}/{DB}"
        env = {**os.environ, "TEST_DB_URL": jdbc_url, "DB_URL": jdbc_url,
               "TEST_DB_USERNAME": PG_USER, "TEST_DB_PASSWORD": PG_PASSWORD,
               "DB_USERNAME": PG_USER, "DB_PASSWORD": PG_PASSWORD,
               "APP_RATE_LIMIT_ENABLED": "false", "PGPASSWORD": PG_PASSWORD,
               "BREVO_ENABLED": "false", "GOOGLE_AUTH_ENABLED": "false"}
        app_log_path = VERIFICATION_DIR / "http-app.log"
        app_log_path.parent.mkdir(parents=True, exist_ok=True)
        with app_log_path.open("wb") as log:
            process_kwargs = {}
            if os.name == "nt":
                process_kwargs["creationflags"] = subprocess.CREATE_NO_WINDOW
            application = subprocess.Popen(
                [java, "-jar", str(jar), "--spring.profiles.active=test", "--server.address=127.0.0.1",
                 f"--server.port={PORT}", "--app.rate-limit.enabled=false"],
                env=env, cwd=REPO_ROOT, stdout=log, stderr=subprocess.STDOUT, **process_kwargs)
            try:
                for attempt in range(120):
                    if application.poll() is not None:
                        raise RuntimeError(f"Spring Boot exited with status {application.returncode}; see {app_log_path}")
                    try:
                        status, _, _ = request(client(), "GET", "/api/v1/health")
                        if status == 200:
                            break
                    except (urllib.error.URLError, TimeoutError):
                        time.sleep(1)
                else:
                    raise RuntimeError(f"Spring Boot startup timed out; see {app_log_path}")
                run()
            finally:
                application.terminate()
                application.wait(timeout=30)
                write_results()
    else:
        BASE = os.environ.get("ESTATEVISTA_BASE_URL", BASE)
        run()
        write_results()

    failures = sum(row.endswith("| FAIL |") for row in rows)
    print(f"{len(rows)} requests, {failures} failed; results: {results_path}")
    raise SystemExit(1 if failures else 0)
