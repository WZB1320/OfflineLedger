package com.ledger.offline.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [buildRowMeta] 标签行分段规则（0.2.14 大字/标签行互换后的行为锁定）。
 *
 * 大字主标题改成分类名后，商户名下沉到标签行，未识别提醒是否还醒目全靠
 * 这里的 warn 标记 + 渲染层上色——顺序和标记必须钉死，防以后调样式时回退。
 */
class RowMetaTest {

    private val unknownMerchant = "未识别商户"
    private val fixHint = "待修正"

    @Test
    fun `普通采集行顺序为时间_商户_来源且无警示段`() {
        val segs = buildRowMeta(
            time = "12:30",
            merchant = "便利蜂",
            sourceLabel = "微信",
            unknown = false,
            unknownMerchant = unknownMerchant,
            fixHint = fixHint
        )
        assertEquals(listOf("12:30", "便利蜂", "微信"), segs.map { it.text })
        assertTrue(segs.none { it.warn })
    }

    @Test
    fun `手动记录省略来源段_手动标记由行内小标签承担`() {
        val segs = buildRowMeta(
            time = "08:00",
            merchant = "菜场",
            sourceLabel = "",
            unknown = false,
            unknownMerchant = unknownMerchant,
            fixHint = fixHint
        )
        assertEquals(listOf("08:00", "菜场"), segs.map { it.text })
    }

    @Test
    fun `完全未识别行_商户段与待修正段都警示`() {
        val segs = buildRowMeta(
            time = "19:45",
            merchant = "",
            sourceLabel = "微信",
            unknown = true,
            unknownMerchant = unknownMerchant,
            fixHint = fixHint
        )
        assertEquals(listOf("19:45", "未识别商户", "微信", "待修正"), segs.map { it.text })
        assertFalse(segs[0].warn)
        assertTrue("商户段必须染橙", segs[1].warn)
        assertFalse(segs[2].warn)
        assertTrue("待修正段必须染橙", segs[3].warn)
    }

    @Test
    fun `已手动改分类但无商户名_占位但不报红不催办`() {
        // 通知无商户名（库里为空串），用户已手动选了「餐饮-买菜」：
        // FlowList.isUnclassified 因分类不再是兜底而返回 false。
        // 这种行用户已经处理过，只占位，不染橙、不加「待修正」。
        val segs = buildRowMeta(
            time = "07:20",
            merchant = "",
            sourceLabel = "支付宝",
            unknown = false,
            unknownMerchant = unknownMerchant,
            fixHint = fixHint
        )
        assertEquals(listOf("07:20", "未识别商户", "支付宝"), segs.map { it.text })
        assertTrue(segs.none { it.warn })
    }
}
