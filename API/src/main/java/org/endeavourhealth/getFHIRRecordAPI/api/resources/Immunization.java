package org.endeavourhealth.getFHIRRecordAPI.api.resources;


import org.endeavourhealth.getFHIRRecordAPI.common.constants.ResourceConstants;
import org.endeavourhealth.getFHIRRecordAPI.common.models.ImmunizationFull;
import org.hl7.fhir.dstu3.model.CodeableConcept;
import org.hl7.fhir.dstu3.model.Coding;
import org.hl7.fhir.dstu3.model.DateTimeType;
import org.hl7.fhir.dstu3.model.Extension;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public class Immunization {

    public static final String VACCINATION_PROCEDURE =
            "https://fhir.hl7.org.uk/STU3/StructureDefinition/Extension-CareConnect-VaccinationProcedure-1";


    public static org.hl7.fhir.dstu3.model.Immunization getImmunizationResource(ImmunizationFull immunizationFull) {

        org.hl7.fhir.dstu3.model.Immunization immunization = new org.hl7.fhir.dstu3.model.Immunization();
        immunization.setId(UUID.randomUUID().toString());
        immunization.setStatus(org.hl7.fhir.dstu3.model.Immunization.ImmunizationStatus.COMPLETED);
        //immunization.setPrimarySource(true);
        immunization.setDate(immunizationFull.getClinicalEffectiveDate());
        immunization.getMeta().addProfile("https://fhir.nhs.uk/STU3/StructureDefinition/CareConnect-GPC-Immunization-1");
        immunization.addIdentifier()
                .setValue(String.valueOf(immunizationFull.getId()))
                .setSystem(ResourceConstants.SYSTEM_ID);

        Extension extension = new Extension();
        extension.setUrl("https://fhir.nhs.uk/STU3/StructureDefinition/Extension-CareConnect-GPC-DateRecorded-1");
        DateTimeType dateTimeType = (DateTimeType) extension.addChild("valueDateTime");
        dateTimeType.setValue(immunizationFull.getClinicalEffectiveDate());
        immunization.addExtension(extension);


        // VHP (2026-12-08): the original sent this extension with no url and never set vaccineCode (1..1). The GP code is
        // a vaccination procedure, which CareConnect carries in its VaccinationProcedure extension; vaccineCode gets the
        // term as text, since the vaccine product isn't in the record
        Extension extension1 = new Extension(VACCINATION_PROCEDURE);
        immunization.setVaccineCode(new CodeableConcept().setText(
                immunizationFull.getName() != null && !immunizationFull.getName().isBlank()
                        ? immunizationFull.getName() : immunizationFull.getCode()));
        List<Coding> coding=new ArrayList<>();
        coding.add(new Coding(immunizationFull.getCodeURL(),immunizationFull.getCode(),immunizationFull.getName()));
        CodeableConcept codeableConcept = (CodeableConcept) extension1.addChild("valueCodeableConcept");
        codeableConcept.setCoding(coding);
        immunization.addExtension(extension1);


        org.hl7.fhir.dstu3.model.Immunization.ImmunizationExplanationComponent expl=new org.hl7.fhir.dstu3.model.Immunization.ImmunizationExplanationComponent();
        List<Coding> coding1=new ArrayList<>();
        coding1.add(new Coding().setSystem(immunizationFull.getCodeURL()));
        expl.addReason().setCoding(coding1);
        immunization.setExplanation(expl);

        return immunization;
    }


}
