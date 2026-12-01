// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 hakarune
package io.github.hakarune.hangman;

import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.text.method.LinkMovementMethod;
import android.view.MenuItem;
import android.widget.TextView;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.text.HtmlCompat;

/**
 * About and licence information.
 *
 * <p>This screen is not decoration: the GPL expects users to be told what they are
 * running and where to get the source, and the app redistributes Apache-2.0 libraries
 * whose notices have to reach the user somehow. A CREDITS.md in the repository does
 * not travel with an installed APK.
 */
public class AboutActivity extends AppCompatActivity {

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        setTheme(Prefs.einkEnabled(this) ? R.style.Theme_HangmanEink : R.style.Theme_Hangman);
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_about);
        SystemInsets.pad(findViewById(R.id.about_root));
        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        }

        TextView version = findViewById(R.id.about_version);
        version.setText(getString(R.string.about_version, versionName()));

        TextView body = findViewById(R.id.about_body);
        body.setText(HtmlCompat.fromHtml(getString(R.string.about_body),
                HtmlCompat.FROM_HTML_MODE_COMPACT));
        body.setMovementMethod(LinkMovementMethod.getInstance());
    }

    /**
     * Reads the version from the installed package rather than BuildConfig, because
     * BuildConfig generation is switched off in gradle.properties to keep builds fast.
     */
    private String versionName() {
        try {
            PackageInfo info = getPackageManager().getPackageInfo(getPackageName(), 0);
            return info.versionName != null ? info.versionName : "";
        } catch (PackageManager.NameNotFoundException e) {
            // Cannot happen: we are asking about ourselves.
            return "";
        }
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        if (item.getItemId() == android.R.id.home) {
            finish();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }
}
