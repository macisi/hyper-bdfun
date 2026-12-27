package com.aritxonly.bdfun.core.domain

/**
 * 打开视频时按当前网络类型选默认清晰度。
 *
 * 无线网络用无线档、移动数据用移动档。每个新稿件读取一次默认值，分 P 沿用当前选择。
 */
fun defaultVideoQuality(cellular: Boolean, wifiQuality: Int, cellularQuality: Int): Int =
    if (cellular) cellularQuality else wifiQuality

/** 先确定目标稿件的画质偏好，随后用它请求该稿件的播放信息。 */
fun resolveVideoQualityForTarget(
    currentBvid: String,
    targetBvid: String,
    currentQuality: Int,
    defaultQuality: () -> Int,
): Int = if (targetBvid.isNotBlank() && targetBvid != currentBvid) defaultQuality() else currentQuality
