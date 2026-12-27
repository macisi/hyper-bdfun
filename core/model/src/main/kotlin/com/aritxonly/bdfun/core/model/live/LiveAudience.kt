package com.aritxonly.bdfun.core.model.live

data class LiveViewer(val uid: Long, val name: String, val face: String, val score: String, val rank: Int)
data class LiveAudience(val viewers: List<LiveViewer>, val online: String = "")
data class LiveGift(val name: String, val image: String, val price: String)
