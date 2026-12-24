package com.ledger.offline.data

/**
 * 「新增分类 / 挂载位置」单选的取值口径（纯 Kotlin，供 JVM 单测钉死）。
 *
 * 不碰 Android 类：只把 RadioGroup 的 checkedRadioButtonId 翻译回 parent_id，
 * 空串 = 作为新的一级分类。刻意不依赖 RadioButton 的 tag 或 findViewById ——
 * 选中态与取值绑在同一份 id → parent_id 映射上，才不会「界面选中 A、入库落到 B」。
 *
 * -1（View.NO_ID，组里没登记选中项）与任何未知 id 一律回退一级：
 * 取不到选中项时宁可新建一个一级，也不能把分类悄悄挂到别的一级下面。
 */
object CategoryMountChoice {

    /** 作为新的一级分类：parent_id 为空串 */
    const val AS_TOP = ""

    /** 与 android.view.View.NO_ID 同值，纯 Kotlin 里不引 Android 依赖 */
    const val NO_ID = -1

    fun parentOf(checkedId: Int, mountOf: Map<Int, String>): String =
        if (checkedId == NO_ID) AS_TOP else mountOf[checkedId] ?: AS_TOP
}
