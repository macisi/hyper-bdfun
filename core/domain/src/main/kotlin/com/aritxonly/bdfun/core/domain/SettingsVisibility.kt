package com.aritxonly.bdfun.core.domain

import com.aritxonly.bdfun.core.model.settings.Setting
import com.aritxonly.bdfun.core.model.settings.SettingValue

/** 仅允许已声明的布尔键（支持 `!` 取反）和整数选项比较；不执行任意表达式。 */
object SettingsVisibility {
    fun valid(condition: String, settings: Map<String, Setting>): Boolean = condition.split("&&").all { term ->
        val parts = term.split('=')
        when (parts.size) {
            1 -> {
                val key = parts[0].removePrefix("!")
                key.isNotEmpty() && settings[key]?.default is SettingValue.Flag
            }
            2 -> {
                val setting = settings[parts[0]]
                parts[1].toIntOrNull()?.let { value -> setting?.options?.any { it.value == SettingValue.Number(value) } } == true
            }
            else -> false
        }
    }

    fun matches(condition: String, values: Map<String, SettingValue>): Boolean = condition.split("&&").all { term ->
        val parts = term.split('=')
        when (parts.size) {
            1 -> {
                val negated = parts[0].startsWith("!")
                val key = if (negated) parts[0].drop(1) else parts[0]
                val flag = (values[key] as? SettingValue.Flag)?.value
                if (negated) flag == false else flag == true
            }
            2 -> parts[1].toIntOrNull()?.let { values[parts[0]] == SettingValue.Number(it) } == true
            else -> false
        }
    }
}
