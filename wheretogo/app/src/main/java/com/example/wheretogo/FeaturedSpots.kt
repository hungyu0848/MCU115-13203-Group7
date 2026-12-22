package com.example.wheretogo

/**
 * Well-known places worth a trip, as a draft for the team to confirm. They come first in the suggestions,
 * and carry what the official dataset leaves out: how long to stay and, for some, the ticket price.
 *
 * To change the list, edit the lines below: 縣市|景點名稱|停留分鐘|全票票價|票價說明 (the last two are optional).
 * A name must be written exactly as the app shows it; FeaturedSpotsTest checks the format.
 * Prices were looked up on 2026-12-22; docs/RECOMMENDATION.md lists how reliable each source is.
 */
internal object FeaturedSpots {
    class Pick(val minutes: Int, val priceTwd: Int?, val priceNote: String?)

    private const val LIST = """
基隆市|和平島地質公園|90|120
基隆市|正濱漁港色彩屋|40
基隆市|阿根納造船廠|30
基隆市|國立海洋科技博物館|120|200
基隆市|潮境公園|60
基隆市|望幽谷|60
基隆市|情人湖公園|60
基隆市|外木山湖海灣|50
基隆市|白米甕砲台(荷蘭城)|40
基隆市|碧砂漁港|60
新北市|八斗子車站|20
新北市|九份老街|120
新北市|新北市立黃金博物館|90|80
新北市|黃金瀑布|20
新北市|陰陽海|20
新北市|水湳洞十三層遺址|30
新北市|無耳茶壺山步道|80
新北市|猴硐貓村|60
新北市|三貂嶺瀑布步道|120
新北市|南雅奇岩|30
新北市|鼻頭角步道|70
新北市|龍洞灣岬步道|70
新北市|三貂角燈塔|40
新北市|福隆海水浴場|60
新北市|不厭亭|30
新北市|虎豹潭|50
新北市|十分瀑布公園|60
新北市|十分老街|60
新北市|平溪老街|50
新北市|菁桐老街|50
新北市|野柳地質公園|90|120
新北市|金山老街(金包里老街)|60
新北市|朱銘美術館|120|350
新北市|老梅綠石槽|40
新北市|富貴角|50
新北市|白沙灣海水浴場|50
新北市|淺水灣海濱公園|50
新北市|淡水老街|90
新北市|淡水漁人碼頭(淡二漁港)|60
新北市|紅毛城園區(新北市立淡水古蹟博物館)|60|80
新北市|八里(渡船頭)老街|50
新北市|新北市立十三行博物館|70
新北市|三峽老街|70
新北市|新北市立鶯歌陶瓷博物館|90|80
新北市|鶯歌老街|60
新北市|新北市美術館|80
新北市|林本源園邸|60|80
新北市|碧潭風景區|50
新北市|烏來老街|60
新北市|內洞國家森林遊樂區|100
新北市|深坑老街|60
新北市|坪林老街|50
新北市|翡翠茶園|40
臺北市|國立故宮博物院|120|150|國人憑身分證件 150 元，一般全票 350 元
臺北市|國立臺灣科學教育館|120|120
臺北市|國立臺灣博物館|70|30
臺北市|國立臺灣博物館_鐵道部園區|80|100
臺北市|臺北市立美術館|90|30
臺北市|華山1914文化創意產業園區|70
臺北市|大稻埕街區_迪化街店屋|70
臺北市|艋舺龍山寺|40
臺北市|臺北市鄉土教育中心_剝皮寮歷史街區|50
臺北市|寶藏巖國際藝術村|50
臺北市|南港山系_象山親山步道|70
臺北市|貓空樟樹步道|70
臺北市|竹子湖|60
臺北市|陽明山國家公園_冷水坑|50
臺北市|擎天崗|70
臺北市|陽明山溫泉區_小油坑|30
臺北市|士林觀光夜市|90
臺北市|饒河街觀光夜市|80
桃園市|大溪老街|80
桃園市|慈湖紀念雕塑公園|50
桃園市|大溪老茶廠|70
桃園市|石門水庫|80
桃園市|小烏來天空步道|60|50
桃園市|角板山行館|70
桃園市|東眼山國家森林遊樂區|120|100|假日全票 100 元，平日 80 元
桃園市|三坑老街|40
桃園市|永安漁港|60
桃園市|竹圍漁港|50
桃園市|草漯沙丘地質公園|50
桃園市|白沙岬燈塔|40
桃園市|新屋綠色走廊|50
桃園市|Xpark 八景島水族館|120|600
桃園市|馬祖新村眷村文創園區|60
桃園市|八德埤塘自然生態公園|50
桃園市|虎頭山環保公園|40
桃園市|桃園忠烈祠暨神社文化園區|40
桃園市|中壢觀光夜市|80
新竹縣|內灣老街|80
新竹縣|北埔老街|70
新竹縣|湖口老街|60
新竹縣|綠世界生態農場|150|480
新竹縣|峨眉湖環湖步道|60
新竹縣|關西老街|50
新竹市|新竹漁港|60
新竹市|新竹都城隍廟|50
新竹市|新竹市立動物園|90|50
新竹市|香山濕地賞蟹步道|50
新竹市|青青草原|60
宜蘭縣|宜蘭傳藝園區|150|150
宜蘭縣|蘭陽博物館|90|100
宜蘭縣|五峰旗風景區|80
宜蘭縣|林美石磐步道|80
宜蘭縣|湯圍溝溫泉公園(湯圍風呂)|50
宜蘭縣|外澳海灘|60
宜蘭縣|羅東林業文化園區|70
宜蘭縣|羅東觀光夜市|80
宜蘭縣|梅花湖風景區|60
宜蘭縣|豆腐岬遊憩區|50
宜蘭縣|太平山國家森林遊樂區|180|200
"""

    val picks: Map<Pair<String, String>, Pick> = LIST.trim().lines().associate { line ->
        val part = line.split('|')
        val price = part.getOrNull(3)?.toInt()
        (part[0] to part[1]) to Pick(part[2].toInt(), price, part.getOrNull(4) ?: price?.let { "全票 $it 元" })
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
    val price = pick?.priceTwd?.takeIf { !feeKnown }
    return copy(
        visitMinutes = if (known.estimatedStay) pick?.minutes ?: kind.stayMinutes else visitMinutes,
        admissionTwd = price ?: admissionTwd,
        feeKnown = feeKnown || price != null,
        // Tourism factories and museums are often filed under scenery; nobody asking for nature wants one.
        preferences = when (kind) {
            SpotKind.FACTORY -> preferences - SCENERY - PlacePreference.PHOTOGRAPHY
            SpotKind.MUSEUM -> preferences - SCENERY
            else -> preferences
        },
        details = if (price == null) known else known.copy(feeNote = pick.priceNote)
    )
}

private val SCENERY = setOf(PlacePreference.NATURE, PlacePreference.OUTDOORS)
