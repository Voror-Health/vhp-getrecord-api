# GetRecord API on the vhp-demo test box

> **Superseded for installs (2026-12-07, later the same day):** `vhp-demo/install.sh` now deploys the GetRecord API and
> sets up its Casdoor objects, config rows and DataSteward data itself (vhp-demo README "GetRecord API"). Don't run
> `setup-test-box.py` on a box installed that way: in populate mode the install derives the application's client
> secret and the service user's password, and this script's own would clash with them. `check-test-box.sh` still
> works on any box. What follows is the record of the first, manual deployment.

How vhp-getrecord-api was deployed on the local Docker test box (`vhp-demo` container, `https://vhp-test.localhost`)
on 2026-12-07, and how to repeat it. The box's install (`vhp-demo/install.sh`) knows nothing about this app yet: it
installs from GitHub releases, and the GetRecord API has none. Everything below was done by hand on top of an
installed box (populate mode).

| File | What |
|---|---|
| `setup-test-box.py` | Casdoor, config rows and DataSteward User Manager data (run on the box as root; safe to re-run) |
| `check-test-box.sh` | end-to-end calls with real Casdoor tokens (run on the box as root) |

## Result

All endpoints answer through nginx, Casdoor, the real valve and DataSteward (`check-test-box.sh`, 2026-12-07):

| Call | Status |
|---|---|
| no token | 401 |
| `svc-getrecord` token (has `vhp_service`, not `vhp_getrecord_api`) | 403 |
| Palantir `object-types` | 200 |
| `POST /patient/$getstructuredrecord` for 9435727875 | 200: Bundle (collection) with Patient, Organization, Practitioner, EpisodeOfCare |
| same, invalid NHS number | 400 OperationOutcome |
| Palantir `objects/patient/9435727875`, `objects/fhirrecord/9435727875` | 200 |
| openEHR `compositions/9435727875` | 200 (no compositions) |
| valid NHS number not in any database | 404 |

Since 2026-12-08 the script also calls the FHIR formats and versions (vhp-getrecord-api README "FHIR formats", "FHIR R4 /
UK Core"): `application/fhir+json`, `_format=xml`, R4 by `fhirVersion=4.0` and on `/R4/` (it prints how many entries
have a UK Core profile, and any without a `fullUrl`), an R4 XML request body, 406 for `fhirVersion=5.0` and for
`fhirVersion=3.0` on `/R4/`, and 415 for a `text/plain` body. It needs a `getrecord.war` built on or after 2026-12-08.

**Run on the Docker demo box on 2026-12-08** (the build with R4 steps 1-4 deployed over the 2026-12-07 war): every call as
expected. STU3 as before (4 entries for 9435727875); `fhir+json` and `_format=xml` answer in those types; R4 by
`fhirVersion=4.0` and on `/R4/` answer `application/fhir+json;fhirversion=4.0` with 6 entries (the practitioner's
PractitionerRole and the registration's EpisodeOfCare added), all with a `fullUrl`, 4 with a UK Core profile (EpisodeOfCare
has none); the R4 XML request works; 406 / 406 / 415 as wanted. That R4 bundle, saved and run through
`UkCoreValidationTest -Dukcore.validate=<file>`, has **no UK Core errors** (warnings: no narrative; information: the local
`dds` identifiers match no UK Core slice). It holds no clinical data (this box's data, above), so the clinical resources'
R4 output is still only checked on the test fixtures.

**No clinical data comes back on this box**, and that is the box's data, not the API: in `demo_compass` the
`concept`, `value_set` and `value_set_member` tables are **empty**. Every clinical query joins `concept`, and the
conditions, observations, allergies and diagnostic reports also need the Endeavour IM value sets
(`VSET_Conditions_1`, `VSET_Allergy`, `VSET_VitalSigns`, `VSET_Microbiology`, ...), which the box's
`information_model` doesn't have either (it has 27 structural value sets only). Patient 9435727875 has 1160
observations, 6 allergies and 2 medication statements in `demo_compass`. The Record Viewer would show the same gap.

## Steps taken

### 1. Builds

- `vhp-getrecord-api/API/target/getrecord.war` (`mvn -B package`, 72 tests).
- **DataSteward**: the box ran release v0.1.2, which has no `userAccess/recordAccess`. Its WAR was patched with only
  the two classes changed for this app (`dal/ProjectDal`, `endpoints/UserAccessEndpoint`, from the local build);
  everything else, front end included, is v0.1.2's. A local build differed from v0.1.2 in exactly those two classes
  (plus front-end asset names). The original is kept as `/opt/vhp/vhp-datasteward.war.v0.1.2.bak`.

### 2. Casdoor (`setup-test-box.py`, through the admin API with the `app-built-in` credentials)

| Object | Change |
|---|---|
| application `fhir-record-api` (owner `admin`, org `voror`) | **new**, a copy of the box's `record-viewer` application (same cert, JWT, password grant, 8 h tokens) with its own client id/secret and no redirect URLs (no browser login) |
| role `vhp_getrecord_api` | **new**; members `demouser` (the test caller) and `vhp-admin` |
| user `svc-getrecord` | **new** service user, generated password (in `/etc/vhp/secrets.env` as `PW_SVC_GETRECORD`, and in the `datasteward` row) |
| role `vhp_service` | `svc-getrecord` added (DataSteward's machine API needs it) |

Callers get a token with the password grant, e.g. through the new application:
`POST https://vhp-test.localhost:8443/api/login/oauth/access_token` with `grant_type=password`, the
`fhir-record-api` client id/secret (its `auth` row) and the user's name and password, then call with
`Authorization: Bearer <access_token>`.

### 3. Config rows (database `config`, app_id `fhir-record-api`)

| Row | Content |
|---|---|
| `auth` | `casdoor-endpoint` `https://vhp-test.localhost:8443`, `org-name` `voror`, `app-name` `fhir-record-api`, `client-id`, `client-secret` |
| `datasteward` | `url` `https://vhp-test.localhost/vhp-datasteward/machine-api`, `username` `svc-getrecord`, `password` |
| `run_mode` | `{"mode":"live","useDSM":true,"config_mappings":[{"config":"demo_compass","db_type":"GP"}],"devConfigName":"demo_compass","nhs_mappings":[],"value_set_codes":[]}` |

The compassV2 database comes from the existing shared rows `global` / `db_subscriber:demo_compass` and
`db_subscriber` / `demo_compass` (ConfigManager falls back to `global`). No `cors` row (none needed).

### 4. DataSteward (database `datasteward`, User Manager tables)

| Table | Change |
|---|---|
| `application` | `fhir-record-api` (id `17cddbd5-…`, as `deploy/datasteward_getrecord_seed.sql`) |
| `application_access_profile` | `fhir-record-api` (id `77261fcf-…`) |
| `application_policy` | **new** policy "GetRecord API caller" (`5e0a3b8e-…`, first job category) holding that profile |
| `user_application_policy` | `demouser` (Casdoor id `cfa2d4b2-…`) → "GetRecord API caller" (demouser had no policy) |
| `user_project` | `demouser` assigned to "Test Data Project" (`8c952633-…`: active, authorised, `config_name` `demo_compass`, publisher `EMIS99`, the only practice in `demo_compass`), as default |

No DataSteward schema change. The same can be done on the DataSteward pages (Applications, Application policies,
Users).

### 5. Deploy

```bash
systemctl stop tomcat
rm -rf /opt/tomcat/webapps/{vhp-datasteward,getrecord} /opt/tomcat/work/Catalina/localhost/{vhp-datasteward,getrecord}
install -m 0640 -o tomcat -g vhp vhp-datasteward.war getrecord.war /opt/tomcat/webapps/
systemctl start tomcat
```

(Tomcat restarts every webapp; the queue readers are separate services and keep running.) The valve log shows
`app_id=fhir-record-api` and `required API roles: [vhp_getrecord_api]`.

## To repeat on another box

```bash
docker cp getrecord.war vhp-demo:/tmp/ ; docker cp <patched or newer>/vhp-datasteward.war vhp-demo:/tmp/
docker cp setup-test-box.py vhp-demo:/tmp/ ; docker cp check-test-box.sh vhp-demo:/tmp/
docker exec vhp-demo python3 /tmp/setup-test-box.py      # [--caller <casdoor user>]
# deploy as in step 5, then
docker exec vhp-demo bash /tmp/check-test-box.sh          # [nhs-number] [caller]
```

From Git Bash, set `MSYS_NO_PATHCONV=1` first, or `/tmp/...` arguments are rewritten to Windows paths.

## Caveats

- **Re-running `install.sh` (phase apps) puts DataSteward v0.1.2 back** and the GetRecord API stops working (403/503
  from the missing `recordAccess`), and it does not deploy `getrecord.war`. The proper fix is a DataSteward release
  with `recordAccess`, a release for this app and a `REL_*` entry in the install. Casdoor objects, config rows and UM
  rows survive a re-run of the apps phase, not a full reinstall.
- The app's own log lines (SLF4J) don't appear in `catalina.out` on this box: ConfigManager sets up logging from a
  logback config row, and `fhir-record-api` has none.
- Rollback: restore `/opt/vhp/vhp-datasteward.war.v0.1.2.bak` as `webapps/vhp-datasteward.war`, delete
  `webapps/getrecord.war`, the three `fhir-record-api` config rows, the Casdoor application, role and user, and the UM
  rows above.
