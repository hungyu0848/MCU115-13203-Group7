package com.google.mlkit.samples.nl.translate

import android.content.Intent
import androidx.appcompat.app.AppCompatDelegate
import com.google.mlkit.samples.nl.translate.java.MainActivity
import com.mlkit.example.internal.BaseEntryChoiceActivity
import com.mlkit.example.internal.Choice

class EntryChoiceActivity : BaseEntryChoiceActivity() {

  override fun getChoices(): List<Choice> {
    return listOf(
      Choice(
        "Java",
        getString(R.string.choice_java_description),
        Intent(this, MainActivity::class.java)
      ),
      Choice(
        "Kotlin",
        getString(R.string.choice_kotlin_description),
        Intent(this, com.google.mlkit.samples.nl.translate.kotlin.MainActivity::class.java)
      )
    )
  }

  companion object {
    init {
      AppCompatDelegate.setCompatVectorFromResourcesEnabled(true)
    }
  }
}
