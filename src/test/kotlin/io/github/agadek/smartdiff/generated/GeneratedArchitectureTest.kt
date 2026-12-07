package io.github.agadek.smartdiff.generated

import com.tngtech.archunit.core.domain.JavaClass.Predicates.resideInAPackage
import com.tngtech.archunit.core.importer.ClassFileImporter
import com.tngtech.archunit.core.importer.ImportOption
import com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses
import org.junit.Test

/** Deciding whether a file is generated starts no process (changes-tree/08 R20). */
class GeneratedArchitectureTest {

    // changes-tree/08-generated-files R20
    @Test
    fun `R20 the generated package starts no process`() {
        val classes = ClassFileImporter()
            .withImportOption(ImportOption.DoNotIncludeTests())
            .importPackages("io.github.agadek.smartdiff.generated")
        noClasses().that(resideInAPackage("io.github.agadek.smartdiff.generated.."))
            .should().dependOnClassesThat().haveFullyQualifiedName("java.lang.ProcessBuilder")
            .orShould().dependOnClassesThat().haveFullyQualifiedName("java.lang.Runtime")
            .orShould().dependOnClassesThat().haveFullyQualifiedName("com.intellij.execution.configurations.GeneralCommandLine")
            .orShould().dependOnClassesThat().resideInAPackage("git4idea..")
            .check(classes)
    }
}
