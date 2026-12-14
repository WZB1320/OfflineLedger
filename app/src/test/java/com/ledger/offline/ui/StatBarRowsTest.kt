package com.ledger.offline.ui

import com.ledger.offline.data.CategoryBreakdown
import com.ledger.offline.data.model.Transaction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 统计页占比展开的行模型。纯 JVM 断言：错位展开（点 A 开出 B 的账）、
 * 收起失效、切月残留展开态，这些在界面上很难归因，必须在行构建层钉死。
 */
class StatBarRowsTest {

    private fun slice(id: String, vararg txns: Transaction) = CategoryBreakdown.Slice(
        categoryId = id,
        name = id,
        amount = txns.sumOf { it.amount },
        count = txns.size,
        unclassified = false,
        colorHex = "#8A8A82",
        ratio = 0.0,
        txns = txns.toList()
    )

    private fun txn(amount: Double, occurredAt: Long) = Transaction(
        amount = amount, merchant = "m$occurredAt", occurredAt = occurredAt
    )

    private val food = slice("food", txn(10.0, 1), txn(20.0, 2))
    private val transport = slice("transport", txn(30.0, 3))

    @Test
    fun `全部收起时每片只出一行`() {
        val rows = StatBarRows.build(listOf(food, transport), -1)
        assertTrue(rows.all { it is StatBarRow.Bar })
        assertEquals(2, rows.size)
    }

    @Test
    fun `展开的片明细紧随其后，别的片不受影响`() {
        val rows = StatBarRows.build(listOf(food, transport), 0)
        assertEquals(listOf("bar", "detail", "detail", "bar"), rows.map {
            if (it is StatBarRow.Bar) "bar" else "detail"
        })
        // 明细顺序与 slice.txns 一致，且都归属同一片
        val details = rows.filterIsInstance<StatBarRow.Detail>()
        assertEquals(food.txns, details.map { it.txn })
        assertTrue(details.all { it.slice === food })
        // 展开的 bar 行带 expanded 标记（箭头朝上用）
        assertEquals(true, (rows.first() as StatBarRow.Bar).expanded)
        assertEquals(false, (rows.last() as StatBarRow.Bar).expanded)
    }

    @Test
    fun `点别的片先收旧再开新，同时只展开一个`() {
        val slices = listOf(food, transport)
        val afterFirst = StatBarRows.build(slices, 0)
        val afterSecond = StatBarRows.build(slices, 1)
        assertEquals(4, afterFirst.size)     // food 展开：2 bar + 2 detail
        assertEquals(3, afterSecond.size)    // transport 展开：2 bar + 1 detail（transport 只有 1 笔）
        assertTrue(afterSecond.filterIsInstance<StatBarRow.Detail>()
            .all { it.slice === transport })
    }

    @Test
    fun `切换月份数据变短时越界展开位视作全部收起`() {
        val shortSlices = listOf(food)
        val rows = StatBarRows.build(shortSlices, 5)
        assertTrue(rows.all { it is StatBarRow.Bar })
    }

    @Test
    fun `没有明细的片不展开，不产生空明细段`() {
        val empty = CategoryBreakdown.Slice(
            categoryId = "x", name = "x", amount = 0.0, count = 0,
            unclassified = false, colorHex = "#FFF", ratio = 0.0, txns = emptyList()
        )
        val rows = StatBarRows.build(listOf(empty, transport), 0)
        assertTrue(rows.all { it is StatBarRow.Bar })
        assertEquals(2, rows.size)
    }
}
