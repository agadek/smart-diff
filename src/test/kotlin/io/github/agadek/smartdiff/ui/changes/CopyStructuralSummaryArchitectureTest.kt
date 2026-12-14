package io.github.agadek.smartdiff.ui.changes

import com.tngtech.archunit.core.domain.JavaClass.Predicates.simpleNameContaining
import com.tngtech.archunit.core.importer.ClassFileImporter
import com.tngtech.archunit.core.importer.ImportOption
import com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses
import org.junit.Test

/** Copy Structural Summary uses only the IDE clipboard and status bar (changes-tree/10 R17, R18). */
class CopyStructuralSummaryArchitectureTest {

    // changes-tree/10-copy-summary R17, R18; changes-tree/11 R27
    @Test
    fun `R17 R18 copying uses no network process notification or file writer`() {
        val classes = ClassFileImporter().withImportOption(ImportOption.DoNotIncludeTests())
            .importPackages("io.github.agadek.smartdiff.ui.changes")
        val copyClasses = simpleNameContaining("SummaryMarkdown")
            .or(simpleNameContaining("CopyStructuralSummary"))
            .or(simpleNameContaining("CopyOutlineSummary"))
            .or(simpleNameContaining("StructuralSummaryCopy"))
            .or(simpleNameContaining("CopySummaryMenus"))
            // changes-tree/11 R27: Copy and Insert Refactorings follow the same rule.
            .or(simpleNameContaining("Refactorings"))
        noClasses().that(copyClasses)
            .should().dependOnClassesThat().resideInAnyPackage("java.net..", "com.intellij.notification..", "git4idea..")
            .orShould().dependOnClassesThat().haveFullyQualifiedName("java.lang.ProcessBuilder")
            .orShould().dependOnClassesThat().haveFullyQualifiedName("java.lang.Runtime")
            .orShould().dependOnClassesThat().haveFullyQualifiedName("java.io.FileWriter")
            .orShould().dependOnClassesThat().haveFullyQualifiedName("java.io.FileOutputStream")
            .check(classes)
    }
}
