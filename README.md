# 明明音乐 Android 原生 App

原生 Compose 音乐播放器（v1.1.0 起不再使用 WebView），深色界面、强调色 #FC3C44。

## 数据接口：主备关系（2026-12-11 用户决定）

- **主接口 = 用户脚本内置数据源**：QQ / 酷我 / 网易 / 酷狗 / 咪咕 / B站直连
  （QQ musicu、酷我 r.s、网易 search/get、酷狗 mobilecdn、咪咕 search_all、B站 search/type），
  播放解析走念心 / 官方 vkey / 酷我 convert_url / 屿溪海棠等链。
- **替补接口 = 明明音乐 lzmhhh**：`https://music.lzmhhh.com/api/music/search|list|url|pic|lrc`
  （POST form，无鉴权），只在主接口失败或返回空时才调；20 个网易榜单作榜单替补。
- 不含任何硬编码密钥、不含 QQ 扫码登录、不含裸 IP 端点；登录为游客态（本地收藏/历史）。

## 功能（v1）

- 底部导航：推荐 / 排行榜 / 歌单 / 歌手 / 我的
- 首页：每日推荐 / Daily 30 / 刷歌、推荐歌单（可切源、换一批）、官方榜单
- 搜索：6 源 tabs（QQ/酷我/网易/酷狗/咪咕/B站）+ 热搜词
- 歌单广场 / 歌单详情 / 歌手列表与详情
- 底部迷你播放条（实时歌词行）+ 全屏播放器（黑胶旋转、歌词滚动跟随、倍速/音质/模式）+ 播放队列
- 本地收藏与播放历史（SharedPreferences）；后台播放（Media3 + 前台服务）

## 构建：GitHub Actions 自动打包

推到 `main` 即触发 `.github/workflows/build-apk.yml`（JDK 17 + Gradle 8.9，
`gradle assembleDebug`），完成后在 Actions 页面的 Artifacts 里下载
`music-lzmhhh-apk`，解压得到 `app-debug.apk` 即可安装（debug 签名，仅自用）。

本地构建：Android Studio 打开本文件夹，Build → Build APK(s)。

## 已知风险

- lzmhhh 接口从云电脑从未实测成功（TLS 通、随后 10 秒空回复），
  主链与替补链都需在手机/家庭网络上实测搜索与播放。
- 第三方聚合接口无鉴权、无文档，随时可能改版或下线；App 遇到失败会自动
  走替补链、跳过无法播放的歌曲并提示。
