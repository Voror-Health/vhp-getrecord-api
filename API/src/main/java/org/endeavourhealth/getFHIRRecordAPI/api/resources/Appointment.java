package org.endeavourhealth.getFHIRRecordAPI.api.resources;

import org.endeavourhealth.getFHIRRecordAPI.common.constants.ResourceConstants;
import org.endeavourhealth.getFHIRRecordAPI.common.models.AppointmentFull;
import org.hl7.fhir.dstu3.model.CodeType;
import org.hl7.fhir.dstu3.model.CodeableConcept;
import org.hl7.fhir.dstu3.model.Coding;

import java.text.SimpleDateFormat;
import java.util.*;
import java.util.concurrent.TimeUnit;

public class Appointment {

	/**
	 *
	 * @param appointmentResult
	 * @return
	 * @throws Exception
	 */
	public static org.hl7.fhir.dstu3.model.Appointment getAppointmentResource(AppointmentFull appointmentResult) throws Exception {
		org.hl7.fhir.dstu3.model.Appointment appointment = new org.hl7.fhir.dstu3.model.Appointment();
		appointment.setId(String.valueOf(UUID.randomUUID()));
		appointment.getMeta().addProfile("https://fhir.hl7.org.uk/STU3/StructureDefinition/CareConnect-Appointment-1");
		appointment.addIdentifier()
				.setValue(String.valueOf(appointmentResult.getId()))
				.setSystem(ResourceConstants.SYSTEM_ID);

		Date startDt = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss").parse(replaceNull(appointmentResult.getStartDate()));
		appointment.setStart(startDt);
		//appointment.setEnd(new Date(startDt.getTime()+ TimeUnit.MINUTES.toMinutes(appointmentResult.getActualDuration())));
		appointment.setEnd(addMinutesToDate(appointmentResult.getActualDuration(),startDt));
		setStatus(appointment, appointmentResult.getStatus());

		if(null!=appointmentResult.getType()) {
			Coding coding = new Coding();
			coding.setSystem("http://hl7.org/fhir/STU3/v2/0276/index.html");
			coding.setDisplay(replaceNull(appointmentResult.getType()));
			appointment.getAppointmentType().addCoding(coding).setText(appointmentResult.getType());
		}

		if(null !=appointmentResult.getSpecialityMap().get("code"))
		{
			//  Encounter -> type -> coding -> code (code value)
//                            Display ( description)
			// -> text (description)
			CodeableConcept code = new CodeableConcept();
			code.addCoding()
					.setCode(appointmentResult.getSpecialityMap().get("code"))
					.setDisplay(appointmentResult.getSpecialityMap().get("value"));
			//.setSystem("http://hl7.org/fhir/ValueSet/encounter-participant-type");
			code.setText(appointmentResult.getSpecialityMap().get("value"));

			List codes=  new ArrayList<CodeableConcept>();
			codes.add(code);
			appointment.setSpecialty(codes);


		}
		return appointment;
	}
	/**
	 * The status from the record's appointment status term (a concept description such as "Booked", "Finished" or
	 * "Did Not Attend"). The original passed the lower-cased term to the FHIR enum, so any term that isn't a FHIR code
	 * threw and failed the whole bundle (VHP, 2026-12-08, docs/getrecord-fhir-r4.md step 4). Known terms are mapped;
	 * an unknown term is logged and the status (1..1) is sent as data-absent-reason "unknown" rather than guessed.
	 */
	static void setStatus(org.hl7.fhir.dstu3.model.Appointment appointment, String term) {
		if (term == null) {
			return; // as before: no term, no status
		}
		org.hl7.fhir.dstu3.model.Appointment.AppointmentStatus status = status(term);
		if (status != null) {
			appointment.setStatus(status);
			return;
		}
		if (UNKNOWN_STATUSES_LOGGED.add(term)) {
			LOG.warn("Appointment status term '{}' has no FHIR status: sent as data-absent-reason unknown", term);
		}
		appointment.getStatusElement().addExtension(DATA_ABSENT_REASON, new CodeType("unknown"));
	}

	/** the FHIR status for a status term, or null when there is none */
	public static org.hl7.fhir.dstu3.model.Appointment.AppointmentStatus status(String term) {
		String key = term.toLowerCase(Locale.ROOT).replaceAll("[^a-z]", "");
		if (key.isEmpty()) {
			return null;
		}
		for (org.hl7.fhir.dstu3.model.Appointment.AppointmentStatus s : org.hl7.fhir.dstu3.model.Appointment.AppointmentStatus.values()) {
			if (s != org.hl7.fhir.dstu3.model.Appointment.AppointmentStatus.NULL && s.toCode().replace("-", "").equals(key)) {
				return s;
			}
		}
		if (key.startsWith("cancelled") || key.startsWith("canceled")) {
			return org.hl7.fhir.dstu3.model.Appointment.AppointmentStatus.CANCELLED; // "Cancelled by Patient", ...
		}
		return STATUS_TERMS.get(key);
	}

	private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger(Appointment.class);
	static final String DATA_ABSENT_REASON = "http://hl7.org/fhir/StructureDefinition/data-absent-reason";
	private static final Set<String> UNKNOWN_STATUSES_LOGGED = java.util.concurrent.ConcurrentHashMap.newKeySet();
	/** status terms (letters only, lower case) that aren't FHIR codes but have a clear FHIR status */
	private static final Map<String, org.hl7.fhir.dstu3.model.Appointment.AppointmentStatus> STATUS_TERMS = Map.of(
			"finished", org.hl7.fhir.dstu3.model.Appointment.AppointmentStatus.FULFILLED,
			"completed", org.hl7.fhir.dstu3.model.Appointment.AppointmentStatus.FULFILLED,
			"seen", org.hl7.fhir.dstu3.model.Appointment.AppointmentStatus.FULFILLED,
			"attended", org.hl7.fhir.dstu3.model.Appointment.AppointmentStatus.FULFILLED,
			"didnotattend", org.hl7.fhir.dstu3.model.Appointment.AppointmentStatus.NOSHOW,
			"dna", org.hl7.fhir.dstu3.model.Appointment.AppointmentStatus.NOSHOW,
			"scheduled", org.hl7.fhir.dstu3.model.Appointment.AppointmentStatus.BOOKED,
			"waiting", org.hl7.fhir.dstu3.model.Appointment.AppointmentStatus.ARRIVED,
			"inprogress", org.hl7.fhir.dstu3.model.Appointment.AppointmentStatus.ARRIVED);

	static final long ONE_MINUTE_IN_MILLIS = 60000;
	public static Date addMinutesToDate(int minutes, Date beforeTime) {

		long curTimeInMs = beforeTime.getTime();
		Date afterAddingMins = new Date(curTimeInMs
				+ (minutes * ONE_MINUTE_IN_MILLIS));
		return afterAddingMins;
	}

	/**
	 *
	 * @param input
	 * @return
	 */
	public static String replaceNull(String input) {
		return input == null ? "" : input;
	}


}
