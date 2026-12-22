package com.example.wheretogo

/** What a visit feels like, so a trip does not string together five parks. */
internal enum class SpotKind(names: String) {
    FACTORY("觀光工廠|夢工場|夢工廠|文具|蠟筆|彩筆|共和國|卡司|體驗館|知識館|食館"),
    FOOD("夜市|老街|市場|漁市|美食|商圈|酒莊|酒廠|茶廠|餅|糕|巧克力|咖啡|米粉"),
    TRAIL("步道|古道|登山|林道|稜線"),
    WATER("瀑布|溪$|溪口|湖|潭|埤|水庫|海灣|海灘|沙灘|沙灣|漁港|海岸|濕地|碼頭|冷泉|溫泉|岬|角$"),
    TEMPLE("宮$|廟|寺|祠|教堂|教會|聖母|神社"),
    MUSEUM("博物|美術|紀念館|文物|故居|文化館|展示館|陳列館|藝文|科學|藝術"),
    HERITAGE("古厝|洋樓|車站|橋|砲台|遺址|宿舍|文創|園區|老屋|聚落|眷村"),
    FARM("農場|農園|牧場|休閒農業|花園|茶園|莊園"),
    PARK("公園|綠地|廣場|森林"),
    OTHER("");

    private val pattern = Regex(names)

    companion object {
        fun of(spot: LocalAttraction): SpotKind {
            val name = spot.location.name
            return entries.firstOrNull { it != OTHER && it.pattern.containsMatchIn(name) } ?: OTHER
        }
    }
}
