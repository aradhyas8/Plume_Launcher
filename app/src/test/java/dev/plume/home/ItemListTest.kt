package dev.plume.home

import dev.plume.theme.Change
import dev.plume.theme.Node
import dev.plume.theme.NodeType
import dev.plume.theme.Part
import dev.plume.theme.Piece
import dev.plume.theme.Template
import dev.plume.theme.When
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** What the author's item tree says about itself: whether it lifts itself, and whether it names the app. */
class ItemListTest {
    private fun text(vararg pieces: Piece, whens: List<When> = emptyList()) =
        Node(type = NodeType.TEXT, part = Part(base = Change(text = Template(pieces.toList())), whens = whens))

    private val name = Piece.Live("item.name")

    @Test fun anItemThatTestsFocusDeepInsideLiftsItself() {
        val glow = Node(type = NodeType.SHAPE, part = Part(whens = listOf(When(mapOf("focused" to "true"), Change(alpha = 1f)))))
        assertTrue(Node(type = NodeType.STACK, children = listOf(text(Piece.Fixed("a")), glow)).testsFocus())
    }

    @Test fun anItemThatTestsOnlyOtherThingsIsLiftedByPlume() {
        val dark = Node(type = NodeType.SHAPE, part = Part(whens = listOf(When(mapOf("dark" to "true"), Change(alpha = 0.5f)))))
        assertFalse(Node(type = NodeType.STACK, children = listOf(dark, text(Piece.Fixed("a")))).testsFocus())
        assertFalse(Node(type = NodeType.STACK).testsFocus())
    }

    @Test fun anItemShowsItsNameInAPlainTextOrOneThatAConditionSets() {
        assertTrue(Node(type = NodeType.STACK, children = listOf(text(Piece.Fixed("x "), name))).showsName())
        val set = When(mapOf("focused" to "true"), Change(text = Template(listOf(name))))
        assertTrue(text(Piece.Fixed("-"), whens = listOf(set)).showsName())
    }

    @Test fun anItemWithoutItsNameLeavesPlumesLabelOn() {
        assertFalse(Node(type = NodeType.STACK, children = listOf(text(Piece.Fixed("x")), text(Piece.Live("clock.time")))).showsName())
    }
}
