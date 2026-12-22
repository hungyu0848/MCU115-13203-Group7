package com.example.wheretogo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TicketPriceTest {
    @Test fun readsTheOrdinaryAdultTicketFromOfficialWording() {
        mapOf(
            "全票300元、優惠(滿6足歲) / 學生票250元" to 300,
            "全票(3歲(含)以上至70歲以下一般民眾)：200元(全館抵消費)" to 200,
            "成人票：每張售價100元。優待票：每張售價50元。" to 100,
            "普通票：NT$300(於館內消費滿NT$200可折抵NT$100)" to 300,
            "全票及套票均含100元滿百折抵劵可使用。 全票 500元 限定優惠價450元" to 500,
            "全票：每人 NT$350(含導覽)" to 350,
            "門票：80元/人" to 80,
            "1.每人NT.100/人，送抵用卷NT.100可折抵購物消費" to 100,
            "入場費100（含茶水）；針對6歲以下幼童半價優惠" to 100,
            "NT$300" to 300,
        ).forEach { (text, price) -> assertEquals(text, price, TicketPrice.read(text)) }
    }

    @Test fun unclearOrConditionalPricesStayUnknown() {
        listOf(
            "半日遊+鋼琴模型DIY每人200元半日遊+直笛DIY每人230元",
            "導覽每人650元，東南亞移民餐桌每人1200元",
            "平日：20人內皆收費NT$2,000，每多1人加收NT$100；假日：每人NT$100",
            "登島有環境清潔維護費，合計收取100元。行程費用則依旅行社而定。",
            "演出票價$500~$1500",
            "依官網說明",
        ).forEach { assertNull(it, TicketPrice.resolve(it, emptyList(), free = false)) }
    }

    @Test fun aListedChargeWinsOverTheFreeFlag() {
        assertEquals(300, TicketPrice.resolve("全票300元", emptyList(), free = true))
        assertEquals(150, TicketPrice.resolve("", listOf("全票" to 150, "優惠票" to 100, "免費票" to 0), free = true))
        assertNull(TicketPrice.resolve("", listOf("登島費" to 100, "半價票" to 50), free = true))
        assertEquals(0, TicketPrice.resolve("", emptyList(), free = true))
        assertEquals(0, TicketPrice.resolve("免費參觀，餐飲另計", emptyList(), free = false))
        assertNull(TicketPrice.resolve("", emptyList(), free = false))
    }
}
