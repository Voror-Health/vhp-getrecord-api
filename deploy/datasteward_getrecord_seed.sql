-- 2026-12-07 (OPTIONAL - review before running, against the DataSteward `datasteward` database):
-- the User Manager application and access profile the GetRecord API checks.
--
-- Every GetRecord API call needs the caller's OWN application policy (DataSteward Users page) to grant some access
-- profile of the UM application 'fhir-record-api' (the original ExternalAPIAccessFilter's
-- UserCache.getExternalUserApplicationAccess rule, now DataSteward's /machine-api/userAccess/recordAccess
-- "applicationAccess"). Unlike the Record Viewer, the project's application policy does not matter here. Which
-- databases and patients the caller can then read comes from their project assignments (project config name and,
-- for an active project, its publishers).
--
-- A legacy User Manager database copied into DataSteward already has the 'fhir-record-api' application and needs
-- nothing from this file. Otherwise this adds only the application and one profile (fixed ids, INSERT IGNORE: safe to
-- re-run). Which policies get it is a data-governance decision (it is access to patient records), so that part is left
-- as an example to edit and run by hand.
--
-- The same can be done without SQL in DataSteward: Applications page -> add the application 'fhir-record-api' and a
-- profile, then the Application policies tab to tick it in the chosen policies. Use one or the other: the page refuses
-- a second application of the same name, but this file uses fixed ids and INSERT IGNORE, so running it after creating
-- them on the page would add a second, same-named application.

INSERT IGNORE INTO application (id, name, description, application_tree, is_deleted) VALUES
    ('17cddbd5-b519-485c-8682-f28ee02e6b15', 'fhir-record-api', 'GetRecord API (FHIR / openEHR / Palantir)', '{}', 0);

INSERT IGNORE INTO application_access_profile (id, name, description, application_id, is_deleted, super_user) VALUES
    ('77261fcf-ef61-4c58-8165-3cce7732d056', 'fhir-record-api', 'May retrieve patient records through the GetRecord API',
     '17cddbd5-b519-485c-8682-f28ee02e6b15', 0, 0);

-- Example: give the profile to a policy (repeat per policy), then make that policy the caller's own policy.
--
-- INSERT IGNORE INTO application_policy_attribute (id, application_policy_id, application_access_profile_id, is_deleted)
-- VALUES ('43bc3c71-cd62-4549-a34c-c18c6dba4184', '<application_policy.id>', '77261fcf-ef61-4c58-8165-3cce7732d056', 0);
