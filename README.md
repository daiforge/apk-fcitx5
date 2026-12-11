# apk-fcitx5（Termux 单机编译版）

这是个人使用的 Fcitx5 Android 项目仓库，主要在 Android 手机的 Termux 环境中编译。项目源码、预编译库和构建环境分开管理，换手机时按本文重新部署即可。

## 1. 仓库结构

所有项目统一放在 **$HOME/projects**：

| 目录 | 用途 | GitHub 仓库 |
|---|---|---|
| ~/projects/apk-fcitx5 | Android 主项目 | [daiforge/apk-fcitx5](https://github.com/daiforge/apk-fcitx5) |
| ~/projects/libs-prebuilt | Android 原生预编译库 | [daiforge/libs-prebuilt](https://github.com/daiforge/libs-prebuilt) |

**libs-prebuilt 是独立仓库**，不放在主项目目录中，也不通过主项目的 Git 子模块初始化。主项目构建脚本会自动从主项目的上一级目录查找它：

**~/projects/apk-fcitx5 → ~/projects/libs-prebuilt**

主项目的 .gitmodules 中其余源码依赖仍按 Git 子模块管理，首次部署主项目时需要初始化这些源码子模块。

## 2. 新手机首次部署

### 2.1 Termux 基础环境

安装 Termux 后，准备 Git 和 SSH。GitHub SSH 访问需要先在新手机配置 SSH Key，并将公钥添加到 GitHub 账户。

~~~sh
pkg update
pkg install git openssh
mkdir -p "$HOME/projects"
~~~

确认 SSH 可以访问 GitHub：

~~~sh
ssh -T git@github.com
~~~

### 2.2 克隆主项目和源码子模块

首次克隆时初始化主项目中声明的源码子模块：

~~~sh
cd "$HOME/projects"
git clone --recurse-submodules git@github.com:daiforge/apk-fcitx5.git
~~~

如果主项目已经克隆，但源码子模块尚未下载，执行下面完整步骤。这里会递归初始化主项目及其源码依赖中的嵌套子模块：

~~~sh
PROJECT="$HOME/projects/apk-fcitx5"

git -C "$PROJECT" submodule sync --recursive
git -C "$PROJECT" submodule update --init --recursive

echo "===== 检查所有源码子模块 ====="
git -C "$PROJECT" submodule status --recursive
~~~

检查状态时，每个子模块行首都不应出现 **-**（未初始化）、**+**（检出版本与主项目记录不一致）或 **U**（冲突）。该步骤只处理主项目声明的源码子模块，不会下载独立的 **libs-prebuilt**。

### 2.3 单独克隆预编译库

在 **~/projects** 下单独克隆，不要把它克隆到 apk-fcitx5 里面：

~~~sh
cd "$HOME/projects"
git clone --depth 1 --single-branch --branch master git@github.com:daiforge/libs-prebuilt.git
~~~

最终目录结构：

~~~text
~/projects/
├── apk-fcitx5/
│   ├── app/
│   ├── build-logic/
│   ├── gradle/
│   └── ...
└── libs-prebuilt/
    └── ...
~~~

如果构建时提示缺少 libs-prebuilt，检查它是否与主项目处于同一级目录，以及目录名是否完全一致。

## 3. 固定构建版本

本仓库当前使用以下版本。更换手机时按此版本准备 Android SDK 和 NDK，不要随意混用其他版本。

| 组件 | 固定版本 / 设置 |
|---|---|
| Android Gradle Plugin（AGP） | **9.6.0-alpha04** |
| Gradle | **9.9.3** |
| Android SDK Platform | **37** |
| Android SDK Build Tools | **37.0.0** |
| Android SDK Platform Tools | **37.0.0** |
| Android NDK | **29.0.14206865**（r29） |
| CMake | **4.2.1** |
| Java | Gradle 运行环境使用 Java 17 或更高版本 |
| 编译 ABI | **arm64-v8a** |
| 构建类型 | **Debug** |

本机约定路径：

| 项目 | 路径 |
|---|---|
| Android SDK | $HOME/android_dev/android-sdk |
| Android NDK | $HOME/android_dev/android-ndk-r29 |
| Gradle 用户目录 | $HOME/android_dev/android_cache/.gradle |
| Android 主项目 | $HOME/projects/apk-fcitx5 |
| 预编译库 | $HOME/projects/libs-prebuilt |

确保 Termux 环境中的 ANDROID_SDK_ROOT 指向上述 SDK 目录，Java 环境可运行 Gradle，并且 NDK、Build Tools、Platform Tools、Platform 37 和 CMake 均已安装到 Gradle/Android SDK 能识别的位置。

Gradle 使用全局安装版本，不使用项目中的 gradlew。两个 Wrapper 配置文件也保留 Gradle 9.9.3 版本记录，方便核对。

## 4. 编译 APK

每次编译前进入主项目目录，使用全局 Gradle：

~~~sh
cd "$HOME/projects/apk-fcitx5"
gradle assembleDebug
~~~

APK 输出位置：

~~~text
app/build/outputs/apk/debug/
~~~

当前配置只构建 arm64-v8a Debug，不生成其他 ABI 的 APK。

## 5. 本仓库已做的个人化修改

以下是相对上游项目的主要构建配置调整。

### 5.1 预编译库独立存放

- 将原先主项目内的 prebuilt 路径改为读取 **~/projects/libs-prebuilt**。
- libs-prebuilt 使用独立 GitHub 仓库 **daiforge/libs-prebuilt**。
- 构建时自动检查该目录；缺失时会给出明确的克隆提示。
- 不需要把约 483 MB 的预编译库放进主项目目录。

### 5.2 Android / Native 工具链版本更新

- AGP：**9.6.0-alpha04**。
- Gradle：**9.9.3**。
- Compile SDK / Target SDK：**37**。
- Build Tools / Platform Tools：**37.0.0**。
- NDK：**29.0.14206865**。
- CMake：**4.2.1**。
- Java 源码兼容级别配置保留项目中的 Java 11 设置；运行 Gradle 的 JDK 使用 Java 17 或更高版本。

### 5.3 ARM64 Debug

- 在 gradle.properties 中设置 **buildABI=arm64-v8a**。
- 默认只构建 ARM64 ABI 的 Debug APK，减少不需要的架构构建工作。

### 5.4 禁止自动生成 local.properties

- Nix 开发环境关闭自动生成 local.properties。
- 不要求把本机 SDK 绝对路径写入项目文件。
- SDK 路径由本机 Android/Termux 环境提供。

### 5.5 构建配置位置

| 配置 | 文件 |
|---|---|
| AGP 和依赖版本 | gradle/libs.versions.toml |
| Gradle 版本记录 | gradle/wrapper/gradle-wrapper.properties |
| build-logic Gradle 版本记录 | build-logic/gradle/wrapper/gradle-wrapper.properties |
| ABI 构建开关 | gradle.properties |
| SDK / NDK / CMake 默认版本 | build-logic/convention/src/main/kotlin/Versions.kt |
| Nix 工具链版本及 local.properties 开关 | flake.nix |
| 外部预编译库目录 | build-logic/convention/src/main/kotlin/NativeBaseConventionPlugin.kt |

修改工具链版本时，应同步检查上述相关配置，避免版本不一致。

## 6. 更新主项目

已经克隆过项目的设备，不要重复克隆。进入项目后获取远端更新并覆盖本地跟踪分支：

~~~sh
git -C "$HOME/projects/apk-fcitx5" fetch origin master
git -C "$HOME/projects/apk-fcitx5" reset --hard origin/master
~~~

更新后同步子模块地址并递归更新源码子模块：

~~~sh
git -C "$HOME/projects/apk-fcitx5" submodule sync --recursive
git -C "$HOME/projects/apk-fcitx5" submodule update --init --recursive
git -C "$HOME/projects/apk-fcitx5" submodule status --recursive
~~~

独立预编译库需要单独更新：

~~~sh
git -C "$HOME/projects/libs-prebuilt" pull --ff-only
~~~

注意：reset --hard 会丢弃主项目中未提交的本地修改；执行前先保存需要保留的改动。
