# HW7 加分題：台北 101 到台北車站的路線

在 Google 地圖上畫出台北 101 到台北車站的路線，並用下方三個按鈕（開車、走路、單車）切換交通方式。開啟 App 時預設顯示走路路線。

## 執行方式

1. 在 Google Cloud Console 的同一個專案啟用 **Maps SDK for Android** 和 **Directions API**。
2. 用 Android Studio 開啟這個資料夾，在 `local.properties` 加上一行：

   ```
   MAPS_API_KEY=你的金鑰
   ```

   建置時會自動填入 `AndroidManifest.xml` 的 `com.google.android.geo.API_KEY`。`local.properties` 不會被 commit，金鑰不會外流。
3. Build and Run。

## 程式說明

- `MainActivity.kt`：地圖、標記、三個按鈕，切換時先清掉舊路線再畫新的紅線
- `RouteService.kt`：呼叫 Directions API 並解碼路線
- `RouteServiceTest.kt`：單元測試，執行 `./gradlew testDebugUnitTest`

作業講義的 `com.google.maps.android:maps-services:2.2.0` 在 Maven 上不存在，這裡改用正確的 `com.google.maps:google-maps-services:2.2.0`，並加上提供 `PolyUtil` 的 `com.google.maps.android:android-maps-utils`。
