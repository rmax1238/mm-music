# Lzmhhh Music Android WebView 打包工程

本工程将 `https://music.lzmhhh.com/` 封装为原生 Android WebView 应用，已针对音乐播放场景做了适配：
- 开启 `JavaScript`、`DOM Storage`、`Cookie` 与自动连播（`mediaPlaybackRequiresUserGesture = false`）
- 支持返回键网页历史回退
- 屏幕旋转与后台切换不中断 WebView 播放状态
- 支持 HTTP/HTTPS 混合音频流加载

## 方式一：GitHub Actions 云端自动构建 APK（无需本地装 Android Studio）

1. 在 GitHub 新建一个仓库（公开或私有均可）。
2. 解压本压缩包，将所有文件上传（或 `git push`）到仓库根目录（保留 `.github/workflows/build-apk.yml`）。
3. 进入仓库的 **Actions** 页面，运行 **Build Android APK** 工作流。
4. 构建完成（约 1~2 分钟）后，在页面底部的 **Artifacts** 中下载 `music-lzmhhh-apk`，解压得到 `app-debug.apk` 即可直接安装到安卓手机。

## 方式二：Android Studio 本地构建

1. 解压后使用 Android Studio 打开本文件夹。
2. 等待 Gradle Sync 完成。
3. 点击菜单 **Build → Build Bundle(s) / APK(s) → Build APK(s)** 生成可安装的 APK。

## 自定义应用名称与网址

- 修改应用名：`app/src/main/res/values/strings.xml` 中的 `app_name`
- 修改网址：`app/src/main/java/com/lzmhhh/music/MainActivity.kt` 中的 `TARGET_URL`
- 替换图标：替换 `app/src/main/res/mipmap-*/ic_launcher*.png`
