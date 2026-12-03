// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 hakarune
package io.github.hakarune.hangman;

import android.content.Context;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.util.Log;

import android.view.MenuItem;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/**
 * The background loop.
 *
 * <p>Process-wide rather than per-activity: moving between the game, the flash
 * cards and the settings screen should not restart the music, and each of those
 * would otherwise own a player of its own.
 *
 * <p>Three things it has to get right, none of them about playback:
 *
 * <ul>
 *   <li>Give way to other apps. Audio focus is requested on resume and abandoned
 *       on pause, so a phone call or another player takes over cleanly instead of
 *       playing underneath.
 *   <li>Give way to speech. The app reads words aloud, and music over the top of
 *       the word a child is trying to hear defeats the point - so it ducks while
 *       anything is being spoken.
 *   <li>Stop when the game is not in front. Nobody wants a spelling game still
 *       playing from their pocket.
 * </ul>
 */
public final class Music {

    private static final String TAG = "Music";

    /** How far the music drops while something is being spoken. */
    private static final float DUCK = 0.18f;

    private static MediaPlayer player;
    private static boolean ducked;
    private static boolean wanted;
    private static float volume = 0.35f;

    private Music() {
    }

    private static final AudioManager.OnAudioFocusChangeListener FOCUS =
            new AudioManager.OnAudioFocusChangeListener() {
                @Override
                public void onAudioFocusChange(int change) {
                    switch (change) {
                        case AudioManager.AUDIOFOCUS_LOSS:
                        case AudioManager.AUDIOFOCUS_LOSS_TRANSIENT:
                            pausePlayer();
                            break;
                        case AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK:
                            setDucked(true);
                            break;
                        case AudioManager.AUDIOFOCUS_GAIN:
                            setDucked(false);
                            if (wanted) {
                                startPlayer();
                            }
                            break;
                        default:
                            break;
                    }
                }
            };

    /** Starts or resumes the loop, if the player has asked for it. */
    public static void resume(@NonNull Context context) {
        Context app = context.getApplicationContext();
        wanted = Prefs.musicEnabled(app);
        volume = Prefs.musicVolume(app) / 100f;
        if (!wanted) {
            stop();
            return;
        }
        if (player == null) {
            try {
                player = MediaPlayer.create(app, R.raw.music_calm);
                if (player == null) {
                    return;                      // nothing to do; the game is silent
                }
                player.setLooping(true);
            } catch (Exception e) {
                // A missing codec or a busy device must not stop the game starting.
                Log.e(TAG, "Could not open the music", e);
                player = null;
                return;
            }
        }
        AudioManager am = (AudioManager) app.getSystemService(Context.AUDIO_SERVICE);
        if (am != null) {
            // The AudioFocusRequest form needs API 26 and minSdk here is 21, so the
            // older call stays until that floor moves.
            am.requestAudioFocus(FOCUS, AudioManager.STREAM_MUSIC,
                    AudioManager.AUDIOFOCUS_GAIN);
        }
        applyVolume();
        startPlayer();
    }

    /** Pauses the loop and hands audio focus back. Call from onPause. */
    public static void pause(@NonNull Context context) {
        pausePlayer();
        AudioManager am = (AudioManager) context.getApplicationContext()
                .getSystemService(Context.AUDIO_SERVICE);
        if (am != null) {
            am.abandonAudioFocus(FOCUS);
        }
    }

    /** Quietens the music while something is being spoken. */
    public static void setDucked(boolean value) {
        ducked = value;
        applyVolume();
    }

    /**
     * Flips the music on or off and applies it at once.
     *
     * <p>For the top-bar button. Writing the preference is what makes the choice
     * stick, so the button and the settings switch cannot disagree.
     */
    public static boolean toggle(@NonNull Context context) {
        Context app = context.getApplicationContext();
        boolean on = !Prefs.musicEnabled(app);
        Prefs.setMusicEnabled(app, on);
        if (on) {
            resume(app);
        } else {
            stop();
        }
        return on;
    }

    /** Points the menu item's icon at the current state. */
    public static void applyIcon(@NonNull Context context, @Nullable MenuItem item) {
        if (item == null) {
            return;
        }
        boolean on = Prefs.musicEnabled(context.getApplicationContext());
        item.setIcon(on ? R.drawable.ic_music_on : R.drawable.ic_music_off);
        item.setTitle(on ? R.string.action_music_off : R.string.action_music_on);
    }

    /** Drops the player entirely, for when the setting is switched off. */
    public static void stop() {
        if (player != null) {
            try {
                player.stop();
                player.release();
            } catch (Exception e) {
                Log.e(TAG, "Could not release the music", e);
            }
            player = null;
        }
    }

    private static void startPlayer() {
        if (player == null) {
            return;
        }
        try {
            if (!player.isPlaying()) {
                player.start();
            }
        } catch (IllegalStateException e) {
            Log.e(TAG, "Could not start the music", e);
        }
    }

    private static void pausePlayer() {
        if (player == null) {
            return;
        }
        try {
            if (player.isPlaying()) {
                player.pause();
            }
        } catch (IllegalStateException e) {
            Log.e(TAG, "Could not pause the music", e);
        }
    }

    private static void applyVolume() {
        if (player == null) {
            return;
        }
        float v = volume * (ducked ? DUCK : 1f);
        try {
            player.setVolume(v, v);
        } catch (IllegalStateException e) {
            Log.e(TAG, "Could not set the volume", e);
        }
    }
}
