package io.github.agadek.smartdiff.engine.declarations.psi.rust

import com.intellij.openapi.application.ReadAction
import com.intellij.openapi.project.ProjectManager
import com.intellij.openapi.util.ThrowableComputable
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import io.github.agadek.smartdiff.engine.api.Cancellation
import io.github.agadek.smartdiff.engine.api.ComparisonRequest
import io.github.agadek.smartdiff.engine.api.ComparisonResult
import io.github.agadek.smartdiff.engine.api.Status
import io.github.agadek.smartdiff.engine.declarations.psi.DeclarationEngine

/** Import-only file region changes of Rust (outline/25 R17 to R20, R25): the import blocks the engine reports. */
class RustImportOnlyEngineTest : BasePlatformTestCase() {

    private fun compare(old: String, new: String, language: String, file: String): ComparisonResult {
        val result = ReadAction.compute(ThrowableComputable<ComparisonResult, RuntimeException> {
            DeclarationEngine(ProjectManager.getInstance().defaultProject)
                .compare(ComparisonRequest(old, new, language, file), Cancellation.NONE)
        })
        assertEquals(Status.ANALYZED, result.status)
        return result
    }

    /** The text of the old blocks, then of the new blocks, that the engine reports for the file region change. */
    private fun blocks(old: String, new: String, language: String = "Rust", file: String = "a.rs"): Pair<List<String>, List<String>> {
        val pairs = compare(old, new, language, file).fileRegion?.importOnlyBlocks.orEmpty()
        return pairs.mapNotNull { it.old }.map { old.substring(it.start, it.end).trim() } to
            pairs.mapNotNull { it.new }.map { new.substring(it.start, it.end).trim() }
    }

    private fun assertNoBlocks(old: String, new: String, language: String = "Rust", file: String = "a.rs") {
        val (oldBlocks, newBlocks) = blocks(old, new, language, file)
        assertTrue("no import fold, got $oldBlocks and $newBlocks", oldBlocks.isEmpty() && newBlocks.isEmpty())
    }

    // outline/25 R17, R19
    fun `test outline 25 R17 R19 Rust use items are import-only`() {
        val old = "use std::fmt;\nuse std::io::{self, Read};\n\nfn f() -> i32 { 1 }\n"
        val new = "use std::fmt;\nuse std::io::{self, Write};\nuse std::sync::Arc;\n\nfn f() -> i32 { 1 }\n"
        val (oldBlocks, newBlocks) = blocks(old, new)
        assertEquals(listOf("use std::fmt;\nuse std::io::{self, Read};"), oldBlocks)
        assertEquals(listOf("use std::fmt;\nuse std::io::{self, Write};\nuse std::sync::Arc;"), newBlocks)
    }

    // outline/25 R19
    fun `test outline 25 R19 reordered Rust use items are import-only`() {
        val (oldBlocks, newBlocks) = blocks("use a::B;\nuse a::C;\n\nfn f() {}\n", "use a::C;\nuse a::B;\n\nfn f() {}\n")
        assertEquals(1, oldBlocks.size)
        assertEquals(1, newBlocks.size)
    }

    // outline/25 R20
    fun `test outline 25 R20 a changed top-level macro call next to a use change is not import-only in Rust`() {
        assertNoBlocks(
            "use a::B;\n\nthing!(1);\n\nfn f() {}\n",
            "use a::C;\n\nthing!(2);\n\nfn f() {}\n",
        )
    }

    // outline/25 R20
    fun `test outline 25 R20 a changed module attribute next to a use change is not import-only in Rust`() {
        assertNoBlocks(
            "#![allow(unused)]\nuse a::B;\n\nfn f() {}\n",
            "#![deny(unused)]\nuse a::C;\n\nfn f() {}\n",
        )
    }

    // outline/25 R20
    fun `test outline 25 R20 a changed pub use next to a use change is not import-only in Rust`() {
        assertNoBlocks(
            "use a::B;\n\npub use a::X;\n\nfn f() {}\n",
            "use a::C;\n\npub use a::Y;\n\nfn f() {}\n",
        )
        assertNoBlocks(
            "use a::B;\npub(crate) use a::X;\n\nfn f() {}\n",
            "use a::C;\npub(crate) use a::Y;\n\nfn f() {}\n",
        )
    }

    // outline/25 R18
    fun `test outline 25 R18 a use inside a function is not a top-level import in Rust`() {
        assertNoBlocks(
            "fn f() {\n    use a::B;\n}\n",
            "fn f() {\n    use a::C;\n}\n",
        )
    }
}
