package io.github.frank94chan.bastionterm.feature.terminal

import io.github.frank94chan.bastionterm.core.model.ExtraKeyCategory
import io.github.frank94chan.bastionterm.core.model.ExtraKeyDefaults
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExtraKeysCustomizationTest {

    @Test
    fun testDefaultRow1First8KeysAreGoldenLayout() {
        val row1 = ExtraKeyDefaults.defaultRow1
        assertTrue("Row 1 should have at least 8 keys", row1.size >= 8)

        // 验证前 4 个为功能按键
        assertEquals("KEYBOARD", row1[0])
        assertEquals("BUFFER_EDITOR", row1[1])
        assertEquals("SNIPPETS", row1[2])
        assertEquals("BATCH_COMMAND", row1[3])

        // 验证 5~8 为上下左右方向按键
        assertEquals("UP", row1[4])
        assertEquals("DOWN", row1[5])
        assertEquals("LEFT", row1[6])
        assertEquals("RIGHT", row1[7])
    }

    @Test
    fun testNoDuplicateKeysInDefaultRows() {
        val row1 = ExtraKeyDefaults.defaultRow1
        val row2 = ExtraKeyDefaults.defaultRow2

        assertEquals("Row 1 keys must be unique", row1.size, row1.distinct().size)
        assertEquals("Row 2 keys must be unique", row2.size, row2.distinct().size)

        // 跨行也不能有重复默认定义
        val intersection = row1.intersect(row2.toSet())
        assertTrue("Row 1 and Row 2 should not share duplicate default keys", intersection.isEmpty())
    }

    @Test
    fun testAllKnownKeysHaveValidDefinitions() {
        for (def in ExtraKeyDefaults.allKnownKeys) {
            assertTrue("Key ID should not be blank", def.id.isNotBlank())
            assertTrue("Key label should not be blank", def.label.isNotBlank())
            assertTrue("Key description should not be blank", def.description.isNotBlank())
            assertNotNull("Category must be set", def.category)
        }
    }

    @Test
    fun testFallbackLookupForUnknownKey() {
        val unknownDef = ExtraKeyDefaults.getDef("CUSTOM_MACRO_ABC")
        assertEquals("CUSTOM_MACRO_ABC", unknownDef.id)
        assertEquals("CUSTOM_MACRO_ABC", unknownDef.label)
        assertEquals(ExtraKeyCategory.SYMBOL, unknownDef.category)
    }

    @Test
    fun testReorderingAndMovingBetweenRowsSimulation() {
        val row1 = ExtraKeyDefaults.defaultRow1.toMutableList()
        val row2 = ExtraKeyDefaults.defaultRow2.toMutableList()

        // 模拟将 Row 2 的管道符 '|' 挪到 Row 1 的首位
        val pipeKey = row2.removeAt(0)
        row1.add(0, pipeKey)

        assertEquals("|", row1[0])
        assertEquals("KEYBOARD", row1[1])

        // 模拟隐藏冷门按键
        val removed = row1.remove("CTRL_H")
        assertTrue("CTRL_H should be successfully removed", removed)
        assertTrue("CTRL_H should no longer be in row1", "CTRL_H" !in row1)
    }
}
