package com.mlkit.example.internal

import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.ListView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity

/** 列出所有選項的入口畫面，子類別只需要提供 [getChoices]。 */
abstract class BaseEntryChoiceActivity : AppCompatActivity() {

  protected abstract fun getChoices(): List<Choice>

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    setContentView(R.layout.activity_entry_choice)

    val choices = getChoices()
    val listView = findViewById<ListView>(R.id.choiceList)
    listView.adapter =
      object : ArrayAdapter<Choice>(this, R.layout.item_choice, R.id.choiceTitle, choices) {
        override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
          val view = super.getView(position, convertView, parent)
          view.findViewById<TextView>(R.id.choiceTitle).text = choices[position].title
          view.findViewById<TextView>(R.id.choiceDescription).text = choices[position].description
          return view
        }
      }
    listView.setOnItemClickListener { _, _, position, _ ->
      startActivity(choices[position].launchIntent)
    }
  }
}
