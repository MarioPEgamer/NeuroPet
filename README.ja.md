# NeuroPet

**[English](README.md#english)** ・ **[繁體中文](README.md#繁體中文)** ・ **[简体中文](README.md#简体中文)** ・ **日本語**

Neuro、Evil、Vedal のデスクトップペットです（ファン制作・非公式）。

**[最新版をダウンロード](https://github.com/Weiwei1129/NeuroPet/releases/latest)**

## 初めてインストールする場合（Windows 10 / 11）

1. `NeuroPet_lite.zip`（527 MB）をダウンロードし、任意のフォルダに解凍します。Windows 標準の展開機能で問題ありません。
2. `NeuroPet` フォルダを開き、`Start.bat` をダブルクリックします。
3. 初回起動時に開くウィンドウで「インストール」を押すと、小規模言語モデル（本格的な会話用）とリアルタイム音声（各約 1 GB）を追加できます。これらをインストールしなくても動作し、収録済みのセリフや歌には音声が付いています。

## すでに導入済みでアップデートする場合

v2026.12.29 以降では、新しいバージョンが出るとデスクトップペットが自動で知らせてくれます。「今すぐ更新」を押すだけでアップデートが完了します。手動で確認したい場合は、右クリック → 設定 → 基本 →「更新を確認」から行えます。

v2026.12.28 または v2026.12.28-2 をお使いの場合は、今回だけ手動でアップデートしてください。`NeuroPet_update.zip`（17 MB）をダウンロードし、中にある `README 怎麼更新 How to update.txt` の手順（ペットを終了 → zip を解凍 → 元の `NeuroPet` フォルダにファイルをコピーして上書き）に従って更新します。設定・記憶・プレイリストはそのまま保持されます。それより古いバージョンの場合は、`NeuroPet_lite.zip` をダウンロードしてください。

## ガイド・説明

- [操作ガイド](https://github.com/Weiwei1129/NeuroPet/blob/main/操作說明.txt)（中国語）：ダウンロード、インストール、遊び方、アップデート、トラブルシューティング
- オリジナル楽曲 14 曲を初期収録：右クリック → 歌う
- [楽曲追加ガイド](https://github.com/Weiwei1129/NeuroPet/blob/main/放歌說明.txt)（中国語）：曲の追加方法とファイル名の付け方

## クレジット・謝辞

- UI イラスト：[ChaosFerret『Neuro and Evil』](https://www.deviantart.com/chaosferret/art/Neuro-and-Evil-1003510649)（CC BY 3.0）、その他は Paccha 氏のスプライトをもとに作成
- キャラクタースプライト：[Paccha](https://linktr.ee/paccha_)（Neuron、Eviling、Weuron）、[Moneka](https://linktr.ee/monikaphobia)（Tuteling、Vedaling）
- ベース・参考プロジェクト：[NeurolingsCE-Qt](https://github.com/qingchenyouforcc/NeurolingsCE-Qt)（轻尘呦）、[web-mascot](https://github.com/CommentOut64/web-mascot)（CommentOut64）、[Shijima-Qt](https://github.com/pixelomer/Shijima-Qt)（pixelomer）
- エンジン：[Shimeji-ee](https://kilkakon.com/shimeji)（Kilkakon）、[Shimeji](http://www.group-finity.com/Shimeji/)（Group Finity）
- スペシャルサンクス：[CommentOut64](https://github.com/CommentOut64)（@comment_out）— 本アプリで使用している音声エンジン NeoTTS の開発および Baidu Netdisk へのアップロード支援
- 音声：[NeoTTS](https://github.com/CommentOut64/neo-tts)（CommentOut64）、[GPT-SoVITS](https://github.com/RVC-Boss/GPT-SoVITS)（RVC-Boss）、音声モデル XiaoYuanAI
- コード作成支援：Claude（Anthropic 社の AI アシスタント）

完全な一覧：[ライセンスと出典](https://github.com/Weiwei1129/NeuroPet/blob/main/授權與來源.md)

## ライセンス

- **コード**（本プロジェクトで新規作成・改変した部分）：[GPL-3.0](LICENSE)。エンジンおよびビルド手順を含む完全なソースコードは [`source`](source) フォルダにあります
- **キャラクタースプライト**およびそれらをもとに改変した画像：[CC BY-NC-SA 4.0](licenses/art_CC-BY-NC-SA-4.0.txt)（**商用利用不可**）
- **ウィンドウ内のイラスト**：ChaosFerret 氏の作品は [CC BY 3.0](https://creativecommons.org/licenses/by/3.0/)、Paccha 氏のスプライトをもとに作成したものは CC BY-NC-SA 4.0

パッケージ全体について、販売および商用利用は禁止されています。再配布する場合はクレジットとライセンス情報を残し、公式版であるかのように見せないでください。本作は非公式のファン作品であり、Vedal とは無関係です。ご自身の作品が含まれており削除を希望される場合は、Issue を作成してお知らせください。
