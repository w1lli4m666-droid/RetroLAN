<p align="center"><img src="assets/retrolan-logo.svg" width="88" height="88" alt="RetroLAN"></p>

# RetroLAN

[English](README.md) · [简体中文](README.zh-CN.md) · [繁體中文](README.zh-TW.md) · **[日本語](README.ja.md)** · [한국어](README.ko.md)

Android TV ボックスでレトロゲームを楽しめます。ゲームはテレビ側で動作し、スマートフォンのブラウザがワイヤレスコントローラーになります。専用アプリは不要です。

**言語：** RetroLAN は端末の言語設定に従い、未対応の場合は英語で表示します。右上の旗アイコンから、英語・簡体字中国語・繁体字中国語・日本語・韓国語を選べます。

## 遊び方

[ビルドガイド](docs/BUILDING.md)に従い、このリポジトリから APK を生成できます。

1. **Android 4.4（API 19）以降**を搭載した **ARMv7 または x86** の TV ボックスに APK をインストールします。TV ボックスとスマートフォンを同じ信頼できる家庭内 LAN に接続します。
2. テレビのリモコンで右上のリモート操作ボタンを選び、決定キーを押します。スマートフォンで QR コードを読み取り、ブラウザで開きます。iPhone では Safari をお使いください。
3. 圧縮していない **NES／ファミコン**（`.nes`）または **ゲームボーイアドバンス**（`.gba`）の ROM をアップロードします。テレビで 3×3 のゲーム一覧に戻り、遊びたいゲームを起動します。
4. スマートフォンでコントローラー画面を開き、端末を横向きにします。ボタン配置はゲームに合わせて切り替わり、GBA では L・R ボタンも使えます。

## 主な機能

- **パッケージ画像：** ROM の識別は端末内で行います。自動取得を有効にすると、スマートフォンが Libretro から該当する画像を取得します。ROM は Libretro に送信されません。PNG または JPEG 画像を自分で登録することもできます。
- **クイックセーブ：** ゲーム内のセーブとは別に、ROM ごとに 1 件保存できます。再度保存すると前のデータを上書きします。
- **巻き戻し：** ボタンを押し続けると、直前のプレイ画面が逆再生されます。離すとその場面から再開します。履歴はゲームを終了すると消えます。巻き戻せるのは最長で約 10 秒で、ゲームによっては短くなります。

## コード構成

- [`app/src/main/java/`](app/src/main/java/): テレビ向け UI、ゲーム一覧、音声、セーブ、LAN サーバー
- [`app/src/main/assets/index.html`](app/src/main/assets/index.html): スマートフォン向けブラウザーコントローラーと ROM アップロード
- [`app/src/main/cpp/`](app/src/main/cpp/): JNI ブリッジ、FCEUmm（NES）と mGBA（GBA）のコア
- [`scripts/`](scripts/): Android APK とネイティブコードのビルドスクリプト
- [`tests/`](tests/): ホストテストとオリジナルの診断 ROM 生成ツール

Linux x86-64 上で JDK 17、Android API 19、Build-Tools 35.0.0、NDK r25c、ECJ 3.40.0、CMake 3.x を使用します。ツールのパスはガイドをご覧ください。

```bash
RETROLAN_GBA=1 ./scripts/build-apk.sh
```

## テスト環境と制限事項

利用する権利のある ROM のみをお使いください。市販ゲームの ROM や BIOS ファイルは付属しません。ペアリングには LAN 内の HTTP を使います。インターネットには公開しないでください。
