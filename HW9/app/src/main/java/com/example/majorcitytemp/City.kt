package com.example.majorcitytemp

/**
 * 下拉選單中的一個城市。
 * 用經緯度查詢而不用城市名稱，避免同名地點（例如 Taoyuan、Hsinchu）查到別的地方。
 */
data class City(val name: String, val lat: Double, val lon: Double) {
    // Spinner 的 ArrayAdapter 會用 toString() 當作顯示文字
    override fun toString() = name
}

/** 全台 20 個縣市；縣的座標取縣治所在地。 */
val TAIWAN_CITIES = listOf(
    City("Taipei 台北市", 25.0375, 121.5637),
    City("New Taipei 新北市", 25.0120, 121.4657),
    City("Taoyuan 桃園市", 24.9937, 121.3010),
    City("Hsinchu 新竹市", 24.8066, 120.9686),
    City("Miaoli 苗栗縣 (苗栗市)", 24.5602, 120.8214),
    City("Taichung 台中市", 24.1618, 120.6469),
    City("Changhua 彰化縣 (彰化市)", 24.0755, 120.5445),
    City("Nantou 南投縣 (南投市)", 23.9026, 120.6905),
    City("Yunlin 雲林縣 (斗六市)", 23.7092, 120.5410),
    City("Chiayi 嘉義市", 23.4813, 120.4536),
    City("Tainan 台南市", 22.9922, 120.1850),
    City("Kaohsiung 高雄市", 22.6210, 120.3120),
    City("Pingtung 屏東縣 (屏東市)", 22.6830, 120.4880),
    City("Yilan 宜蘭縣 (宜蘭市)", 24.7570, 121.7530),
    City("Hualien 花蓮縣 (花蓮市)", 23.9910, 121.6200),
    City("Taitung 台東縣 (台東市)", 22.7554, 121.1500),
    City("Keelung 基隆市", 25.1317, 121.7445),
    City("Penghu 澎湖縣 (馬公市)", 23.5700, 119.5660),
    City("Jinmen 金門縣 (金城鎮)", 24.4368, 118.3186),
    City("Lianjiang 連江縣 (南竿)", 26.1579, 119.9519),
)
