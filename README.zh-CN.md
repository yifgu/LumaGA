# LumaGA

<p align="center">
  <img src="docs/logo.png" width="128" alt="LumaGA logo">
</p>

[English](README.md) | **简体中文**

NGA（bbs.nga.cn）论坛的 Android 第三方客户端，[MNGA](https://github.com/BugenZhao/MNGA) 的 Android 移植版。UI 使用 **Jetpack Compose** 构建，核心业务逻辑复用 MNGA 的 **Rust** 后端，通过 JNI 以 `liblogic.so` 方式接入。

## 功能特性

- **首页版块列表**：宫格布局（每行 3 个，图标 + 标题），收藏版块置顶，分类折叠/展开，过滤（仅收藏 / 全部）
- **帖子列表**：默认排序 / 最新回复 / 最新发布 / 热门 / 推荐等模式，下拉刷新，滑动收藏
- **帖子详情**：楼层展示、点赞 / 点踩 / 引用回复、楼中楼评论、附件与图片查看、只看作者、跳楼定位
- **登录**：内置 WebView 登录 NGA，自动读取 Cookie 授权；支持退出 / 添加账号
- **收藏**：版块收藏（可远程同步）、话题收藏、收藏夹
- **短消息 / 通知**：站内信、通知列表、未读角标
- **搜索**：版块、话题、用户全局搜索
- **浏览历史**：自动记录
- **个性化**：深浅色主题、主题色、字号、图片缩放、屏蔽内容等
- **动态配色**：Android 12+ 可在「设置 → 主题色」中选择「动态配色」，跟随壁纸取色，也可在同一列表中选择固定主题色；系统栏图标跟随应用深浅色设置。经典模式保留已选固定主题色和原有配色。
- **其他**：缓存管理、`mnga://` 深链、剪贴板链接跳转、Plus 功能位

## 示例

主页 | 列表页 | 帖子页 | 帖子页
--- | --- | --- | ---
![主页](docs/screenshots/mnga_home.jpg) | ![列表页](docs/screenshots/lumaga_list.jpg) | ![帖子页](docs/screenshots/lumaga_post.jpg) | ![帖子页](docs/screenshots/lumaga_post_2.jpg)

## 使用说明

- 到 [Releases](https://github.com/yifgu/LumaGA/releases) 页面下载签名安装包 `LumaGA_<version>.apk`。
- 覆盖更新要求安装包签名一致；请勿假设上游或其他分支的 APK 可以覆盖安装。
- 安装后打开 App，在首页登录 NGA 账号即可浏览版块、帖子与短消息。
- Android 14+ 采用与 [LibChecker](https://github.com/LibChecker/LibChecker) 相同的系统跨 Activity 预测性返回：每个页面由内部 Activity 承载，取消手势保留当前页，完成手势返回上一页，不依赖应用收到手势进度。此前单 Activity 的 Navigation Compose 在所报告的 HONOR 设备上收不到进度。Android 13 及以下保留原有页面导航；主页在 Android 13+ 由系统处理返回，Android 12 及以下保留双击返回退出。Android 13–14 需在开发者选项中开启预测性返回动画。
- 请在真机测试「主页 → 个人中心 → 设置 → 关于」的左右边缘手势取消/完成、工具栏及按钮返回、弹窗关闭，以及返回帖子后的滚动位置；仅向 AndroidX 注入返回事件的测试不能验证系统预览动画。
- 支持 `mnga://` 深链：例如 `mnga://forum/f/722` 可直达对应版块；App 在前台时也会自动识别剪贴板中的链接并跳转。

## 目录结构

```
LumaGA/
├── app/                      # Compose UI（移植自 MNGA 的 SwiftUI 界面）
│   ├── build.gradle.kts
│   └── src/main/
│       ├── AndroidManifest.xml
│       ├── java/com/bugenzhao/mnga/
│       │   ├── ui/           # 各界面（forumlist、topiclist、topicdetails、login、search…）
│       │   ├── model/        # 状态与业务模型
│       │   ├── storage/      # 本地存储（偏好、认证、收藏、屏蔽词）
│       │   └── util/         # 工具类
│       └── res/              # 资源
├── logic/                    # Android 逻辑接入模块
│   ├── build.gradle.kts
│   └── src/main/
│       ├── java/             # JNI 桥接 + 检入的 protobuf Java/Kotlin 生成代码
│       └── jniLibs/          # 预编译 liblogic.so（arm64-v8a / x86 / x86_64）
├── rust/                     # 生成 liblogic.so 的 Rust workspace（从 MNGA 引入）
│   ├── logic/                # Rust 业务逻辑 crate
│   ├── protos/               # .proto 定义
│   ├── build-jni-libs.sh     # 交叉编译 liblogic.so 到 jniLibs
│   ├── gen-kotlin-protos.sh  # 生成 Kotlin protobuf 绑定
│   └── README.md
├── gradle/                   # Gradle wrapper 与版本目录
└── .github/workflows/        # CI（ci.yml 构建 APK；rust.yml 重编译 .so 并跑测试）
```

## 构建

### 前置条件

- JDK 17+
- Android SDK（`compileSdk 36`）
- 首次构建需联网拉取依赖

### 构建 APK

```bash
# 配置本机 SDK 路径（如环境变量未设置）
echo "sdk.dir=$HOME/Library/Android/sdk" > local.properties

./gradlew assembleDebug
# 产物：app/build/outputs/apk/debug/app-debug.apk

adb install -r app/build/outputs/apk/debug/app-debug.apk   # 安装到设备
```

> `liblogic.so` 已检入 `logic/src/main/jniLibs/`，纯 Gradle 构建**不需要** NDK 或 Rust 工具链。

### 重新编译 Rust 逻辑库

修改 `rust/` 下的源码后，重新生成并提交二进制：

```bash
rust/build-jni-libs.sh      # 生成 liblogic.so（arm64-v8a / x86_64 / x86）
rust/gen-kotlin-protos.sh   # 仅当 rust/protos/ 变更时
```

两个脚本都需要 `protoc`；前者还需要 `cargo-ndk` 与 Android NDK（Android 构建会从源码编译 OpenSSL，耗时较长）。

## CI

- [ci.yml](.github/workflows/ci.yml)：每次 push、目标为 `main` 的 PR 或手动运行时构建 release APK，并上传 `app-release` 产物。
  push 和手动构建使用仓库 Secrets 中的 `LUMA_KEYSTORE_BASE64`、`LUMA_STORE_PASSWORD` 和 `LUMA_KEY_PASSWORD` 签名（密钥别名为 `luma`）；PR 构建不签名。
  工作流合入默认分支后，打开 **Actions → CI → Run workflow**，选择待构建分支（通常为 `main`），点击 **Run workflow**。
  运行成功后，从详情页下载 `app-release` 并解压得到 `LumaGA_<version>.apk`。
  如需同时发布 GitHub Release，手动运行时启用 **publish_release**。CI 校验 APK 签名，并确认两个版本字段均高于已发布 APK 的历史最高版本（不只对比最新发布），然后在构建提交上创建 `v<version>` 并上传 APK，发布说明取自 CHANGELOG。
  仅构建时保持该选项关闭；已有 Release 不会被覆盖。本分支的版本号应独立于上游递增。
- `scripts/create-release.sh` 使用相同的已发布 APK 历史版本检查。
- 本地构建的应用内更新仓库默认为 `yifgu/LumaGA`，可用 Gradle 参数 `-PlumaReleaseRepository=owner/repo` 覆盖。本地发布脚本从 origin 设置该参数；CI 使用当前工作流所在仓库作为更新和发布仓库。
- [rust.yml](.github/workflows/rust.yml)：`rust/` 变更时重编译三个 ABI 的 `liblogic.so` 并运行 Rust 单元测试。

## 登录说明

登录使用内置 WebView 打开 NGA 登录页，登录成功后读取 `ngaPassportUid` / `ngaPassportCid` Cookie 完成授权。实现在 `app/src/main/java/com/bugenzhao/mnga/ui/screens/login/LoginSheet.kt`。

## 致谢与许可

MNGA 未附带 LICENSE，其 README 保留所有权利，因此本移植项目（含 `rust/` 下引入的 Rust 源码）未经作者许可不可再分发。`rust/logic/sled` 保留其自身的 MIT / Apache-2.0 许可文件。

本项目仅供学习交流使用，请遵守 NGA 用户协议与相关法律法规。
