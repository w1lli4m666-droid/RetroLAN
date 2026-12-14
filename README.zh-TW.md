<p align="center"><img src="assets/retrolan-logo.svg" width="88" height="88" alt="RetroLAN"></p>

# RetroLAN

[English](README.md) · [简体中文](README.zh-CN.md) · **[繁體中文](README.zh-TW.md)** · [日本語](README.ja.md) · [한국어](README.ko.md)

用 Android 電視盒玩復古遊戲，讓手機變成無線手把。遊戲在電視盒上執行，手機只需要瀏覽器，不必安裝 App。

**語言：** RetroLAN 優先跟隨裝置的系統語言，不支援時使用英文。點選右上角的旗幟，可切換英文、簡體中文、繁體中文、日文和韓文。

## 開始遊玩

依照[建置指南](docs/BUILDING.md)從本儲存庫產生 APK。

1. 在搭載 **ARMv7 或 x86** 處理器、執行 **Android 4.4（API 19）以上版本**的電視盒上安裝 APK。讓電視盒與手機連上同一個可信任的家用區域網路。
2. 用電視遙控器選取右上角的「遠端控制」，按下確認鍵。用手機掃描 QR Code，在瀏覽器中開啟網頁。iPhone 建議使用 Safari。
3. 上傳未壓縮的 **NES/FC**（`.nes`）或 **GBA**（`.gba`）遊戲檔案。在電視上返回九宮格遊戲庫，選擇遊戲並啟動。
4. 在手機上開啟手把頁面，將手機轉成橫向。按鍵配置會隨遊戲切換，GBA 手把還有 L、R 肩鍵。

## 遊玩功能

- **封面：** RetroLAN 在本機辨識 ROM。啟用自動比對後，手機會從 Libretro 下載符合的封面，不會將 ROM 上傳到該網站。你也可以自行上傳 PNG 或 JPEG 封面。
- **快速存檔：** 每個 ROM 各有一個快存欄位，與遊戲內存檔分開。再次快存會覆蓋前一次的快存。
- **倒帶：** 按住倒帶鍵就能看到畫面逐步倒轉，放開後從當下的畫面繼續遊玩。只保留本次遊戲最近約 10 秒的紀錄，部分遊戲會更短。

## 程式碼結構

- [`app/src/main/java/`](app/src/main/java/): 電視介面、遊戲庫、音訊、存檔與區域網路服務
- [`app/src/main/assets/index.html`](app/src/main/assets/index.html): 手機網頁控制器與 ROM 上傳
- [`app/src/main/cpp/`](app/src/main/cpp/): JNI 橋接，以及 FCEUmm（NES）與 mGBA（GBA）核心
- [`scripts/`](scripts/): Android APK 與原生程式碼建置指令碼
- [`tests/`](tests/): 主機測試與原創測試 ROM 產生器

在 Linux x86-64 上建置，需要 JDK 17、Android API 19、Build-Tools 35.0.0、NDK r25c、ECJ 3.40.0 與 CMake 3.x。工具路徑見指南。

```bash
RETROLAN_GBA=1 ./scripts/build-apk.sh
```

## 測試與限制

請只使用有權遊玩的 ROM。專案不附帶商業 ROM 或 BIOS 檔案。配對使用區域網路 HTTP，請勿將服務開放至網際網路。
