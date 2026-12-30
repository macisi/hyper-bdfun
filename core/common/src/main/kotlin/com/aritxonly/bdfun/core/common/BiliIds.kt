package com.aritxonly.bdfun.core.common

/** App 推荐或消息只给 aid 时，AV/BV 换算覆盖 51 位稿件号。 */
fun biliAidToBvid(aid: Long): String {
    val limit = 1L shl 51
    if (aid !in 1L until limit) return ""
    val alphabet = "FcwAPNKTMug3GV5Lj7EJnHpWsx4tb8haYeviqBz6rkCy12mUSDQX9RdoZf"
    val bvid = "BV1000000000".toCharArray()
    var value = (limit or aid) xor 23442827791579L
    for (index in bvid.lastIndex downTo 3) {
        bvid[index] = alphabet[(value % 58).toInt()]
        value /= 58
    }
    val fourth = bvid[3]
    bvid[3] = bvid[9]
    bvid[9] = fourth
    val fifth = bvid[4]
    bvid[4] = bvid[7]
    bvid[7] = fifth
    return bvid.concatToString()
}
