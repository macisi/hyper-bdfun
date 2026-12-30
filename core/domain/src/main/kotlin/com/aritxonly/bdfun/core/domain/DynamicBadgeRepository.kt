package com.aritxonly.bdfun.core.domain

import com.aritxonly.bdfun.core.common.Outcome

interface DynamicBadgeRepository {
    suspend fun redCount(): Outcome<Int>
    suspend fun updateBaseline(): Outcome<String>
    suspend fun updateCount(baseline: String): Outcome<Int>
}
