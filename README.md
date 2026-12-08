# vhp-getrecord-api

The Voror **GetRecord API** on **Java 21 / Tomcat 11 (Jakarta EE) / Casdoor / MySQL 8.4**. It reads a patient's record
from the VHP compassV2 subscriber databases and returns it as:

- a **FHIR STU3 / CareConnect** bundle: `POST /patient/$getstructuredrecord` (FHIR `Parameters` body, JSON or XML;
  response format by `_format` / `Accept`, see "FHIR formats"), or **FHIR R4 / UK Core** with `fhirVersion=4.0` or at
  `POST /R4/patient/$getstructuredrecord` (see "FHIR R4 / UK Core");
- **openEHR** RM compositions: `GET /openehr/compositions/{nhsNumber}[/{encounterId}]?dob=`;
- a **Palantir (Foundry) OntologyObjectV2** emulation of a FHIR JSON bundle:
  `GET /api/v2/ontologies/nhs/objects/patient/{nhsNumber}[?select=&excludeRid=]`,
  `GET /api/v2/ontologies/nhs/objects/fhirrecord/{nhsNumber}` and `GET /api/v2/ontologies/nhs/object-types[/{type}]`.

Source: `D:\OpenCode\GetRecordAPI` (Voror's rewrite of Endeavour's getFHIRRecordAPI; `D:\VHP\GetRecordAPI` is an
identical copy, kept as reference). Same modules, same packages (`org.endeavourhealth.getFHIRRecordAPI.*`), endpoint
paths, response bodies, `app_id` (`fhir-record-api`) and WAR name (`getrecord.war`). Ported as in AGENTS.md §4.

```
vhp-getrecord-api
├── pom.xml          parent (JDK 21; Jersey 3.1.10 / Jackson 2.18 BOMs, Endeavour BOM last)
├── common/          DAL (JDBCDAL, compassV2 over JDBC), models, openEHR RM models   → common-2.0-SNAPSHOT.jar
├── API/             JAX-RS endpoints, FHIR / openEHR builders, Palantir mapper      → API/target/getrecord.war
├── deploy/          optional DataSteward seed for the 'fhir-record-api' UM application; test-box/: the first, manual deployment on the vhp-demo box and check-test-box.sh (vhp-demo's install deploys it since 2026-12-07)
├── compassV2.sql    the compassV2 schema the DAL reads (copied from the source, reference only)
└── samplegetfhircalls.txt   example curl calls (now with "Bearer ")
```

## Build and test

```bash
export JAVA_HOME="/c/Program Files/Java/jdk-21.0.10"; export PATH="$JAVA_HOME/bin:$PATH"
mvn -B package          # 169 tests: common 21, API 148
```

Deploy `API/target/getrecord.war` as `webapps/getrecord.war` → `https://<host>/getrecord/patient/$getstructuredrecord`.
It is also a module of the workspace reactor (`D:\VHP\pom.xml`).

| Test | What it covers |
|---|---|
| `common` `RmModelsTest` (21) | original: openEHR RM models (JUnit 4, run on the vintage engine) |
| `API` `BuildersTest` (26), `OpenEhrEndpointTest` (6) | original: openEHR builders, NHS number validation |
| `API` `HapiFhirOnJava21Test` (1) | HAPI FHIR (STU3 structures) on Java 21: a builder's resource is encoded and parsed as `FhirApi.toJson` does. It found the `fhir-dstu2` class clash below |
| `API` `DataStewardClientTest` (5) | `recordAccess` parsing, encoding, per-user cache and expiry, unknown user = no access, failures thrown and not cached, 401 → new token + one retry |
| `API` `FhirUtilDataStewardTest` (4) | DataSteward's answer becomes the same `ConfigDetails` (config name, db type, valid ODS codes; inactive project = no ODS codes) as the UserCache / ProjectCache lookups did |
| `API` `GoldenStu3Test` (32) | golden files (2026-12-08, step 1 of `docs/getrecord-fhir-r4.md`): every FHIR builder on fixed model objects (29 cases, a fake DAL for its lookups) must give the STU3 JSON in `API/src/test/resources/golden/stu3/`. Random ids become `UUID-n` and today's timestamps `NOW`; timezone and locale are fixed. After an intended change, regenerate with `mvn -pl API test -Dtest=GoldenStu3Test -Dgolden.update=true` and review the diff. The original bugs fixed in step 4 are listed in that note §1 |
| `API` `NhsNumberCheckTest` (5) | `run_mode.nhs_number_check`: checksum by default, `format`, `off`, never relaxed when `mode` is `live`, bad value or unreadable row = full check |
| `API` `ExternalAPIAccessFilterTest` (2) | a caller-sent `user_id` header is replaced by the principal |
| `API` `FhirFormatTest` (9), `CareRecordEndpointTest` (5) | FHIR content negotiation (VHP): `_format` over `Accept`, q-values, request types, `fhirVersion` (STU3 default, R4 on request, R4 only on `/R4/`, others refused); XML and JSON requests give the same parameters; OperationOutcome and bundle encoded in each format and version |
| `API` `GoldenR4Test` (33) | R4 golden files (step 3): every `GoldenStu3Test` case converted to R4 / UK Core, plus `Bundle-sample` (one of each resource type, wired like `FhirApi`), must match `API/src/test/resources/golden/r4/`; no CareConnect / UKCR / relative extension URL survives; converting doesn't change the STU3 bundle |
| `API` `Step4FixesTest` (7) | the STU3 content fixes (step 4) on inputs the golden files don't cover: appointment status terms ("Finished", "Did Not Attend", "Cancelled by Patient"; an unknown term → `data-absent-reason`, also in R4), every contact type kept, UCUM only for whitelisted units, reference-range bounds without a comparator or value, a condition without a status, Palantir's `medicationRequests[].basedOn` unchanged |
| `API` `UkCoreValidationTest` (1) | `Bundle-sample` in R4 validates against UK Core STU2 **2.0.2** (package in `src/test/resources/ukcore/`, no network) with **no errors**. Structure, cardinality, profiles, extensions and invariants are checked, terminology is not (no SNOMED server). Opt-in: `-Dukcore.validate=<file>[,<file>...]` validates R4 bundles saved from a running API (one test per file) |
| `API` `Tomcat11SmokeTest` (12) | the real `web.xml`/`context.xml` on embedded Tomcat 11.0.2 with a test valve (`X-Test-User`/`X-Test-Roles`, reads `protected_paths`/`required_roles` like the real one) and a DataSteward stub: 401 on every path without a user, 403 without the role on `/patient`, `/openehr` and `/api`, 403 without UM access, 503 when DataSteward fails, the Palantir object types, 400 OperationOutcome for a bad NHS number, valid requests reaching the record lookup; FHIR JSON / XML requests, OperationOutcome errors in the negotiated format, 406 / 415 / 400 for unsupported formats and bad bodies, a generic 500 with a reference; R4 by `fhirVersion=4.0` and on `/R4/` (Content-Type names the version), 406 for a conflicting version on `/R4/`, an R4 XML request read, `/R4/` protected like the rest |

Surefire points `CONFIG_JDBC_URL` at a closed port, so the smoke test stops at the record lookup (no `run_mode` row, no
database: 404). **Not verified:** a real compassV2 database, a real config DB, real Casdoor and DataSteward, a real
Tomcat 11. No FHIR bundle, openEHR composition or Palantir object has been built from real data on this port.

## What changed

### Web and security layer

| Original | Port |
|---|---|
| Keycloak (its valve and `login-config` were already commented out: "not Java 17 compatible") | `org.voror.auth.casdoor.CasdoorAuthenticatorValve` in `context.xml`; `protected_paths` `/` (every path); `required_roles` **`vhp_getrecord_api`** (new Casdoor role) |
| common/api `ExternalAPIAccessFilter`: sent the raw `Authorization` header to Keycloak's userinfo (`keycloak_filter` row), checked `UserCache.getExternalUserApplicationAccess(sub, "fhir-record-api")`, set a `user_id` header to the Keycloak `sub` | `framework/ExternalAPIAccessFilter`: the valve has validated the token; the UM check is DataSteward's `recordAccess` answer (same rule: the user's **own** application policy grants a `fhir-record-api` profile); `user_id` is set to the Casdoor user **name** (a caller-sent one is replaced, as before). No access: 403 as before; DataSteward failing: **503** (was 403) |
| — | `framework/PathRoleFilter` (from vhp-information-model): the role on every path, because the valve only role-checks `/api/*` and this servlet is mapped to `/*` |
| web.xml init-params: `coreui.endpoints` + app endpoints, swagger listing, `JacksonFeature`, Keycloak `CustomRolesAllowedFeature` | `framework/JerseyApplication` (app endpoints, Jackson, `RolesAllowedDynamicFeature`, metrics). common/api's DDS-UI endpoints (`/audit`, `/cache`, `/config`, `/security`, `/userManager`) were never part of this API and are gone; so is the swagger 1.5 `swagger.json` (no endpoint had swagger annotations) |
| `/public/*`: common/api `WellKnownEndpoint` (Keycloak client config) | not ported (no Keycloak, no front end) |
| common/api `StartupConfig`, `MetricsContextListener`, `CORSFilter` | `framework/*` Jakarta copies (+ DataSteward client start-up). CORS behaviour unchanged (`cors` row) |
| `javax.ws.rs` / `javax.servlet` | `jakarta.*`; Jersey 3.1.10 (was 2.39.1) |

### User Manager / DSM lookups → DataSteward

`FhirUtil.checkUserAccessToOrganisations` asked the library caches for the user's project assignments
(`UserCache.getUserProjectForUserId`), each project's config name (`ProjectCache.getProjectDetails`) and, for an active
project, its publishers' ODS codes (`ProjectCache.getAllPublishersForValidProject(projectId, true)`). With `useDSM`,
patients whose organisation isn't one of those publishers are left out. All of this now comes from **one**
DataSteward call, `GET /machine-api/userAccess/recordAccess?name=&application=fhir-record-api` (new, `vhp_service`
only; `vhp-datasteward` README "Machine API"), made by the filter and cached per user for the `datasteward` row's
`cache-seconds` (default 300), so `FhirUtil` reuses it (`datasteward/DataStewardClient`, `RecordAccess`). Behaviour is
the same except: each project is listed once (the original searched a project's database once per assignment), and
an assignment to a project DataSteward no longer has is skipped.

The users' UM data is keyed by the Casdoor `id` in DataSteward; this app only ever passes the user **name**
(`docs/casdoor-user-ids.md`).

### Build

- `common` keeps common **core** for `EnterpriseConnector` (unchanged: `JDBCDAL` opens `db_subscriber:<config name>`
  as before). Core's Keycloak adapters, Jersey 2 / HK2, servlet API, JAXB RI 2.3.0 and Connector/J 8.0.19 are
  excluded; Connector/J **8.4.0** instead; the PostgreSQL driver is back as `runtime` (`ConnectionManager.isPostgreSQL`
  links to it, AGENTS.md §6).
- **`me.fhir:fhir-dstu2` is excluded** from core (the original excluded it from common api for the same reason): it
  bundles an old `org.hl7.fhir.instance.model.api.IBaseResource` that shadows HAPI 3.8's, and every bundle failed with
  `NoSuchMethodError: IBaseResource.getStructureFhirVersionEnum()`.
- **HAPI FHIR 8.12.1** (2026-12-08; was 3.8.0, the original's), STU3 structures as before: step 2 of
  `docs/getrecord-fhir-r4.md`. No builder needed a change. `GoldenStu3Test` proves the STU3 output is the same as under
  3.8 for every builder: its golden files were regenerated under 3.8 in a canonical layout (HAPI 8's pretty printer puts
  short arrays on one line), and the 8.12 output matches them. **Jackson is 2.21.9 in this app** (HAPI 8.12 is built against
  2.21; the workspace template is 2.18). The Endeavour BOM pins Guava 19, commons-io 1.3.2, commons-lang3 3.4 and
  commons-codec 1.10, which HAPI 8 can't run on (`NoClassDefFoundError: StringBuilderWriter`). The parent pom pins HAPI's own
  versions of those (+ commons-text 1.10.0). Every Guava / commons-io / lang3 / codec member that the Endeavour jars (core,
  fhir, utility, security, configmanager) call was checked to exist in the new versions (constant-pool scan + `javap`).
  The HAPI BOM is **not** imported: it also moved logback (1.1.3 → 1.6.3), slf4j (1.7 → 2.0), the PostgreSQL and MSSQL
  drivers and httpclient. Logging is unchanged (slf4j 1.7.25, logback 1.1.3; jcl-over-slf4j pinned to 1.7.25). HAPI's core
  libraries add Saxon-HE, ICU4J, OkHttp/Okio/Kotlin stdlib, xmlresolver and the OpenTelemetry API, so the WAR grows from
  44.6 to 74.1 MB. They are kept, because no one has checked which HAPI code paths load them.
- `FhirApi.handleRequestBundle` returns the HAPI `Bundle`, and `$getstructuredrecord` encodes it once in the negotiated
  format. JSON responses are compact HAPI JSON in FHIR element order (before: HAPI JSON → json-simple → Jackson, with keys in
  hash order). The Palantir endpoints keep the json-simple form (`FhirApi.handleRequest`).
  `hapi-fhir-client`, the AWS Lambda SDK, `cryptolib`, `jsonassert` and `swagger-jersey2-jaxrs` were never used and are
  dropped. `aws-java-sdk-s3` stays for `S3Filer` (unused, kept).
- The original JUnit 4 tests run unchanged on the vintage engine.

### FHIR formats (VHP, 2026-12-08)

The original took and returned `application/json` only: `application/fhir+json` got 415 and there was no XML.
`CareRecordEndpoint` + `FhirFormat` now negotiate as the FHIR spec describes. The bundle is still **FHIR STU3**, built
exactly as before.

| | Accepted | Notes |
|---|---|---|
| Request `Content-Type` | `application/json` (also when missing), `application/fhir+json`, `application/fhir+xml`, `application/xml`, `text/xml` | JSON is read by Gson as before (lenient). XML is parsed by HAPI as an STU3 `Parameters` resource and then handled the same way. Anything else: **415** |
| Response | `_format` (`json`, `xml` or a MIME type) wins over `Accept` (q-values honoured; `*/*` or none = `application/json`, as before) | `application/json`, `application/fhir+json`, `application/fhir+xml`, `application/xml` (the DSTU2 names `application/json+fhir` / `xml+fhir` are understood). `fhirVersion=3.0` or none = STU3; `fhirVersion=4.0` = R4 (next section); any other version is not acceptable. Nothing servable: **406** |

**Every error is now an `OperationOutcome`** in the negotiated format (406 is always JSON), with `issue.code` set
(`invalid`, `not-found`, `structure`, `required`, `not-supported`, `exception`) and the message in `diagnostics` and
`details.text`. Before, 404 and 500 sent the bare exception message as text labelled `application/json`, and the
NHS-number 400 had no `issue.code`. **A 500 is generic** ("An internal error occurred while building the record.
Reference: <uuid>"): the exception message (SQL, config details) no longer reaches the caller, and the same reference
is logged with the stack trace. New: a body that isn't
readable JSON/XML, or an empty body, is a 400 (was a 500). A JSON success response has the same content as before; since the HAPI 8.12 upgrade it is HAPI's compact JSON in FHIR
element order (was hash order), and its Content-Type follows the request (`application/fhir+json` when asked for).

Not covered: RDF/turtle, `_pretty`, `_summary`, GET with query parameters.

### FHIR R4 / UK Core (VHP, 2026-12-08)

Design: `docs/getrecord-fhir-r4.md` (workspace root). The STU3 bundle is still what `FhirApi` builds; for an R4 request
`process/r4/R4Output` converts it with HL7's version converter (`VersionConvertorFactory_30_40`) and
`process/r4/UkCoreAdapter` makes it fit **UK Core STU2 2.0.2** (tables in `UkCoreMappings`). STU3 callers see no change,
and STU3 stays the default.

- **Asking for R4:** `Accept: application/fhir+json; fhirVersion=4.0` (or `_format=application/fhir+xml;fhirVersion=4.0`),
  or the path `POST /R4/patient/$getstructuredrecord` (`R4CareRecordEndpoint`), which always answers R4: a conflicting
  `fhirVersion=3.0` there is a 406. An R4 response's Content-Type carries `fhirversion=4.0` (Jersey lower-cases the
  parameter name). Request bodies may be R4 `Parameters` (`Content-Type: ...; fhirVersion=4.0` for XML). Errors are R4 OperationOutcomes.
- **What the adapter does:** UK Core profiles by resource type (Flag and EpisodeOfCare have none: base R4; no Bundle
  profile); every entry gets `fullUrl` `urn:uuid:<id>` and references to bundle resources point at it (R4 requires
  fullUrls; the Lists get ids). Ethnic category → `Extension-UKCore-EthnicCategory` (as text: STU3 sends no code);
  religion → core `patient-religion` (text only: the STU3 code is a compassV2 code under a CareConnect ValueSet URL); GP
  registration → an **EpisodeOfCare** (type `http://endeavourhealth.org/fhir/CodeSystem/episode-of-care-type|gp-registration`,
  the practice as managing organisation); a practitioner's UKCR role extensions → a **PractitionerRole** (SDS job role
  code under the CareConnect code system URL: UK Core 2.0.2 has none); DateRecorded → `Immunization.recorded`; last issue
  date → `Extension-UKCore-MedicationStatementLastIssueDate`; the quantity-text extension is dropped (`dispenseRequest.quantity`
  keeps value and unit); UCUM only for units on a whitelist (others stay as text without a system); reference-range
  comparators dropped; the Observation's relative-URL `descriptionDisplay` extension → `Observation.note`; ReferralRequest →
  **ServiceRequest**, converted by hand (HL7's converter refuses it; specialty → `performerType`, recipients → `performer`);
  ODS identifiers on one system (`ods-organization-code`); `http://hl7.org/fhir/language` → `urn:ietf:bcp:47`; codes trimmed;
  codings with only a system removed; narratives without a `div` removed. Anything else CareConnect / UKCR / STU3-only is
  dropped and logged once per kind.
- **Gaps in the GP data, filled honestly:** the GP's immunisation code is a procedure, not a vaccine → CareConnect's
  VaccinationProcedure extension becomes `Extension-UKCore-VaccinationProcedure`, `vaccineCode` is text only; FamilyMemberHistory has no
  relationship → `v3-RoleCode FAMMEMB` ("family member"); UK Core requires `MedicationRequest.substitution` →
  `allowedBoolean` marked with `data-absent-reason` `unknown`. The MedicationStatement's `basedOn` (its issues) converts as is.
- **Checked:** the full sample bundle validates against UK Core 2.0.2 with no errors (`UkCoreValidationTest`, terminology
  not checked). **Not checked:** terminology (SNOMED / dm+d value sets), a real record from compassV2, a real receiver.

### STU3 content fixes (2026-12-08, step 4 of `docs/getrecord-fhir-r4.md`)

The STU3 output changed on purpose, to fix bugs of the original (both versions get the fixes; the golden files were
updated and every diff reviewed):

- **Appointment status**: a status term that wasn't a FHIR code after lower-casing (e.g. "Finished") threw and **failed the
  whole bundle**. Terms are now mapped ("Finished" / "Completed" / "Seen" → `fulfilled`, "Did Not Attend" / "DNA" →
  `noshow`, "Cancelled by …" → `cancelled`, "Waiting" / "In Progress" → `arrived`, FHIR codes as they are). An unknown term
  is logged once and sent as `_status` with `data-absent-reason` `unknown`, not guessed. The participants' `declined` /
  `accepted` follows the mapped status, so "Cancelled by Patient" now gives `declined`.
- **Contacts**: email, fax and every other contact type are sent (the original kept only `Phone`).
- **Units**: UCUM `system` and `code` only for units on the whitelist (`resources/Ucum`, shared with the R4 adapter);
  other units stay as `unit` text. Before, every free-text unit claimed UCUM, with no code.
- **Reference ranges**: no `comparator` on the bounds (forbidden on a SimpleQuantity; `low` already means ≥); a bound
  without a comparator or value no longer throws; no empty `referenceRange`.
- **Condition** without a status: built without `clinicalStatus` (threw).
- **Immunization**: the GP code's extension has its URL (`Extension-CareConnect-VaccinationProcedure-1`, was `null`) and
  `vaccineCode.text` is set (1..1, was missing).
- **Medication link**: `MedicationStatement.basedOn` → its MedicationRequests (was `MedicationRequest.basedOn` → the
  statement, not allowed). The Palantir output's `medicationRequests[].basedOn` is unchanged.
- **Lists**: `orderedBy` is `event-date` (was `" event-date"` with a space, and in three lists added to `List.code`
  instead of `orderedBy`).
- **Location, Procedure**: no `text` (was `text.status` without the required `div`).
- **ODS**: meta tags use `https://fhir.nhs.uk/Id/ods-organization-code`, as Organization already did (was `.../ODS-Code`).

Not changed: the Lists' `date` is the time of the request (when the list was compiled, which is what `List.date` means);
the Condition category's R4 terminology URL; the appointment type under a v2 table URL with no code.

### Contract changes for callers

- **`Authorization: Bearer <token>`**. The original filter prefixed `Bearer ` itself, so callers sent the bare token
  (`samplegetfhircalls.txt`, the "test site" scripts). The Casdoor valve needs the `Bearer ` prefix (capital B).
- The token is a **Casdoor** access token of a Casdoor **user** (password grant,
  `POST <casdoor>/api/login/oauth/access_token`), with the role `vhp_getrecord_api`. A `client_credentials`
  (application) token has no roles and is refused (`docs/casdoor-app-tokens-and-roles.md`). The old
  `/auth-api/api/authenticate/$gettoken` (another Endeavour app) is not part of the VHP.
- That user needs a DataSteward User Manager record: an application policy with a `fhir-record-api` profile
  (`deploy/datasteward_getrecord_seed.sql` or the DataSteward Applications page) and project assignments whose
  projects have a `configName` (and, with `useDSM`, are active with publishers).

## Configuration (config DB, app_id `fhir-record-api`, falling back to `global`)

| Row | Used by | Notes |
|---|---|---|
| `auth` | Casdoor valve | `casdoor-endpoint`, `org-name`, `app-name`, `client-id`, `client-secret` (as the other apps) |
| `datasteward` | `DataStewardClient` | `url` (`https://<host>/vhp-datasteward/machine-api`), `username`/`password` of a Casdoor service user with **`vhp_service`**, optional `cache-seconds`, `timeout-seconds`; Casdoor client fields fall back to `auth` |
| `run_mode` | `FhirUtil` (unchanged), `NhsNumberCheck` | `mode` (`test` maps NHS numbers via `nhs_mappings` and masks demographics; `live` for production), `useDSM` (true in live: databases and publishers from DataSteward; false: `devConfigName`, `\|`-separated, never in live), `config_mappings` (config name → `GP`/`ACUTE`/`COMMUNITY`), `value_set_codes`, and (VHP, 2026-12-07) **`nhs_number_check`**: `checksum` (default: 10 digits + Modulo 11 check digit, as the original), `format` (10 digits), `off` (anything not blank) for test data with made-up NHS numbers. Ignored, with a warning, when `mode` is `live` |
| `db_subscriber:<config name>` and app `db_subscriber` / `<config name>` | `EnterpriseConnector` (unchanged) | the compassV2 databases, as before |
| `cors` | `CORSFilter` (optional, unchanged) | response headers; `Access-Control-Allow-Origin` echoes a listed origin |

The `keycloak_filter` / `ex_access_filter` row is no longer read.

Casdoor: role **`vhp_getrecord_api`** for the callers; the DataSteward service user needs `vhp_service`.
DataSteward: the `recordAccess` endpoint (this change to `vhp-datasteward`), the `fhir-record-api` UM application.

## Known gaps and kept behaviour

- **CORS preflight**: the valve answers 401 to a browser's `OPTIONS` preflight (no `Authorization` header) before
  `CORSFilter` runs, so browser pages on another origin can't call the API. Server-to-server callers (Foundry,
  integrations) are unaffected. The original had no authenticating valve, so preflights got through.
- **The openEHR output is not valid openEHR** (kept as the original): made-up archetype ids and at-codes, no template,
  wrong `CODE_PHRASE` shape. No openEHR server would accept it. A rework (CKM archetypes, node paths, terminology rules,
  open decisions) is agreed in `docs/getrecord-openehr-mapping.md` (workspace root; it changes the `/openehr/*` response body). Nothing from it is implemented yet.
- **The "test site"** (`D:\OpenCode\GetRecordAPI\test site`: demo pages with Basic auth, the `$gettoken` auth-api
  and hard-coded `demo.discoverydataservice.net` URLs) is a separate webapp and is **not ported**.
- `JDBCDAL.applicationAccessProfile` (reads `user_manager.*` tables over the subscriber connection) and
  `saveHL7Message` are unused by any endpoint and kept unchanged; don't start using the former (UM data is in
  DataSteward now).
- Kept bugs of the original (pinned by `Tomcat11SmokeTest`): an unknown Palantir object type answers
  `{"error":"Object type '" + objectType + "' not found"}` literally. `PalantirObjectEndpoint` turns any error,
  including a database failure, into 404.
- Without `useDSM` (`run_mode`), **no publisher filter** applies: every patient in the `devConfigName` databases can be
  read by any allowed caller, as in the original. Keep `useDSM: true` outside development.
- No audit trail of who read which record (as the original).
