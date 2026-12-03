# NenkinCortex — 実装仕様書セット
2026-12-02 / v0.1 設計案

既存のWindows Androidプロジェクトを維持する。仕様書の正本はWindows側のdocs/とし、WSL側は /mnt/d/Rokid/NenkinCortex/docs/ を直接参照する（API変更は双方で同じ版を使用）。Android Studioは使用しない。

## Phase 01の操作・検証

現在のアプリはホーム・アプリ・アシスタント・通知・設定の最小画面と、Phase 03のサーバー接続確認を備えます。アプリ登録、AI、通知配信は後続Phaseで実装します。

- 下／右：次の項目、上／左：前の項目（端では循環）。
- Enter／テンキーEnter／方向キー中央：決定。設定画面では選択した操作を実行し、その他の子画面ではホームに戻ります。
- Esc／Androidの戻る：ホームへ戻る。ホームでは画面を終了します。
- タップでも項目を開けます。選択中は緑背景・黒文字・▶で表示します。
- キー解放時に1回実行し、リピート・重複UP・キャンセル済みUPを抑止します。回転・再生成では画面とホームの選択位置を保存・復元します。

通常のWindows PowerShellでビルド・単体試験:

```powershell
.\gradlew.bat assembleDebug testDebugUnitTest
$adb = 'C:\Android\Sdk\platform-tools\adb.exe'
& $adb devices -l
# 接続先が既存RokidVirtualであることを確認してから実行
& $adb -s emulator-5554 shell getprop ro.boot.qemu.avd_name
& $adb -s emulator-5554 install -r .\app\build\outputs\apk\debug\app-debug.apk
& $adb -s emulator-5554 shell am start -W -n com.nenkincortex/.MainActivity
```

単体試験結果は `app/build/reports/tests/testDebugUnitTest/index.html`。実際の確認画像・画面ツリー・ログは `captures/phase01/` に保存しています（Git対象外）。

`scripts/check-phase01.ps1` は、インストール済みアプリを既存RokidVirtualだけで検証する補助スクリプトです。画面遷移・回転・バックグラウンドプロセス終了後の復元を検査し、回転設定はfinallyで元に戻します。このCodex環境ではPowerShellファイル実行がポリシーで拒否されるため、同ファイルの一括実行は未検証です。今回の結合確認はADBコマンドを個別に実行しました。ポリシー変更は不要です。

主なコード：`MainActivity.kt`（描画・ライフサイクル）、`hub/HubController.kt`（画面状態とMockTrigger）、`hub/KeyPressGate.kt`（重複抑止）、`hub/KeyEventTrigger.kt`（Androidキー変換）、`res/layout/`（XML画面）。

開始順序: [全体仕様](docs/SPECIFICATION.md) → [アーキテクチャ](docs/ARCHITECTURE.md) → [Phase 00](docs/phases/00_environment.md)。USB到着時は途中でも [Phase 13](docs/phases/13_hardware_probe.md) の調査を先行する。各Phaseは実装・試験・記録の単位であり、未検証の実機機能を完成扱いしない。

- [Hub API](docs/HUB_API.md) / [Server API](docs/SERVER_API.md) / [記憶モデル](docs/MEMORY_MODEL.md)
- [セキュリティ](docs/SECURITY.md) / [実機・資料](docs/HARDWARE.md) / [進捗](docs/STATUS.md)

エージェントへの初回指示例: 「AGENTS.md と docs/SPECIFICATION.md、docs/phases/00_environment.md を読み、既存構成を調査して Phase 00 のみ実行してください。完了条件を検証し STATUS.md に結果を記録してください。実機はUSB未到着のため操作しないこと。」

## Phase 03の接続確認

WSLサーバーが起動している状態で、Windowsの `curl.exe http://localhost:8080/health` が `{"status":"ok","apiVersion":"v1"}` を返すことを確認します。エミュレーターでは、ホーム → 設定 →「接続を確認」を選びます。debug版の初期接続先は `http://10.0.2.2:8080`。「前回確認：正常（ok / v1）」が成功です。このhealth確認にDevice tokenの入力は不要です。

「接続先を変更」でURLを保存できます。HTTPはdebug版のエミュレーター／localhostに限り、release版はHTTPSのみです。接続先変更後は未確認に戻ります。常時監視や自動再接続はせず、通信失敗後は再度「接続を確認」を選びます。

ビルド・単体試験は上記と同じ `assembleDebug testDebugUnitTest`。31件の単体試験に加え、RokidVirtualとWSLの接続、およびテスト用HTTPサーバーによる異常系を確認済みです。結果・制限は [STATUS](docs/STATUS.md)、画像・ログは `captures/phase03/` にあります。

停止・復帰などを再現する補助サーバー（Windowsの127.0.0.1:18080のみ使用）は、別のPowerShellで次のように起動できます。アプリの接続先を一時的に `http://10.0.2.2:18080` にして使用します。

```powershell
New-Item -ItemType Directory -Force captures/phase03 | Out-Null
Set-Content captures/phase03/mock-mode.txt good -Encoding ASCII
java --add-modules jdk.httpserver scripts/Phase03Mock.java captures/phase03/mock-mode.txt
```

別ターミナルで同じファイルに `stop`（待受停止）、`good`（復帰）、`invalid`、`missing`、`version`、`http`（503）、`large`、`slow` を書き込み、アプリで手動確認します。終了は `exit` を書き込みます。確認後は接続先を8080に戻します。ユーザーのWSLサーバーを停止する必要はありません。

## Phase 04のアプリ間接続

HubServiceと、独立したWriter／Reader／未許可テストAPKを追加しました。WSLやDevice tokenは不要です。Writer／Readerの「Hubに接続・ping」で疎通を確認し、「Hubから切断」の後でも再接続できます。Hubがなくても端末内カウンターを操作できます。記憶の共有保存はまだ実装していません。

通常のPowerShellで、同じ開発用署名を使用して4 APKと単体試験をビルドします。

```powershell
$env:NENKIN_DEBUG_KEYSTORE = Join-Path $env:USERPROFILE '.android/debug.keystore'
.\gradlew.bat --init-script scripts/shared-debug-signing.init.gradle `
  :app:assembleDebug :apps:sample-writer:assembleDebug `
  :apps:sample-reader:assembleDebug :apps:unauthorized:assembleDebug testDebugUnitTest
```

未許可APKだけは `.gradle/phase04-untrusted.keystore` に自動生成する別の使い捨てテスト鍵を使用します。固定のテスト用パスワードは秘密情報ではなく、この鍵を正式署名に使ってはいけません。鍵ファイルはGit対象外です。ネットワークが利用可能なら、全モジュールのAARも作る `assembleDebug` を実行できます。このCodex環境ではAARの注釈抽出に必要なLint依存が不足しているため、上記のAPK指定で検証しています。

既存RokidVirtualであることを確認してインストールします。

```powershell
$adb = 'C:\Android\Sdk\platform-tools\adb.exe'
& $adb -s emulator-5554 shell getprop ro.boot.qemu.avd_name
& $adb -s emulator-5554 install -r app/build/outputs/apk/debug/app-debug.apk
& $adb -s emulator-5554 install -r apps/sample-writer/build/outputs/apk/debug/sample-writer-debug.apk
& $adb -s emulator-5554 install -r apps/sample-reader/build/outputs/apk/debug/sample-reader-debug.apk
& $adb -s emulator-5554 install -r apps/unauthorized/build/outputs/apk/debug/unauthorized-debug.apk
& $adb -s emulator-5554 shell am start -n com.nenkincortex.writer/com.nenkincortex.sample.SampleActivity
```

Readerはパッケージを `com.nenkincortex.reader`、未許可APKは `com.nenkincortex.unauthorized` に替えて起動できます。未許可APKのpingはSDKを通さず直接bindし、Androidの署名権限による拒否を確認します。

debug APKに含まれるIPC契約試験は、各サンプルの別UIDで8件ずつ実行します（検証中のサンプル画面は終了します）。

```powershell
& $adb -s emulator-5554 shell am instrument -w com.nenkincortex.writer/com.nenkincortex.sample.IpcInstrumentation
& $adb -s emulator-5554 shell am instrument -w com.nenkincortex.reader/com.nenkincortex.sample.IpcInstrumentation
```

コードの役割：`protocol`はAIDL契約、`hub-sdk`は接続とsuspend API、`app/.../ipc`はHubService、`sample-ui`は検証画面の共通コード、`apps/`はそれぞれ別APKの定義です。単体49件、IPC契約16件とエミュレーターでのライフサイクル・拒否・フォールバックを確認しました。詳細は [Hub API](docs/HUB_API.md) と [実施記録](docs/STATUS.md) を参照してください。

## Phase一覧

- [00 環境調査・固定](docs/phases/00_environment.md) — 実機: 不要
- [01 Hub UI・入力](docs/phases/01_hub_foundation.md) — 実機: 不要
- [02 WSL2サーバー](docs/phases/02_server_foundation.md) — 実機: 不要
- [03 AndroidとWSLの接続](docs/phases/03_network_connection.md) — 実機: 不要（実機LANは13）
- [04 Hub SDK / AIDL](docs/phases/04_hub_ipc.md) — 実機: 不要
- [05 共通記憶](docs/phases/05_shared_memory.md) — 実機: 不要
- [06 アプリ発見・起動](docs/phases/06_app_registry.md) — 実機: 不要
- [07 イベント配送](docs/phases/07_event_bus.md) — 実機: 不要
- [08 通常Web検索](docs/phases/08_web_search.md) — 実機: 不要
- [09 LLMと検索付き回答](docs/phases/09_llm_integration.md) — 実機: 不要
- [10 音声入力・意図解析](docs/phases/10_voice_command.md) — 実機: 一部（実機録音は13）
- [11 永続ジョブ・通知](docs/phases/11_async_notification.md) — 実機: 一部（実機通知は15）
- [12 読み取り専用Agent監視](docs/phases/12_agent_monitor.md) — 実機: 不要
- [13 RV101実機検証](docs/phases/13_hardware_probe.md) — 実機: 必須
- [14 他画面からHub起動](docs/phases/14_global_trigger.md) — 実機: 必須
- [15 割り込み表示](docs/phases/15_overlay.md) — 実機: 必須
- [16 性能・省電力・統合](docs/phases/16_optimization.md) — 実機: 必須
