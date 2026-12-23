package com.example.wheretogo

/**
 * Well-known places worth a trip. They come first in the suggestions,
 * and carry what the official dataset leaves out: how long to stay and, for some, the ticket price.
 *
 * To change the list, edit the lines below: 縣市|景點名稱|停留分鐘|全票票價|票價說明 (the last two are optional).
 * 0 is a free place: an old street, harbour, trail and the like. Leave the price out when it is not known.
 * A name must be written exactly as the app shows it; FeaturedSpotsTest checks the format.
 * Places and prices were checked on 2026-12-23; docs/RECOMMENDATION.md lists how reliable each source is.
 */
internal object FeaturedSpots {
    class Pick(val minutes: Int, val priceTwd: Int?, val priceNote: String?)

    private const val LIST = """
基隆市|和平島地質公園|90|120
基隆市|正濱漁港色彩屋|40
基隆市|阿根納造船廠|30
基隆市|國立海洋科技博物館|120|200
基隆市|潮境公園|60|0
基隆市|望幽谷|60
基隆市|情人湖公園|60|0
基隆市|外木山湖海灣|50|0
基隆市|白米甕砲台(荷蘭城)|40
基隆市|碧砂漁港|60|0
新北市|八斗子車站|20
新北市|九份老街|120|0
新北市|新北市立黃金博物館|90|80
新北市|黃金瀑布|20
新北市|陰陽海|20|0
新北市|水湳洞十三層遺址|30|0
新北市|猴硐貓村|60|0
新北市|三貂嶺瀑布步道|120|0
新北市|南雅奇岩|30
新北市|鼻頭角步道|70
新北市|龍洞灣岬步道|70
新北市|福隆海水浴場|60|220|全票 220 元；海泳只到 10/20，冬季收費請看官網
新北市|不厭亭|30|0
新北市|虎豹潭|50|0
新北市|十分瀑布公園|60|0
新北市|十分老街|60|0
新北市|平溪老街|50|0
新北市|菁桐老街|50|0
新北市|野柳地質公園|90|120
新北市|金山老街(金包里老街)|60|0
新北市|朱銘美術館|120|350
新北市|老梅綠石槽|40|0
新北市|富貴角|50|0
新北市|白沙灣海水浴場|50|0
新北市|淺水灣海濱公園|50|0
新北市|淡水老街|90|0
新北市|淡水漁人碼頭(淡二漁港)|60|0
新北市|紅毛城園區(新北市立淡水古蹟博物館)|60|80
新北市|八里(渡船頭)老街|50|0
新北市|新北市立十三行博物館|70|80|全票 80 元，新北市民免費
新北市|三峽老街|70|0
新北市|新北市立鶯歌陶瓷博物館|90|80
新北市|鶯歌老街|60|0
新北市|新北市美術館|80|100|展覽全票 100 元，戶外園區免費
新北市|林本源園邸|60|80
新北市|碧潭風景區|50|0
新北市|烏來老街|60|0
新北市|內洞國家森林遊樂區|100|80|假日全票 80 元，平日 65 元
新北市|深坑老街|60|0
新北市|坪林老街|50|0
臺北市|國立故宮博物院|120|150|國人憑身分證件 150 元，一般全票 350 元
臺北市|國立臺灣科學教育館|120|120
臺北市|國立臺灣博物館|70|30
臺北市|國立臺灣博物館_鐵道部園區|80|100
臺北市|臺北市立美術館|90|30
臺北市|華山1914文化創意產業園區|70|0
臺北市|大稻埕街區_迪化街店屋|70|0
臺北市|艋舺龍山寺|40|0
臺北市|臺北市鄉土教育中心_剝皮寮歷史街區|50|0
臺北市|寶藏巖國際藝術村|50|0
臺北市|南港山系_象山親山步道|70|0
臺北市|貓空樟樹步道|70|0
臺北市|竹子湖|60|0
臺北市|陽明山國家公園_冷水坑|50|0
臺北市|擎天崗|70|0
臺北市|陽明山溫泉區_小油坑|30|0
臺北市|士林觀光夜市|90|0
臺北市|饒河街觀光夜市|80|0
桃園市|大溪老街|80|0
桃園市|慈湖紀念雕塑公園|50|0
桃園市|大溪老茶廠|70
桃園市|石門水庫|80|50|機車每輛 50 元，小客車 120 元，步行免費
桃園市|小烏來天空步道|60|50
桃園市|角板山行館|70|0
桃園市|東眼山國家森林遊樂區|120|100|假日全票 100 元，平日 80 元
桃園市|三坑老街|40|0
桃園市|永安漁港|60|0
桃園市|竹圍漁港|50|0
桃園市|草漯沙丘地質公園|50|0
桃園市|白沙岬燈塔|40|0
桃園市|新屋綠色走廊|50|0
桃園市|Xpark 八景島水族館|120|600
桃園市|馬祖新村眷村文創園區|60|0
桃園市|八德埤塘自然生態公園|50|0
桃園市|虎頭山環保公園|40|0
桃園市|桃園忠烈祠暨神社文化園區|40|0
桃園市|中壢觀光夜市|80|0
新竹縣|內灣老街|80|0
新竹縣|北埔老街|70|0
新竹縣|湖口老街|60|0
新竹縣|綠世界生態農場|150|480
新竹縣|峨眉湖環湖步道|60|0
新竹縣|關西老街|50|0
新竹市|新竹漁港|60|0
新竹市|新竹都城隍廟|50|0
新竹市|新竹市立動物園|90|50
新竹市|香山濕地賞蟹步道|50|0
新竹市|青青草原|60|0
宜蘭縣|宜蘭傳藝園區|150|150
宜蘭縣|蘭陽博物館|90|100
宜蘭縣|五峰旗風景區|80|0
宜蘭縣|林美石磐步道|40|0
宜蘭縣|湯圍溝溫泉公園(湯圍風呂)|50|0
宜蘭縣|外澳海灘|60|0
宜蘭縣|羅東林業文化園區|70|0
宜蘭縣|羅東觀光夜市|80|0
宜蘭縣|梅花湖風景區|60|0
宜蘭縣|豆腐岬遊憩區|50
宜蘭縣|太平山國家森林遊樂區|180|200|假日全票 200 元，平日 150 元
"""

    /** Tickets of places that are not recommended by themselves: 縣市|景點名稱|全票票價|票價說明 (optional). */
    private const val OTHER_PRICES = """
新北市|滿月圓國家森林遊樂區|100|假日全票 100 元，平日 80 元
桃園市|拉拉山國家森林遊樂區|150
新北市|小白宮(新北市立淡水古蹟博物館)|80|與紅毛城、滬尾礮臺同一張票
新北市|滬尾礮臺(新北市立淡水古蹟博物館)|80|與紅毛城、小白宮同一張票
新北市|烏來台車|50|單程全票 50 元
新北市|烏來觀光台車|50|單程全票 50 元
新北市|世界宗教博物館|200|常設展全票 200 元
臺北市|長榮海事博物館|200
臺北市|臺北自來水園區|180|假日全票 180 元，平日 160 元
宜蘭縣|宜蘭設治紀念館|30
新竹市|玻璃工藝博物館|50
宜蘭縣|龜山島|100|登島費用 100 元，船票另計
宜蘭縣|長埤湖風景區|0|湖區免費，園內主題樂園另收費
臺北市|陽明書屋|80
新北市|雲仙樂園|300|假日全票 300 元，平日 250 元，含纜車
新北市|野柳海洋世界|480
新北市|新北市坪林茶業博物館|80
桃園市|小人國|1050
新竹縣|六福村主題遊樂園|1400
新竹縣|小叮噹科學主題樂園|760
新竹縣|山上人家森林農場|200
桃園市|羊世界牧場|100
臺北市|台北當代藝術館|100
臺北市|臺北市立兒童新樂園|30|入園全票 30 元，設施另計
臺北市|台北101|600|觀景台全票 600 元，不上樓免費
宜蘭縣|棲蘭森林遊樂區|130
宜蘭縣|蘇澳冷泉|120|大眾池全票 120 元
宜蘭縣|太平山蹦蹦車|80|局部行駛，全票 80 元
"""

    private fun note(price: Int?, text: String?) = text ?: price?.takeIf { it > 0 }?.let { "全票 $it 元" }

    val picks: Map<Pair<String, String>, Pick> = LIST.trim().lines().associate { line ->
        val part = line.split('|')
        val price = part.getOrNull(3)?.toInt()
        (part[0] to part[1]) to Pick(part[2].toInt(), price, note(price, part.getOrNull(4)))
    }

    /** Price and wording for places the official list leaves open. */
    val prices: Map<Pair<String, String>, Pair<Int, String?>> =
        picks.mapNotNull { (key, pick) -> pick.priceTwd?.let { key to (it to pick.priceNote) } }.toMap() +
            OTHER_PRICES.trim().lines().associate { line ->
                val part = line.split('|')
                (part[0] to part[1]) to (part[2].toInt() to note(part[2].toInt(), part.getOrNull(3)))
            }

    fun find(city: String, name: String): Pick? = picks[city to name]
}

/**
 * Fills in what the dataset does not say. Official values always win:
 * only an estimated stay and an unknown price are replaced.
 */
internal fun LocalAttraction.completed(): LocalAttraction {
    val known = details ?: return this
    val pick = FeaturedSpots.find(city, location.name)
    val price = FeaturedSpots.prices[city to location.name]?.takeIf { !feeKnown }
    return copy(
        visitMinutes = if (known.estimatedStay) pick?.minutes ?: kind.stayMinutes else visitMinutes,
        admissionTwd = price?.first ?: admissionTwd,
        feeKnown = feeKnown || price != null,
        // Tourism factories and museums are often filed under scenery; nobody asking for nature wants one.
        preferences = when (kind) {
            SpotKind.FACTORY -> preferences - SCENERY - PlacePreference.PHOTOGRAPHY
            SpotKind.MUSEUM -> preferences - SCENERY
            else -> preferences
        },
        details = if (price == null) known else known.copy(feeNote = price.second ?: known.feeNote)
    )
}

private val SCENERY = setOf(PlacePreference.NATURE, PlacePreference.OUTDOORS)
