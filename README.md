# Fcitx5 Android — Termux 私用编译记录

个人使用的 Fcitx5 Android 项目，在 Termux / Android 手机上构建 ARM64 Debug APK。本文用于换手机恢复环境。

---

## 1. 固定版本

| 组件 | 版本 / 路径 |
|---|---|
| AGP | **9.6.0-alpha04** |
| Gradle | **9.9.3**（Termux 全局 Gradle） |
| SDK Build Tools / Platform Tools | **37.0.0** |
| Android Platform | **37** |
| NDK | **29.0.14206865**（r29） |
| CMake | **4.2.1** |
| ABI / 类型 | **arm64-v8a / Debug** |
| SDK | `$HOME/android_dev/android-sdk` |
| NDK | `$HOME/android_dev/android-ndk-r29` |
| Gradle 用户目录 | `$HOME/android_dev/android_cache/.gradle` |

版本配置：AGP 在 `gradle/libs.versions.toml`；ABI 在 `gradle.properties`；工具链默认值在 `build-logic/convention`。不要随意升级，升级前先验证兼容性和完整编译。

---

## 2. Termux 环境

安装基础工具：

~~~sh
pkg update -y
pkg install -y git openssh curl wget unzip zip tar p7zip clang make cmake ninja pkg-config openjdk-17
pkg install -y x11-repo
pkg update -y
pkg install -y extra-cmake-modules gettext
mkdir -p "$HOME/projects"
~~~

GitHub SSH 访问需先配置 SSH Key，并将公钥添加到 GitHub：

~~~sh
ssh -T git@github.com
~~~

---

## 3. 获取项目和子模块

主项目放在 `$HOME/projects/apk-fcitx5`。首次克隆时递归获取源码子模块：

~~~sh
cd "$HOME/projects"
git clone --recurse-submodules git@github.com:daiforge/apk-fcitx5.git
~~~

已克隆但子模块未完整初始化时：

~~~sh
PROJECT="$HOME/projects/apk-fcitx5"
git -C "$PROJECT" submodule sync --recursive
git -C "$PROJECT" submodule update --init --recursive
git -C "$PROJECT" submodule status --recursive
~~~

检查状态时，子模块行首不应出现 `-`、`+` 或 `U`。必须递归初始化嵌套子模块；以主仓库记录的 gitlink 版本为准，不要擅自切换到上游最新版本。

源码缺失曾涉及 KenLM、Anthy Unicode 等嵌套子模块。先完整初始化子模块，不要通过修改 CMake 或零散下载源码绕过。

---

## 4. 独立预编译库

`libs-prebuilt` 是独立仓库，不属于主项目子模块，必须与主项目放在同一级目录：

~~~sh
cd "$HOME/projects"
git clone --depth 1 --single-branch --branch master git@github.com:daiforge/libs-prebuilt.git
~~~

目录结构：

~~~text
~/projects/
├── apk-fcitx5/
└── libs-prebuilt/
~~~

构建脚本从主项目上一级目录查找 `libs-prebuilt`。不要把它克隆进主项目内部。

---

## 5. SDK / NDK 配置

SDK、NDK 和 CMake 路径由全局 Gradle 初始化脚本配置：

`$HOME/android_dev/android_cache/.gradle/init.gradle`

- SDK：`$HOME/android_dev/android-sdk`
- NDK：`$HOME/android_dev/android-ndk-r29`
- 项目不使用、不读取、不生成 `local.properties`。
- 不要把旧手机的绝对路径写进项目文件；换手机只恢复本机全局工具链配置。

---

## 6. 编译

进入项目根目录，使用全局 Gradle：

~~~sh
cd "$HOME/projects/apk-fcitx5"
gradle assembleDebug
~~~

成功标志：`BUILD SUCCESSFUL`

APK 目录：`app/build/outputs/apk/debug/`。当前只构建 `arm64-v8a` Debug。不要使用项目自带的 `./gradlew`。

---

## 7. 常见依赖问题

**ECM 找不到：** 原因是旧版 `FindECM.cmake` 写死 `/usr/share/ECM/cmake`，Termux 安装位置不同。现已改为自动搜索（包含 `$PREFIX`），无需手动设置 `ECM_DIR`。Windows 会在 Gradle 配置阶段停止并说明不支持。若未安装 ECM：

~~~sh
pkg install -y x11-repo
pkg update -y
pkg install -y extra-cmake-modules
~~~

**Gettext 找不到：**

~~~sh
pkg install -y gettext
test -x "$PREFIX/bin/msgmerge"
test -x "$PREFIX/bin/msgfmt"
~~~

**NDK 冲突 [CXX1100]：** 检查全局 `init.gradle` 中的 SDK / NDK / CMake 路径。本项目不生成 `local.properties`。

**Configuration Cache 报错：** 项目已对当前不兼容的 CMake 安装、文件清理、依赖检查及预编译库准备任务标记为不兼容 Configuration Cache。相关任务仍会正常执行；直接运行 `gradle assembleDebug`，无需额外追加参数。

**Gradle 10 弃用警告：** 若出现 Deprecated Gradle features 提示但构建成功，不代表编译失败。需要定位时运行：

~~~sh
gradle assembleDebug --warning-mode all
~~~

---

## 8. 更新项目

覆盖主项目到 GitHub 最新版本：

~~~sh
PROJECT="$HOME/projects/apk-fcitx5"
git -C "$PROJECT" fetch origin master
git -C "$PROJECT" reset --hard origin/master
git -C "$PROJECT" submodule sync --recursive
git -C "$PROJECT" submodule update --init --recursive
~~~

独立预编译库单独更新：

~~~sh
git -C "$HOME/projects/libs-prebuilt" pull --ff-only
~~~

注意：`reset --hard` 会丢弃主项目未提交的本地修改。执行前保存需要保留的内容。

---

**换手机原则：恢复固定工具链 → 递归初始化源码子模块 → 单独准备 libs-prebuilt → 检查 ECM / Gettext → 执行 `gradle assembleDebug`。**
