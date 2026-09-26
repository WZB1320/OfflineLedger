package com.ledger.offline.data

import com.ledger.offline.data.model.Direction
import com.ledger.offline.data.model.Transaction
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * [TransactionDao.statsOf] 的口径锁定（0.2.12）。
 *
 * 它顶替的是已删除的 SQL 版 `stats(from, to)`——那个实现里解密失败的行按 0.0
 * 计入但**计数不减**。合并进 refresh 的单遍扫描后，口径由本测试钉死，防止
 * 两个版本悄悄漂移（比如有人「顺手」把 0.0 行从 count 里剔除，
 * 统计页的笔数就会和用户的账目对不上）。
 */
class TransactionDaoStatsTest {

    private fun txn(amount: Double, direction: Direction) = Transaction(
        amount = amount,
        direction = direction
    )

    @Test
    fun `空表全部归零`() {
        val stats = TransactionDao.statsOf(emptyList())
        assertEquals(0.0, stats.expense, 1e-9)
        assertEquals(0.0, stats.income, 1e-9)
        assertEquals(0, stats.count)
    }

    @Test
    fun `收支分开累加且计数包含全部行`() {
        val stats = TransactionDao.statsOf(
            listOf(
                txn(25.5, Direction.EXPENSE),
                txn(8800.0, Direction.INCOME),
                txn(12.3, Direction.EXPENSE),
                txn(0.01, Direction.INCOME)
            )
        )
        assertEquals(37.8, stats.expense, 1e-9)
        assertEquals(8800.01, stats.income, 1e-9)
        assertEquals(4, stats.count)
    }

    @Test
    fun `金额为 0 的行也要计数——与已删 SQL 版的口径一致`() {
        val stats = TransactionDao.statsOf(
            listOf(txn(0.0, Direction.EXPENSE), txn(99.9, Direction.EXPENSE))
        )
        assertEquals(99.9, stats.expense, 1e-9)
        assertEquals(2, stats.count)
    }
}
