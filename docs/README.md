# 開発ドキュメント

企画書をもとにした、仮想ペット見守りアプリの開発ドキュメントです。

## ドキュメント一覧

- [要件定義](requirements.md)：目的、利用者、機能要件、MVPの範囲
- [アーキテクチャ](architecture.md)：アプリ、Firebase、データ構造、処理フロー
- [評価計画](evaluation.md)：3週間の実験、ログ指標、インタビュー項目
- [開発計画](development-plan.md)：15週の予定、役割分担、完了条件
- [セキュリティ方針](security.md)：認証、Firestoreルール、個人情報、運用上の注意
- [Firebase Authentication実装](firebase-auth.md)：Firebase設定、ログイン、デモモードの確認方法
- [Firebase Firestore実装](firebase-firestore.md)：careEvents保存、招待コード、ルール
- [改訂スケジュール（2026-09）](schedule-2026-09.md)：9月以降の週次計画、マイルストーン、Issue一覧
- [実装設計図 v2](architecture-v2.md)：現行コードからの変更点、データモデルv2、ルール権限表、Functions設計
- [ペットの絵](ui-proposal/characters/)：6 種×2 段階と卵の SVG、アプリ用の絵への変換 `to_vector.py`
- [部屋の小物](ui-proposal/room-items/)：ペットが見つけてくる小物 6 個の SVG、アプリ用の絵への変換 `to_vector.py`（決定 D9）
- [決定記録](decisions.md)：設計上の決定と理由（D1〜）
- [満たしたい条件と提案の判定](design-principles.md)：守る条件 P1〜P11、判定の 8 問、班のフィードバックの判定記録
- [配布と障害把握](release.md)：Crashlytics、App Distribution、リリース署名
- [受け入れ条件チェックリスト](acceptance-checklist.md)：requirements.md §6 の確認手順と結果
- [電池・通知・オフライン試験](test-battery-notification.md)：放置試験、通知到達、オフライン復帰
- [ドッグフーディング](dogfooding.md)：実験前 3 日間の班内試用、観点、不具合の重大度
- [実験キット](experiment-kit/README.md)：参加者向け説明書、同意書のひな形、セットアップ手順、サポート窓口、運用手順

## 推奨する読み方

1. [要件定義](requirements.md)で、何を作るかを確認する
2. [アーキテクチャ](architecture.md)で、どのように作るかを確認する
3. [開発計画](development-plan.md)で、誰がいつ作るかを確認する
4. [評価計画](evaluation.md)で、実験で何を確かめるかを確認する
5. Firebase接続時に[Firebase Authentication実装](firebase-auth.md)と[セキュリティ方針](security.md)を確認する

設計が変わった場合は、実装だけでなく該当するドキュメントも更新します。
