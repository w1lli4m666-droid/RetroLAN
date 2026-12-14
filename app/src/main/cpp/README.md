# RetroLAN 的 NES 核心

此目录的 `libretro-fceumm.tar.gz` 是上游仓库的完整、未修改源代码快照（不含 Git 记录）。构建脚本校验 SHA-256 后从本地解压，不需要下载模拟器核心，也不会联机获取游戏。

- 上游：[libretro/libretro-fceumm](https://github.com/libretro/libretro-fceumm/tree/fb919fb6fa881aaa6279b765d480220579e5c606)
- 版本：`fb919fb6fa881aaa6279b765d480220579e5c606`
- SHA-256：`090c7a31181398be0b89ed8ddf16a991705c6938f071dd2eb0f605bc9ea17e84`
- 上游许可和作者信息：`FCEUmm-COPYING.txt`、`FCEUmm-Authors.txt`。各文件的版权声明与许可保留在源码快照内。
- 获取同一快照：在匹配版本的上游 Git 工作目录中执行 `git archive --format=tar --prefix=fceumm/ HEAD | gzip -n -9 > libretro-fceumm.tar.gz`。不同的 git/gzip 版本可能会产生不同压缩字节。

## 构建与自测

从项目根目录执行。原生组件使用 Linux 主机、GNU make、Bash、tar、sha256sum 和官方 Android NDK r25c。主机自测还需 Python 3 和 C 编译器，不需要 NDK。

```sh
ANDROID_NDK_HOME=/path/to/android-ndk-r25c ./scripts/build-native.sh
./scripts/build-native.sh --test
python3 tests/native_rom.py PadCheck.nes
```

- 默认输出 Android API 19 的 `armeabi-v7a`、`x86` 两个 `libretrolan.so`，位于 `app/src/main/jniLibs/`。模拟器的 ARMv7 编译参数使用 `-mfpu=vfpv3-d16`。仅编译某一 ABI 可设 `ABIS=armeabi-v7a`。更换 NDK、架构参数或核心版本时先清理先前的 `build/native`、`app/src/main/jniLibs` 生成物。
- 主机测试加载自制 NROM 测试卡带，检查标准手柄八个按键、右方向键与 A 同时按下、按键释放、画面更新、声音样本和 SRAM 保存/重载；生成的画面在 `build/native/idle.ppm` 与 `pressed.ppm`。主机测试不测量电视、无线网络、JNI、音频设备或触屏的实际延迟。
- `tests/native_rom.py` 与生成的测试卡带均为本项目原创，以 CC0-1.0 提供，可直接复制或修改。屏幕上亮绿表示该键被按住；测试音量较低，松手后声音停止。
- 当前只支持普通单人手柄。WebSocket 的十进制整数按标准 Libretro 键位传入：B=1、Select=4、Start=8、上=16、下=32、左=64、右=128、A=256。与实体按键合并时按位或；实体手柄需发送 Android 按键事件（不处理摇杆轴）。调试用键盘映射：Z=A、X=B、Enter=Start、空格=Select、方向键=十字键。
- 按游戏目录持久化电池存档 `game.nes.srm`，约每 1800 帧检查一次，正常退出时再同步。没有电池存档的游戏不生成文件；这不等同于即时存档。
- 帧率按核心返回的 NTSC/PAL 时序设置，RGB565 原生 256×240 帧交给 Android Surface 合成器缩放至 4:3。声卡不可用时以静音继续运行。未启用 HD 扩展资源和 NTSC 模拟滤镜。

## 可选 GBA 核心（开发版）

- 上游：[mGBA 0.10.5](https://github.com/mgba-emu/mgba/tree/26b7884bc25a5933960f3cdcd98bac1ae14d42e2)，版本 `26b7884bc25a5933960f3cdcd98bac1ae14d42e2`。
- `mgba-0.10.5.tar.xz`：上游源代码，未包含不参与构建的 `cinema/` 树（含大量测试卡带）。SHA-256：`5214a35ee7bf4f3b79a428d966462424aa05f589dcf1e1626c1b72efaa6c049c`。源码许可及原作者信息见 `mGBA-LICENSE.txt` 和快照中的各文件头。使用 mGBA 的高层 BIOS 模拟，不加载外部 BIOS 文件。
- `mgba-reload.patch`：在卸载或反初始化时清空已释放的指针和核心状态，确保交替启动游戏及处理无效 ROM 时不再重复释放。其余代码采用上游实现，关闭独立界面、可选外部依赖与 GB 子核心。GBA 编译不作为 NES 专用 APK 的依赖，Android 会按游戏平台装入对应核心。
- 要启用 GBA 构建，使用 CMake 3.x、GNU patch、xz 和原有 NDK r25c。默认仍仅构建 NES。启动 GBA 时使用 3:2 显示，掌机原生 240×160、32,768 Hz 双声道；L/R 分别为 1024/2048；实体手柄 L1/R1 或键盘 Q/W 也可操作。普通 GBA 电池存档使用 `game.gba.srm`，以 mGBA 固定的 128 KiB 缓冲保存并与 NES 的存档隔离。

```sh
export ANDROID_NDK_HOME=/path/to/android-ndk-r25c
RETROLAN_GBA=1 ./scripts/build-native.sh
RETROLAN_GBA=1 ./scripts/build-native.sh --test
python3 tests/native_gba_rom.py build/diagnostic.gba
```

测试 ROM 及 5×7 点阵字型均为本项目原创（CC0-1.0），不含平台方标志、固件或商业游戏数据。主机测试检查十键、L+R+A 组合键、画面响应、声音、SRAM 和 NES→GBA→NES 切换。目标电视盒子的性能与触屏延迟须在实机上测量。


## 即时存档与向后回退

NES 和 GBA 的即时存档各按 ROM 单独保存在应用私有目录，只有一个槽位。封装校验包含核心版本、ROM 的 SHA-256、压缩载荷长度与 CRC；校验不通过不会尝试加载。先同步临时文件再原地替换，取消和写入失败保留原槽位。电池存档 `.srm` 独立，加载或回退不会回写旧的电池 RAM，少数完全依赖电池 RAM 表示实时进度的游戏可能因此保留某些较新的数据。

回退期间不运行正向模拟，也不输出音频。预览使用与状态同时记录的实际 RGB565 帧；松手后从选定位置继续，丢弃未来分支。历史只存在内存，约每 200 ms 记录一次，最多 10 秒且压缩历史不超过 6 MiB；复杂游戏可能更短。键盘 R 或物理遥控器的回退键使用内部位 512，不交给普通模拟器按键。

本机的 `./scripts/build-native.sh --test` 需要系统 zlib 开发头和库（例如 Debian 的 `zlib1g-dev`），并以原创测试 ROM 验证损坏数据拒绝、较早状态载入、松手后正向重新分支和关闭再载入。设置 `RETROLAN_GBA=1` 时也执行 GBA 的同类测试。
