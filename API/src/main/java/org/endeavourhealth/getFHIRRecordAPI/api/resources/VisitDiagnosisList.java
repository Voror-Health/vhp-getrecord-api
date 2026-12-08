package org.endeavourhealth.getFHIRRecordAPI.api.resources;

import org.hl7.fhir.dstu3.model.CodeableConcept;
import org.hl7.fhir.dstu3.model.ListResource;

public class VisitDiagnosisList {

    public static ListResource getConditionListResource()
    {
        ListResource conditionList = new ListResource();
        conditionList.setStatus(ListResource.ListStatus.CURRENT);
        conditionList.setTitle("VisitDiagnosis");
        conditionList.setDate(new java.util.Date());
        conditionList.setMode(ListResource.ListMode.SNAPSHOT);
        conditionList.getMeta().addProfile("https://fhir.hl7.org.uk/STU3/StructureDefinition/CareConnect-List-1");
        CodeableConcept code = new CodeableConcept();
        code.addCoding()
                .setCode("717711000000103")
                .setSystem("http://snomed.info/sct")
                .setDisplay("Problems");
        conditionList.setCode(code);
        CodeableConcept orderbycode = new CodeableConcept();
        // VHP (2026-12-08): the original sent " event-date" (leading space), some lists on List.code instead of orderedBy
        orderbycode.addCoding()
                .setCode("event-date")
                .setSystem("http://hl7.org/fhir/list-order");
        conditionList.setOrderedBy(orderbycode);

        return conditionList;
    }
}
