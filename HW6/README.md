# HW6：背景音樂

以作業五（Thread / Handler / 進度條）為基礎，加入背景音樂：

- 背景工作執行時，用 `MediaPlayer` 循環播放音樂
- 工作完成、取消或關閉畫面時，停止播放並釋放資源

播放程式在 `app/src/main/java/com/example/hw6/MainActivity.kt` 的 `startMusic()` 與 `stopMusic()`，
音樂檔在 `app/src/main/res/raw/background_music.mp3`。

> 作業六原本在 2026-11-16 與作業五一起提交於 `HW5` 資料夾（commit `03fc4fd`），這裡整理成獨立專案。
