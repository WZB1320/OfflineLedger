package com.ledger.offline.data

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 「挂载位置」单选 → parent_id 的口径。
 *
 * 这里钉死的是保存那一刻的翻译规则，不是为了模拟 RadioGroup 的点击
 * （那要 Robolectric，本仓库刻意不加）。单选互斥本身由按钮显式 id +
 * addView 之后 check() 保证，属真机验证范围。
 */
class CategoryMountChoiceTest {

    private val mountOf = mapOf(1 to "", 2 to "food", 3 to "transport")

    @Test
    fun `选中某个一级翻译回该一级的 id`() {
        assertEquals("food", CategoryMountChoice.parentOf(2, mountOf))
        assertEquals("transport", CategoryMountChoice.parentOf(3, mountOf))
    }

    @Test
    fun `选中作为新的一级翻译回空串`() {
        assertEquals(CategoryMountChoice.AS_TOP, CategoryMountChoice.parentOf(1, mountOf))
    }

    @Test
    fun `组里没登记选中项时回退新的一级`() {
        // 旧代码里 mCheckedId 停在 -1，findViewById(-1) 返回 null 也走这个分支
        assertEquals("", CategoryMountChoice.parentOf(CategoryMountChoice.NO_ID, mountOf))
    }

    @Test
    fun `未知 id 不猜父级`() {
        assertEquals("", CategoryMountChoice.parentOf(999, mountOf))
        assertEquals("", CategoryMountChoice.parentOf(2, emptyMap()))
    }
}
