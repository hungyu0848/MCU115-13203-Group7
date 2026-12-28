# HW9：Major City Weather

從下拉選單選擇台灣的縣市（共 20 個），按下 **Get Weather** 後以對話框顯示目前的氣溫與濕度。
資料來源為 [OpenWeatherMap](https://openweathermap.org/current)。

## 執行前設定

1. 到 OpenWeatherMap 註冊並取得免費的 API Key（新的 Key 可能要等一段時間才會生效）。
2. 在 `HW9/local.properties` 加上一行：

   ```properties
   OPENWEATHER_API_KEY=你的API Key
   ```

3. 用 Android Studio 開啟 `HW9` 資料夾，Sync 後執行。

`local.properties` 已列在 `.gitignore`，API Key 不會被上傳。
