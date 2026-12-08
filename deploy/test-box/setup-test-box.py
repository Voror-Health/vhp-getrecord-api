#!/usr/bin/env python3
"""Sets up the GetRecord API on a vhp-demo test box (Docker or host). Run it ON the box, as root:

    python3 setup-test-box.py [--caller demouser]

Safe to re-run: every step checks first and changes only what is missing. What it does (README.md in this folder):

  Casdoor   application 'fhir-record-api' (copied from the box's 'record-viewer' application, new client id/secret),
            role 'vhp_getrecord_api' (members: the caller user, and the admin user if there is one),
            service user 'svc-getrecord' with a generated password, added to role 'vhp_service'
  config    app_id 'fhir-record-api': rows auth, datasteward, run_mode
  DataSteward (UM tables)
            application 'fhir-record-api' + access profile, policy 'GetRecord API caller' holding it,
            the caller's user_application_policy, the caller's assignment to every project whose config_name has a
            db_subscriber row

Secrets never go to stdout: the client secret goes into the auth row only, the service user's password into the
datasteward row and /etc/vhp/secrets.env (PW_SVC_GETRECORD).
"""
import argparse
import base64
import json
import re
import secrets
import ssl
import subprocess
import sys
import urllib.parse
import urllib.request
import uuid

APP_ID = "fhir-record-api"          # webapp app_id, Casdoor application name and UM application name
ROLE = "vhp_getrecord_api"
SERVICE_USER = "svc-getrecord"
ORG = "voror"
TEMPLATE_APP = "record-viewer"      # Casdoor application to copy (same org, cert, token format)
POLICY_NAME = "GetRecord API caller"
SECRETS = "/etc/vhp/secrets.env"
CA = "/etc/vhp/tls/ca.crt"

# fixed ids, as deploy/datasteward_getrecord_seed.sql
UM_APP_ID = "17cddbd5-b519-485c-8682-f28ee02e6b15"
UM_PROFILE_ID = "77261fcf-ef61-4c58-8165-3cce7732d056"
UM_POLICY_ID = "5e0a3b8e-1f6c-4f0e-9a51-2c7d8b9e4f10"
UM_ATTR_ID = "43bc3c71-cd62-4549-a34c-c18c6dba4184"


def log(msg):
    print(msg, flush=True)


# ----------------------------------------------------------------------------------------------------- MySQL (socket)

def sql(db, query, *params):
    """Runs one statement as root over the socket; params are quoted here (values are ours, not user input)."""
    def q(v):
        if v is None:
            return "NULL"
        return "'" + str(v).replace("\\", "\\\\").replace("'", "''") + "'"
    text = query
    for p in params:
        text = text.replace("%s", q(p), 1)
    out = subprocess.run(["mysql", "-N", "-B", db, "-e", text], capture_output=True, text=True)
    if out.returncode != 0:
        sys.exit(f"mysql {db}: {out.stderr.strip()}")
    # batch mode escapes \n, \t, \\ and \0 inside values
    unescape = {"n": "\n", "t": "\t", "\\": "\\", "0": "\0"}

    def field(f):
        return re.sub(r"\\(.)", lambda m: unescape.get(m.group(1), m.group(0)), f)
    return [[field(f) for f in line.split("\t")] for line in out.stdout.splitlines()]


def config_row(app_id, config_id):
    rows = sql("config", "SELECT config_data FROM config WHERE app_id = %s AND config_id = %s", app_id, config_id)
    return rows[0][0] if rows else None


def put_config_row(config_id, data, replace=False):
    exists = config_row(APP_ID, config_id) is not None
    if exists and not replace:
        log(f"  config {APP_ID}/{config_id}: already there, left as it is")
        return
    if exists:
        sql("config", "UPDATE config SET config_data = %s WHERE app_id = %s AND config_id = %s",
            json.dumps(data, indent=2), APP_ID, config_id)
    else:
        sql("config", "INSERT INTO config (app_id, config_id, config_data) VALUES (%s, %s, %s)",
            APP_ID, config_id, json.dumps(data, indent=2))
    log(f"  config {APP_ID}/{config_id}: {'replaced' if exists else 'added'}")


# ----------------------------------------------------------------------------------------------------- Casdoor API

class Casdoor:
    def __init__(self, endpoint):
        self.endpoint = endpoint.rstrip("/")
        cid, csecret = sql("casdoor", "SELECT client_id, client_secret FROM application "
                                      "WHERE owner = 'admin' AND name = 'app-built-in'")[0]
        self.auth = "Basic " + base64.b64encode(f"{cid}:{csecret}".encode()).decode()
        self.ctx = ssl.create_default_context(cafile=CA)

    def call(self, method, path, body=None):
        req = urllib.request.Request(self.endpoint + "/api/" + path, method=method,
                                     data=None if body is None else json.dumps(body).encode(),
                                     headers={"Authorization": self.auth, "Content-Type": "application/json"})
        with urllib.request.urlopen(req, context=self.ctx, timeout=30) as r:
            resp = json.loads(r.read().decode())
        if isinstance(resp, dict) and resp.get("status") == "error":
            sys.exit(f"Casdoor {method} {path.split('?')[0]}: {resp.get('msg')}")
        return resp.get("data") if isinstance(resp, dict) and "status" in resp else resp

    def get(self, kind, owner, name):
        return self.call("GET", f"get-{kind}?id=" + urllib.parse.quote(f"{owner}/{name}"))

    def add(self, kind, obj):
        return self.call("POST", f"add-{kind}", obj)

    def update(self, kind, owner, name, obj):
        return self.call("POST", f"update-{kind}?id=" + urllib.parse.quote(f"{owner}/{name}"), obj)

    def token(self, client_id, client_secret, user, password):
        body = urllib.parse.urlencode({"grant_type": "password", "client_id": client_id, "client_secret": client_secret,
                                       "username": user, "password": password}).encode()
        req = urllib.request.Request(self.endpoint + "/api/login/oauth/access_token", data=body, method="POST")
        with urllib.request.urlopen(req, context=self.ctx, timeout=30) as r:
            return json.loads(r.read().decode()).get("access_token")


def read_secrets():
    values = {}
    for line in open(SECRETS, encoding="utf-8"):
        m = re.match(r"^([A-Z0-9_]+)=(.*)$", line.strip())
        if m:
            values[m.group(1)] = m.group(2).strip("'\"")
    return values


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--caller", default="demouser", help="Casdoor user who calls the API (default demouser)")
    ap.add_argument("--replace-rows", action="store_true", help="rewrite this app's config rows even if present")
    args = ap.parse_args()

    template_auth = json.loads(config_row(TEMPLATE_APP, "auth") or config_row("datasteward", "auth"))
    endpoint = template_auth["casdoor-endpoint"]
    ds_url = json.loads(config_row(TEMPLATE_APP, "datasteward") or config_row("dds-ui", "datasteward"))["url"]
    cas = Casdoor(endpoint)
    sec = read_secrets()

    # ------------------------------------------------------------------ Casdoor: application
    log("Casdoor")
    app = cas.get("application", "admin", APP_ID)
    if app:
        log(f"  application {APP_ID}: already there")
        client_id, client_secret = app["clientId"], app["clientSecret"]
    else:
        tpl = cas.get("application", "admin", TEMPLATE_APP)
        if not tpl:
            sys.exit(f"no Casdoor application {TEMPLATE_APP} to copy")
        app = dict(tpl)
        client_id, client_secret = secrets.token_hex(10), secrets.token_hex(20)
        app.update({"name": APP_ID, "displayName": "GetRecord API", "clientId": client_id, "clientSecret": client_secret,
                    "redirectUris": [], "createdTime": ""})
        cas.add("application", app)
        log(f"  application {APP_ID}: added (client id {client_id}, copied from {TEMPLATE_APP})")

    # ------------------------------------------------------------------ Casdoor: service user
    svc_password = sec.get("PW_SVC_GETRECORD")
    if cas.get("user", ORG, SERVICE_USER):
        log(f"  user {SERVICE_USER}: already there")
        if not svc_password:
            sys.exit(f"{SERVICE_USER} exists but {SECRETS} has no PW_SVC_GETRECORD")
    else:
        svc_password = svc_password or secrets.token_urlsafe(18)
        tpl_user = cas.get("user", ORG, args.caller) or {}
        user = {k: tpl_user[k] for k in ("type", "countryCode", "signupApplication") if k in tpl_user}
        user.update({"owner": ORG, "name": SERVICE_USER, "displayName": "GetRecord API service",
                     "email": f"{SERVICE_USER}@invalid", "password": svc_password, "isAdmin": False})
        cas.add("user", user)
        log(f"  user {SERVICE_USER}: added")
    if "PW_SVC_GETRECORD" not in sec:
        with open(SECRETS, "a", encoding="utf-8") as f:
            f.write(f"PW_SVC_GETRECORD='{svc_password}'\n")
        log(f"  {SECRETS}: PW_SVC_GETRECORD added")

    # ------------------------------------------------------------------ Casdoor: roles
    def ensure_member(role_name, user_name, create=False):
        role = cas.get("role", ORG, role_name)
        member = f"{ORG}/{user_name}"
        if not role:
            if not create:
                sys.exit(f"no Casdoor role {role_name}")
            cas.add("role", {"owner": ORG, "name": role_name, "displayName": role_name, "isEnabled": True,
                             "users": [member], "roles": [], "domains": []})
            log(f"  role {role_name}: added with {user_name}")
            return
        users = role.get("users") or []
        if member in users:
            log(f"  role {role_name}: {user_name} already a member")
            return
        role["users"] = users + [member]
        cas.update("role", ORG, role_name, role)
        log(f"  role {role_name}: {user_name} added")

    ensure_member("vhp_service", SERVICE_USER)
    if not cas.get("user", ORG, args.caller):
        sys.exit(f"no Casdoor user {args.caller}")
    ensure_member(ROLE, args.caller, create=True)
    admin = sec.get("ADMIN_USER") or "vhp-admin"
    if cas.get("user", ORG, admin):
        ensure_member(ROLE, admin)

    # ------------------------------------------------------------------ config rows
    log("Config rows")
    auth = {"casdoor-endpoint": endpoint, "org-name": ORG, "app-name": APP_ID,
            "client-id": client_id, "client-secret": client_secret}
    put_config_row("auth", auth, args.replace_rows)
    put_config_row("datasteward", {"url": ds_url, "username": SERVICE_USER, "password": svc_password},
                   args.replace_rows)
    # live mode with the DataSteward lookups. config_mappings: every db_subscriber row of the box, as GP (compassV2)
    subscribers = [r[0].split(":", 1)[1] for r in sql("config", "SELECT config_id FROM config WHERE app_id = 'global' "
                                                               "AND config_id LIKE 'db\\_subscriber:%'")]
    run_mode = {"mode": "live", "useDSM": True,
                "config_mappings": [{"config": s, "db_type": "GP"} for s in subscribers],
                "devConfigName": "|".join(subscribers), "nhs_mappings": [], "value_set_codes": []}
    put_config_row("run_mode", run_mode, args.replace_rows)

    # ------------------------------------------------------------------ DataSteward User Manager
    log("DataSteward User Manager")
    caller_id = cas.get("user", ORG, args.caller)["id"]
    sql("datasteward", "INSERT IGNORE INTO application (id, name, description, application_tree, is_deleted) "
                       "VALUES (%s, %s, 'GetRecord API (FHIR / openEHR / Palantir)', '{}', 0)", UM_APP_ID, APP_ID)
    sql("datasteward", "INSERT IGNORE INTO application_access_profile (id, name, description, application_id, "
                       "is_deleted, super_user) VALUES (%s, %s, 'May retrieve patient records through the GetRecord API', "
                       "%s, 0, 0)", UM_PROFILE_ID, APP_ID, UM_APP_ID)
    job = sql("datasteward", "SELECT id FROM job_category WHERE COALESCE(is_deleted, 0) = 0 ORDER BY id LIMIT 1")
    if not job:
        sys.exit("DataSteward has no job_category (needed by application_policy)")
    sql("datasteward", "INSERT IGNORE INTO application_policy (id, name, description, job_category_id, is_deleted) "
                       "VALUES (%s, %s, 'Callers of the GetRecord API', %s, 0)", UM_POLICY_ID, POLICY_NAME, job[0][0])
    sql("datasteward", "INSERT IGNORE INTO application_policy_attribute (id, application_policy_id, "
                       "application_access_profile_id, is_deleted) VALUES (%s, %s, %s, 0)",
        UM_ATTR_ID, UM_POLICY_ID, UM_PROFILE_ID)
    log(f"  application {APP_ID}, its profile and policy '{POLICY_NAME}': present")
    current = sql("datasteward", "SELECT application_policy_id FROM user_application_policy WHERE user_id = %s", caller_id)
    if not current:
        sql("datasteward", "INSERT INTO user_application_policy (user_id, application_policy_id) VALUES (%s, %s)",
            caller_id, UM_POLICY_ID)
        log(f"  {args.caller}: application policy '{POLICY_NAME}'")
    elif current[0][0] != UM_POLICY_ID:
        has = sql("datasteward", "SELECT 1 FROM application_policy_attribute WHERE application_policy_id = %s "
                                 "AND application_access_profile_id = %s AND COALESCE(is_deleted, 0) = 0",
                  current[0][0], UM_PROFILE_ID)
        if not has:
            sql("datasteward", "INSERT INTO application_policy_attribute (id, application_policy_id, "
                               "application_access_profile_id, is_deleted) VALUES (%s, %s, %s, 0)",
                str(uuid.uuid4()), current[0][0], UM_PROFILE_ID)
            log(f"  {args.caller} already has policy {current[0][0]}: the {APP_ID} profile added to it")
        else:
            log(f"  {args.caller}: own policy already grants {APP_ID}")
    else:
        log(f"  {args.caller}: application policy already set")

    projects = sql("datasteward", "SELECT uuid, name, config_name FROM project WHERE config_name IS NOT NULL "
                                  "AND config_name <> ''")
    for uuid_, name, cfg in projects:
        if cfg not in subscribers:
            continue
        if sql("datasteward", "SELECT 1 FROM user_project WHERE user_id = %s AND project_id = %s "
                              "AND COALESCE(is_deleted, 0) = 0", caller_id, uuid_):
            log(f"  {args.caller}: already assigned to project '{name}'")
            continue
        org = sql("datasteward", "SELECT child_uuid FROM master_mapping WHERE parent_uuid = %s AND parent_map_type_id = 14 "
                                 "AND child_map_type_id = 8 LIMIT 1", uuid_)
        default = 0 if sql("datasteward", "SELECT 1 FROM user_project WHERE user_id = %s AND is_default = 1", caller_id) else 1
        sql("datasteward", "INSERT INTO user_project (id, user_id, organisation_id, project_id, is_default, is_deleted) "
                           "VALUES (%s, %s, %s, %s, %s, 0)", str(uuid.uuid4()), caller_id, org[0][0] if org else None,
            uuid_, default)
        log(f"  {args.caller}: assigned to project '{name}' (config {cfg})")

    # ------------------------------------------------------------------ check: the two tokens work
    log("Check")
    for who, pw in ((SERVICE_USER, svc_password),):
        tok = cas.token(client_id, client_secret, who, pw)
        log(f"  {who}: password grant through {APP_ID} {'works' if tok else 'FAILED'}")
    log("Done. Restart Tomcat (or redeploy getrecord.war) so the webapp reads its new rows.")


if __name__ == "__main__":
    main()
