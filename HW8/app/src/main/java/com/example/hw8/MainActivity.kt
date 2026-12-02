package com.example.hw8

import android.content.ContentValues
import android.database.sqlite.SQLiteConstraintException
import android.database.sqlite.SQLiteDatabase
import android.os.Bundle
import android.widget.*
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat

class MainActivity : AppCompatActivity() {
    private val items = ArrayList<String>()
    private lateinit var adapter: ArrayAdapter<String>
    private lateinit var helper: MyDBHelper
    private lateinit var db: SQLiteDatabase
    private lateinit var brand: EditText
    private lateinit var model: EditText
    private lateinit var year: EditText
    private lateinit var price: EditText

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_main)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }
        brand = findViewById(R.id.edBrand)
        model = findViewById(R.id.edModel)
        year = findViewById(R.id.edYear)
        price = findViewById(R.id.edPrice)
        helper = MyDBHelper(this)
        db = helper.writableDatabase
        adapter = ArrayAdapter(this, android.R.layout.simple_list_item_1, items)
        findViewById<ListView>(R.id.listView).adapter = adapter
        findViewById<Button>(R.id.btnInsert).setOnClickListener {
            val values = readValues() ?: return@setOnClickListener
            try {
                db.insertOrThrow("myTable", null, values)
                showToast("新增成功")
                clearInputs()
                queryCars()
            } catch (e: SQLiteConstraintException) {
                showToast("新增失敗：此廠牌已存在")
            }
        }
        findViewById<Button>(R.id.btnUpdate).setOnClickListener {
            val values = readValues() ?: return@setOnClickListener
            val key = brand.text.toString().trim()
            values.remove("brand")
            val count = db.update("myTable", values, "brand = ?", arrayOf(key))
            showToast(if (count > 0) "修改成功" else "找不到此廠牌")
            if (count > 0) clearInputs()
            queryCars()
        }
        findViewById<Button>(R.id.btnDelete).setOnClickListener {
            val key = brand.text.toString().trim()
            if (key.isEmpty()) {
                showToast("請輸入要刪除的廠牌")
                return@setOnClickListener
            }
            val count = db.delete("myTable", "brand = ?", arrayOf(key))
            showToast(if (count > 0) "刪除成功" else "找不到此廠牌")
            if (count > 0) clearInputs()
            queryCars()
        }
        findViewById<Button>(R.id.btnQuery).setOnClickListener {
            val key = brand.text.toString().trim()
            val count = queryCars(key.ifEmpty { null })
            showToast("共有 ${count} 筆資料")
        }
        queryCars()
    }

    private fun readValues(): ContentValues? {
        val brandText = brand.text.toString().trim()
        val modelText = model.text.toString().trim()
        val yearNumber = year.text.toString().trim().toIntOrNull()
        val priceNumber = price.text.toString().trim().toLongOrNull()
        if (brandText.isEmpty() || modelText.isEmpty() || year.text.isNullOrBlank() || price.text.isNullOrBlank()) {
            showToast("欄位請勿留空")
            return null
        }
        if (yearNumber == null || yearNumber <= 0 || priceNumber == null || priceNumber < 0) {
            showToast("請輸入有效的年份及價格")
            return null
        }
        return ContentValues().apply {
            put("brand", brandText)
            put("model", modelText)
            put("year", yearNumber)
            put("price", priceNumber)
        }
    }

    private fun queryCars(key: String? = null): Int {
        items.clear()
        db.query("myTable", arrayOf("brand", "model", "year", "price"),
            if (key == null) null else "brand = ?",
            if (key == null) null else arrayOf(key), null, null, "brand ASC").use { cursor ->
            while (cursor.moveToNext()) {
                items.add("廠牌：${cursor.getString(0)}　車型：${cursor.getString(1)}\n年份：${cursor.getInt(2)}　價格：${cursor.getLong(3)}")
            }
        }
        adapter.notifyDataSetChanged()
        return items.size
    }
    private fun clearInputs() = listOf(brand, model, year, price).forEach { it.text.clear() }
    private fun showToast(message: String) = Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    override fun onDestroy() {
        helper.close()
        super.onDestroy()
    }
}
