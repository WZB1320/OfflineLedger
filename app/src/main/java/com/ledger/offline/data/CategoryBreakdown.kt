package com.ledger.offline.data

import com.ledger.offline.data.model.Direction
import com.ledger.offline.data.model.Transaction
import com.ledger.offline.parse.CategoryRule

/**
 * 统计页的分类占比。纯 Kotlin，可在 JVM 单测里断言口径。
 *
 * ## 为什么不能在 SQL 里 GROUP BY
 * `amount_enc` / `merchant_enc` 是密文，SQL 既不能 `SUM(amount)` 也不能
 * `GROUP BY merchant`。只能先把明文 `category_id` 取出来，再在内存里累加
 * （几千行量级毫无压力）。
 *
 * ## 「未分类」与「其他」的关系（做统计前必读）
 * 没有商户名 ⇒ `MerchantNormalizer` 返回常量「未识别商户」⇒ 必然不命中任何关键词
 * ⇒ `category_id` 同样落到 fallback `other`。所以两者在库里是**同一个 id**，
 * 是包含关系、不是并列。条形图拆开画（提示该补商户名），
 * 但 §9 的「未分类占比 < 15%」验收必须按**合并口径**算，只算「未分类」会漏掉一半。
 */
object CategoryBreakdown {

    /** 验收线：方案 §9「未分类占比 < 15%」。UI 层不许再写一遍这个数字 */
    const val ACCEPT_RATIO = 0.15

    /** 无商户名的那一片（未分类）在条形图上的颜色，取自设计稿的 warn 色 */
    const val UNCLASSIFIED_COLOR = "#B45309"

    const val UNCLASSIFIED_LABEL = "未分类（无商户名）"
    const val OTHER_LABEL = "其他（有商户·未命中）"

    data class Slice(
        val categoryId: String,
        val name: String,
        val amount: Double,
        val count: Int,
        /** true = 无商户名那一片（未分类）；false = 有商户名但关键词没命中（其他）或普通分类 */
        val unclassified: Boolean,
        val colorHex: String,
        /** 占支出总额的比例；总额为 0 时统一为 0.0，避免出现 NaN */
        val ratio: Double,
        /**
         * 这一片里的每一笔支出（按时间倒序）。点占比条展开明细用。
         *
         * 必须在这里就分好组、与金额**同一遍循环**累加：单独再扫一遍列表
         * 按 categoryId 重组，「未分类 vs 其他」（同一个 id 靠商户名区分）和
         * 「二级折叠」的口径都得重写一遍，迟早和条形图对不上。
         */
        val txns: List<Transaction> = emptyList()
    )

    data class Result(
        val slices: List<Slice>,
        val totalExpense: Double,
        val unclassifiedAmount: Double,
        /** 合并口径：未分类 + 其他，除以支出总额 */
        val unclassifiedRatio: Double,
        val count: Int
    ) {
        fun accepted(): Boolean = unclassifiedRatio < ACCEPT_RATIO
    }

    /**
     * @param rollup 二级 id → 一级 id 的折叠表（来自 CategoryDao.rollup）。
     *        记录可以落在二级（txn.category_id 指向最细粒度），统计条形按一级聚合；
     *        空表 = 全是一级（旧数据 / 单测场景），行为与改造前完全一致。
     */
    fun of(
        txns: List<Transaction>,
        categories: List<CategoryRule>,
        fallback: CategoryRule,
        unknownMerchant: String,
        rollup: Map<String, String> = emptyMap()
    ): Result {
        val expense = txns.filter { it.direction == Direction.EXPENSE }
        val total = expense.sumOf { it.amount }
        val byId = categories.associateBy { it.id }

        // 有商户名 / 无商户名分开累加：两者 category_id 相同，只有 merchant 能区分
        var fallbackKnown = 0.0
        var fallbackKnownCount = 0
        var fallbackUnknown = 0.0
        var fallbackUnknownCount = 0
        val sums = HashMap<String, Double>()
        val counts = HashMap<String, Int>()
        val txnsById = HashMap<String, MutableList<Transaction>>()
        val fallbackUnknownTxns = ArrayList<Transaction>()
        val fallbackKnownTxns = ArrayList<Transaction>()

        for (t in expense) {
            // 二级折叠到一级后再分组；fallback 判定也用折叠后的 id——
            // other 本身是一级，折叠不改变它，口径统一
            val cid = rollup[t.categoryId] ?: t.categoryId
            if (cid == fallback.id) {
                // 已经处在 cid == fallback.id 的分支里，这里的 merchant 判据
                // 与 FlowList.isUnclassified 是同一个拆分口径，别再写第二份
                if (FlowList.isUnclassified(t, unknownMerchant, fallback.id)) {
                    fallbackUnknown += t.amount
                    fallbackUnknownCount++
                    fallbackUnknownTxns += t
                } else {
                    fallbackKnown += t.amount
                    fallbackKnownCount++
                    fallbackKnownTxns += t
                }
                continue
            }
            sums[cid] = (sums[cid] ?: 0.0) + t.amount
            counts[cid] = (counts[cid] ?: 0) + 1
            txnsById.getOrPut(cid) { ArrayList() }.add(t)
        }

        fun ratio(v: Double) = if (total <= 0.0) 0.0 else v / total

        val slices = ArrayList<Slice>()
        for ((id, amount) in sums) {
            val rule = byId[id] ?: continue
            slices += Slice(
                categoryId = id,
                name = rule.name,
                amount = amount,
                count = counts[id] ?: 0,
                unclassified = false,
                colorHex = rule.color.ifBlank { fallback.color },
                ratio = ratio(amount),
                txns = (txnsById[id] ?: emptyList()).sortedByDescending { it.occurredAt }
            )
        }
        if (fallbackUnknown > 0.0) {
            slices += Slice(
                categoryId = fallback.id,
                name = UNCLASSIFIED_LABEL,
                amount = fallbackUnknown,
                count = fallbackUnknownCount,
                unclassified = true,
                colorHex = UNCLASSIFIED_COLOR,
                ratio = ratio(fallbackUnknown),
                txns = fallbackUnknownTxns.sortedByDescending { it.occurredAt }
            )
        }
        if (fallbackKnown > 0.0) {
            slices += Slice(
                categoryId = fallback.id,
                name = OTHER_LABEL,
                amount = fallbackKnown,
                count = fallbackKnownCount,
                unclassified = false,
                colorHex = fallback.color.ifBlank { CategoryRule.DEFAULT_FALLBACK_COLOR },
                ratio = ratio(fallbackKnown),
                txns = fallbackKnownTxns.sortedByDescending { it.occurredAt }
            )
        }
        slices.sortByDescending { it.amount }

        val unclassifiedTotal = fallbackUnknown + fallbackKnown
        return Result(
            slices = slices,
            totalExpense = total,
            unclassifiedAmount = unclassifiedTotal,
            unclassifiedRatio = ratio(unclassifiedTotal),
            count = expense.size
        )
    }
}
