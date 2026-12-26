package com.pharmasync.system;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import org.junit.jupiter.api.Test;

/** C6: the module and layer boundaries of the project, enforced as tests. */
class ArchitectureTest {

    private static final JavaClasses CLASSES = new ClassFileImporter()
            .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
            .importPackages("com.pharmasync");

    @Test
    void sharedDomainKnowsNeitherApplicationNorSpring() {
        noClasses().that().resideInAPackage("com.pharmasync.common..")
                .should().dependOnClassesThat().resideInAnyPackage(
                        "com.pharmasync.branch..", "com.pharmasync.head..", "org.springframework..")
                .check(CLASSES);
    }

    @Test
    void branchDoesNotDependOnHeadOffice() {
        noClasses().that().resideInAPackage("com.pharmasync.branch..")
                .should().dependOnClassesThat().resideInAPackage("com.pharmasync.head..")
                .check(CLASSES);
    }

    @Test
    void headOfficeDoesNotDependOnBranch() {
        noClasses().that().resideInAPackage("com.pharmasync.head..")
                .should().dependOnClassesThat().resideInAPackage("com.pharmasync.branch..")
                .check(CLASSES);
    }

    @Test
    void coreLogicDoesNotDependOnOuterLayers() {
        noClasses().that().resideInAnyPackage("com.pharmasync.branch.core..", "com.pharmasync.head.core..")
                .should().dependOnClassesThat().resideInAnyPackage(
                        "org.springframework..", "..web..", "..service..", "..store..",
                        "com.pharmasync.branch.sync..")
                .check(CLASSES);
    }
}
