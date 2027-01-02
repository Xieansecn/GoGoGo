package com.yingsuo.gogogo;

import android.content.Context;
import android.os.Bundle;
import android.text.InputType;

import androidx.preference.EditTextPreference;
import androidx.preference.ListPreference;
import androidx.preference.Preference;
import androidx.preference.PreferenceFragmentCompat;
import androidx.preference.SwitchPreferenceCompat;

import com.yingsuo.database.HistoryRetentionPolicy;
import com.yingsuo.utils.GoUtils;

import java.util.Objects;

public class FragmentSettings extends PreferenceFragmentCompat {

    private void setupDecimalEditTextPreference(EditTextPreference preference) {
        if (preference != null) {
            preference.setSummaryProvider((Preference.SummaryProvider<EditTextPreference>) EditTextPreference::getText);
            preference.setOnBindEditTextListener(editText -> {
                editText.setInputType(InputType.TYPE_NUMBER_FLAG_DECIMAL | InputType.TYPE_CLASS_NUMBER);
                editText.setSelection(editText.length());
            });
            preference.setOnPreferenceChangeListener((pref, newValue) -> {
                if (newValue.toString().trim().isEmpty()) {
                    GoUtils.DisplayToast(this.getContext(), getResources().getString(R.string.app_error_input_null));
                    return false;
                }
                return true;
            });
        }
    }

    @Override
    public void onCreatePreferences(Bundle savedInstanceState, String rootKey) {
        addPreferencesFromResource(R.xml.preferences_main);

        ListPreference pfJoystick = findPreference("setting_joystick_type");
        if (pfJoystick != null) {
            pfJoystick.setSummaryProvider((Preference.SummaryProvider<ListPreference>) preference -> Objects.requireNonNull(preference.getEntry()));
            pfJoystick.setOnPreferenceChangeListener((preference, newValue) -> !newValue.toString().trim().isEmpty());
        }

        EditTextPreference pfWalk = findPreference("setting_walk");
        setupDecimalEditTextPreference(pfWalk);

        EditTextPreference pfRun = findPreference("setting_run");
        setupDecimalEditTextPreference(pfRun);

        EditTextPreference pfBike = findPreference("setting_bike");
        setupDecimalEditTextPreference(pfBike);

        EditTextPreference pfAltitude = findPreference("setting_altitude");
        setupDecimalEditTextPreference(pfAltitude);

        EditTextPreference pfLatOffset = findPreference("setting_lat_max_offset");
        setupDecimalEditTextPreference(pfLatOffset);

        EditTextPreference pfLonOffset = findPreference("setting_lon_max_offset");
        setupDecimalEditTextPreference(pfLonOffset);

        SwitchPreferenceCompat pLog = findPreference("setting_log_off");
        if (pLog != null) {
            pLog.setOnPreferenceChangeListener((preference, newValue) -> {
                if (((SwitchPreferenceCompat) preference).isChecked() != (Boolean) newValue) {
                    GoApplication.applyLogConfig(requireContext().getApplicationContext(), (Boolean) newValue);
                    return true;
                } else {
                    return false;
                }
            });
        }

        EditTextPreference pfPosHisValid = findPreference("setting_history_expiration");
        if (pfPosHisValid != null) {
            setupDecimalEditTextPreference(pfPosHisValid);
            pfPosHisValid.setOnPreferenceChangeListener((preference, newValue) -> {
                double days;
                try {
                    days = Double.parseDouble(newValue.toString().trim());
                } catch (NumberFormatException e) {
                    days = Double.NaN;
                }
                if (!HistoryRetentionPolicy.isValidDays(days)) {
                    GoUtils.DisplayToast(requireContext(),
                            getResources().getString(R.string.setting_history_expiration_invalid));
                    return false;
                }
                return true;
            });
        }

        Preference pfWelcomeRestore = findPreference("setting_welcome_restore");
        if (pfWelcomeRestore != null) {
            pfWelcomeRestore.setOnPreferenceClickListener(preference -> {
                requireContext()
                        .getSharedPreferences(WelcomeActivity.KEY_ACCEPT_AGREEMENT, Context.MODE_PRIVATE)
                        .edit()
                        .putBoolean(WelcomeActivity.KEY_SKIP_WELCOME, false)
                        .apply();
                GoUtils.DisplayToast(requireContext(), getResources().getString(R.string.setting_welcome_restore_done));
                return true;
            });
        }

        String verName;
        verName = GoUtils.getVersionName(FragmentSettings.this.getContext());
        Preference pfVersion = findPreference("setting_version");
        if (pfVersion != null) {
            pfVersion.setSummary(verName);
        }
    }
}