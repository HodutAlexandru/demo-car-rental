package com.example.carrental.architecture;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noFields;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;
import jakarta.persistence.Entity;
import org.springframework.beans.factory.annotation.Autowired;

@AnalyzeClasses(packages = "com.example.carrental", importOptions = ImportOption.DoNotIncludeTests.class)
class ArchitectureTest {

    @ArchTest
    static final ArchRule controllersMustNotDependOnRepositories =
            noClasses().that().resideInAnyPackage("..rental..")
                    .and().haveSimpleNameEndingWith("Controller")
                    .should().dependOnClassesThat()
                    .haveSimpleNameEndingWith("Repository");

    @ArchTest
    static final ArchRule controllersMustNotDependOnPersistenceTypes =
            noClasses().that().resideInAnyPackage("..rental..")
                    .and().haveSimpleNameEndingWith("Controller")
                    .should().dependOnClassesThat()
                    .resideInAPackage("jakarta.persistence..");

    @ArchTest
    static final ArchRule servicesMustNotDependOnControllers =
            noClasses().that().resideInAnyPackage("..rental..")
                    .and().haveSimpleNameEndingWith("Service")
                    .should().dependOnClassesThat()
                    .haveSimpleNameEndingWith("Controller");

    @ArchTest
    static final ArchRule entitiesMustResideInRentalPackage =
            classes().that().areAnnotatedWith(Entity.class)
                    .should().resideInAPackage("..rental..");

    @ArchTest
    static final ArchRule noFieldInjection =
            noFields().should().beAnnotatedWith(Autowired.class);
}
