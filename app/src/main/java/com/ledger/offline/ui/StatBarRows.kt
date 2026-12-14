package com.ledger.offline.ui

import com.ledger.offline.data.CategoryBreakdown
import com.ledger.offline.data.model.Transaction

/**
 * 统计页「分类占比」的扁平渲染行：占比条行 + （展开时）其下的明细行。
 *
 * 抽成纯 Kotlin 是为了让「展开哪个、明细跟在哪」可在 JVM 单测里钉死——
 * 这些口径错了，界面上表现为「点开 A 展开的是 B 的账」，肉眼看很难归因。
 *
 * 行模型必须 public：StatBarAdapter 的公开绑定函数签名里会引用它，
 * 否则 Kotlin 会报「public 暴露 internal」。仅在本模块内使用。
 */
sealed class StatBarRow {

    /** 占比条行。[index] 是它在 slices 里的下标（展开状态按它记录） */
    data class Bar(
        val slice: CategoryBreakdown.Slice,
        val index: Int,
        val expanded: Boolean
    ) : StatBarRow()

    /** 展开后的单笔明细行，紧随其所属占比条 */
    data class Detail(
        val slice: CategoryBreakdown.Slice,
        val txn: Transaction
    ) : StatBarRow()
}

internal object StatBarRows {

    /**
     * slices + 当前展开位 → 扁平渲染列表。
     *
     * - 同时只允许展开一个分类：再点同一个收起，点别的先收旧再开新——
     *   多个同时展开会把占比条推到屏幕外，用户找不到刚点的那个。
     * - [expandedIndex] 越界（切月后 slices 变短）视作全部收起，不抛异常。
     * - 明细按时间倒序，与流水页同向。
     */
    fun build(slices: List<CategoryBreakdown.Slice>, expandedIndex: Int): List<StatBarRow> {
        val out = ArrayList<StatBarRow>(slices.size + 2)
        slices.forEachIndexed { i, slice ->
            val expanded = i == expandedIndex && slice.txns.isNotEmpty()
            out += StatBarRow.Bar(slice, i, expanded)
            if (expanded) {
                slice.txns.forEach { out += StatBarRow.Detail(slice, it) }
            }
        }
        return out
    }
}
