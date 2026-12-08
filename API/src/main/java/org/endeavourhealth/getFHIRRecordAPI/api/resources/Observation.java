package org.endeavourhealth.getFHIRRecordAPI.api.resources;

import org.endeavourhealth.getFHIRRecordAPI.common.constants.ResourceConstants;
import org.endeavourhealth.getFHIRRecordAPI.common.dal.JDBCDAL;
import org.endeavourhealth.getFHIRRecordAPI.common.models.ObservationFull;
import org.hl7.fhir.dstu3.model.*;
import org.json.simple.JSONArray;
import org.json.simple.JSONObject;
import org.json.simple.parser.JSONParser;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.text.SimpleDateFormat;
import java.util.Arrays;
import java.util.Iterator;
import java.util.List;
import java.util.UUID;

import static org.endeavourhealth.getFHIRRecordAPI.common.constants.ResourceConstants.*;

public class Observation {
    private static final Logger LOG = LoggerFactory.getLogger(Observation.class);
    private ObservationFull observationFull;
    private JDBCDAL jdbcdal;

    public Observation(ObservationFull observationFull, JDBCDAL jdbcdal) {
        this.observationFull = observationFull;
        this.jdbcdal = jdbcdal;
    }

    public org.hl7.fhir.dstu3.model.Observation getObservationResource() throws Exception{
        org.hl7.fhir.dstu3.model.Observation observation = new org.hl7.fhir.dstu3.model.Observation();

        observation.setStatus(org.hl7.fhir.dstu3.model.Observation.ObservationStatus.FINAL);
        observation.setEffective(getEffectiveDateTime(observationFull.getDateStr())); //observation.clinical_effective_date
        observation.getMeta().addProfile(ResourceConstants.OBSERVATION_PROFILE);
        observation.addIdentifier()
                .setValue(String.valueOf(observationFull.getId()))
                .setSystem(ResourceConstants.SYSTEM_ID);


        String json = jdbcdal.getJsonValueFromObservationAdditional(observationFull.getId());
        if(json != null) {
            JSONParser parser = new JSONParser();
            JSONArray jsonArray= (JSONArray)parser.parse(json);
            Iterator<JSONObject> iterator = jsonArray.iterator();
            org.hl7.fhir.dstu3.model.Observation.ObservationReferenceRangeComponent observationReferenceRangeComponent = new org.hl7.fhir.dstu3.model.Observation.ObservationReferenceRangeComponent();

            // VHP (2026-12-08): a bound without a comparator or value threw a NullPointerException, and the comparator
            // was copied onto the bound, which STU3 forbids (a SimpleQuantity: "low" already means >=, "high" <=)
            while(iterator.hasNext()) {
                JSONObject json1=(JSONObject)iterator.next();
                SimpleQuantity low = rangeBound((JSONObject) json1.get("low"));
                if (low != null) {
                    observationReferenceRangeComponent.setLow(low);
                }
                SimpleQuantity high = rangeBound((JSONObject) json1.get("high"));
                if (high != null) {
                    observationReferenceRangeComponent.setHigh(high);
                }
            }

            if (observationReferenceRangeComponent.hasLow() || observationReferenceRangeComponent.hasHigh()) {
                observation.getReferenceRange().add(observationReferenceRangeComponent);
            }
        }

        UUID uuid = UUID.randomUUID();
        observation.setId(String.valueOf(uuid));
       // List<Extension> extensionList = new ArrayList<>();
        Extension extension = new Extension();
        extension.setUrl(OBSERVATION_DESCRIPTION);
        StringType stringType = (StringType) extension.addChild(VALUE_STRING);
        stringType.setValue(observationFull.getName());

        if(observationFull.getResultValue() > 0.0) {
            Quantity typeQuantity = (Quantity) observation.addChild(VALUE_QUANTITY);
            typeQuantity.setValue(observationFull.getResultValue());
            Ucum.setUnit(typeQuantity, observationFull.getResultValueUnits());
        }

        CodeableConcept codeConcept = addCodeableConcept(observationFull.getCode(), observationFull.getDescription(), observationFull.getCodeURL(),
                "",extension);

        observation.setCode(codeConcept);
        CodeableConcept category = new CodeableConcept();
        category.setText(observationFull.getCategoryText());
        category.addCoding()
                .setCode(observationFull.getCategoryCode())
                .setDisplay(observationFull.getCategoryText())
                .setSystem(observationFull.getCategory());
        observation.setCategory(Arrays.asList(category));

        return observation;
    }


    /** one reference range bound from the additional JSON ({value, comparator, unit}); null without a value */
    private static SimpleQuantity rangeBound(JSONObject json) {
        if (json == null || json.get("value") == null) {
            return null;
        }
        SimpleQuantity q = new SimpleQuantity();
        try {
            q.setValue(new java.math.BigDecimal(json.get("value").toString()));
        } catch (NumberFormatException e) {
            return null;
        }
        if (json.get("unit") != null) {
            Ucum.setUnit(q, json.get("unit").toString());
        }
        return q;
    }

    private Period getEffectiveDateTime(String date) {
        Period period = new Period();
        try {
            SimpleDateFormat format = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss");
            period.setStart(format.parse(date));
        } catch (Exception e) {
            LOG.error(e.getMessage());
        }
        return period;
    }


    private CodeableConcept addCodeableConcept(String codeValue, String displayValue, String systemValue, String idValue, Extension extension) {
        CodeableConcept code = new CodeableConcept();
        code.addCoding()
                .setCode(codeValue)
                .setDisplay(displayValue)
                .setSystem(systemValue)
                .setId(idValue).addExtension(extension);

        return code;
    }
}
