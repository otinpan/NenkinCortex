# NenkinCortex — 実装仕様書セット
2026-12-02 / v0.1 設計案

既存のWindows Androidプロジェクトへこのセットをコピーする。既存AGENTS.mdがある場合は上書きせず統合する。WSL2側のサーバーリポジトリにも docs を同期する（API変更は双方で同じ版を使用）。

開始順序: [全体仕様](docs/SPECIFICATION.md) → [アーキテクチャ](docs/ARCHITECTURE.md) → [Phase 00](docs/phases/00_environment.md)。USB到着時は途中でも [Phase 13](docs/phases/13_hardware_probe.md) の調査を先行する。各Phaseは実装・試験・記録の単位であり、未検証の実機機能を完成扱いしない。

- [Hub API](docs/HUB_API.md) / [Server API](docs/SERVER_API.md) / [記憶モデル](docs/MEMORY_MODEL.md)
- [セキュリティ](docs/SECURITY.md) / [実機・資料](docs/HARDWARE.md) / [進捗](docs/STATUS.md)

エージェントへの初回指示例: 「AGENTS.md と docs/SPECIFICATION.md、docs/phases/00_environment.md を読み、既存構成を調査して Phase 00 のみ実行してください。完了条件を検証し STATUS.md に結果を記録してください。実機はUSB未到着のため操作しないこと。」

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
