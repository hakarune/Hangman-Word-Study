// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 hakarune
package io.github.hakarune.hangman;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.List;
import java.util.Locale;

/**
 * Reads text aloud, when the device can.
 *
 * <p>Text-to-speech is optional hardware as far as this app is concerned. Plenty of
 * e-readers and stripped-down tablets ship with no engine at all, so every entry
 * point here is written to do nothing quietly rather than fail: {@link #isAvailable}
 * lets the settings screen grey the option out, and speaking before the engine has
 * finished starting is a no-op rather than a crash.
 *
 * <p>The locale is chosen from the text's own script. Someone studying Russian
 * vocabulary wants the Russian read in Russian, and the app has no other way to know
 * - a list carries no language tag, but its characters give it away.
 */
public final class Speech {

    private static final String TAG = "Speech";

    private final TextToSpeech tts;
    private boolean ready;
    private boolean broken;

    public interface OnReady {
        void onSpeechReady(boolean available);
    }

    public Speech(@NonNull Context context, @Nullable final OnReady callback) {
        tts = new TextToSpeech(context.getApplicationContext(), status -> {
            ready = status == TextToSpeech.SUCCESS;
            broken = !ready;
            if (ready) {
                duckMusicWhileSpeaking();
            }
            if (callback != null) {
                callback.onSpeechReady(ready);
            }
        });
    }

    /**
     * Quietens the background music for as long as the engine is speaking.
     *
     * <p>Driven by the engine's own callbacks rather than by a timer: how long a
     * word takes to read depends on the engine, the voice and the language, and a
     * guess would either duck past the end or come back over the top of it.
     */
    private void duckMusicWhileSpeaking() {
        try {
            tts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
                @Override
                public void onStart(String utteranceId) {
                    Music.setDucked(true);
                }

                @Override
                public void onDone(String utteranceId) {
                    Music.setDucked(false);
                }

                @Override
                public void onError(String utteranceId) {
                    Music.setDucked(false);
                }
            });
        } catch (Exception e) {
            // Third-party engine: losing the duck is not worth losing speech over.
            Log.e(TAG, "Could not follow speech progress", e);
        }
    }

    /**
     * Whether any engine is installed at all.
     *
     * <p>Resolved from the package manager rather than by starting an engine, so the
     * settings screen can answer the question without the cost or the wait.
     */
    public static boolean isAvailable(@NonNull Context context) {
        Intent intent = new Intent(TextToSpeech.Engine.INTENT_ACTION_TTS_SERVICE);
        List<ResolveInfo> engines = context.getPackageManager()
                .queryIntentServices(intent, PackageManager.MATCH_DEFAULT_ONLY);
        return engines != null && !engines.isEmpty();
    }

    /** Speaks, replacing anything already being read. Silent if unavailable. */
    public void say(@Nullable String text) {
        if (!ready || broken || text == null || text.trim().isEmpty()) {
            return;
        }
        Locale locale = localeFor(text);
        try {
            int result = tts.setLanguage(locale);
            if (result == TextToSpeech.LANG_MISSING_DATA
                    || result == TextToSpeech.LANG_NOT_SUPPORTED) {
                // No voice for that script. Reading Cyrillic with an English voice
                // produces nonsense, so say nothing rather than something wrong.
                if (!locale.equals(Locale.getDefault())) {
                    return;
                }
            }
            tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "hangman");
        } catch (Exception e) {
            // Engines are third-party code; a misbehaving one must not take the game
            // down over a convenience feature.
            Log.e(TAG, "Speech failed", e);
            broken = true;
        }
    }

    public void stop() {
        // Stopping skips onDone, so the music would stay quiet for good.
        Music.setDucked(false);
        if (ready && !broken) {
            try {
                tts.stop();
            } catch (Exception e) {
                Log.e(TAG, "Could not stop speech", e);
            }
        }
    }

    /** Must be called from the owner's onDestroy, or the engine leaks. */
    public void release() {
        try {
            tts.stop();
            tts.shutdown();
        } catch (Exception e) {
            Log.e(TAG, "Could not shut down speech", e);
        }
        ready = false;
    }

    /**
     * Picks a voice from the script the text is written in.
     *
     * <p>Only the first letter is inspected: a word is written in one script, and
     * scanning further would make a Chinese clue with an English word in it flip
     * language halfway through.
     */
    @NonNull
    static Locale localeFor(@NonNull String text) {
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (!Character.isLetter(c)) {
                continue;
            }
            Character.UnicodeBlock block = Character.UnicodeBlock.of(c);
            if (block == Character.UnicodeBlock.CYRILLIC) {
                return new Locale("ru");
            }
            if (block == Character.UnicodeBlock.HIRAGANA
                    || block == Character.UnicodeBlock.KATAKANA) {
                return Locale.JAPANESE;
            }
            if (block == Character.UnicodeBlock.CJK_UNIFIED_IDEOGRAPHS
                    || block == Character.UnicodeBlock.CJK_UNIFIED_IDEOGRAPHS_EXTENSION_A) {
                return Locale.CHINESE;
            }
            if (block == Character.UnicodeBlock.HANGUL_SYLLABLES
                    || block == Character.UnicodeBlock.HANGUL_JAMO) {
                return Locale.KOREAN;
            }
            if (block == Character.UnicodeBlock.GREEK) {
                return new Locale("el");
            }
            break;
        }
        return Locale.getDefault();
    }
}
