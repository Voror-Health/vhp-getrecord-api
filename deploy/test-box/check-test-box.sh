#!/usr/bin/env bash
# End-to-end check of the GetRecord API on a vhp-demo test box. Run ON the box as root, after setup-test-box.py:
#
#   bash check-test-box.sh [nhs-number] [caller]        (defaults: 9435727875, demouser with the box's PW_DEMO)
#
# Gets Casdoor tokens with the password grant through the fhir-record-api application (client id/secret from its
# auth row), calls every endpoint, then the FHIR formats and versions (STU3 / R4, JSON / XML, the 406 / 415 refusals),
# and prints status codes and sizes. Tokens and secrets are never printed: only the
# decoded JWT payload's name and roles.
set -euo pipefail
NHS=${1:-9435727875}
CALLER=${2:-demouser}
CA=/etc/vhp/tls/ca.crt
set -a; . /etc/vhp/secrets.env; set +a

row() { mysql -N -B config -e "SELECT config_data FROM config WHERE app_id='$1' AND config_id='$2'" | sed 's/\\n/ /g'; }
AUTH=$(row fhir-record-api auth)
CASDOOR=$(jq -r '."casdoor-endpoint"' <<<"$AUTH")
CID=$(jq -r '."client-id"' <<<"$AUTH")
CSECRET=$(jq -r '."client-secret"' <<<"$AUTH")
APP=$(jq -r .url <<<"$(row fhir-record-api datasteward)" | sed 's|/vhp-datasteward/machine-api||')/getrecord

token() {   # token <user> <password>  (secrets go to curl on stdin, never on the command line)
    printf 'grant_type=password&client_id=%s&client_secret=%s&username=%s&password=%s' "$CID" "$CSECRET" "$1" "$2" \
        | curl -fsS --cacert "$CA" --data @- "$CASDOOR/api/login/oauth/access_token" | jq -r .access_token
}
claims() { cut -d. -f2 <<<"$1" | tr '_-' '/+' | base64 -d 2>/dev/null | jq -c '{name, roles: [.roles[]?.name]}' || true; }
call() {    # call <label> <expected status> <method> <path> [token] [body] [accept] [content-type]
    local label=$1 want=$2 method=$3 path=$4 tok=${5:-} body=${6:-} accept=${7:-application/json}
    local ctype=${8:-application/json} hdr out code size hfile res
    hdr=(-H "Accept: $accept")
    if [ -n "$tok" ]; then   # the token goes to curl in a root-only file, not on the command line
        hfile=$(umask 077; mktemp); printf 'Authorization: Bearer %s\n' "$tok" >"$hfile"; hdr+=(-H "@$hfile")
    fi
    out=$(mktemp)
    if [ -n "$body" ]; then
        res=$(curl -s --cacert "$CA" -o "$out" -w '%{http_code} %{content_type}' -X "$method" "${hdr[@]}" -H "Content-Type: $ctype" --data "$body" "$APP$path")
    else
        res=$(curl -s --cacert "$CA" -o "$out" -w '%{http_code} %{content_type}' -X "$method" "${hdr[@]}" "$APP$path")
    fi
    code=${res%% *}; LAST_TYPE=${res#* }
    [ -n "$tok" ] && rm -f "$hfile"
    size=$(wc -c <"$out")
    printf '%-58s %s (want %s) %7s bytes  %s\n' "$label" "$code" "$want" "$size" "$([ "$code" = "$want" ] && echo ok || echo MISMATCH)"
    LAST=$out
}

CALLER_TOKEN=$(token "$CALLER" "$PW_DEMO")
DS=$(row fhir-record-api datasteward)
SVC_TOKEN=$(token "$(jq -r .username <<<"$DS")" "$(jq -r .password <<<"$DS")")
echo "caller token:  $(claims "$CALLER_TOKEN")"
echo "service token: $(claims "$SVC_TOKEN")"
echo

# run_mode.nhs_number_check: a bad check digit is refused (400), or with "off"/"format" looked up (404)
NHS_CHECK=$(row fhir-record-api run_mode | jq -r '.nhs_number_check // "checksum"')
NHS_MODE=$(row fhir-record-api run_mode | jq -r '.mode // ""')
BAD_WANT=400; [ "$NHS_CHECK" != checksum ] && [ "$NHS_MODE" != live ] && BAD_WANT=404

PARAMS='{"resourceType":"Parameters","parameter":[{"name":"patientNHSNumber","valueIdentifier":{"system":"https://fhir.hl7.org.uk/Id/nhs-number","value":"'$NHS'"}}]}'

call "no token"                                       401 GET  /api/v2/ontologies/nhs/object-types
call "service user (no vhp_getrecord_api role)"       403 POST '/patient/$getstructuredrecord' "$SVC_TOKEN" "$PARAMS"
call "Palantir object types"                          200 GET  /api/v2/ontologies/nhs/object-types "$CALLER_TOKEN"
call "FHIR \$getstructuredrecord"                     200 POST '/patient/$getstructuredrecord' "$CALLER_TOKEN" "$PARAMS"
jq -r '"  bundle: \(.resourceType) \(.type), \(.entry|length) entries: " + ([.entry[].resource.resourceType] | group_by(.) | map("\(.[0]) \(length)") | join(", "))' "$LAST" 2>/dev/null || head -c 300 "$LAST"
call "FHIR, bad check digit (run_mode $NHS_CHECK)"     $BAD_WANT POST '/patient/$getstructuredrecord' "$CALLER_TOKEN" "${PARAMS/$NHS/9434765918}"
call "Palantir patient object"                        200 GET  "/api/v2/ontologies/nhs/objects/patient/$NHS" "$CALLER_TOKEN"
jq -r '"  object: \(.__apiName), " + ([to_entries[] | select(.value|type=="array") | "\(.key) \(.value|length)"] | join(", "))' "$LAST" 2>/dev/null || head -c 300 "$LAST"
call "Palantir fhirrecord"                            200 GET  "/api/v2/ontologies/nhs/objects/fhirrecord/$NHS" "$CALLER_TOKEN"
call "openEHR compositions"                           200 GET  "/openehr/compositions/$NHS" "$CALLER_TOKEN"
jq -r '"  openEHR: " + (keys | join(", "))' "$LAST" 2>/dev/null || head -c 300 "$LAST"
call "unknown patient (valid number, not in any DB)"  404 POST '/patient/$getstructuredrecord' "$CALLER_TOKEN" "${PARAMS/$NHS/9434765919}"
jq -r '"  \(.resourceType): " + ([.issue[]? | "\(.code) \(.diagnostics // "")"] | join("; "))' "$LAST" 2>/dev/null || head -c 300 "$LAST"

# FHIR formats and versions (README "FHIR formats", "FHIR R4 / UK Core"): STU3 stays the default
ukcore() { jq -r '"  R4: \(.resourceType) \(.type), \(.entry|length) entries, " + ([.entry[].resource.meta.profile[0]? // empty | select(startswith("https://fhir.hl7.org.uk/StructureDefinition/UKCore-"))] | length | tostring) + " with a UK Core profile, " + ([.entry[] | select(.fullUrl == null)] | length | tostring) + " without fullUrl"' "$LAST" 2>/dev/null || head -c 300 "$LAST"; }
call "FHIR, application/fhir+json (STU3)"            200 POST '/patient/$getstructuredrecord' "$CALLER_TOKEN" "$PARAMS" 'application/fhir+json'
echo "  Content-Type: $LAST_TYPE"
call "FHIR, _format=xml (STU3 XML)"                  200 POST '/patient/$getstructuredrecord?_format=xml' "$CALLER_TOKEN" "$PARAMS"
echo "  Content-Type: $LAST_TYPE, starts: $(head -c 60 "$LAST" | tr -d '\n')"
call "FHIR R4 (Accept fhirVersion=4.0)"              200 POST '/patient/$getstructuredrecord' "$CALLER_TOKEN" "$PARAMS" 'application/fhir+json; fhirVersion=4.0'
echo "  Content-Type: $LAST_TYPE"; ukcore
call "FHIR R4 on /R4/"                               200 POST '/R4/patient/$getstructuredrecord' "$CALLER_TOKEN" "$PARAMS"
ukcore
call "FHIR R4 XML request body on /R4/"              200 POST '/R4/patient/$getstructuredrecord' "$CALLER_TOKEN" \
    '<Parameters xmlns="http://hl7.org/fhir"><parameter><name value="patientNHSNumber"/><valueIdentifier><system value="https://fhir.hl7.org.uk/Id/nhs-number"/><value value="'$NHS'"/></valueIdentifier></parameter></Parameters>' \
    'application/fhir+json' 'application/fhir+xml'
call "FHIR, fhirVersion=5.0 (not served: 406)"       406 POST '/patient/$getstructuredrecord' "$CALLER_TOKEN" "$PARAMS" 'application/fhir+json; fhirVersion=5.0'
call "FHIR, fhirVersion=3.0 on /R4/ (conflict: 406)" 406 POST '/R4/patient/$getstructuredrecord' "$CALLER_TOKEN" "$PARAMS" 'application/fhir+json; fhirVersion=3.0'
call "FHIR, text/plain body (415)"                   415 POST '/patient/$getstructuredrecord' "$CALLER_TOKEN" "$PARAMS" 'application/json' 'text/plain' 
