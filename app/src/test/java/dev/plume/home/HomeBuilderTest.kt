package dev.plume.home

import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import dev.plume.theme.Component
import dev.plume.theme.Items
import dev.plume.theme.Node
import dev.plume.theme.NodeType
import dev.plume.theme.Size
import dev.plume.theme.sizeOf
import org.junit.Assert.assertEquals
import org.junit.Test

class HomeBuilderTest {
    @Test fun findsNestedComponentWithoutInventingMissingSlots() {
        val apps = Node(component = Component.APPS, items = Items.GRID)
        val root = Node(type = NodeType.ROW, children = listOf(
            Node(component = Component.CLOCK), Node(type = NodeType.SIDEBAR, children = listOf(apps))))
        assertEquals(apps, root.slot(Component.APPS))
        assertEquals(null, root.slot(Component.CARDS))
        assertEquals(apps, apps.slot(Component.APPS))
    }

    @Test fun `weight reserves the remaining space without measuring the child's wrap size first`() {
        assertEquals(0, homeExtent(Size.WRAP, 1f, MATCH_PARENT, 2f))
    }

    @Test fun `explicit dp size retains its base extent with weight`() {
        assertEquals(38, homeExtent(sizeOf(25), 1f, WRAP_CONTENT, 1.5f))
    }

    @Test fun `fill overrides the component's default extent`() {
        assertEquals(MATCH_PARENT, homeExtent(Size.FILL, 0f, WRAP_CONTENT, 2f))
        assertEquals(WRAP_CONTENT, homeExtent(Size.WRAP, 0f, WRAP_CONTENT, 2f))
    }
}
