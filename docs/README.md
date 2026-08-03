# 開発ドキュメント

企画書をもとにした、仮想ペット見守りアプリの開発ドキュメントです。

## ドキュメント一覧

- [要件定義](requirements.md)：目的、利用者、機能要件、MVPの範囲
- [アーキテクチャ](architecture.md)：アプリ、Firebase、データ構造、処理フロー
- [評価計画](evaluation.md)：3週間の実験、ログ指標、インタビュー項目
- [開発計画](development-plan.md)：15週の予定、役割分担、完了条件
- [セキュリティ方針](security.md)：認証、Firestoreルール、個人情報、運用上の注意
- [Firebase Authentication実装](firebase-auth.md)：Firebase設定、ログイン、デモモードの確認方法

## 推奨する読み方

1. [要件定義](requirements.md)で、何を作るかを確認する
2. [アーキテクチャ](architecture.md)で、どのように作るかを確認する
3. [開発計画](development-plan.md)で、誰がいつ作るかを確認する
4. [評価計画](evaluation.md)で、実験で何を確かめるかを確認する
5. Firebase接続時に[Firebase Authentication実装](firebase-auth.md)と[セキュリティ方針](security.md)を確認する

設計が変わった場合は、実装だけでなく該当するドキュメントも更新します。
