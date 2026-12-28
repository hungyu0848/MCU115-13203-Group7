# HW11 - ML Kit 翻譯 App

以 Google 的 ML Kit Translation 範例為基礎完成的離線翻譯 App，入口畫面可以選擇 Java 版或 Kotlin 版。

## 功能

* 輸入文字後即時翻譯，預設為英文翻中文
* 選擇來源與目標語言，並可一鍵交換
* 下載、刪除語言模型，並顯示目前已下載的模型

第一次使用某個語言時需要網路來下載模型，下載完成後就能離線翻譯。

## 對原始範例的修改

* 補上範例缺少的 `internal/chooserx` 模組（入口選單畫面）
* 建置工具更新為 Gradle 8.7、AGP 8.5.0、Kotlin 1.9.0，移除已停用的 jcenter 與 kotlin-android-extensions
* 介面改為中文，語言選單改為顯示完整語言名稱
* 修正快速輸入時，較舊的翻譯結果可能蓋掉新結果
* 修正翻譯未完成就按交換時，「翻譯中…」被當成原文
* 修正畫面更新下載按鈕狀態時，誤觸發下載或刪除模型
* 翻譯或下載失敗時顯示錯誤訊息，不再停在「翻譯中…」

## 執行方式

用 Android Studio 開啟 `HW11` 資料夾，同步後執行 `app`（需 Android 7.0 以上）。

## License

Copyright 2020 Google, Inc.

Licensed to the Apache Software Foundation (ASF) under one or more contributor
license agreements.  See the NOTICE file distributed with this work for
additional information regarding copyright ownership.  The ASF licenses this
file to you under the Apache License, Version 2.0 (the "License"); you may not
use this file except in compliance with the License.  You may obtain a copy of
the License at

  http://www.apache.org/licenses/LICENSE-2.0

Unless required by applicable law or agreed to in writing, software
distributed under the License is distributed on an "AS IS" BASIS, WITHOUT
WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.  See the
License for the specific language governing permissions and limitations under
the License.
