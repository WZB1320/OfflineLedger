package com.ledger.offline.capture

import com.ledger.offline.parse.ProbeLog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 无障碍「页面采样」的准入口径。
 *
 * 采样要喂的是「适配支付宝成功页」的真实样本。口径错了有两种翻车：
 * 门槛太窄 → 成功页样本永远采不到（适配无从谈起）；
 * 门槛太宽 → 20 格环形缓冲被首页/营销页刷满，有用的样本全被挤掉。
 */
class PageSampleGateTest {

    @Test
    fun `支付相关页面命中采样`() {
        assertTrue(PageSampleGate.isSampleWorthy("交易成功 商户：瑞幸咖啡 金额：¥15.90"))
        assertTrue(PageSampleGate.isSampleWorthy("付款成功 收款方 全家便利店"))
        assertTrue(PageSampleGate.isSampleWorthy("账单详情 余额 宝 转入"))
    }

    @Test
    fun `营销页与首页不命中采样`() {
        assertFalse(PageSampleGate.isSampleWorthy("领红包 签到得积分 天天领现金"))
        assertFalse(PageSampleGate.isSampleWorthy("理财收益周报 基金行情"))

        // 恰好达到门槛但无支付语境的内容
        assertFalse(PageSampleGate.isSampleWorthy("朋友圈动态列表"))
    }

    @Test
    fun `空壳页面（自绘控件读不到文本）不采样`() {
        assertFalse(PageSampleGate.isSampleWorthy(""))
        assertFalse(PageSampleGate.isSampleWorthy("支"))   // 低于 MIN_TEXT
    }

    @Test
    fun `超长页面被截断到上限`() {
        val longPage = "支付成功".repeat(500)
        assertTrue(PageSampleGate.capped(longPage).length <= PageSampleGate.MAX_TEXT)
    }

    /**
     * 采样条目借用 outcome 字段携带 SAMPLE 标记，走的是同一套分隔编解码。
     * 若编解码对它做了特判或丢字段，诊断列表就会把样本误渲染成「已入账 / 被丢弃」。
     */
    @Test
    fun `采样条目走通用编解码往返无损`() {
        val entry = ProbeLog.ProbeEntry(
            at = 1_700_000_000_000L,
            pkg = "com.eg.android.AlipayGphone",
            sourceId = "alipay",
            title = "com.alipay.mobile.payui.PayResultActivity",
            text = "支付成功 商户：瑞幸咖啡 金额：¥15.90 多行\\文本",
            outcome = ProbeLog.SAMPLE_OUTCOME,
            drop = null
        )
        val decoded = ProbeLog.decodeAll(ProbeLog.encodeAll(listOf(entry))).single()
        assertEquals(entry, decoded)
        assertTrue(ProbeLog.isSample(decoded))
        assertFalse(ProbeLog.isSample(decoded.copy(outcome = "ADDED")))
    }
}
