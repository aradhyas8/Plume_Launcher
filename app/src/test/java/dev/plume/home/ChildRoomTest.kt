package dev.plume.home

import dev.plume.theme.Component
import dev.plume.theme.Insets
import dev.plume.theme.Node
import dev.plume.theme.NodeType
import dev.plume.theme.readPack
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Test

/** The empty room outside each child's box, checked against the bundled packs' real layout trees. */
class ChildRoomTest {
    private val themes: File = listOf(
        File("src/main/assets/themes"),
        File("app/src/main/assets/themes"),
    ).first { it.isDirectory }

    private fun layoutOf(id: String): Node = readPack(File(themes, "$id/theme.json").readBytes(), id).layout

    @Test fun classicScrollersGetTheirSideRoomFromTheRootPadding() {
        val root = layoutOf("classic")
        assertEquals(NodeType.STACK, root.type)
        val column = root.children[0]
        assertEquals(Insets(27, 48, 32, 48), column.padding)
        val columnRoom = childRoom(root, Insets.ZERO, 0)
        val body = column.children[1]
        val bodyRoom = childRoom(column, columnRoom, 1)
        assertEquals(Insets(0, 48, 32, 48), bodyRoom)
        assertEquals(Insets(0, 48, 0, 48), childRoom(body, bodyRoom, 1))
        assertEquals(Insets(0, 48, 32, 48), childRoom(body, bodyRoom, 2))
    }

    @Test fun railColumnsAreSplitByTheRowGapAndTheCardsBleedIntoIt() {
        val root = layoutOf("rail")
        assertEquals(Insets(28, 36, 28, 36), root.padding)
        val leftRoom = childRoom(root, Insets.ZERO, 0)
        val rightRoom = childRoom(root, Insets.ZERO, 1)
        assertEquals(Insets(28, 36, 28, 16), leftRoom)
        assertEquals(Insets(28, 16, 28, 36), rightRoom)
        assertEquals(Insets(0, 16, 28, 36), childRoom(root.children[1], rightRoom, 2))
        assertEquals(Insets(8, 36, 28, 16), childRoom(root.children[0], leftRoom, 1))
    }

    @Test fun wallGridAndCardsGetPaddingAndMarginsAdded() {
        val root = layoutOf("wall")
        val inner = root.children[0]
        assertEquals(Insets(24, 40, 24, 40), inner.padding)
        assertEquals(Insets(0, 40, 24, 40), childRoom(inner, childRoom(root, Insets.ZERO, 0), 1))
        val cards = root.children[1]
        assertEquals(Insets(0, 40, 24, 40), cards.margin)
        assertEquals(Insets(0, 40, 24, 40), childRoom(root, Insets.ZERO, 1))
    }

    @Test fun gapSeparatesMiddleSiblingsInARowOnBothSides() {
        val row = Node(
            type = NodeType.ROW,
            gap = 20,
            children = listOf(
                Node(component = Component.APPS),
                Node(component = Component.APPS),
                Node(component = Component.CARDS),
            ),
        )
        assertEquals(Insets(0, 20, 0, 20), childRoom(row, Insets.ZERO, 1))
    }
}
