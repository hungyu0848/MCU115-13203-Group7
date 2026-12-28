/*
 * Copyright 2019 Google Inc. All Rights Reserved.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 *  Unless required by applicable law or agreed to in writing, software
 *  distributed under the License is distributed on an "AS IS" BASIS,
 *  WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 *  See the License for the specific language governing permissions and
 *  limitations under the License.
 */

package com.google.mlkit.samples.nl.translate.java;

import android.annotation.SuppressLint;
import android.os.Bundle;
import androidx.fragment.app.Fragment;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.ToggleButton;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.Observer;
import androidx.lifecycle.ViewModelProvider;
import com.google.android.material.textfield.TextInputEditText;
import com.google.mlkit.samples.nl.translate.R;
import java.util.List;

/***
 * Fragment view for handling translations
 */
public class TranslateFragment extends Fragment {

  public static TranslateFragment newInstance() {
    return new TranslateFragment();
  }

  @Override
  public void onCreate(@Nullable Bundle savedInstanceState) {
    super.onCreate(savedInstanceState);
    setHasOptionsMenu(false);
  }

  @Nullable
  @Override
  public View onCreateView(
      @NonNull LayoutInflater inflater,
      @Nullable ViewGroup container,
      @Nullable Bundle savedInstanceState) {
    return inflater.inflate(R.layout.translate_fragment, container, false);
  }

  @SuppressLint("ClickableViewAccessibility")
  @Override
  public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
    super.onViewCreated(view, savedInstanceState);
    final Button switchButton = view.findViewById(R.id.buttonSwitchLang);
    final ToggleButton sourceSyncButton = view.findViewById(R.id.buttonSyncSource);
    final ToggleButton targetSyncButton = view.findViewById(R.id.buttonSyncTarget);
    final TextInputEditText srcTextView = view.findViewById(R.id.sourceText);
    final TextView targetTextView = view.findViewById(R.id.targetText);
    final TextView downloadedModelsTextView = view.findViewById(R.id.downloadedModels);
    final Spinner sourceLangSelector = view.findViewById(R.id.sourceLangSelector);
    final Spinner targetLangSelector = view.findViewById(R.id.targetLangSelector);

    final TranslateViewModel viewModel = new ViewModelProvider(this).get(TranslateViewModel.class);

    // Get available language list and set up source and target language spinners
    // with default selections.
    final ArrayAdapter<TranslateViewModel.Language> adapter =
        new ArrayAdapter<>(
            requireContext(),
            android.R.layout.simple_spinner_dropdown_item,
            viewModel.getAvailableLanguages());
    sourceLangSelector.setAdapter(adapter);
    targetLangSelector.setAdapter(adapter);
    sourceLangSelector.setSelection(adapter.getPosition(new TranslateViewModel.Language("en")));
    targetLangSelector.setSelection(adapter.getPosition(new TranslateViewModel.Language("zh")));

    // Show whether the models of the currently selected languages are downloaded.
    final Runnable updateSyncButtons =
        new Runnable() {
          @Override
          public void run() {
            List<String> downloadedModels = viewModel.availableModels.getValue();
            sourceSyncButton.setChecked(
                !viewModel.requiresModelDownload(
                    adapter.getItem(sourceLangSelector.getSelectedItemPosition()),
                    downloadedModels));
            targetSyncButton.setChecked(
                !viewModel.requiresModelDownload(
                    adapter.getItem(targetLangSelector.getSelectedItemPosition()),
                    downloadedModels));
          }
        };

    sourceLangSelector.setOnItemSelectedListener(
        new AdapterView.OnItemSelectedListener() {
          @Override
          public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
            setProgressText(targetTextView);
            viewModel.sourceLang.setValue(adapter.getItem(position));
            updateSyncButtons.run();
          }

          @Override
          public void onNothingSelected(AdapterView<?> parent) {
            targetTextView.setText("");
          }
        });
    targetLangSelector.setOnItemSelectedListener(
        new AdapterView.OnItemSelectedListener() {
          @Override
          public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
            setProgressText(targetTextView);
            viewModel.targetLang.setValue(adapter.getItem(position));
            updateSyncButtons.run();
          }

          @Override
          public void onNothingSelected(AdapterView<?> parent) {
            targetTextView.setText("");
          }
        });

    switchButton.setOnClickListener(
        new View.OnClickListener() {
          @Override
          public void onClick(View v) {
            String targetText = targetTextView.getText().toString();
            setProgressText(targetTextView);
            int sourceLangPosition = sourceLangSelector.getSelectedItemPosition();
            sourceLangSelector.setSelection(targetLangSelector.getSelectedItemPosition());
            targetLangSelector.setSelection(sourceLangPosition);

            // Also update srcTextView with targetText, unless there is no finished translation yet.
            if (!targetText.equals(getString(R.string.translate_progress))
                && !targetText.isEmpty()) {
              srcTextView.setText(targetText);
            }
          }
        });

    // Set up toggle buttons to delete or download remote models locally. Click listeners are used
    // because updateSyncButtons also changes the checked state, and that must not start a
    // download or delete a model.
    sourceSyncButton.setOnClickListener(
        new View.OnClickListener() {
          @Override
          public void onClick(View v) {
            TranslateViewModel.Language language =
                adapter.getItem(sourceLangSelector.getSelectedItemPosition());
            if (sourceSyncButton.isChecked()) {
              viewModel.downloadLanguage(language);
            } else {
              viewModel.deleteLanguage(language);
            }
          }
        });
    targetSyncButton.setOnClickListener(
        new View.OnClickListener() {
          @Override
          public void onClick(View v) {
            TranslateViewModel.Language language =
                adapter.getItem(targetLangSelector.getSelectedItemPosition());
            if (targetSyncButton.isChecked()) {
              viewModel.downloadLanguage(language);
            } else {
              viewModel.deleteLanguage(language);
            }
          }
        });

    // Translate input text as it is typed
    srcTextView.addTextChangedListener(
        new TextWatcher() {
          @Override
          public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

          @Override
          public void onTextChanged(CharSequence s, int start, int before, int count) {}

          @Override
          public void afterTextChanged(Editable s) {
            setProgressText(targetTextView);
            viewModel.sourceText.postValue(s.toString());
          }
        });
    viewModel.translatedText.observe(
        getViewLifecycleOwner(),
        new Observer<TranslateViewModel.ResultOrError>() {
          @Override
          public void onChanged(TranslateViewModel.ResultOrError resultOrError) {
            if (resultOrError.error != null) {
              srcTextView.setError(getString(R.string.translate_failed));
              targetTextView.setText("");
            } else {
              srcTextView.setError(null);
              targetTextView.setText(resultOrError.result);
            }
          }
        });

    // Update sync toggle button states based on downloaded models list.
    viewModel.availableModels.observe(
        getViewLifecycleOwner(),
        new Observer<List<String>>() {
          @Override
          public void onChanged(@Nullable List<String> translateRemoteModels) {
            String output =
                getString(
                    R.string.downloaded_models_label,
                    TextUtils.join(", ", translateRemoteModels));
            downloadedModelsTextView.setText(output);
            updateSyncButtons.run();
          }
        });
  }

  private void setProgressText(TextView tv) {
    tv.setText(getString(R.string.translate_progress));
  }
}
