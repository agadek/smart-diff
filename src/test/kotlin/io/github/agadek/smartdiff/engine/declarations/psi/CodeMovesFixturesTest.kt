package io.github.agadek.smartdiff.engine.declarations.psi

import com.intellij.testFramework.fixtures.BasePlatformTestCase
import io.github.agadek.smartdiff.engine.api.ComparisonEngine
import io.github.agadek.smartdiff.engine.api.LanguageIds
import io.github.agadek.smartdiff.engine.treesitter.TreeSitterEngine
import io.github.agadek.smartdiff.engine.treesitter.TreeSitterHelpers
import java.io.File
import java.nio.file.Path

/**
 * Golden fixtures of code moves (relationships/08-moves-inside-declarations, Tests):
 * `src/test/testData/declarations/code-moves/<language>/<case>/{old,new}.<ext>` and `expected-outline.txt`, checked by
 * [CodeMovesFixtures]. Run the build with `-Psmartdiff.updateGolden=true` to write the expected files; review every
 * change.
 */
class CodeMovesFixturesTest : BasePlatformTestCase() {

    // relationships/08-moves-inside-declarations R2 to R16, R20, R22, R27
    fun `test Java code moves`() = checkFixtures("java", "JAVA", "java")

    // relationships/08-moves-inside-declarations R2 to R16, R20, R22
    fun `test Kotlin code moves`() = checkFixtures("kotlin", "kotlin", "kt")

    // relationships/08-moves-inside-declarations R2 to R16, R20, R22
    fun `test Scala 2 code moves`() = checkFixtures("scala2", "Scala", "scala")

    // relationships/08-moves-inside-declarations R2 to R16, R20, R22, R27
    fun `test Scala 3 code moves`() = checkFixtures("scala3", "Scala", "scala")

    // relationships/08-moves-inside-declarations R2 to R16, R20, R22, R27
    fun `test Python code moves`() = checkFixtures("python", "Python", "py")

    // relationships/08-moves-inside-declarations R2 to R16, R20, R22, R29
    fun `test Swift code moves`() = checkFixtures("swift", LanguageIds.TREE_SITTER_SWIFT, "swift", treeSitter())

    // relationships/08-moves-inside-declarations R2 to R16, R20, R22, R29
    fun `test C# code moves`() = checkFixtures("c-sharp", LanguageIds.TREE_SITTER_C_SHARP, "cs", treeSitter())

    // relationships/08-moves-inside-declarations R2 to R16, R20, R22, R29, R30
    fun `test C code moves`() = checkFixtures("c", LanguageIds.TREE_SITTER_C, "c", treeSitter())

    // relationships/08-moves-inside-declarations R2 to R16, R20, R22, R29
    fun `test C++ code moves`() = checkFixtures("cpp", LanguageIds.TREE_SITTER_CPP, "cpp", treeSitter())

    private fun treeSitter(): ComparisonEngine =
        TreeSitterEngine(TreeSitterHelpers { Path.of(System.getProperty(TreeSitterHelpers.HELPER_PROPERTY)) }, enabled = { true })

    private fun checkFixtures(directory: String, languageId: String, extension: String, engine: ComparisonEngine = DeclarationEngine(project)) {
        val failures = CodeMovesFixtures.check(File(TEST_DATA, directory), engine, languageId, extension)
        if (failures.isNotEmpty()) fail("${failures.size} $directory fixtures failed:\n\n" + failures.joinToString("\n"))
    }

    private companion object {
        val TEST_DATA = File("src/test/testData/declarations/code-moves")
    }
}
