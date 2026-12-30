package com.aritxonly.teakui.material

enum class TeakModalKind {
    Dialog,
    BottomSheet,
}

data class TeakModalMaterialTuning(
    val backgroundAlpha: Float,
    val blurRadiusDp: Float,
) {
    companion object {
        const val MinBackgroundAlpha = 0.20f
        const val MaxBackgroundAlpha = 0.95f
        const val MinBlurRadiusDp = 0f
        const val MaxBlurRadiusDp = 150f

        const val DialogDefaultBackgroundAlpha = 0.65f
        const val DialogDefaultBlurRadiusDp = 80f
        const val BottomSheetDefaultBackgroundAlpha = 0.70f
        const val BottomSheetDefaultBlurRadiusDp = 80f
    }
}


/** 根据弹层种类读取对话框或底部面板对应的材质参数。 */
fun TeakMaterialFineTuning.miuixModalMaterial(kind: TeakModalKind): TeakModalMaterialTuning {
    val tuning = normalized()
    return when (kind) {
        TeakModalKind.Dialog -> TeakModalMaterialTuning(tuning.dialogBackgroundAlpha, tuning.dialogBlurRadiusDp)
        TeakModalKind.BottomSheet -> TeakModalMaterialTuning(tuning.bottomSheetBackgroundAlpha, tuning.bottomSheetBlurRadiusDp)
    }
}
