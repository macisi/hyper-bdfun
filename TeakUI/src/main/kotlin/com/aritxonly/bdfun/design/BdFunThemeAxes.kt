package com.aritxonly.bdfun.design

import androidx.compose.runtime.Immutable
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList

/** 主题轴 1：外观明暗模式。 */
enum class AppearanceMode {
    Light,
    Dark,
    ;

    val isDark: Boolean get() = this == Dark

    companion object {
        fun fromDark(dark: Boolean): AppearanceMode = if (dark) Dark else Light
    }
}

/** 主题轴 3：材质等级（由 `:ui-kit:components` 定义并通过 `:TeakUI` 透出）。 */
typealias MaterialTier = com.aritxonly.teakui.material.MaterialTier

/** 主题轴 2：品牌色系唯一标识。 */
@Immutable
data class BrandPaletteId(val key: String) {
    companion object {
        val HyperBlue = BrandPaletteId("hyper_blue")
        val BiliPink = BrandPaletteId("bili_pink")
    }
}

/** 一套完整的品牌色板定义（同时承载浅色与深色模式，可选映射历史持久化 `storedStyle`）。 */
@Immutable
data class BrandPaletteDefinition(
    val id: BrandPaletteId,
    val displayName: String,
    val storedStyle: Int? = null,
    val light: BrandModePalette,
    val dark: BrandModePalette,
)

/**
 * 线程安全的品牌色板注册表。
 * 预置 HyperBlue 与 BiliPink，支持运行时注册第 3 套及更多品牌色而无需修改业务代码。
 */
object BrandPaletteRegistry {
    private val builtInIds: Set<BrandPaletteId> = setOf(
        BrandPaletteId.HyperBlue,
        BrandPaletteId.BiliPink,
    )
    private val definitions = ConcurrentHashMap<BrandPaletteId, BrandPaletteDefinition>()
    private val orderedIds = CopyOnWriteArrayList<BrandPaletteId>()

    init {
        register(HyperBlueBrandDefinition)
        register(BiliPinkBrandDefinition)
    }

    /** 注册或更新指定品牌定义。 */
    fun register(definition: BrandPaletteDefinition) {
        definitions[definition.id] = definition
        orderedIds.addIfAbsent(definition.id)
    }

    /** 取消注册自定义品牌；内置品牌（HyperBlue / BiliPink）受保护不可移除。 */
    fun unregister(id: BrandPaletteId): Boolean {
        if (id in builtInIds) return false
        val removed = definitions.remove(id) != null
        if (removed) orderedIds.remove(id)
        return removed
    }

    /** 在作用域内临时注册一套品牌色板，结束时自动恢复注册表原状，避免测试污染全局状态。 */
    fun <T> withTemporaryBrand(
        definition: BrandPaletteDefinition,
        block: (BrandPaletteDefinition) -> T,
    ): T {
        val previous = definitions[definition.id]
        register(definition)
        return try {
            block(definition)
        } finally {
            if (previous != null) {
                definitions[definition.id] = previous
            } else {
                unregister(definition.id)
            }
        }
    }

    /** 按品牌标识查找定义，未知标识安全回退至 HyperBlue。 */
    fun resolve(id: BrandPaletteId): BrandPaletteDefinition =
        definitions[id] ?: definitions[BrandPaletteId.HyperBlue] ?: HyperBlueBrandDefinition

    /** 按持久化整数 `colorStyle` 查找品牌定义，未知值安全回退至 HyperBlue。 */
    fun fromStoredStyle(style: Int): BrandPaletteDefinition {
        for (id in orderedIds) {
            val candidate = definitions[id]
            if (candidate != null && candidate.storedStyle == style) return candidate
        }
        return resolve(BrandPaletteId.HyperBlue)
    }

    /** 按注册顺序返回当前全部已注册品牌 ID。 */
    fun registeredIds(): List<BrandPaletteId> = orderedIds.toList()

    /** 按注册顺序返回当前全部已注册品牌定义。 */
    fun all(): List<BrandPaletteDefinition> = orderedIds.mapNotNull { definitions[it] }

    /** 通过显式三轴参数解析完整语义设计令牌。 */
    fun resolveTokens(
        appearance: AppearanceMode,
        brandId: BrandPaletteId,
        materialTier: MaterialTier,
    ): BdFunDesignTokens = resolveBdFunDesignTokens(
        appearance = appearance,
        definition = resolve(brandId),
        materialTier = materialTier,
    )

    /** 通过明暗布尔值、持久化 `storedStyle` 与材质等级解析完整语义设计令牌。 */
    fun resolveTokens(
        dark: Boolean,
        storedStyle: Int,
        materialTier: MaterialTier,
    ): BdFunDesignTokens = resolveBdFunDesignTokens(
        appearance = AppearanceMode.fromDark(dark),
        definition = fromStoredStyle(storedStyle),
        materialTier = materialTier,
    )
}
