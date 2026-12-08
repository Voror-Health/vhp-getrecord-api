package org.endeavourhealth.getFHIRRecordAPI.api.process;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import org.endeavourhealth.getFHIRRecordAPI.api.models.ConfigDetails;
import org.endeavourhealth.getFHIRRecordAPI.api.openehr.builders.*;
import org.endeavourhealth.getFHIRRecordAPI.common.dal.JDBCDAL;
import org.endeavourhealth.getFHIRRecordAPI.common.models.*;
import org.endeavourhealth.getFHIRRecordAPI.common.models.openehr.*;
import org.json.simple.JSONArray;
import org.json.simple.JSONObject;
import org.json.simple.parser.JSONParser;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.*;
import java.util.stream.Collectors;

public class OpenEhrApi {

    private static final Logger LOG = LoggerFactory.getLogger(OpenEhrApi.class);

    static final Gson GSON = new GsonBuilder()
            .excludeFieldsWithoutExposeAnnotation()
            .setPrettyPrinting()
            .create();

    public JSONObject handleRequest(String nhsNumber, String dateOfBirth, String userId) throws Exception {
        FhirBundleParams fbp = new FhirBundleParams();
        fbp = FhirUtil.readFhirConfigs(fbp);
        fbp = FhirUtil.readDSMConfigsAndODSList(fbp, userId);
        fbp.setNhsNumber(nhsNumber);
        if (dateOfBirth != null && !dateOfBirth.isEmpty()) {
            fbp.setDateOfBirth(dateOfBirth);
        }

        return prepareOpenEhrCompositions(fbp);
    }

    public JSONObject handleRequestByEncounter(
            String nhsNumber, String dateOfBirth, Long encounterId, String userId) throws Exception {

        FhirBundleParams fbp = new FhirBundleParams();
        fbp = FhirUtil.readFhirConfigs(fbp);
        fbp = FhirUtil.readDSMConfigsAndODSList(fbp, userId);
        fbp.setNhsNumber(nhsNumber);
        if (dateOfBirth != null && !dateOfBirth.isEmpty()) {
            fbp.setDateOfBirth(dateOfBirth);
        }

        return prepareSingleOpenEhrComposition(fbp, encounterId);
    }

    private JSONObject prepareOpenEhrCompositions(FhirBundleParams fbp) throws Exception {
        fbp.reorderConfigList();
        JSONArray allCompositions = new JSONArray();

        Map<Long, List<Object>> encounterContentMap = new LinkedHashMap<>();
        List<Object> persistentContent = new ArrayList<>();
        Map<Long, EncounterFull> encounterMetaMap = new HashMap<>();

        PatientFull patient = null;

        if (fbp.getDsmConfigDetails() != null && !fbp.getDsmConfigDetails().isEmpty()) {
            for (ConfigDetails cfgdtls : fbp.getDsmConfigDetails()) {
                String dbtype = cfgdtls.getDbtype();

                try (JDBCDAL dal = new JDBCDAL()) {
                    dal.setConnectionAndOrgs(cfgdtls.getValidOrgs(), cfgdtls.getConfigName());

                    PatientFull p = dal.getPatientFull(
                            fbp.getNhsNumber(), fbp.getDateOfBirth(),
                            true, fbp.isUseDSM(), dbtype);

                    if (p == null) continue;

                    if (patient == null) patient = p;

                    Map<Long, String> patientMap = dal.getPatientIds(fbp.getNhsNumber(), fbp.isUseDSM());
                    List<Long> patientIds = new ArrayList<>(patientMap.keySet());

                    LOG.info("Fetching observations for OpenEHR");
                    List<ObservationFull> observations = dal.getObservationFullList(
                            patientIds, fbp.getValueSetCodeMap());
                    groupObservations(observations, encounterContentMap, persistentContent);

                    LOG.info("Fetching conditions for OpenEHR");
                    List<ConditionFull> conditions = dal.getConditionFullList(patientIds, dbtype);
                    groupConditions(conditions, encounterContentMap, persistentContent);

                    LOG.info("Fetching allergies for OpenEHR");
                    List<AllergyFull> allergies = dal.getAllergyFullList(patientIds);
                    groupAllergies(allergies, encounterContentMap, persistentContent);

                    LOG.info("Fetching medications for OpenEHR");
                    List<MedicationStatementFull> medications = dal.getMedicationStatementFullList(patientIds);
                    groupMedications(medications, encounterContentMap, persistentContent);

                    LOG.info("Fetching procedures for OpenEHR");
                    List<ProcedureFull> procedures = dal.getProcedureFull(patientIds);
                    groupProcedures(procedures, encounterContentMap, persistentContent);

                    LOG.info("Fetching immunizations for OpenEHR");
                    List<ImmunizationFull> immunizations = dal.getImmunizationsFullList(patientIds);
                    groupImmunizations(immunizations, encounterContentMap, persistentContent);

                    LOG.info("Fetching referrals for OpenEHR");
                    List<ReferralRequestFull> referrals = dal.getReferralRequestFullList(patientIds);
                    groupReferrals(referrals, encounterContentMap, persistentContent);

                    LOG.info("Fetching family history for OpenEHR");
                    List<FamilyMemberHistoryFull> familyHistory = dal.getFamilyMemberHistoryFullList(patientIds);
                    groupFamilyHistory(familyHistory, encounterContentMap, persistentContent);

                    LOG.info("Fetching alerts for OpenEHR");
                    List<AlertFull> alerts = dal.getAlertFullList(patientIds);
                    groupAlerts(alerts, encounterContentMap, persistentContent);

                    LOG.info("Fetching encounters for OpenEHR");
                    List<EncounterFull> encounters = dal.getEncounterFullList(
                            patientIds, null, true, dbtype);
                    for (EncounterFull e : encounters) {
                        long encId = e.getEncounterid();
                        if (encId > 0) {
                            encounterMetaMap.put(encId, e);
                            encounterContentMap.computeIfAbsent(encId, k -> new ArrayList<>());
                        }
                    }
                }
            }
        }

        if (patient == null) {
            throw new org.endeavourhealth.getFHIRRecordAPI.api.models.ResourceNotFoundException(
                    "Patient with NHS number '" + fbp.getNhsNumber() + "' not found");
        }

        for (Map.Entry<Long, List<Object>> entry : encounterContentMap.entrySet()) {
            Long encId = entry.getKey();
            List<Object> content = entry.getValue();
            EncounterFull encounter = encounterMetaMap.get(encId);

            if (encounter != null) {
                RmComposition comp = CompositionBuilder.buildEncounterComposition(
                        encounter, patient, content);
                allCompositions.add(parseRmObject(comp));
            }
        }

        if (!persistentContent.isEmpty()) {
            RmComposition comp = CompositionBuilder.buildPersistentComposition(
                    patient, "Persistent Clinical Record", persistentContent);
            allCompositions.add(parseRmObject(comp));
        }

        JSONObject result = new JSONObject();
        result.put("compositions", allCompositions);
        result.put("total", allCompositions.size());
        return result;
    }

    private JSONObject prepareSingleOpenEhrComposition(FhirBundleParams fbp, Long encounterId) throws Exception {
        fbp.reorderConfigList();
        JSONArray compositions = new JSONArray();

        Map<Long, List<Object>> encounterContentMap = new LinkedHashMap<>();
        List<Object> persistentContent = new ArrayList<>();
        Map<Long, EncounterFull> encounterMetaMap = new HashMap<>();

        PatientFull patient = null;

        if (fbp.getDsmConfigDetails() != null && !fbp.getDsmConfigDetails().isEmpty()) {
            for (ConfigDetails cfgdtls : fbp.getDsmConfigDetails()) {
                String dbtype = cfgdtls.getDbtype();

                try (JDBCDAL dal = new JDBCDAL()) {
                    dal.setConnectionAndOrgs(cfgdtls.getValidOrgs(), cfgdtls.getConfigName());

                    PatientFull p = dal.getPatientFull(
                            fbp.getNhsNumber(), fbp.getDateOfBirth(),
                            true, fbp.isUseDSM(), dbtype);

                    if (p == null) continue;
                    if (patient == null) patient = p;

                    Map<Long, String> patientMap = dal.getPatientIds(fbp.getNhsNumber(), fbp.isUseDSM());
                    List<Long> patientIds = new ArrayList<>(patientMap.keySet());

                    List<ObservationFull> observations = dal.getObservationFullList(
                            patientIds, fbp.getValueSetCodeMap());
                    groupObservations(observations, encounterContentMap, persistentContent);

                    List<ConditionFull> conditions = dal.getConditionFullList(patientIds, dbtype);
                    groupConditions(conditions, encounterContentMap, persistentContent);

                    List<AllergyFull> allergies = dal.getAllergyFullList(patientIds);
                    groupAllergies(allergies, encounterContentMap, persistentContent);

                    List<MedicationStatementFull> medications = dal.getMedicationStatementFullList(patientIds);
                    groupMedications(medications, encounterContentMap, persistentContent);

                    List<ProcedureFull> procedures = dal.getProcedureFull(patientIds);
                    groupProcedures(procedures, encounterContentMap, persistentContent);

                    List<ImmunizationFull> immunizations = dal.getImmunizationsFullList(patientIds);
                    groupImmunizations(immunizations, encounterContentMap, persistentContent);

                    List<ReferralRequestFull> referrals = dal.getReferralRequestFullList(patientIds);
                    groupReferrals(referrals, encounterContentMap, persistentContent);

                    List<FamilyMemberHistoryFull> familyHistory = dal.getFamilyMemberHistoryFullList(patientIds);
                    groupFamilyHistory(familyHistory, encounterContentMap, persistentContent);

                    List<AlertFull> alerts = dal.getAlertFullList(patientIds);
                    groupAlerts(alerts, encounterContentMap, persistentContent);

                    List<EncounterFull> encounters = dal.getEncounterFullList(
                            patientIds, null, true, dbtype);
                    for (EncounterFull e : encounters) {
                        long encId = e.getEncounterid();
                        if (encId > 0) {
                            encounterMetaMap.put(encId, e);
                            encounterContentMap.computeIfAbsent(encId, k -> new ArrayList<>());
                        }
                    }
                }
            }
        }

        if (patient == null) {
            throw new org.endeavourhealth.getFHIRRecordAPI.api.models.ResourceNotFoundException(
                    "Patient with NHS number '" + fbp.getNhsNumber() + "' not found");
        }

        EncounterFull encounter = encounterMetaMap.get(encounterId);
        if (encounter != null) {
            List<Object> content = encounterContentMap.getOrDefault(encounterId, new ArrayList<>());
            RmComposition comp = CompositionBuilder.buildEncounterComposition(
                    encounter, patient, content);
            compositions.add(parseRmObject(comp));
        }

        JSONObject result = new JSONObject();
        result.put("composition", compositions);
        return result;
    }

    // --- Grouping helpers ---

    private void groupObservations(List<ObservationFull> obs,
                                   Map<Long, List<Object>> encounterMap,
                                   List<Object> persistent) {
        for (ObservationFull o : obs) {
            RmObservation rm = ObservationBuilder.build(o);
            long encId = o.getEncounterId();
            if (encId > 0) {
                encounterMap.computeIfAbsent(encId, k -> new ArrayList<>()).add(rm);
            } else {
                persistent.add(rm);
            }
        }
    }

    private void groupConditions(List<ConditionFull> conditions,
                                 Map<Long, List<Object>> encounterMap,
                                 List<Object> persistent) {
        for (ConditionFull c : conditions) {
            RmEvaluation rm = ConditionBuilder.build(c);
            long encId = c.getEncounterId();
            if (encId > 0) {
                encounterMap.computeIfAbsent(encId, k -> new ArrayList<>()).add(rm);
            } else {
                persistent.add(rm);
            }
        }
    }

    private void groupAllergies(List<AllergyFull> allergies,
                                Map<Long, List<Object>> encounterMap,
                                List<Object> persistent) {
        for (AllergyFull a : allergies) {
            RmEvaluation rm = AllergyBuilder.build(a);
            persistent.add(rm);
        }
    }

    private void groupMedications(List<MedicationStatementFull> meds,
                                  Map<Long, List<Object>> encounterMap,
                                  List<Object> persistent) {
        for (MedicationStatementFull m : meds) {
            RmAction rm = ActionBuilder.build(m);
            persistent.add(rm);
        }
    }

    private void groupProcedures(List<ProcedureFull> procedures,
                                 Map<Long, List<Object>> encounterMap,
                                 List<Object> persistent) {
        for (ProcedureFull p : procedures) {
            RmAction rm = ProcedureBuilder.build(p);
            persistent.add(rm);
        }
    }

    private void groupImmunizations(List<ImmunizationFull> imms,
                                    Map<Long, List<Object>> encounterMap,
                                    List<Object> persistent) {
        for (ImmunizationFull imm : imms) {
            RmAction rm = ImmunizationBuilder.build(imm);
            long encId = parseLong(imm.getEncounterID());
            if (encId > 0) {
                encounterMap.computeIfAbsent(encId, k -> new ArrayList<>()).add(rm);
            } else {
                persistent.add(rm);
            }
        }
    }

    private void groupReferrals(List<ReferralRequestFull> referrals,
                                Map<Long, List<Object>> encounterMap,
                                List<Object> persistent) {
        for (ReferralRequestFull r : referrals) {
            RmAction rm = ReferralBuilder.build(r);
            persistent.add(rm);
        }
    }

    private void groupFamilyHistory(List<FamilyMemberHistoryFull> history,
                                    Map<Long, List<Object>> encounterMap,
                                    List<Object> persistent) {
        for (FamilyMemberHistoryFull f : history) {
            RmObservation rm = FamilyHistoryBuilder.build(f);
            persistent.add(rm);
        }
    }

    private void groupAlerts(List<AlertFull> alerts,
                             Map<Long, List<Object>> encounterMap,
                             List<Object> persistent) {
        for (AlertFull a : alerts) {
            RmCluster rm = AlertBuilder.build(a);
            persistent.add(rm);
        }
    }

    // --- Utility ---

    private long parseLong(String val) {
        if (val == null || val.isEmpty()) return 0;
        try { return Long.parseLong(val); } catch (NumberFormatException e) { return 0; }
    }

    private JSONObject parseRmObject(Object rmObject) throws Exception {
        String json = GSON.toJson(rmObject);
        JSONParser parser = new JSONParser();
        return (JSONObject) parser.parse(json);
    }
}
