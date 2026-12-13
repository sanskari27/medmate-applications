package in.medmate.pharmacy;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;
import org.springframework.web.bind.annotation.RestController;

@AnalyzeClasses(
    packages = "in.medmate.pharmacy",
    importOptions = ImportOption.DoNotIncludeTests.class)
class ArchitectureTest {

  @ArchTest
  static final ArchRule feature_stays_out_of_io =
      noClasses()
          .that()
          .resideInAPackage("..feature..")
          .should()
          .dependOnClassesThat()
          .resideInAnyPackage(
              "in.medmate.pharmacy.persistence..",
              "in.medmate.pharmacy.infrastructure..",
              "in.medmate.pharmacy.domain..");

  @ArchTest
  static final ArchRule application_stays_out_of_http =
      noClasses()
          .that()
          .resideInAPackage("..application..")
          .should()
          .dependOnClassesThat()
          .resideInAnyPackage(
              "in.medmate.pharmacy.feature..", "in.medmate.pharmacy.infrastructure..");

  @ArchTest
  static final ArchRule domain_is_plain =
      noClasses()
          .that()
          .resideInAPackage("..domain..")
          .should()
          .dependOnClassesThat()
          .resideInAnyPackage(
              "in.medmate.pharmacy.feature..",
              "in.medmate.pharmacy.application..",
              "in.medmate.pharmacy.persistence..",
              "in.medmate.pharmacy.infrastructure..")
          .allowEmptyShould(true);

  @ArchTest
  static final ArchRule persistence_does_not_call_http =
      noClasses()
          .that()
          .resideInAPackage("..persistence..")
          .should()
          .dependOnClassesThat()
          .resideInAnyPackage("in.medmate.pharmacy.feature..", "in.medmate.pharmacy.application..")
          .allowEmptyShould(true);

  @ArchTest
  static final ArchRule controllers_do_not_touch_repositories =
      noClasses()
          .that()
          .resideInAPackage("..feature..")
          .should()
          .dependOnClassesThat()
          .haveSimpleNameEndingWith("Repository");

  @ArchTest
  static final ArchRule services_are_not_controllers =
      noClasses()
          .that()
          .resideInAPackage("..application..")
          .should()
          .beAnnotatedWith(RestController.class);
}
