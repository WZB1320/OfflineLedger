package com.ledger.offline.ui

import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import android.widget.LinearLayout
import com.ledger.offline.R
import com.ledger.offline.databinding.ItemStatBarBinding
import com.ledger.offline.databinding.ItemStatDetailBinding
import com.ledger.offline.classify.MerchantNormalizer
import com.ledger.offline.data.CategoryBreakdown
import com.ledger.offline.data.MonthWindow
import java.util.Locale

/**
 * 统计页「分类占比」的条形。占比用 LinearLayout 权重表达，不做像素换算。
 *
 * 点占比条在该分类下方展开它的每一笔交易（再点收起，同时只展开一个），
 * 行模型由 [StatBarRows.build] 生成——口径在那边有单测钉死，这里只管渲染。
 */
class StatBarAdapter : RecyclerView.Adapter<StatBarAdapter.Holder>() {

    private var slices: List<CategoryBreakdown.Slice> = emptyList()
    private var rows: List<StatBarRow> = emptyList()

    /** 当前展开的 slice 下标；-1 = 全部收起。submit 换月时收起 */
    private var expandedIndex = -1

    fun submit(list: List<CategoryBreakdown.Slice>) {
        slices = list
        expandedIndex = -1
        rebuild()
    }

    private fun rebuild() {
        rows = StatBarRows.build(slices, expandedIndex)
        notifyDataSetChanged()
    }

    private fun toggle(index: Int) {
        expandedIndex = if (expandedIndex == index) -1 else index
        rebuild()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
        return if (viewType == VIEW_DETAIL) {
            Holder.Detail(ItemStatDetailBinding.inflate(LayoutInflater.from(parent.context), parent, false))
        } else {
            Holder.Bar(ItemStatBarBinding.inflate(LayoutInflater.from(parent.context), parent, false))
        }
    }

    override fun getItemViewType(position: Int): Int =
        if (rows[position] is StatBarRow.Detail) VIEW_DETAIL else VIEW_BAR

    override fun getItemCount(): Int = rows.size

    override fun onBindViewHolder(holder: Holder, position: Int) {
        when (val row = rows[position]) {
            is StatBarRow.Bar -> (holder as Holder.Bar).bind(row) { toggle(row.index) }
            is StatBarRow.Detail -> (holder as Holder.Detail).bind(row)
        }
    }

    sealed class Holder(itemView: android.view.View) : RecyclerView.ViewHolder(itemView) {

        class Bar(private val binding: ItemStatBarBinding) : Holder(binding.root) {

            fun bind(row: StatBarRow.Bar, onToggle: () -> Unit) = with(binding) {
                val slice = row.slice
                tvName.text = slice.name
                tvAmount.text = "¥" + money(slice.amount)
                tvAmount.setTextColor(
                    root.context.getColor(
                        if (slice.unclassified) R.color.warn else R.color.text_primary
                    )
                )
                tvPct.text = String.format(Locale.US, "%.1f%%", slice.ratio * 100)

                // 未分类那一片用虚线空心圆，与流水列表里的记号保持一致
                vDot.background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    if (slice.unclassified) {
                        setColor(Color.TRANSPARENT)
                        setStroke(2, Color.parseColor(CategoryBreakdown.UNCLASSIFIED_COLOR), 4f, 3f)
                    } else {
                        setColor(
                            runCatching { Color.parseColor(slice.colorHex) }.getOrDefault(Color.GRAY)
                        )
                    }
                }

                val fill = GradientDrawable().apply {
                    setColor(
                        runCatching { Color.parseColor(slice.colorHex) }.getOrDefault(Color.GRAY)
                    )
                    cornerRadius = 4f * root.resources.displayMetrics.density
                }
                vFill.background = fill

                // 权重 = 比例；剩余部分留空。比例为 0 时给一个极小的权重，避免条形完全消失
                val ratio = slice.ratio.coerceIn(0.0, 1.0)
                vFill.layoutParams =
                    LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, ratio.toFloat())
                vRest.layoutParams = LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.MATCH_PARENT, (1.0 - ratio).toFloat()
                )

                // 可展开的才有箭头；没有明细的分类不装作可点
                if (slice.txns.isEmpty()) {
                    tvChevron.visibility = android.view.View.INVISIBLE
                    root.isClickable = false
                    root.setOnClickListener(null)
                } else {
                    tvChevron.visibility = android.view.View.VISIBLE
                    tvChevron.text = if (row.expanded) "▴" else "▾"
                    root.isClickable = true
                    root.setOnClickListener { onToggle() }
                }
            }

            private fun money(v: Double): String = String.format(Locale.US, "%.2f", v)
        }

        class Detail(private val binding: ItemStatDetailBinding) : Holder(binding.root) {

            fun bind(row: StatBarRow.Detail) = with(binding) {
                val txn = row.txn
                // 未识别商户不冒充店名，直接用流水页同一个常量桶名
                tvMerchant.text = txn.merchant.ifBlank { MerchantNormalizer.UNKNOWN_MERCHANT }
                tvMerchant.setTextColor(
                    root.context.getColor(
                        if (txn.merchant.isBlank() || txn.merchant == MerchantNormalizer.UNKNOWN_MERCHANT)
                            R.color.warn else R.color.text_primary
                    )
                )
                tvDate.text = MonthWindow.dayLabel(txn.occurredAt)
                tvAmount.text = "¥" + String.format(Locale.US, "%.2f", txn.amount)
                // 明细行用所属分类的色点，与上一行的条形对上
                vDot.background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(
                        if (row.slice.unclassified) Color.parseColor(CategoryBreakdown.UNCLASSIFIED_COLOR)
                        else runCatching { Color.parseColor(row.slice.colorHex) }.getOrDefault(Color.GRAY)
                    )
                }
            }
        }
    }

    companion object {
        private const val VIEW_BAR = 0
        private const val VIEW_DETAIL = 1
    }
}
