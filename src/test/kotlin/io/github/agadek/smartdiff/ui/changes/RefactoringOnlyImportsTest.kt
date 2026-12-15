package io.github.agadek.smartdiff.ui.changes

import com.intellij.openapi.application.ReadAction
import com.intellij.openapi.project.ProjectManager
import com.intellij.openapi.util.ThrowableComputable
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import io.github.agadek.smartdiff.engine.api.Cancellation
import io.github.agadek.smartdiff.engine.api.ComparisonRequest
import io.github.agadek.smartdiff.engine.api.ComparisonResult
import io.github.agadek.smartdiff.engine.api.Status
import io.github.agadek.smartdiff.engine.declarations.psi.DeclarationEngine

/** Import changes of real files in the refactoring-only verdict (changes-tree/12 R10, outline/25 R17, R28). */
class RefactoringOnlyImportsTest : BasePlatformTestCase() {

    private fun verdict(old: String, new: String, language: String, file: String): RefactoringVerdict? {
        val result = ReadAction.compute(ThrowableComputable<ComparisonResult, RuntimeException> {
            DeclarationEngine(ProjectManager.getInstance().defaultProject)
                .compare(ComparisonRequest(old, new, language, file), Cancellation.NONE)
        })
        assertEquals(Status.ANALYZED, result.status)
        return RefactoringOnly.verdict(result, old, new)
    }

    fun `test changes-tree 12 R10 changed imports in a covered language count and add imports`() {
        val verdict = verdict("import a.B;\nimport a.C;\n\nclass A {}\n", "import a.B;\nimport a.D;\n\nclass A {}\n", "JAVA", "A.java")
        assertNotNull(verdict)
        assertEquals(setOf(RefactoringLabel.IMPORTS), verdict!!.labels)
    }

    fun `test changes-tree 12 R10 an import change with a package line change does not count`() {
        assertNull(verdict("package p;\n\nimport a.B;\n\nclass A {}\n", "package q;\n\nimport a.C;\n\nclass A {}\n", "JAVA", "A.java"))
    }

    fun `test changes-tree 12 R10 an import change in a language outline 25 does not cover does not count`() {
        assertNull(verdict("import a.B\n\nclass A {}\n", "import a.C\n\nclass A {}\n", "Groovy", "A.groovy"))
    }
}
