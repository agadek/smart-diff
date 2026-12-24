package io.github.agadek.smartdiff.ui

import com.intellij.diff.DiffContext
import com.intellij.diff.DiffExtension
import com.intellij.diff.DiffManager
import com.intellij.diff.DiffRequestPanel
import com.intellij.diff.FrameDiffTool
import com.intellij.diff.requests.DiffRequest
import com.intellij.diff.requests.SimpleDiffRequest
import com.intellij.diff.tools.util.side.TwosideTextDiffViewer
import com.intellij.icons.AllIcons
import com.intellij.openapi.Disposable
import com.intellij.openapi.util.Disposer
import com.intellij.openapi.util.IconLoader
import com.intellij.testFramework.ExtensionTestUtil
import com.intellij.testFramework.PlatformTestUtil
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import com.intellij.ui.LayeredIcon
import io.github.agadek.smartdiff.engine.api.Cancellation
import io.github.agadek.smartdiff.engine.api.ChangeNode
import io.github.agadek.smartdiff.engine.api.ComparisonEngine
import io.github.agadek.smartdiff.engine.api.ComparisonRequest
import io.github.agadek.smartdiff.engine.api.ComparisonResult
import io.github.agadek.smartdiff.engine.api.Confidence
import io.github.agadek.smartdiff.engine.api.Content
import io.github.agadek.smartdiff.engine.api.DeclarationKind
import io.github.agadek.smartdiff.engine.api.EngineId
import io.github.agadek.smartdiff.engine.api.Presence
import io.github.agadek.smartdiff.engine.api.Relationship
import io.github.agadek.smartdiff.engine.api.RelationshipEndpoint
import io.github.agadek.smartdiff.engine.api.RelationshipKind
import io.github.agadek.smartdiff.engine.api.Status
import io.github.agadek.smartdiff.engine.api.Subject
import io.github.agadek.smartdiff.engine.api.TextRange
import io.github.agadek.smartdiff.engine.registry.ComparisonEngineFactory
import java.awt.GraphicsEnvironment

/** The moved-code markers of the shown outline rows (outline/13 R1 to R6). */
class MovedCodeMarkersTest : BasePlatformTestCase() {

    private val created = mutableListOf<Pair<DiffRequest, FrameDiffTool.DiffViewer>>()
    private val settings get() = SmartDiffSettings.getInstance()
    private var savedSettings: SmartDiffSettings.SettingsState? = null

    override fun setUp() {
        super.setUp()
        savedSettings = settings.state
        val extension = object : DiffExtension() {
            override fun onViewerCreated(viewer: FrameDiffTool.DiffViewer, context: DiffContext, request: DiffRequest) {
                created += request to viewer
            }
        }
        ExtensionTestUtil.addExtensions(DiffExtension.EP_NAME, listOf(extension), testRootDisposable)
        ExtensionTestUtil.maskExtensions(
            ComparisonEngineFactory.EP_NAME,
            listOf(object : ComparisonEngineFactory {
                override fun create(p: com.intellij.openapi.project.Project?) = MarkerEngine()
            }),
            testRootDisposable,
        )
    }

    override fun tearDown() {
        try {
            savedSettings?.let(settings::loadState)
        } catch (e: Throwable) {
            addSuppressedException(e)
        } finally {
            super.tearDown()
        }
    }

    fun `test outline 13 R1 the setting is on by default and off adds no marker`() {
        // outline/13 R1
        assertTrue("marking moved code starts on", SmartDiffSettings.SettingsState().markMovedCode)
        settings.loadState(SmartDiffSettings.SettingsState())

        val on = open(history()).awaitResult()
        assertEquals("a marker per moved row on each side", 8, on.outline.movedMarkers.shown.size)

        settings.markMovedCode = false

        val off = open(history()).awaitResult()
        assertTrue("no markers when the setting is off", off.outline.movedMarkers.shown.isEmpty())
        assertTrue(
            "no gutter icon in either editor",
            listOf(off.viewer.editor1, off.viewer.editor2).all { editor ->
                editor.markupModel.allHighlighters.none { it.gutterIconRenderer is MovedCodeGutterIcon }
            },
        )
    }

    fun `test outline 13 R2 a moved declaration has one marker on each side`() {
        // outline/13 R2
        // The moved-code icons themselves: outline/19 replaces them while its setting is on.
        settings.groupRelationshipMarkers = false
        val shown = open(history()).awaitResult()
        val old = shown.viewer.editor1
        val new = shown.viewer.editor2

        val oldMarkers = shown.outline.movedMarkers.shown.filter { it.document === old.document }
        val newMarkers = shown.outline.movedMarkers.shown.filter { it.document === new.document }
        assertEquals(4, oldMarkers.size)
        assertEquals(4, newMarkers.size)
        assertTrue("old markers sit at the first line of each old range", oldMarkers.all { marker ->
            MOVED_DECLARATIONS.any { rangeOf(OLD, it)?.start == marker.startOffset }
        })
        assertTrue("new markers sit at the first line of each new range", newMarkers.all { marker ->
            MOVED_DECLARATIONS.any { rangeOf(NEW, it)?.start == marker.startOffset }
        })
        assertTrue("every marker has a gutter icon", (oldMarkers + newMarkers).all { it.gutterIconRenderer != null })

        shown.outline.setOutlineView(OutlineView.REFACTORINGS)
        assertEquals("the refactorings view marks the same ranges", 8, shown.outline.movedMarkers.shown.size)
        assertEquals(
            "the move relationship rows carry the ranges",
            MOVED_DECLARATIONS.map { rangeOf(NEW, it)!!.start }.sorted(),
            shown.outline.movedMarkers.shown.filter { it.document === new.document }.map { it.startOffset }.sorted(),
        )
    }

    fun `test outline 13 R3 hidden moved rows have no marker`() {
        // outline/13 R3
        val shown = open(history()).awaitResult()
        val outline = shown.outline
        assertEquals(8, outline.movedMarkers.shown.size)

        outline.setHidden(ChangeType.MOVED, true)
        assertTrue("the change type filter removes the markers", outline.movedMarkers.shown.isEmpty())

        outline.setHidden(ChangeType.MOVED, false)
        assertEquals(8, outline.movedMarkers.shown.size)

        outline.setOutlineView(OutlineView.REFACTORINGS)
        assertEquals("the refactorings view marks the relationship rows", 8, outline.movedMarkers.shown.size)

        outline.setHiddenRelationshipKind(RelationshipKind.MOVE, true)
        assertTrue("the relationship kind filter removes the markers", outline.movedMarkers.shown.isEmpty())
    }

    fun `test outline 13 R4 the icon is the same on both sides and adds no colour`() {
        // outline/13 R4
        // The moved-code icons themselves: outline/19 replaces them while its setting is on.
        settings.groupRelationshipMarkers = false
        val shown = open(history()).awaitResult()
        val markers = shown.outline.movedMarkers.shown

        assertEquals("one icon for all markers", 1, markers.map { it.gutterIconRenderer!!.icon }.toSet().size)
        assertTrue("no text attributes replace the diff's colours", markers.all { it.getTextAttributes(null) == null })
        assertTrue(
            "all markers are line marks",
            markers.all { it.startOffset < it.endOffset && it.document.getLineNumber(it.startOffset) <= it.document.getLineNumber(it.endOffset - 1) },
        )
    }

    fun `test outline 13 R5 the tooltip names the other side's line`() {
        // outline/13 R5
        // The moved-code icons themselves: outline/19 replaces them while its setting is on.
        settings.groupRelationshipMarkers = false
        val shown = open(history()).awaitResult()
        val tooltips = shown.outline.movedMarkers.shown.map { it.gutterIconRenderer!!.tooltipText }

        assertTrue("new side: ${tooltips}", "applyDiscount: Moved from line 42" in tooltips)
        assertTrue("old side: ${tooltips}", "applyDiscount: Moved to line 17" in tooltips)
        assertTrue(
            "the scrollbar names the same line as the icon",
            shown.outline.movedMarkers.shown.all { it.errorStripeTooltip == it.gutterIconRenderer!!.tooltipText },
        )
    }

    fun `test outline 13 R6 each marker has a thin scrollbar mark`() {
        // outline/13 R6
        val shown = open(history()).awaitResult()
        val markers = shown.outline.movedMarkers.shown

        assertEquals(8, markers.size)
        assertTrue("one colour for every mark", markers.all { it.getErrorStripeMarkColor(null) == MarkerColors.movedMark(shown.viewer.editor2.colorsScheme) })
        assertTrue("the marks are thin", markers.all { it.isThinErrorStripeMark })
    }

    private fun icons(shown: Shown, newSide: Boolean) = (if (newSide) shown.viewer.editor2 else shown.viewer.editor1).markupModel.allHighlighters
        .mapNotNull { it.gutterIconRenderer }.filter { it is MovedCodeGutterIcon || it is RelationshipGutterIcon }

    private fun grouped(shown: Shown) = shown.outline.movedMarkers.shownRelationships

    private fun iconOf(shown: Shown, name: String, newSide: Boolean = true): RelationshipGutterIcon = grouped(shown)
        .filter { it.document === (if (newSide) shown.viewer.editor2 else shown.viewer.editor1).document }
        .map { it.gutterIconRenderer as RelationshipGutterIcon }
        .single { icon -> icon.target.rows.any { it.title.contains(name) } }

    fun `test outline 19 R3 R16 a covered declaration has one icon`() {
        // outline/19 R2, R3, R16
        val shown = open(history()).awaitResult()
        for (newSide in listOf(false, true)) {
            val icons = icons(shown, newSide)
            assertEquals("one icon per declaration", 4, icons.size)
            assertTrue("all of them relationship markers", icons.all { it is RelationshipGutterIcon })
        }
        for ((editor, text) in listOf(shown.viewer.editor1 to OLD, shown.viewer.editor2 to NEW)) {
            assertEquals(
                "at the first line of each range",
                MOVED_DECLARATIONS.map { rangeOf(text, it)!!.start }.sorted(),
                grouped(shown).filter { it.document === editor.document }.map { it.startOffset }.sorted(),
            )
        }
        assertTrue("no text attributes replace the diff's colours", grouped(shown).all { it.getTextAttributes(null) == null })
        shown.outline.setOutlineView(OutlineView.REFACTORINGS)
        assertEquals("both views", 8, grouped(shown).size)
        shown.outline.setHiddenRelationshipKind(RelationshipKind.MOVE, true)
        assertTrue("the kind filter removes them", grouped(shown).isEmpty())
        shown.outline.setOutlineView(OutlineView.CONTAINER_TREE)
        assertEquals("R8: the kind filter is not the container tree's", 8, grouped(shown).size)
        assertTrue("with the move icon", grouped(shown).all { it.gutterIconRenderer!!.icon == AllIcons.Actions.MoveTo2 })
        shown.outline.setOutlineView(OutlineView.REFACTORINGS)
        shown.outline.setHiddenRelationshipKind(RelationshipKind.MOVE, false)
        shown.outline.setOutlineVisible(false)
        assertTrue("hiding the outline removes them", grouped(shown).isEmpty())
    }

    fun `test outline 54 R13 a line has one icon at most`() {
        // outline/54-one-key-per-action R13
        val shown = open(history()).awaitResult()
        val markers = shown.outline.movedMarkers
        val editor = shown.viewer.editor2
        // Two declarations and a moved one that start on one line.
        val start = rangeOf(NEW, DISCOUNT)!!.start
        val whole = TextRange(start, start + 6)
        val part = TextRange(start + 2, start + 6)
        fun target(title: String, range: TextRange) =
            RelationshipTarget(null, range, listOf(RelationshipRow(title, OutlinePath(emptyList()), setOf(RelationshipKind.EXTRACT))))
        fun iconsOf() = editor.markupModel.allHighlighters.mapNotNull { it.gutterIconRenderer }
            .filter { it is MovedCodeGutterIcon || it is RelationshipGutterIcon }
        val moved = MovedTarget(OutlinePath(emptyList()), "a", part, part)

        markers.show(listOf(moved), listOf(target("extracted a", whole), target("extracted b", part)))
        assertEquals("<html>extracted a<br>extracted b</html>", iconsOf().single().tooltipText)
        assertEquals("the scrollbar marks stay", 2, markers.shown.size)

        markers.show(listOf(moved, MovedTarget(OutlinePath(emptyList()), "b", whole, whole)))
        assertTrue("without relationships, the first moved declaration's icon", iconsOf().single().tooltipText!!.startsWith("a: Moved from line"))
        assertEquals(4, markers.shown.size)
    }

    fun `test outline 54 R14 a reviewed declaration's marker says so instead of a second icon`() = withIconsDrawn {
        // outline/54-one-key-per-action R14
        val shown = open(history()).awaitResult()
        val outline = shown.outline
        val editor = shown.viewer.editor2
        val row = (outline.state as OutlineState.Shown).items.single { it.title.contains("applyDiscount") }
        fun icons() = editor.markupModel.allHighlighters.filter { it.gutterIconRenderer?.javaClass?.name?.startsWith("io.github.agadek.smartdiff") == true }
            .groupBy { editor.document.getLineNumber(it.startOffset) }
        outline.toggleReviewed(row)
        val line = editor.document.getLineNumber(rangeOf(NEW, DISCOUNT)!!.start)
        val icon = icons().getValue(line).single().gutterIconRenderer
        assertEquals("<html>moved applyDiscount<br>${row.title}: reviewed</html>", icon!!.tooltipText)
        assertFalse("drawn in grey", icon.icon == AllIcons.Actions.MoveTo2)
        assertTrue("the text still fades", outline.reviewedFades.shown.any { it.document === editor.document })
        assertTrue("one icon on every line", icons().values.all { it.size == 1 })

        outline.toggleReviewed(row)
        assertEquals("<html>moved applyDiscount</html>", icons().getValue(line).single().gutterIconRenderer!!.tooltipText)

        settings.markMovedCode = false
        outline.toggleReviewed(row)
        assertEquals("without markers the check mark is back", "${row.title}: reviewed", icons().getValue(line).single().gutterIconRenderer!!.tooltipText)
        outline.toggleReviewed(row)
    }

    /** Runs [test] with real icons: without a display the platform draws none and returns an icon itself as its grey one. */
    private fun withIconsDrawn(test: () -> Unit) {
        IconLoader.activate()
        try {
            test()
        } finally {
            if (GraphicsEnvironment.isHeadless()) IconLoader.deactivate()
        }
    }

    fun `test outline 19 R4 R10 the count shows on the icon`() {
        // outline/19 R4, R10
        fun icon(vararg kinds: RelationshipKind) = RelationshipGutterIcon(
            RelationshipTarget(null, TextRange(0, 1), kinds.map { RelationshipRow("$it", OutlinePath(emptyList()), setOf(it)) }), true, {}, { _, _, _ -> },
        ).icon
        assertEquals("a move, as today", AllIcons.Actions.MoveTo2, icon(RelationshipKind.MOVE))
        assertEquals(AllIcons.Nodes.Related, icon(RelationshipKind.EXTRACT))
        fun count(n: Int): RelationshipCountIcon {
            val layered = icon(*Array(n) { RelationshipKind.MOVE }) as LayeredIcon
            assertEquals(AllIcons.Nodes.Related, layered.getIcon(0))
            assertEquals("no wider than the icon alone", AllIcons.Nodes.Related.iconWidth, layered.iconWidth)
            return layered.getIcon(1) as RelationshipCountIcon
        }
        assertEquals("2", count(2).text)
        assertEquals("9", count(9).text)
        assertEquals("9+", count(10).text)
        for (icon in listOf(RelationshipCountIcon("3"), RelationshipCountIcon("9+"))) {
            for (scale in listOf(1, 2)) {
                val image = java.awt.image.BufferedImage(icon.iconWidth * scale, icon.iconHeight * scale, java.awt.image.BufferedImage.TYPE_INT_ARGB)
                val g = image.createGraphics()
                g.scale(scale.toDouble(), scale.toDouble())
                icon.paintIcon(null, g, 0, 0)
                g.dispose()
                val colors = (0 until image.width).flatMap { x -> (0 until image.height).map { y -> image.getRGB(x, y) } }.toSet()
                assertTrue("the badge is drawn at scale $scale", MarkerColors.badgeBackground().rgb in colors)
                // At the smallest size the strokes are thinner than a pixel, so they blend with the badge.
                val brightest = colors.maxOf { java.awt.Color(it, true).let { c -> if (c.alpha == 255) c.red + c.green + c.blue else 0 } }
                assertTrue("the number is drawn on it: $brightest at scale $scale", brightest > if (scale == 1) 500 else 700)
            }
            val metrics = java.awt.Canvas().getFontMetrics(com.intellij.util.ui.UIUtil.getLabelFont().deriveFont(java.awt.Font.BOLD, com.intellij.ui.scale.JBUIScale.scale(8f)))
            assertTrue("the text fits the badge", metrics.stringWidth(icon.text) <= icon.iconWidth)
        }
        for (dark in listOf(false, true)) {
            val scheme = com.intellij.openapi.editor.colors.EditorColorsManager.getInstance().getScheme(if (dark) "Darcula" else "Default")!!
            assertTrue("readable in both themes", ReadableColor.contrast(MarkerColors.badgeForeground(scheme), MarkerColors.badgeBackground(scheme)) >= 4.5)
        }
    }

    fun `test outline 19 R5 the tooltip lists the relationships`() {
        // outline/19 R5
        val shown = open(history(), extra = true).awaitResult()
        val icon = iconOf(shown, "extracted", newSide = false)
        assertEquals("<html>moved applyDiscount<br>extracted shippingCost from applyDiscount</html>", icon.tooltipText)
        assertEquals("the wording of the refactorings view", icon.target.rows.map { it.title }, run {
            shown.outline.setOutlineView(OutlineView.REFACTORINGS)
            val rows = (shown.outline.state as OutlineState.Shown).items.first().children.map { it.title }
            icon.target.rows.map { it.title }.filter { it in rows }
        })
        val escaped = RelationshipGutterIcon(
            RelationshipTarget(null, TextRange(0, 1), listOf(RelationshipRow("moved List<A>", OutlinePath(emptyList()), setOf(RelationshipKind.MOVE)))), true, {}, { _, _, _ -> },
        )
        assertEquals("<html>moved List&lt;A&gt;</html>", escaped.tooltipText)
    }

    fun `test outline 19 R6 R7 click jumps or opens the list`() {
        // outline/19 R6, R7, R15
        val shown = open(history(), extra = true).awaitResult()
        val outline = shown.outline
        val offered = mutableListOf<List<String>>()
        var choice = 0
        outline.movedMarkers.chooser = { rows, _, chosen ->
            offered += rows.map { it.title }
            chosen(rows[choice])
        }
        fun click(icon: RelationshipGutterIcon) = icon.clickAction!!.let { it.actionPerformed(com.intellij.testFramework.TestActionEvent.createTestEvent(it)) }

        outline.setMinimised(true)
        val single = grouped(shown).map { it.gutterIconRenderer as RelationshipGutterIcon }.first { it.target.rows.size == 1 && it.target.rows.single().kinds == setOf(RelationshipKind.MOVE) }
        click(single)
        assertFalse("a click shows the panel again", outline.isMinimised)
        assertEquals("one relationship jumps", single.target.rows.single().path.steps.last().title, outline.panel.selectedItem()!!.title)
        assertTrue(offered.isEmpty())

        val several = iconOf(shown, "extracted shippingCost from applyDiscount", newSide = false)
        click(several)
        assertEquals(listOf(listOf("moved applyDiscount", "extracted shippingCost from applyDiscount")), offered)
        assertEquals("applyDiscount", outline.panel.selectedItem()!!.node!!.let { (it.subject as Subject.Declaration).name })
        choice = 1
        click(several)
        assertEquals("the other end", "shippingCost", outline.panel.selectedItem()!!.node!!.let { (it.subject as Subject.Declaration).name })
        assertTrue("shown in the other editor", outline.navigator.shown.any { it.document === shown.viewer.editor2.document && it.startOffset == rangeOf(NEW, SHIPPING)!!.start })
        assertEquals("the view stays", OutlineView.CONTAINER_TREE, settings.outlineView)

        outline.setOutlineView(OutlineView.REFACTORINGS)
        click(iconOf(shown, "extracted shippingCost from applyDiscount", newSide = false))
        assertEquals("the relationship's row", "extracted shippingCost from applyDiscount", outline.panel.selectedItem()!!.title)
        assertEquals(OutlineView.REFACTORINGS, settings.outlineView)
    }

    fun `test outline 19 R9 scrollbar marks are unchanged`() {
        // outline/19 R9
        fun marks(): List<List<Any?>> {
            val shown = open(history(), extra = true).awaitResult()
            return listOf(shown.viewer.editor1, shown.viewer.editor2).flatMap { editor ->
                editor.markupModel.allHighlighters.filter { it.getErrorStripeMarkColor(null) == MarkerColors.movedMark(editor.colorsScheme) }
                    .map { listOf(it.startOffset, it.endOffset, it.isThinErrorStripeMark, it.errorStripeTooltip) }.sortedBy { it.toString() }
            }
        }
        settings.groupRelationshipMarkers = false
        val before = marks()
        settings.groupRelationshipMarkers = true
        assertEquals(before, marks())
        assertEquals(8, before.size)
        val shown = open(history(), extra = true).awaitResult()
        assertTrue("a relationship marker has no mark of its own", grouped(shown).all { it.getErrorStripeMarkColor(null) == null })
    }

    fun `test outline 19 R11 R13 the settings off`() {
        // outline/19 R11, R13; settings/01-settings-page R35
        settings.groupRelationshipMarkers = false
        val off = open(history(), extra = true).awaitResult()
        assertTrue(grouped(off).isEmpty())
        for (newSide in listOf(false, true)) {
            assertEquals("today's markers", 4, icons(off, newSide).size)
            assertTrue(icons(off, newSide).all { it is MovedCodeGutterIcon && it.icon == AllIcons.Actions.MoveTo2 })
        }
        settings.groupRelationshipMarkers = true
        settings.markMovedCode = false
        val none = open(history(), extra = true).awaitResult()
        assertTrue(grouped(none).isEmpty() && none.outline.movedMarkers.shown.isEmpty())
        assertTrue(listOf(false, true).all { icons(none, it).isEmpty() })
    }

    fun `test outline 19 R14 switching does not compare again`() {
        // outline/19 R14
        val shown = open(history(), extra = true).awaitResult()
        val outline = shown.outline
        val result = (outline.state as OutlineState.Shown).result
        val calls = MarkerEngine.calls
        for (on in listOf(false, true, false)) {
            settings.groupRelationshipMarkers = on
            com.intellij.openapi.application.ApplicationManager.getApplication().messageBus.syncPublisher(SmartDiffSettings.CHANGED).settingsChanged()
            assertEquals(on, grouped(shown).isNotEmpty())
            assertEquals(on, icons(shown, true).none { it is MovedCodeGutterIcon })
        }
        settings.groupRelationshipMarkers = true
        settings.markMovedCode = false
        com.intellij.openapi.application.ApplicationManager.getApplication().messageBus.syncPublisher(SmartDiffSettings.CHANGED).settingsChanged()
        assertTrue(icons(shown, true).isEmpty())
        Thread.sleep(200)
        PlatformTestUtil.dispatchAllEventsInIdeEventQueue()
        assertEquals("no comparison starts", calls, MarkerEngine.calls)
        assertSame("the result stays", result, (outline.state as OutlineState.Shown).result)
    }

    private inner class Shown(val panel: DiffRequestPanel, val viewer: TwosideTextDiffViewer) {
        val outline: OutlineController = OutlineController.of(viewer) ?: error("no outline attached")
        fun awaitResult(): Shown = apply { PlatformTestUtil.waitWithEventsDispatching("no result", { outline.state is OutlineState.Shown }, 10) }
    }

    /** With [extra], code of `applyDiscount` was also extracted into an added method. */
    private fun open(request: SimpleDiffRequest, extra: Boolean = false): Shown {
        MarkerEngine.extra = extra
        val disposable: Disposable = Disposer.newDisposable(testRootDisposable)
        val panel = DiffManager.getInstance().createRequestPanel(project, disposable, null)
        panel.setRequest(request)
        PlatformTestUtil.waitWithEventsDispatching("no viewer", { created.any { it.first === request } }, 10)
        return Shown(panel, created.last { it.first === request }.second as TwosideTextDiffViewer)
    }

    private fun history(): SimpleDiffRequest = SimpleDiffRequest(
        "Fixture.java",
        DiffContents.vcsRevision(project, OLD, "/repo/Fixture.java"),
        DiffContents.vcsRevision(project, NEW, "/repo/Fixture.java"),
        "old",
        "new",
    )

    /** Builds the moved result from the documents, so an edit before the next comparison shifts the ranges. */
    private class MarkerEngine : ComparisonEngine {
        override val id = EngineId("smartdiff.test.movedMarkers")
        override val displayName = "Moved markers (test)"
        override val version = "1"
        override fun supports(languageId: String) = languageId == "JAVA"

        override fun compare(request: ComparisonRequest, cancellation: Cancellation): ComparisonResult {
            calls++
            val nodes = MOVED_DECLARATIONS.map { marker ->
                val subject = if (marker == DISCOUNT) Subject.Declaration(DeclarationKind.ITEM, "applyDiscount", null)
                else Subject.Declaration(DeclarationKind.METHOD, marker.substringAfter("int ").substringBefore("()"), "")
                ChangeNode(
                    subject,
                    rangeOf(request.oldText, marker),
                    rangeOf(request.newText, marker),
                    Presence.MATCHED,
                    moved = true,
                    content = Content.UNCHANGED,
                )
            }
            val added = if (!extra) null else ChangeNode(
                Subject.Declaration(DeclarationKind.METHOD, "shippingCost", null), null, rangeOf(request.newText, SHIPPING), Presence.ADDED,
            )
            val discount = nodes.single { (it.subject as Subject.Declaration).name == "applyDiscount" }
            return ComparisonResult(
                id, version, Status.ANALYZED,
                changes = nodes + listOfNotNull(added),
                relationships = nodes.map { node ->
                    Relationship(
                        setOf(RelationshipKind.MOVE),
                        listOf(RelationshipEndpoint(node.subject, node.oldRange!!)),
                        listOf(RelationshipEndpoint(node.subject, node.newRange!!)),
                        Confidence.HIGH,
                        emptyList(),
                    )
                } + listOfNotNull(
                    added?.let {
                        Relationship(
                            setOf(RelationshipKind.EXTRACT),
                            listOf(RelationshipEndpoint(discount.subject, discount.oldRange!!)),
                            listOf(RelationshipEndpoint(it.subject, it.newRange!!)),
                            Confidence.HIGH,
                            emptyList(),
                        )
                    },
                ),
            )
        }

        companion object {
            @Volatile var extra = false
            @Volatile var calls = 0
        }
    }

    companion object {
        const val SHIPPING = "int filler55()"
        const val ALPHA = "int alpha()"
        const val DISCOUNT = "int applyDiscount()"
        const val BETA = "int beta()"
        const val INNER = "class Inner"
        val MOVED_DECLARATIONS = listOf(ALPHA, DISCOUNT, BETA, INNER)

        private fun java(declarations: List<Pair<Int, String>>, lastLine: Int): String = buildString {
            append("class Fixture {\n")
            for (line in 2..lastLine) {
                val declaration = declarations.firstOrNull { it.first == line }?.second
                append("    ${declaration ?: "int filler$line() { return $line; }"}\n")
            }
            append("}\n")
        }

        val OLD = java(listOf(8 to ALPHA, 42 to DISCOUNT, 25 to BETA, 33 to INNER), 50)
        val NEW = java(listOf(9 to INNER, 20 to BETA, 17 to DISCOUNT, 50 to ALPHA), 60)

        fun rangeOf(text: CharSequence, declaration: String): TextRange? {
            val start = text.indexOf(declaration).takeIf { it >= 0 } ?: return null
            return TextRange(start, start + declaration.length)
        }
    }
}
