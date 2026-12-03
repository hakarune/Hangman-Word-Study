// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 hakarune
package io.github.hakarune.hangman;

import android.app.Activity;
import android.app.Application;
import android.os.Bundle;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/**
 * Follows the app in and out of the foreground, so the music can.
 *
 * <p>Counting started activities rather than pausing in each one's onPause. During
 * a move from the game to the settings screen the incoming activity starts before
 * the outgoing one stops, so the count never reaches zero and the music plays
 * straight through; pausing per activity made it stutter at every screen change.
 *
 * <p>Resuming on every start is also what applies a settings change: Music.resume
 * re-reads the preference and the volume, so coming back from the settings screen
 * picks up whatever was just chosen there.
 */
public class HangmanApp extends Application implements
        Application.ActivityLifecycleCallbacks {

    private int started;

    @Override
    public void onCreate() {
        super.onCreate();
        registerActivityLifecycleCallbacks(this);
    }

    @Override
    public void onActivityStarted(@NonNull Activity activity) {
        started++;
        Music.resume(this);
    }

    @Override
    public void onActivityStopped(@NonNull Activity activity) {
        started = Math.max(0, started - 1);
        if (started == 0) {
            Music.pause(this);
        }
    }

    @Override
    public void onActivityCreated(@NonNull Activity a, @Nullable Bundle s) {
    }

    @Override
    public void onActivityResumed(@NonNull Activity a) {
    }

    @Override
    public void onActivityPaused(@NonNull Activity a) {
    }

    @Override
    public void onActivitySaveInstanceState(@NonNull Activity a, @NonNull Bundle s) {
    }

    @Override
    public void onActivityDestroyed(@NonNull Activity a) {
    }
}
