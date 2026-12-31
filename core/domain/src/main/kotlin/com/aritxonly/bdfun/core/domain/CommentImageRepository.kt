package com.aritxonly.bdfun.core.domain

import com.aritxonly.bdfun.core.common.Outcome

interface CommentImageRepository {
    /** 返回旧上传入口已编码的 pictures 值，表现层只传递，不解析或拼装字段。 */
    suspend fun upload(reference: String): Outcome<String?>
    /** 发送已成功时解析本地附件地址供乐观回显；损坏载荷返回空列表，不影响文字展示。 */
    fun pictureUrls(payload: String?): List<String> = emptyList()
}
