package com.lzmhhh.music.ui

import androidx.compose.ui.graphics.Color

/** 设计语言：复刻 page.html 的 CSS 变量 */
object AppTheme {
    // 深色但不纯黑：旧版 Bg0 是纯 #000000，空态下整屏像黑洞；整体抬亮一档，卡片才读得出层次
    val Bg0 = Color(0xFF0B0B0F)
    val Bg1 = Color(0xFF121217)
    val Bg2 = Color(0xFF1F1F26)
    val Elevated = Color(0xFF2C2C2E)
    val Glass = Color(0x14FFFFFF)
    val GlassStrong = Color(0x9E2C2C30)
    val Line = Color(0x1FFFFFFF)
    val Text0 = Color(0xFFFFFFFF)
    val Text1 = Color(0xB8EBEBF5)
    val Text2 = Color(0x6BEBEBF5)
    val Gold = Color(0xFFFF9F0A)
    val Danger = Color(0xFFFF453A)

    /** 7 档强调色（data-theme）：默认/Apple、QQ 绿、酷我黄、酷狗蓝、网易红、B站粉、咪咕粉 */
    val Accents = listOf(
        Color(0xFFFC3C44), // 默认 / Apple
        Color(0xFF31C27C), // QQ
        Color(0xFFFFB000), // 酷我
        Color(0xFF00A9FF), // 酷狗
        Color(0xFFEC4141), // 网易
        Color(0xFFFB7299), // B站
        Color(0xFFED2177), // 咪咕
    )
    val AccentNames = listOf("Apple", "QQ", "酷我", "酷狗", "网易", "B站", "咪咕")

    val RadiusS = 12
    val RadiusM = 14
    val RadiusL = 20
}

val SPEED_STEPS = listOf(1f, 1.25f, 1.5f, 1.75f, 2f, 0.75f)
