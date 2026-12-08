package org.endeavourhealth.getFHIRRecordAPI.api.resources;

import ca.uhn.fhir.context.FhirContext;
import ca.uhn.fhir.context.support.DefaultProfileValidationSupport;
import ca.uhn.fhir.validation.FhirValidator;
import ca.uhn.fhir.validation.ResultSeverityEnum;
import ca.uhn.fhir.validation.SingleValidationMessage;
import org.endeavourhealth.getFHIRRecordAPI.api.process.r4.R4Output;
import org.hl7.fhir.common.hapi.validation.support.CommonCodeSystemsTerminologyService;
import org.hl7.fhir.common.hapi.validation.support.InMemoryTerminologyServerValidationSupport;
import org.hl7.fhir.common.hapi.validation.support.NpmPackageValidationSupport;
import org.hl7.fhir.common.hapi.validation.support.SnapshotGeneratingValidationSupport;
import org.hl7.fhir.common.hapi.validation.support.ValidationSupportChain;
import org.hl7.fhir.common.hapi.validation.validator.FhirInstanceValidator;
import org.hl7.fhir.r4.model.Resource;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.TestFactory;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The R4 output must validate against UK Core STU2 2.0.2 with no errors (docs/getrecord-fhir-r4.md step 3). It is
 * checked on {@link GoldenR4Test#sampleBundle()}, one of each resource type wired the way FhirApi wires them: the single
 * builder outputs lack the subject / patient references that FhirApi adds, which UK Core requires. The package ({@code fhir.r4.ukcore.stu2} 2.0.2 from
 * packages.simplifier.net) is in {@code src/test/resources/ukcore/}: no network in tests.
 *
 * <p>Structure, cardinality, profiles, extensions and invariants are checked. Terminology is not (no SNOMED server in
 * tests), so code-system and value-set membership errors aren't caught here.</p>
 */
class UkCoreValidationTest {

    private static FhirValidator validator;

    @BeforeAll
    static void setUp() throws Exception {
        GoldenStu3Test.fixZoneAndLocale();
        FhirContext ctx = R4Output.FHIR_R4;
        NpmPackageValidationSupport ukCore = new NpmPackageValidationSupport(ctx);
        ukCore.loadPackageFromClasspath("classpath:ukcore/fhir.r4.ukcore.stu2-2.0.2.tgz");
        ValidationSupportChain chain = new ValidationSupportChain(
                ukCore,
                new DefaultProfileValidationSupport(ctx),
                new CommonCodeSystemsTerminologyService(ctx),
                new InMemoryTerminologyServerValidationSupport(ctx),
                new SnapshotGeneratingValidationSupport(ctx));
        FhirInstanceValidator module = new FhirInstanceValidator(chain);
        module.setNoTerminologyChecks(true);
        validator = ctx.newValidator().registerValidatorModule(module);
    }

    @AfterAll
    static void tearDown() {
        GoldenStu3Test.restoreZoneAndLocale();
    }

    static List<SingleValidationMessage> errors(Resource r) {
        return validator.validateWithResult(r).getMessages().stream()
                .filter(m -> m.getSeverity() == ResultSeverityEnum.ERROR || m.getSeverity() == ResultSeverityEnum.FATAL)
                .collect(Collectors.toList());
    }

    @TestFactory
    List<DynamicTest> everyR4OutputValidatesAgainstUkCore() throws Exception {
        List<DynamicTest> tests = new ArrayList<>();
        for (Map.Entry<String, List<Resource>> e : GoldenR4Test.r4Cases().entrySet()) {
            if (!e.getKey().startsWith("Bundle-")) {
                continue;
            }
            tests.add(DynamicTest.dynamicTest(e.getKey(), () -> {
                List<String> problems = new ArrayList<>();
                for (Resource r : e.getValue()) {
                    for (SingleValidationMessage m : errors(r)) {
                        problems.add(r.fhirType() + " " + m.getLocationString() + ": " + m.getMessage());
                    }
                }
                assertTrue(problems.isEmpty(), e.getKey() + " is not valid UK Core:\n  " + String.join("\n  ", problems));
            }));
        }
        return tests;
    }

    /**
     * Opt-in: validates R4 bundles saved from a running API (e.g. a vhp-demo box), one test per file:
     * {@code mvn -pl API test -Dtest=UkCoreValidationTest -Dukcore.validate=<file>[,<file>...]}. Without the property it
     * makes no tests. Warnings are printed; errors fail the test.
     */
    @TestFactory
    List<DynamicTest> savedR4BundlesValidateAgainstUkCore() {
        List<DynamicTest> tests = new ArrayList<>();
        String files = System.getProperty("ukcore.validate", "");
        for (String file : files.split(",")) {
            if (file.isBlank()) {
                continue;
            }
            tests.add(DynamicTest.dynamicTest(file, () -> {
                String json = java.nio.file.Files.readString(java.nio.file.Path.of(file.trim()));
                Resource bundle = (Resource) R4Output.FHIR_R4.newJsonParser().parseResource(json);
                List<String> problems = new ArrayList<>();
                for (SingleValidationMessage m : validator.validateWithResult(bundle).getMessages()) {
                    String line = m.getSeverity() + " " + m.getLocationString() + ": " + m.getMessage();
                    if (m.getSeverity() == ResultSeverityEnum.ERROR || m.getSeverity() == ResultSeverityEnum.FATAL) {
                        problems.add(line);
                    } else {
                        System.out.println("[ukcore] " + line);
                    }
                }
                assertTrue(problems.isEmpty(), file + " is not valid UK Core:\n  " + String.join("\n  ", problems));
            }));
        }
        return tests;
    }
}
