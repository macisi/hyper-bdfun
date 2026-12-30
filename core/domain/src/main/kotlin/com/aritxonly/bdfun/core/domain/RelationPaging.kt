package com.aritxonly.bdfun.core.domain

fun relationNextPage(page: Int, rawCount: Int, total: Int): Int? =
    (page + 1).takeIf { rawCount >= 20 && (total <= 0 || page.toLong() * 20 < total) }
