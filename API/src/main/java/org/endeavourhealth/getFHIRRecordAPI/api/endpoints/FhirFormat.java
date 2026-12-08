package org.endeavourhealth.getFHIRRecordAPI.api.endpoints;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * FHIR content negotiation for {@code $getstructuredrecord} (VHP, 2026-12-08; the original accepted and returned
 * {@code application/json} only).
 *
 * <p>Request: {@code Content-Type} chooses the parser. Response: the {@code _format} query parameter wins over
 * {@code Accept}, as the FHIR spec says. With neither, or a wildcard, the response stays {@code application/json}, so
 * existing callers see no change.</p>
 *
 * <p>FHIR version (docs/getrecord-fhir-r4.md step 3): a {@code fhirVersion} media type parameter chooses STU3
 * ({@code 3.0}) or R4 ({@code 4.0}). Without one, {@code /patient/...} answers STU3, as before. {@code /R4/patient/...}
 * answers R4 only, and a conflicting {@code fhirVersion} is not acceptable there. Any other version is not acceptable.</p>
 */
public enum FhirFormat {
    JSON("application/json", true),
    FHIR_JSON("application/fhir+json", true),
    XML("application/xml", false),
    FHIR_XML("application/fhir+xml", false);

    /** the FHIR versions served, by their {@code fhirVersion} media type parameter */
    public enum Version {
        STU3("3.0"), R4("4.0");

        private final String mimeVersion;

        Version(String mimeVersion) {
            this.mimeVersion = mimeVersion;
        }

        public String mimeVersion() {
            return mimeVersion;
        }

        /** "3.0", "3.0.2" → STU3; "4.0", "4.0.1" → R4; anything else null */
        static Version of(String fhirVersion) {
            for (Version v : values()) {
                if (fhirVersion.equals(v.mimeVersion) || fhirVersion.startsWith(v.mimeVersion + ".")) {
                    return v;
                }
            }
            return null;
        }
    }

    /** a negotiated format and FHIR version */
    public record Choice(FhirFormat format, Version version) {
        /** the response Content-Type, with charset; fhirVersion is named for R4 so callers can tell */
        public String contentType() {
            return format.mediaType + (version == Version.R4 ? ";fhirVersion=" + Version.R4.mimeVersion : "")
                    + ";charset=UTF-8";
        }
    }

    /** the version used for STU3-only messages and the default of {@code /patient/...} */
    static final String FHIR_VERSION = Version.STU3.mimeVersion;

    private final String mediaType;
    private final boolean json;

    FhirFormat(String mediaType, boolean json) {
        this.mediaType = mediaType;
        this.json = json;
    }

    public String mediaType() {
        return mediaType;
    }

    public boolean isJson() {
        return json;
    }

    /** the response Content-Type for STU3, with charset */
    public String contentType() {
        return mediaType + ";charset=UTF-8";
    }

    // ------------------------------------------------------------------ STU3-only entry points (the original rules)

    /** the request body's format for {@code /patient/...} when only STU3 is acceptable; null otherwise */
    public static FhirFormat forRequest(String contentType) {
        Choice c = forRequest(contentType, null);
        return c == null || c.version != Version.STU3 ? null : c.format;
    }

    /** the response format for {@code /patient/...} when only STU3 is acceptable; null otherwise */
    public static FhirFormat forResponse(String formatParam, String accept) {
        Choice c = forResponse(formatParam, accept, null);
        return c == null || c.version != Version.STU3 ? null : c.format;
    }

    // ------------------------------------------------------------------ with FHIR versions

    /**
     * The request body's format and version. {@code pathVersion} is the version fixed by the path ({@code /R4/...}),
     * or null for {@code /patient/...} (default STU3, either version allowed). No Content-Type means JSON. Returns null
     * for anything else (the caller answers 415).
     */
    public static Choice forRequest(String contentType, Version pathVersion) {
        Version fallback = pathVersion == null ? Version.STU3 : pathVersion;
        if (contentType == null || contentType.isBlank()) {
            return new Choice(JSON, fallback);
        }
        MediaRange range = MediaRange.parse(contentType);
        if (range == null) {
            return null;
        }
        Version v = range.version(pathVersion);
        FhirFormat f = byName(range.type);
        return v == null || f == null ? null : new Choice(f, v);
    }

    /**
     * The response format and version. {@code _format} (if given) wins over {@code Accept}. Returns null when nothing
     * asked for can be served (the caller answers 406).
     */
    public static Choice forResponse(String formatParam, String accept, Version pathVersion) {
        Version fallback = pathVersion == null ? Version.STU3 : pathVersion;
        if (formatParam != null && !formatParam.isBlank()) {
            // in a query string an unencoded '+' arrives as a space: "application/fhir json"
            String f = formatParam.trim().toLowerCase(Locale.ROOT).replace(' ', '+');
            switch (f) {
                case "json":
                    return new Choice(FHIR_JSON, fallback);
                case "xml":
                    return new Choice(FHIR_XML, fallback);
                default:
                    MediaRange range = MediaRange.parse(f);
                    if (range == null) {
                        return null;
                    }
                    Version v = range.version(pathVersion);
                    FhirFormat format = byName(range.type);
                    return v == null || format == null ? null : new Choice(format, v);
            }
        }
        if (accept == null || accept.isBlank()) {
            return new Choice(JSON, fallback);
        }
        List<MediaRange> ranges = new ArrayList<>();
        for (String part : accept.split(",")) {
            MediaRange r = MediaRange.parse(part);
            if (r != null && r.q > 0) {
                ranges.add(r);
            }
        }
        // highest q first; a stable sort keeps the caller's order for equal q
        ranges.sort(Comparator.comparingDouble((MediaRange r) -> r.q).reversed());
        for (MediaRange r : ranges) {
            Version v = r.version(pathVersion);
            if (v == null) {
                continue;
            }
            if (r.type.equals("*/*") || r.type.equals("application/*")) {
                return new Choice(JSON, v);
            }
            FhirFormat f = byName(r.type);
            if (f != null) {
                return new Choice(f, v);
            }
        }
        return null;
    }

    private static FhirFormat byName(String type) {
        switch (type) {
            case "application/json":
                return JSON;
            case "application/fhir+json":
            case "application/json+fhir": // the DSTU2 name
                return FHIR_JSON;
            case "application/xml":
            case "text/xml":
                return XML;
            case "application/fhir+xml":
            case "application/xml+fhir": // the DSTU2 name
                return FHIR_XML;
            default:
                return null;
        }
    }

    /** one media range of an Accept or Content-Type header: type, q and fhirVersion */
    private static final class MediaRange {
        final String type;
        final double q;
        final String fhirVersion;

        private MediaRange(String type, double q, String fhirVersion) {
            this.type = type;
            this.q = q;
            this.fhirVersion = fhirVersion;
        }

        static MediaRange parse(String s) {
            String[] parts = s.split(";");
            String type = parts[0].trim().toLowerCase(Locale.ROOT);
            if (type.isEmpty() || !type.contains("/")) {
                return null;
            }
            double q = 1.0;
            String fhirVersion = null;
            for (int i = 1; i < parts.length; i++) {
                String[] kv = parts[i].split("=", 2);
                if (kv.length != 2) {
                    continue;
                }
                String key = kv[0].trim().toLowerCase(Locale.ROOT);
                String value = kv[1].trim().replace("\"", "");
                if (key.equals("q")) {
                    try {
                        q = Double.parseDouble(value);
                    } catch (NumberFormatException e) {
                        q = 0;
                    }
                } else if (key.equals("fhirversion")) {
                    fhirVersion = value;
                }
            }
            return new MediaRange(type, q, fhirVersion);
        }

        /**
         * The version this range asks for, given the path's: no fhirVersion → the path's (STU3 for /patient); a
         * served version → that one, unless the path fixes another; anything else → null (not acceptable).
         */
        Version version(Version pathVersion) {
            if (fhirVersion == null) {
                return pathVersion == null ? Version.STU3 : pathVersion;
            }
            Version v = Version.of(fhirVersion);
            if (v == null || (pathVersion != null && v != pathVersion)) {
                return null;
            }
            return v;
        }
    }
}
