package org.endeavourhealth.getFHIRRecordAPI.api.resources;

import org.apache.commons.lang3.StringUtils;
import org.endeavourhealth.getFHIRRecordAPI.common.constants.ResourceConstants;
import org.endeavourhealth.getFHIRRecordAPI.common.models.DiagnosticReportFull;
import org.hl7.fhir.dstu3.model.CodeableConcept;
import org.hl7.fhir.dstu3.model.Coding;
import org.hl7.fhir.dstu3.model.Period;
import org.hl7.fhir.dstu3.model.Reference;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.UUID;

public class DiagnosticReport {

    private static final Logger LOG = LoggerFactory.getLogger(DiagnosticReport.class);

    public static org.hl7.fhir.dstu3.model.DiagnosticReport getDiagnosticReportResource(DiagnosticReportFull diagnosticReportFull) {
        org.hl7.fhir.dstu3.model.DiagnosticReport diagnosticReport = new org.hl7.fhir.dstu3.model.DiagnosticReport();

        UUID uuid = UUID.randomUUID();
        diagnosticReport.setId(uuid.toString());
        diagnosticReport.getMeta().addProfile(ResourceConstants.DIAGNOSTIC_REPORT_PROFILE);
        diagnosticReport.setStatus(org.hl7.fhir.dstu3.model.DiagnosticReport.DiagnosticReportStatus.FINAL);

        diagnosticReport.addIdentifier()
                .setValue(String.valueOf(diagnosticReportFull.getId()))
                .setSystem(ResourceConstants.SYSTEM_ID);

        diagnosticReport.setEffective(getEffectivePeriod(diagnosticReportFull.getDate()));

        CodeableConcept code = new CodeableConcept();
        Coding coding = new Coding();
        coding.setSystem(getCodeSystem(diagnosticReportFull.getCodeURL()));
        coding.setCode(diagnosticReportFull.getCode());
        coding.setDisplay(diagnosticReportFull.getDescription());
        code.addCoding(coding);
        diagnosticReport.setCode(code);

        CodeableConcept category = new CodeableConcept();
        category.setText(diagnosticReportFull.getCategory());
        diagnosticReport.setCategory(category);

        return diagnosticReport;
    }

    private static Period getEffectivePeriod(String date) {
        Period period = new Period();
        if (StringUtils.isNotEmpty(date)) {
            try {
                SimpleDateFormat format = new SimpleDateFormat("yyyy-MM-dd");
                period.setStart(format.parse(date));
            } catch (Exception e) {
                LOG.error(e.getMessage());
            }
        }
        return period;
    }

    private static String getCodeSystem(String conceptId) {
        if (conceptId == null || conceptId.isEmpty()) {
            return "http://snomed.info/sct";
        }
        if (conceptId.startsWith("SN_")) {
            return "http://snomed.info/sct";
        } else if (conceptId.startsWith("R2_")) {
            return "http://cts.oeb.ac.uk/snomed/refsets/ECL/2.5.1";
        } else if (conceptId.startsWith("R3_")) {
            return "http://cts.oeb.ac.uk/ctv3/CTV3";
        } else if (conceptId.startsWith("EMLOC_")) {
            return "http://emis.co.uk/EMISLocalCode";
        } else if (conceptId.startsWith("O4_")) {
            return "http://opcs.nhs.uk";
        } else if (conceptId.startsWith("I10_")) {
            return "http://hl7.org/fhir/sid/icd-10";
        } else if (conceptId.startsWith("TPPLOC_")) {
            return "http://tpp.local/code";
        } else if (conceptId.startsWith("BC_")) {
            return "http://barts.cerner/code";
        }
        return "http://snomed.info/sct";
    }
}
