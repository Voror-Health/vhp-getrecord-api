package org.endeavourhealth.getFHIRRecordAPI.api.resources;

import org.hl7.fhir.dstu3.model.CodeableConcept;
import org.hl7.fhir.dstu3.model.ListResource;

public class MedicationStatementList {

    public static ListResource getMedicationStatementListResource()
    {
        ListResource medicationStatementList = new ListResource();
        medicationStatementList.setStatus(ListResource.ListStatus.CURRENT);
        medicationStatementList.setTitle("Medication List");
        medicationStatementList.setDate(new java.util.Date());
        medicationStatementList.setMode(ListResource.ListMode.SNAPSHOT);
        medicationStatementList.getMeta().addProfile("https://fhir.hl7.org.uk/STU3/StructureDefinition/CareConnect-List-1");
        CodeableConcept code = new CodeableConcept();
        code.addCoding()
                .setCode("933361000000108")
                .setSystem("http://snomed.info/sct")
                .setDisplay("Medications and medical devices");
        medicationStatementList.setCode(code);
        CodeableConcept orderbycode = new CodeableConcept();
        // VHP (2026-12-08): the original sent " event-date" (leading space), some lists on List.code instead of orderedBy
        orderbycode.addCoding()
                .setCode("event-date")
                .setSystem("http://hl7.org/fhir/list-order");
        medicationStatementList.setOrderedBy(orderbycode);
        return medicationStatementList;
    }
}
