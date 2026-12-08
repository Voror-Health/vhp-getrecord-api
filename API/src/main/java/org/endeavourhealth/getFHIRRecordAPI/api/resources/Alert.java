package org.endeavourhealth.getFHIRRecordAPI.api.resources;

import org.endeavourhealth.getFHIRRecordAPI.common.constants.ResourceConstants;
import org.endeavourhealth.getFHIRRecordAPI.common.models.AlertFull;
import org.hl7.fhir.dstu3.model.CodeableConcept;
import org.hl7.fhir.dstu3.model.Coding;
import org.hl7.fhir.dstu3.model.Flag;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.UUID;

public class Alert {
    public static Flag getAlertResource(AlertFull alertfull) throws Exception {
        SimpleDateFormat formatter = new SimpleDateFormat("yyyy-MM-dd");
        Date effectiveDate = formatter.parse(alertfull.getEffective_date());

        Flag flag = new Flag();
        flag.setId(UUID.randomUUID().toString());
        flag.getMeta().addProfile("https://fhir.hl7.org.uk/STU3/StructureDefinition/CareConnect-Flag-1");

        flag.addIdentifier()
                .setValue(String.valueOf(alertfull.getId()))
                .setSystem(ResourceConstants.SYSTEM_ID);

        flag.setStatus(Flag.FlagStatus.ACTIVE);

        CodeableConcept code = new CodeableConcept();
        code.setText(alertfull.getFlag_text());
        Coding coding = new Coding();
        coding.setCode("alert");
        coding.setDisplay(alertfull.getFlag_text());
        code.addCoding(coding);
        flag.setCode(code);

        CodeableConcept category = new CodeableConcept();
        Coding categoryCoding = new Coding();
        categoryCoding.setCode("alert");
        categoryCoding.setSystem("http://terminology.hl7.org/CodeSystem/flag-category");
        categoryCoding.setDisplay("Alert");
        category.addCoding(categoryCoding);
        flag.setCategory(category);

        org.hl7.fhir.dstu3.model.Period period = new org.hl7.fhir.dstu3.model.Period();
        period.setStart(effectiveDate);
        flag.setPeriod(period);

        return flag;
    }
}
