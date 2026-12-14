<p align="center"><img src="assets/retrolan-logo.svg" width="88" height="88" alt="RetroLAN"></p>

# RetroLAN

[English](README.md) · **[简体中文](README.zh-CN.md)** · [繁體中文](README.zh-TW.md) · [日本語](README.ja.md) · [한국어](README.ko.md)

用安卓电视盒子玩复古游戏，把手机当作无线手柄。游戏在盒子上运行，手机只需浏览器，不用安装应用。

**语言：** RetroLAN 优先跟随设备的系统语言，不支持时用英文。点击右上角的旗帜，可切换英文、简体中文、繁体中文、日语和韩语。

## 开始游玩

按[构建指南](docs/BUILDING.md)从本仓库生成 APK。

1. 在运行 **Android 4.4（API 19）或更高版本**的 **ARMv7 或 x86** 电视盒子上安装 APK。让盒子和手机接入同一个可信的家庭局域网。
2. 用电视遥控器选中右上角的「远程控制」，按确认键。用手机扫码，在浏览器中打开页面。iPhone 推荐使用 Safari。
3. 上传未压缩的 **NES/FC**（`.nes`）或 **GBA**（`.gba`）游戏文件。在电视上返回九宫格游戏库，选择游戏并启动。
4. 在手机上打开手柄页面，横握手机。按键布局会跟随游戏切换，GBA 手柄还带有 L、R 肩键。

## 游玩功能

- **封面：** RetroLAN 在本地识别 ROM。开启自动匹配后，手机从 Libretro 下载匹配到的封面，不会向其上传 ROM。你也可以手动上传 PNG 或 JPEG 封面。
- **快速存档：** 每个 ROM 有一个独立的快存槽，与游戏内存档分开。再次快存会替换上一次的快存。
- **倒带：** 按住倒带键，画面会逐步倒放；松开后从当前画面继续。仅保留本次游戏最近约 10 秒的记录，部分游戏会更短。

## 代码结构

- [`app/src/main/java/`](app/src/main/java/): 电视界面、游戏库、音频、存档与局域网服务
- [`app/src/main/assets/index.html`](app/src/main/assets/index.html): 手机网页手柄和 ROM 上传
- [`app/src/main/cpp/`](app/src/main/cpp/): JNI 桥接，以及 FCEUmm（NES）与 mGBA（GBA）核心
- [`scripts/`](scripts/): Android APK 与原生代码构建脚本
- [`tests/`](tests/): 主机测试和原创测试 ROM 生成器

在 Linux x86-64 上构建，需要 JDK 17、Android API 19、Build-Tools 35.0.0、NDK r25c、ECJ 3.40.0 和 CMake 3.x。工具路径见指南。

```bash
RETROLAN_GBA=1 ./scripts/build-apk.sh
```

## 测试与限制

请仅使用有权游玩的 ROM。项目不附带商业 ROM 或 BIOS 文件。配对使用局域网 HTTP，请勿将服务开放到公网。
