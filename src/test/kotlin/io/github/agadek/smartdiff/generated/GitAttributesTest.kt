package io.github.agadek.smartdiff.generated

import io.github.agadek.smartdiff.generated.GitAttributes.State
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The `.gitattributes` rules of changes-tree/08 R1 to R6 and R9, on text only. */
class GitAttributesTest {

    private fun root(text: String) = GitAttributes.File("", GitAttributes.parse(text))

    private fun set(path: String, vararg files: GitAttributes.File): String? =
        GitAttributes.setAttribute(GitAttributes.states(path, files.toList()))

    private fun matches(pattern: String, path: String, directory: String = ""): Boolean =
        set(path, GitAttributes.File(directory, GitAttributes.parse("$pattern linguist-generated"))) != null

    // changes-tree/08 R1, R4
    @Test
    fun `R1 R4 each attribute is set bare and as true`() {
        assertEquals("linguist-generated", set("gen/a.go", root("gen/** linguist-generated")))
        assertEquals("linguist-generated", set("api/user.pb.go", root("*.pb.go linguist-generated=true")))
        assertEquals("linguist-vendored", set("vendor/x/y.js", root("vendor/** linguist-vendored")))
        assertEquals("gitlab-generated", set("src/api.ts", root("api.ts gitlab-generated")))
    }

    // changes-tree/08 R4
    @Test
    fun `R4 unset false unspecified and another value`() {
        val text = "gen/** linguist-generated\ngen/keep.go -linguist-generated\ngen/off.go linguist-generated=false\ngen/reset.go !linguist-generated\n"
        assertNull(set("gen/keep.go", root(text)))
        assertNull(set("gen/off.go", root(text)))
        assertNull(set("gen/reset.go", root(text)))
        assertEquals("linguist-generated", set("gen/other.go", root(text)))
        assertNull(set("gen/a.go", root("gen/** linguist-generated=yes")))
        val reset = GitAttributes.states("gen/reset.go", listOf(root(text)))
        assertEquals(State.UNSPECIFIED, reset["linguist-generated"])
    }

    // changes-tree/08 R3
    @Test
    fun `R3 a later line a deeper file and info attributes win`() {
        assertNull(set("a.go", root("*.go linguist-generated\na.go -linguist-generated")))
        assertEquals("linguist-generated", set("a.go", root("a.go -linguist-generated\n*.go linguist-generated")))
        val shallow = root("*.go linguist-generated")
        val deep = GitAttributes.File("src", GitAttributes.parse("*.go -linguist-generated"))
        assertNull(set("src/a.go", shallow, deep))
        assertEquals("linguist-generated", set("lib/a.go", shallow, deep))
        val info = GitAttributes.File("", GitAttributes.parse("src/a.go linguist-generated"))
        assertEquals("linguist-generated", set("src/a.go", shallow, deep, info))
    }

    // changes-tree/08 R9
    @Test
    fun `R9 an unset attribute with none set is an explicit not generated`() {
        val states = GitAttributes.states("package-lock.json", listOf(root("package-lock.json -linguist-generated")))
        assertTrue(GitAttributes.isExplicitlyNotGenerated(states))
        assertFalse(GitAttributes.isExplicitlyNotGenerated(GitAttributes.states("a.go", listOf(root("b.go -linguist-generated")))))
        val mixed = GitAttributes.states("a.go", listOf(root("a.go -linguist-generated linguist-vendored")))
        assertFalse(GitAttributes.isExplicitlyNotGenerated(mixed))
    }

    // changes-tree/08 R5: every row of the details' pattern table
    @Test
    fun `R5 patterns follow the gitattributes rules`() {
        assertTrue(matches("*.pb.go", "api/v1/user.pb.go"))
        assertTrue(matches("/gen/*.go", "gen/a.go"))
        assertFalse(matches("/gen/*.go", "src/gen/a.go"))
        assertFalse(matches("gen/*.go", "gen/sub/a.go"))
        assertTrue(matches("gen/**", "gen/sub/a.go"))
        assertTrue(matches("**/gen/*.go", "src/gen/a.go"))
        assertTrue(matches("a/**/b.go", "a/b.go"))
        assertTrue(matches("a/**/b.go", "a/x/y/b.go"))
        assertTrue(matches("file?.ts", "file1.ts"))
        assertFalse(matches("file[0-9].ts", "filex.ts"))
        assertTrue(matches("file[0-9].ts", "file7.ts"))
        assertTrue(matches("file[!0-9].ts", "filex.ts"))
        assertFalse(matches("gen/", "gen/a.go"))
        assertTrue(matches("*.ts", "api/client.ts", directory = "api"))
        assertFalse(matches("*.ts", "web/client.ts", directory = "api"))
    }

    // changes-tree/08 R6
    @Test
    fun `R6 lines the parser does not accept mark nothing`() {
        assertNull(set("gen/a.go", root("[attr]gen linguist-generated\ngen/** gen")))
        assertNull(set("gen/a.go", root("!gen/** linguist-generated")))
        assertNull(set("gen dir/a.go", root("\"gen dir/**\" linguist-generated")))
        assertNull(set("gen dir/a.go", root("gen\\ dir/** linguist-generated")))
        assertNull(set("gen/[ab.go", root("gen/[ab.go linguist-generated")))
        assertNull(set("a.go", root("# *.go linguist-generated\n\n*.go text eol=lf")))
    }
}
