// SPDX-License-Identifier: GPL-2.0-or-later
package com.retrolan.tv;

import java.util.Locale;

/** Stable app-local language keys. Avoids changing the device's Resources or process locale. */
enum AppLanguage {
    EN("en", "English"), ZH_CN("zh-CN", "简体中文"), ZH_TW("zh-TW", "繁體中文"),
    JA("ja", "日本語"), KO("ko", "한국어");
    final String tag, label;
    AppLanguage(String tag, String label) { this.tag = tag; this.label = label; }

    static AppLanguage explicit(String tag) {
        if (tag != null) for (AppLanguage l : values()) if (l.tag.equalsIgnoreCase(tag)) return l;
        return null;
    }

    static AppLanguage resolve(String language, String script, String region) {
        if ("zh".equalsIgnoreCase(language)) {
            if ("Hant".equalsIgnoreCase(script)) return ZH_TW;
            if ("Hans".equalsIgnoreCase(script)) return ZH_CN;
            return "TW".equalsIgnoreCase(region) || "HK".equalsIgnoreCase(region)
                || "MO".equalsIgnoreCase(region) ? ZH_TW : ZH_CN;
        }
        if ("ja".equalsIgnoreCase(language)) return JA;
        if ("ko".equalsIgnoreCase(language)) return KO;
        return EN;
    }

    static AppLanguage choose(String manual, Locale system) {
        AppLanguage override = explicit(manual);
        if (override != null) return override;
        if (system == null) return EN;
        String script = "";
        try {
            // Locale.getScript() is not available on Android 4.4. Its country is sufficient there.
            script = (String)Locale.class.getMethod("getScript").invoke(system);
        } catch (Exception ignored) { }
        return resolve(system.getLanguage(), script, system.getCountry());
    }

    String t(Text key, Object... args) { return key.in(this, args); }

    enum Text {
        LIBRARY("Local game library","本地游戏库","本機遊戲庫","ローカルゲームライブラリ","로컬 게임 라이브러리"),
        REMOTE("Remote control","远程控制","遠端控制","リモート操作","원격 제어"),
        NO_GAMES("No games yet","还没有游戏","還沒有遊戲","ゲームがまだありません","아직 게임이 없습니다"),
        ADD_HINT("Open “Remote control” on the TV, then scan the code to upload %1$s files.","用遥控器打开「远程控制」，再用手机扫码上传 %1$s 文件。","用遙控器開啟「遠端控制」，再用手機掃碼上傳 %1$s 檔案。","テレビで「リモート操作」を開き、コードを読み取って %1$s ファイルをアップロードしてください。","TV에서 ‘원격 제어’를 열고 코드를 스캔해 %1$s 파일을 업로드하세요."),
        GAME_COUNT("%1$d games","%1$d 个游戏","%1$d 個遊戲","%1$d 本のゲーム","게임 %1$d개"),
        PREV("Previous","上一页","上一頁","前のページ","이전 페이지"),
        NEXT("Next","下一页","下一頁","次のページ","다음 페이지"),
        GAMES("Game library","游戏库","遊戲庫","ゲームライブラリ","게임 라이브러리"),
        LANGUAGE("Language","语言","語言","言語","언어"),
        SYSTEM("System language","跟随系统","跟隨系統","システム言語に従う","시스템 언어 사용"),
        LIBRARY_FAIL("Could not open the game library","无法打开游戏库","無法開啟遊戲庫","ゲームライブラリを開けません","게임 라이브러리를 열 수 없습니다"),
        LAN_START("Could not start local sharing. Check the network or port.","无法开启局域网服务，请检查网络或端口","無法啟動區域網路服務，請檢查網路或連接埠。","ローカル共有を開始できません。ネットワークまたはポートを確認してください。","로컬 공유를 시작할 수 없습니다. 네트워크나 포트를 확인하세요."),
        QR("Phone pairing QR code","手机配对二维码","手機配對 QR 碼","スマホ接続用 QR コード","휴대폰 연결 QR 코드"),
        NO_NETWORK("No local network found","未找到可用的局域网","找不到可用的區域網路","ローカルネットワークが見つかりません","로컬 네트워크를 찾을 수 없습니다"),
        PC_LAN("PC network mode / Scan with phone","电脑局域网模式  /  手机扫码","電腦區域網路模式 / 手機掃碼","PC ネットワークモード / スマホで読み取る","PC 네트워크 모드 / 휴대폰으로 스캔"),
        SCAN("Scan to upload files or use the controller","手机扫码  /  上传和手柄","手機掃碼 / 上傳與控制器","スマホで読み取る / アップロード・コントローラー","휴대폰으로 스캔 / 업로드 및 컨트롤러"),
        NETWORK_HINT("Connect the box to Ethernet or Wi-Fi and try again.","请把盒子接入有线网络或 Wi-Fi，再重试。","請將電視盒接上有線網路或 Wi-Fi，再試一次。","テレビ機器を有線 LAN または Wi-Fi に接続して、再試行してください。","TV 박스를 유선 네트워크 또는 Wi-Fi에 연결한 뒤 다시 시도하세요."),
        PAIR_HINT("Use the same local network. The code works once and expires in 5 minutes.","手机和电视盒子需在同一局域网。二维码限用一次，5 分钟有效。","手機與電視盒須在同一區域網路。QR 碼限用一次，5 分鐘有效。","スマホとテレビ機器を同じ LAN に接続してください。QR コードは 1 回限りで、5 分間有効です。","휴대폰과 TV 박스를 같은 로컬 네트워크에 연결하세요. QR 코드는 1회용이며 5분 동안 유효합니다."),
        CHECK_NETWORK("Check network again","重新检测网络","重新檢查網路","ネットワークを再確認","네트워크 다시 확인"),
        NEW_QR("New QR code","换一个二维码","更換 QR 碼","新しい QR コード","새 QR 코드"),
        UPLOADS("Uploaded files","已上传文件","已上傳檔案","アップロード済みファイル","업로드된 파일"),
        NO_FILES("No files yet","暂无文件","尚無檔案","ファイルはまだありません","아직 파일이 없습니다"),
        AUTO_COVER("Auto cover","自动封面","自動封面","自動カバー","자동 표지"),
        CUSTOM_COVER("Custom cover","自定义封面","自訂封面","カスタムカバー","사용자 표지"),
        DELETE_COVER("Delete cover","删封面","刪除封面","カバーを削除","표지 삭제"),
        DELETE_COVER_ASK("Delete the cover for “%1$s”?","删除「%1$s」的封面？","刪除「%1$s」的封面？","「%1$s」のカバーを削除しますか？","‘%1$s’의 표지를 삭제할까요?"),
        DELETE_COVER_FAIL("Could not delete the cover.","封面删除失败","無法刪除封面","カバーを削除できません","표지를 삭제하지 못했습니다"),
        DELETE_GAME("Delete game","删游戏","刪除遊戲","ゲームを削除","게임 삭제"),
        DELETE_GAME_ASK("Delete “%1$s”? Saved games will be kept.","删除「%1$s」？存档会保留。","刪除「%1$s」？會保留存檔。","「%1$s」を削除しますか？ セーブデータは残ります。","‘%1$s’를 삭제할까요? 저장 데이터는 유지됩니다."),
        DELETE_GAME_FAIL("Could not delete the game.","游戏删除失败","無法刪除遊戲","ゲームを削除できません","게임을 삭제하지 못했습니다"),
        CUSTOM_SKIN("Custom controller skin","自定义手柄皮肤","自訂控制器外觀","カスタムコントローラースキン","사용자 컨트롤러 스킨"),
        DELETE_SKIN("Delete skin","删除皮肤","刪除外觀","スキンを削除","스킨 삭제"),
        DELETE_SKIN_ASK("Delete the custom controller skin?","删除自定义手柄皮肤？","刪除自訂控制器外觀？","カスタムコントローラースキンを削除しますか？","사용자 컨트롤러 스킨을 삭제할까요?"),
        DELETE_SKIN_FAIL("Could not delete the skin.","皮肤删除失败","無法刪除外觀","スキンを削除できません","스킨을 삭제하지 못했습니다"),
        CANCEL("Cancel","取消","取消","キャンセル","취소"),
        DELETE("Delete","删除","刪除","削除","삭제"),
        SAVE_DIR("Could not create the save folder. Check available space.","无法创建存档目录，请检查可用空间","無法建立存檔資料夾，請檢查可用空間。","セーブフォルダーを作成できません。空き容量を確認してください。","저장 폴더를 만들 수 없습니다. 여유 공간을 확인하세요."),
        START_GAME_FAIL("Could not start this game.","无法启动这个游戏","無法啟動此遊戲","このゲームを起動できません","이 게임을 시작할 수 없습니다"),
        CORE_UNSUPPORTED("This box doesn't support the emulator core.","模拟器核心不支持这台盒子","此電視盒不支援模擬核心","この機器はエミュレーションコアに対応していません","이 TV 박스에서는 에뮬레이션 코어를 지원하지 않습니다"),
        QUICK_SAVE("Quick save","快速存档","快速存檔","クイックセーブ","빠른 저장"),
        QUICK_LOAD("Quick load","读取快速存档","讀取快速存檔","クイックロード","빠른 불러오기"),
        QUICK_LOAD_EMPTY("Quick load (empty)","读取快速存档（暂无）","讀取快速存檔（尚無）","クイックロード（データなし）","빠른 불러오기 (저장 없음)"),
        RESUME("Resume game","继续游戏","繼續遊戲","ゲームに戻る","게임 계속"),
        GAME_MENU("Game menu","游戏菜单","遊戲選單","ゲームメニュー","게임 메뉴"),
        NO_GBA_CORE("The GBA core is unavailable for this version or processor.","当前版本或处理器架构未提供 GBA 核心","此版本或處理器架構不提供 GBA 核心","このバージョンまたは CPU では GBA コアを利用できません","이 버전이나 프로세서에서는 GBA 코어를 사용할 수 없습니다"),
        RUN_GBA_FAIL("Could not run this GBA file. Check the file or processor type.","无法运行此 GBA 文件，请检查文件或处理器架构","無法執行此 GBA 檔案，請檢查檔案或處理器架構。","GBA ファイルを実行できません。ファイルまたは CPU を確認してください。","이 GBA 파일을 실행할 수 없습니다. 파일이나 프로세서 종류를 확인하세요."),
        RUN_NES_FAIL("Could not run this NES file. Check the ROM or cartridge type.","无法运行此 NES 文件，请检查文件或卡带类型","無法執行此 NES 檔案，請檢查檔案或卡匣類型。","NES ファイルを実行できません。ファイルまたはカートリッジの種類を確認してください。","이 NES 파일을 실행할 수 없습니다. ROM이나 카트리지 종류를 확인하세요."),
        AUDIO_START("Audio could not start. Check the emulator's sound settings.","无法启动音频输出，本次静音。请检查模拟器声音设置","無法啟動音訊，目前靜音。請檢查模擬器音效設定。","音声を開始できないため消音します。エミュレーターの音声設定を確認してください。","오디오를 시작하지 못했습니다. 에뮬레이터 소리 설정을 확인하세요."),
        SURFACE_FAIL("Could not create the game display on this device.","当前设备无法创建游戏画面","此裝置無法建立遊戲畫面","この機器でゲーム画面を作成できません","이 기기에서 게임 화면을 만들 수 없습니다"),
        VIDEO_FAIL("TV video output failed.","电视画面输出失败","電視畫面輸出失敗","テレビへの映像出力に失敗しました","TV 영상 출력에 실패했습니다"),
        EMU_STOP("The emulator stopped. Check the game file.","模拟器已停止，请检查游戏文件","模擬器已停止，請檢查遊戲檔案。","エミュレーターが停止しました。ゲームファイルを確認してください。","에뮬레이터가 중지되었습니다. 게임 파일을 확인하세요."),
        AUDIO_INTERRUPTED("Audio output stopped. Check the emulator's sound settings.","音频输出中断，本次静音。请检查模拟器声音设置","音訊輸出已中斷，目前靜音。請檢查模擬器音效設定。","音声出力が停止したため消音します。エミュレーターの音声設定を確認してください。","오디오 출력이 중단되었습니다. 에뮬레이터 소리 설정을 확인하세요."),
        SAVE_FAIL("Could not write the save. Check available space.","存档写入失败，请检查可用空间","無法寫入存檔，請檢查可用空間。","セーブを書き込めません。空き容量を確認してください。","저장할 수 없습니다. 여유 공간을 확인하세요."),
        LOAD_CORE_FAIL("Could not load the emulator. Check the box's processor type.","无法加载模拟器，请检查盒子的处理器架构","無法載入模擬器，請檢查電視盒的處理器架構。","エミュレーターを読み込めません。機器の CPU を確認してください。","에뮬레이터를 로드할 수 없습니다. TV 박스의 프로세서 종류를 확인하세요."),
        RUN_GAME_FAIL("Could not run the game. Try another game file.","游戏运行失败，请尝试其他游戏文件","無法執行遊戲，請試試其他遊戲檔案。","ゲームを起動できません。別のゲームファイルを試してください。","게임을 실행할 수 없습니다. 다른 게임 파일을 사용해 보세요."),
        STORE_DIR("Could not create game storage.","无法创建游戏存储","無法建立遊戲儲存空間","ゲームの保存領域を作成できません","게임 저장 공간을 만들 수 없습니다"),
        FILE_SIZE("File size is outside the allowed range.","文件大小不在允许范围内","檔案大小超出允許範圍","ファイルサイズが許容範囲外です","파일 크기가 허용 범위를 벗어났습니다"),
        OUT_OF_SPACE("Not enough free space on the box.","盒子空间不足","電視盒空間不足","機器の空き容量が不足しています","TV 박스의 여유 공간이 부족합니다"),
        FILE_INCOMPLETE("The upload did not finish.","文件未传完","檔案未上傳完成","アップロードが完了しませんでした","파일 업로드가 완료되지 않았습니다"),
        ONLY_NES("Only .nes files are supported.","仅接受 .nes 文件","只接受 .nes 檔案","対応形式は .nes のみです",".nes 파일만 지원합니다"),
        ONLY_NES_GBA("Only .nes and .gba files are supported.","仅接受 .nes 或 .gba 文件","只接受 .nes 或 .gba 檔案","対応形式は .nes と .gba のみです",".nes 및 .gba 파일만 지원합니다"),
        NES_SIZE("The declared NES ROM size is too large.","NES ROM 声明的大小过大","NES ROM 宣告的大小過大","NES ROM の宣言サイズが大きすぎます","NES ROM에 기록된 크기가 너무 큽니다"),
        GBA_SIZE("The GBA ROM size is invalid.","GBA ROM 大小不合法","GBA ROM 大小無效","GBA ROM のサイズが正しくありません","GBA ROM 크기가 잘못되었습니다"),
        GBA_HEADER("The GBA header check failed.","GBA 文件头校验失败","GBA 檔頭驗證失敗","GBA ヘッダーを検証できません","GBA 헤더 검증에 실패했습니다"),
        NES_FORMAT("This is not an iNES or NES 2.0 ROM.","不是 iNES / NES 2.0 格式","不是 iNES / NES 2.0 格式","iNES または NES 2.0 の ROM ではありません","iNES 또는 NES 2.0 ROM이 아닙니다"),
        ROM_INCOMPLETE("The ROM data is incomplete.","ROM 数据不完整","ROM 資料不完整","ROM データが不完全です","ROM 데이터가 완전하지 않습니다"),
        ROM_LARGE("The ROM file is too large.","ROM 文件过大","ROM 檔案過大","ROM ファイルが大きすぎます","ROM 파일이 너무 큽니다"),
        UNTITLED("Untitled %1$s","未命名 %1$s","未命名 %1$s","無題の %1$s","제목 없는 %1$s"),
        GAME_SAVE_FAIL("Could not store the game.","无法保存游戏","無法儲存遊戲","ゲームを保存できません","게임을 보관할 수 없습니다"),
        ROM_SAVE_FAIL("Could not save the ROM file.","无法提交游戏文件","無法儲存 ROM 檔案","ROM ファイルを保存できません","ROM 파일을 저장할 수 없습니다"),
        MATCH_SAVE_FAIL("Could not save the match information.","无法保存匹配信息","無法儲存比對資訊","照合情報を保存できません","매칭 정보를 저장할 수 없습니다"),
        NO_MATCHING_GAME("No matching game found.","找不到对应游戏","找不到對應遊戲","一致するゲームが見つかりません","일치하는 게임을 찾을 수 없습니다"),
        IMAGE_FORMAT("Use a valid PNG or JPEG no larger than 2048 px on either side.","图片需为有效的 PNG/JPEG，边长不超过 2048 像素","圖片須為有效的 PNG / JPEG，長寬均不超過 2048 像素。","縦横ともに 2048 px 以下の有効な PNG または JPEG を使用してください。","가로와 세로가 각각 2048픽셀 이하인 올바른 PNG 또는 JPEG를 사용하세요."),
        IMAGE_SAVE_FAIL("Could not save the image.","无法保存图片","無法儲存圖片","画像を保存できません","이미지를 저장할 수 없습니다"),
        ONLY_IMAGES("Only PNG and JPEG are supported.","仅接受 PNG 或 JPEG","只接受 PNG 或 JPEG","対応画像形式は PNG と JPEG のみです","PNG 및 JPEG만 지원합니다"),
        LAN_ONLY("This TV box only accepts requests from its local page.","只接受盒子的局域网页","只接受電視盒的區域網路頁面","テレビ機器のローカルページからのリクエストのみ受け付けます","TV 박스의 로컬 페이지에서 보낸 요청만 허용됩니다"),
        RESCAN("Scan the QR code again.","请重新扫码","請重新掃描 QR 碼","QR コードをもう一度読み取ってください","QR 코드를 다시 스캔하세요"),
        PAD_CONNECTED("A controller is already connected.","已有手柄连接","已有控制器連線","すでにコントローラーが接続されています","이미 연결된 컨트롤러가 있습니다"),
        PHONE_UNAVAILABLE("The phone page is unavailable.","手机页面不可用","手機頁面無法使用","スマホ用ページを利用できません","휴대폰 페이지를 사용할 수 없습니다"),
        COVER_NOT_FOUND("Cover not found.","找不到封面","找不到封面","カバーが見つかりません","표지를 찾을 수 없습니다"),
        LIBRARY_READ_FAIL("Could not read the game library.","无法读取游戏库","無法讀取遊戲庫","ゲームライブラリを読み込めません","게임 라이브러리를 읽을 수 없습니다"),
        NOT_FOUND("Not found.","未找到","找不到","見つかりません","찾을 수 없습니다"),
        QR_INVALID("This QR code is invalid or already used.","二维码无效或已使用","QR 碼無效或已使用","QR コードが無効か、使用済みです","QR 코드가 잘못되었거나 이미 사용되었습니다"),
        QR_EXPIRED("This QR code expired or was already used.","二维码已过期或已使用","QR 碼已過期或已使用","QR コードの有効期限が切れているか、使用済みです","QR 코드가 만료되었거나 이미 사용되었습니다"),
        PAIR_FAIL("Pairing did not complete.","配对没有完成","配對未完成","接続が完了しませんでした","연결 설정이 완료되지 않았습니다"),
        PAD_FORMAT("Invalid controller data.","手柄状态格式错误","控制器狀態格式錯誤","コントローラーデータの形式が正しくありません","컨트롤러 데이터 형식이 잘못되었습니다"),
        PAD_INCOMPLETE("Incomplete controller data.","未收到完整按键","未收到完整按鍵資料","コントローラーデータが不完全です","컨트롤러 데이터가 완전하지 않습니다"),
        PAD_STILL_ONLINE("The current controller is still online.","现有手柄仍在线","目前的控制器仍在線上","現在のコントローラーはまだ接続中です","현재 컨트롤러가 여전히 연결되어 있습니다"),
        STATE_SAVED("Quick save created.","已快速存档","已快速存檔","クイックセーブしました","빠르게 저장했습니다"),
        STATE_LOADED("Quick save loaded.","已读取快速存档","已讀取快速存檔","クイックロードしました","빠른 저장을 불러왔습니다"),
        STATE_EMPTY("This game has no quick save yet.","这款游戏还没有快速存档","此遊戲尚無快速存檔","このゲームのクイックセーブはまだありません","이 게임에는 아직 빠른 저장이 없습니다"),
        STATE_UNSUPPORTED("The game isn't ready or doesn't support this action.","游戏尚未就绪，或不支持这个操作","遊戲尚未就緒，或不支援這項操作","ゲームの準備ができていないか、この操作に対応していません","게임이 준비되지 않았거나 이 작업을 지원하지 않습니다"),
        STATE_BUSY("An action is in progress. Try again in a moment.","正在处理另一个操作，请稍后再试","正在處理另一項操作，請稍後再試。","別の操作を処理中です。しばらくしてから再試行してください。","다른 작업이 진행 중입니다. 잠시 후 다시 시도하세요."),
        STATE_SWITCHED("The game changed. Try again in the current game.","游戏已切换，请在当前游戏中再次操作","遊戲已切換，請在目前的遊戲中再試一次。","ゲームが切り替わりました。現在のゲームで再試行してください。","게임이 바뀌었습니다. 현재 게임에서 다시 시도하세요."),
        STATE_CLOSED("Start a game on the TV first.","请先在电视上启动游戏","請先在電視上啟動遊戲","先にテレビでゲームを起動してください","먼저 TV에서 게임을 시작하세요"),
        STATE_INVALID("This quick save is damaged or incompatible with the current core.","这份快速存档已损坏，或不适用于当前核心","這份快速存檔已損毀，或與目前的核心不相容","クイックセーブが破損しているか、現在のコアと互換性がありません","빠른 저장이 손상되었거나 현재 코어와 호환되지 않습니다"),
        STATE_FAIL("The action failed. The previous save was not overwritten.","操作未完成，原有存档未被覆盖","操作未完成，原有存檔未被覆寫。","操作に失敗しました。以前のセーブデータは上書きされていません。","작업에 실패했습니다. 이전 저장 데이터는 덮어쓰지 않았습니다."),
        ACTION_FORMAT("Invalid game action format.","操作格式错误","操作格式錯誤","操作の形式が正しくありません","작업 형식이 잘못되었습니다"),
        ACTION_INCOMPLETE("Incomplete game action.","未收到完整操作","未收到完整操作","操作データが不完全です","작업 데이터가 완전하지 않습니다"),
        ACTION_UNSUPPORTED("Unsupported game action.","不支持的游戏操作","不支援的遊戲操作","未対応のゲーム操作です","지원하지 않는 게임 작업입니다"),
        LEAVE_GAME("Exit the game before uploading.","请先退出游戏再上传","請先離開遊戲再上傳","アップロードする前にゲームを終了してください","업로드하기 전에 게임을 종료하세요"),
        FILE_TYPE("Unsupported file type.","不支持这类文件","不支援這類檔案","未対応のファイル形式です","지원하지 않는 파일 종류입니다"),
        NO_PENDING_COVER("There is no pending cover match, or the game already has one.","没有待匹配的封面或已有封面","沒有待比對的封面，或已經有封面。","カバーの照合待ちがないか、すでにカバーがあります。","대기 중인 표지 매칭이 없거나 이미 표지가 있습니다."),
        UPLOAD_BUSY("Another upload is in progress.","已有上传正在进行","已有其他上傳正在進行","別のアップロードを処理中です","다른 업로드가 진행 중입니다"),
        UPLOAD_CHANGED("The upload session changed. Exit the game and try again.","上传会话已变化，请退出游戏后重试","上傳工作階段已變更，請離開遊戲後再試一次。","アップロードの接続が変わりました。ゲームを終了して再試行してください。","업로드 세션이 변경되었습니다. 게임을 종료한 다음 다시 시도하세요."),
        FILE_SAVE_FAIL("Could not save the file.","无法保存文件","無法儲存檔案","ファイルを保存できません","파일을 저장할 수 없습니다"),
        NO_IMAGE("No image found.","没有图片","沒有圖片","画像が見つかりません","이미지가 없습니다"),
        IMAGE_UNAVAILABLE("The image is unavailable.","图片不可用","圖片無法使用","画像を利用できません","이미지를 사용할 수 없습니다");

        private final String[] values;
        Text(String en, String simplified, String traditional, String ja, String ko) {
            values = new String[]{en,simplified,traditional,ja,ko};
        }
        String in(AppLanguage language, Object... args) {
            String s = values[language.ordinal()];
            return args.length == 0 ? s : String.format(Locale.ROOT, s, args);
        }
    }

    static final class Problem extends java.io.IOException {
        private static final long serialVersionUID = 1L;
        final Text key;
        Problem(Text key) { super(key.in(EN)); this.key = key; }
    }
}
