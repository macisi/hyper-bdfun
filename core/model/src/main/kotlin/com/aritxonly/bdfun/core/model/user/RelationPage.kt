package com.aritxonly.bdfun.core.model.user

data class RelationPage(val items: List<RelationUser>, val total: Int, val nextPage: Int?)

data class FollowingGroup(val id: Long, val name: String, val count: Int)
