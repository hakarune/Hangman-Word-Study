// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 hakarune
package io.github.hakarune.hangman;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.res.TypedArray;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.util.AttributeSet;
import android.widget.FrameLayout;
import android.widget.ImageView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/**
 * The themed scenery: a backdrop, a frame, and characters standing in front of it.
 *
 * <p>Separated from the game board because the flash cards want the same setting.
 * What goes inside the frame differs - a robot on one screen, a word on the other -
 * so this draws the scenery and works out where the frame's window is, and leaves
 * the filling of it to whoever is using it. {@link RobotView} extends it; the flash
 * cards listen for the window and lay their card out inside it.
 *
 * <p>A theme that sets none of the scenery attributes gets nothing drawn and a
 * window covering the whole view, which is how the plain and e-ink themes look.
 */
public class SceneView extends FrameLayout {

    /**
     * How much of the view the frame takes, leaving a margin the characters stand
     * in. At 1.0 the frame reaches the view's edge and they have nowhere to be.
     */
    protected static final float FRAME_FIT = 0.86f;

    /** Character heights as a fraction of the view, by side. */
    private static final float DECOR_LEFT_H = 0.58f, DECOR_RIGHT_H = 0.50f;

    /** No character takes more than this much of the width, in any placement. */
    private static final float DECOR_MAX_W = 0.34f;

    /** Told when the frame's window moves, so content can be laid out inside it. */
    public interface OnWindowChanged {
        void onSceneWindow(@NonNull Rect window);
    }

    private ImageView backdrop, frame, decorLeft, decorRight;
    /** Frame window as left/top/right/bottom fractions, or null when there is none. */
    private float[] frameInsets;
    private final Rect window = new Rect();
    @Nullable private OnWindowChanged listener;

    public SceneView(@NonNull Context context) {
        this(context, null);
    }

    public SceneView(@NonNull Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        addScenery(context);
    }

    /** True when the theme supplies a frame to sit inside. */
    protected boolean hasFrame() {
        return frame != null;
    }

    /** The frame's window in view coordinates, valid once the view has a size. */
    @NonNull
    protected Rect sceneWindow() {
        return window;
    }

    public void setOnWindowChanged(@Nullable OnWindowChanged l) {
        listener = l;
        if (l != null && !window.isEmpty()) {
            l.onSceneWindow(window);
        }
    }

    // TypedArray.getFloat annotates its index as @StyleableRes, because a TypedArray
    // almost always comes from obtainStyledAttributes. This one comes from
    // obtainTypedArray, where the index is an ordinary position in the array, so
    // lint's complaint that 0..3 are not styleable ids does not apply.
    @SuppressLint("ResourceType")
    private void addScenery(Context context) {
        TypedArray a = context.obtainStyledAttributes(R.styleable.HangmanScene);
        try {
            backdrop = sceneLayer(a, R.styleable.HangmanScene_hangmanBackdrop,
                    ImageView.ScaleType.CENTER_CROP);
            // Order is paint order. The frame goes down before the characters,
            // so they stand in front of it rather than behind it.
            frame = sceneLayer(a, R.styleable.HangmanScene_hangmanFrame,
                    ImageView.ScaleType.FIT_CENTER);
            decorLeft = sceneLayer(a, R.styleable.HangmanScene_hangmanDecorLeft,
                    ImageView.ScaleType.FIT_CENTER);
            decorRight = sceneLayer(a, R.styleable.HangmanScene_hangmanDecorRight,
                    ImageView.ScaleType.FIT_CENTER);

            int insets = a.getResourceId(R.styleable.HangmanScene_hangmanFrameInsets, 0);
            if (frame != null && insets != 0) {
                TypedArray values = getResources().obtainTypedArray(insets);
                try {
                    frameInsets = new float[]{
                            values.getFloat(0, 0f), values.getFloat(1, 0f),
                            values.getFloat(2, 0f), values.getFloat(3, 0f)};
                } finally {
                    values.recycle();
                }
            }
        } finally {
            a.recycle();
        }
    }

    @Nullable
    private ImageView sceneLayer(TypedArray a, int index, ImageView.ScaleType scale) {
        int res = a.getResourceId(index, 0);
        if (res == 0) {
            return null;
        }
        ImageView v = new ImageView(getContext());
        v.setImageResource(res);
        v.setScaleType(scale);
        v.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        addView(v, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
        return v;
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        layoutScene(w, h);
    }

    /**
     * Sizes the frame, stands the characters beside or below it, and records the
     * window.
     *
     * <p>Everything is positioned by scaling and translating full-size layers rather
     * than by resizing them. Changing a child's layout parameters from inside a
     * size change asks for a second layout pass during the one already running;
     * transforms apply immediately and cannot be dropped.
     */
    private void layoutScene(int w, int h) {
        if (w == 0 || h == 0) {
            return;
        }
        if (frame == null) {
            window.set(0, 0, w, h);
            place(decorLeft, w, h, DECOR_LEFT_H, -1, w * DECOR_MAX_W, w, h);
            place(decorRight, w, h, DECOR_RIGHT_H, 1, 0f, w * (1f - DECOR_MAX_W), h);
        } else {
            frame.setScaleX(FRAME_FIT);
            frame.setScaleY(FRAME_FIT);

            float[] rect = fitted(frame, w, h, FRAME_FIT);
            float[] in = frameInsets != null ? frameInsets : new float[]{0f, 0f, 0f, 0f};
            float left = rect[0] + rect[2] * in[0];
            float top = rect[1] + rect[3] * in[1];
            float right = rect[0] + rect[2] * (1f - in[2]);
            float bottom = rect[1] + rect[3] * (1f - in[3]);
            window.set(Math.round(left), Math.round(top),
                    Math.round(right), Math.round(bottom));

            place(decorLeft, w, h, DECOR_LEFT_H, -1, left, right, bottom);
            place(decorRight, w, h, DECOR_RIGHT_H, 1, left, right, bottom);
        }
        onSceneLaidOut(window, w, h);
        if (listener != null) {
            listener.onSceneWindow(window);
        }
    }

    /** Hook for subclasses that put something inside the frame. */
    protected void onSceneLaidOut(@NonNull Rect sceneWindow, int w, int h) {
    }

    /** Where a FIT_CENTER layer's drawable lands, as left, top, width, height. */
    protected static float[] fitted(ImageView v, int w, int h, float extra) {
        Drawable d = v.getDrawable();
        float iw = Math.max(1, d.getIntrinsicWidth());
        float ih = Math.max(1, d.getIntrinsicHeight());
        float s = Math.min(w / iw, h / ih) * extra;
        return new float[]{(w - iw * s) / 2f, (h - ih * s) / 2f, iw * s, ih * s};
    }

    /**
     * Stands a character on the bottom edge, against the left ({@code anchorX} -1)
     * or right ({@code anchorX} 1) side, as large as it can be without covering the
     * frame's window.
     *
     * <p>There are two places it can go, and which is roomier depends on the shape
     * of the view. In landscape the frame fits by height and leaves wide margins, so
     * the character stands beside it. In portrait the frame fills the width and
     * those margins all but vanish - sized to them a character came out barely
     * thirty pixels wide - but the frame then leaves vertical slack, so it stands
     * below instead. Taking whichever is larger covers both.
     *
     * <p>Either way it stays out of the window, which is transparent: anything
     * reaching into it is drawn across whatever the frame is framing.
     */
    private void place(@Nullable ImageView v, int w, int h, float heightFraction,
                       int anchorX, float winLeft, float winRight, float winBottom) {
        if (v == null) {
            return;
        }
        float[] base = fitted(v, w, h, 1f);
        float wanted = h * heightFraction / base[3];
        float beside = Math.min(wanted, (anchorX < 0 ? winLeft : w - winRight) / base[2]);
        float below = Math.min(wanted, Math.min((h - winBottom) / base[3],
                w * DECOR_MAX_W / base[2]));
        float scale = Math.max(Math.max(beside, below), 0f);

        v.setPivotX(w / 2f);
        v.setPivotY(h / 2f);
        v.setScaleX(scale);
        v.setScaleY(scale);
        v.setTranslationX(anchorX * (w - base[2] * scale) / 2f);
        v.setTranslationY((h - base[3] * scale) / 2f);
    }
}
