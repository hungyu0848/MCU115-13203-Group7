package com.example.hw8

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

class MyDBHelper(
    context: Context,
    name: String = DB_NAME,
    factory: SQLiteDatabase.CursorFactory? = null,
    version: Int = VERSION
) : SQLiteOpenHelper(context, name, factory, version) {
    companion object {
        private const val DB_NAME = "myDatabase" // 資料庫名稱
        private const val VERSION = 1 // 資料庫版本
    }

    override fun onCreate(db: SQLiteDatabase) {
        // 建立 myTable 資料表，包含 4 個欄位 (皆為 NOT NULL)：
        // brand: 車子廠牌 (PRIMARY KEY, NOT NULL)
        // model: 車型 (NOT NULL)
        // year: 年份 (INTEGER, NOT NULL)
        // price: 價格 (INTEGER, NOT NULL)
        db.execSQL(
            "CREATE TABLE myTable(" +
                    "brand TEXT PRIMARY KEY NOT NULL, " +
                    "model TEXT NOT NULL, " +
                    "year INTEGER NOT NULL, " +
                    "price INTEGER NOT NULL)"
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        db.execSQL("DROP TABLE IF EXISTS myTable")
        onCreate(db)
    }
}
