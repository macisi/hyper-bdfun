package com.aritxonly.teakui.icons

import top.yukonga.miuix.kmp.icon.MiuixIcons

/** 通过实例形式的 miuix 入口访问上游嵌套 Symbol 目录。 */
private typealias UpstreamMiuixSymbol = MiuixIcons.Symbol

val MiuixIcons.Symbol: MiuixIcons.Symbol get() = UpstreamMiuixSymbol
