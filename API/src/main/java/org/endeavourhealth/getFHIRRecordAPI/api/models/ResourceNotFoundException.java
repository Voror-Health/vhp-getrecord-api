package org.endeavourhealth.getFHIRRecordAPI.api.models;

public class ResourceNotFoundException extends Exception {
    private static final long serialVersionUID = 1L;

    public ResourceNotFoundException (String msg) {
        super("NotFound:" + msg);
    }

    public ResourceNotFoundException (String msg, Throwable cause) {
        super("NotFound:" + msg, cause);
    }
}
