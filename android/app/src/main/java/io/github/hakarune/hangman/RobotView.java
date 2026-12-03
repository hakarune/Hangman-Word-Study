// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 hakarune
package io.github.hakarune.hangman;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.res.TypedArray;
import android.graphics.drawable.Drawable;
import android.util.AttributeSet;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;

import androidx.annotation.DrawableRes;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/**
 * The robot, drawn as a stack of body parts that appear one per wrong guess.
 *
 * <p>Every part drawable shares one viewport, so stacking them as full-size layers lines
 * them up with no layout arithmetic here. Revealing a part is a visibility flip, which
 * also means no allocation or re-inflation mid-game.
 *
 * <p>The alternative - one complete drawing per error count - would need a separate
 * drawing for every step of every difficulty, and replacing the artwork would mean
 * redrawing all of them. This way a new character is a new set of part files.
 */
public class RobotView extends FrameLayout {

    /**
     * Reveal order. The guess-count tiers in {@link GuessTier} are prefixes of this
     * list, so the order is what makes 6 / 10 / 12 / 13 / 14 / 16 work: the body comes
     * first, then extremities, then the face.
     */
    @DrawableRes
    private static final int[] PARTS = {
            R.drawable.robot_head, R.drawable.robot_body,
            R.drawable.robot_arm_l, R.drawable.robot_arm_r,
            R.drawable.robot_leg_l, R.drawable.robot_leg_r,
            R.drawable.robot_hand_l, R.drawable.robot_hand_r,
            R.drawable.robot_foot_l, R.drawable.robot_foot_r,
            R.drawable.robot_eye_l, R.drawable.robot_eye_r,
            R.drawable.robot_mouth, R.drawable.robot_nose,
            R.drawable.robot_ear_l, R.drawable.robot_ear_r,
    };

    /** Indices into {@link #PARTS} that the losing face replaces. */
    private static final int EYE_L = 10, EYE_R = 11, MOUTH = 12;

    public static int partCount() {
        return PARTS.length;
    }

    /** Where the figure sits inside the gallows, in viewport units of 425x900. */
    private static final float GALLOWS_SCALE = 0.60f;
    private static final float GALLOWS_DX = 100f / 425f;
    private static final float GALLOWS_DY = 96f / 900f;

    /**
     * Which palette slot each part takes, indexed alongside {@link #PARTS}.
     *
     * <p>Tinting per part rather than shipping one coloured drawing means a theme can
     * recolour the whole character without any new artwork, and e-ink can collapse
     * the lot to black. The alternative - one pre-coloured set of files - would fix
     * the robot to a single look and need a second set for every theme.
     */
    private static final int[] SLOT = {
            0, 1, 2, 2, 2, 2,   // head, body, arms, legs
            3, 3, 4, 4,         // hands, feet
            0, 0, 0, 0, 0, 0,   // face and ears follow the head
    };
    /**
     * Palette slot to its index within {@code R.styleable.RobotPalette}. The
     * generated indices are alphabetical, not declaration order, so they are looked
     * up by name rather than assumed.
     */
    private static final int[] SLOT_INDEX = {
            R.styleable.RobotPalette_robotHead,
            R.styleable.RobotPalette_robotBody,
            R.styleable.RobotPalette_robotLimb,
            R.styleable.RobotPalette_robotHand,
            R.styleable.RobotPalette_robotFoot,
    };

    /**
     * How much of the view the frame takes, leaving a margin the decorations peek
     * out of. At 1.0 the frame would reach the view's edge on its tight axis and the
     * decorations behind it would be invisible.
     */
    private static final float FRAME_FIT = 0.86f;

    /** Decoration heights as a fraction of the view, by slot. */
    private static final float DECOR_LEFT_H = 0.58f, DECOR_RIGHT_H = 0.50f;

    /** No decoration takes more than this much of the width, in any placement. */
    private static final float DECOR_MAX_W = 0.34f;

    private final ImageView[] layers = new ImageView[PARTS.length];
    private final FrameLayout figure;
    private final FrameLayout stage;
    private final ImageView gallows;
    private ImageView backdrop, frame, decorLeft, decorRight;
    /** Frame window as left/top/right/bottom fractions, or null when there is no frame. */
    private float[] frameInsets;
    private ImageView deadEyeL, deadEyeR, frown;
    private int revealed;
    private boolean lost;
    private boolean gallowsMode;

    public RobotView(@NonNull Context context) {
        this(context, null);
    }

    public RobotView(@NonNull Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        int[] palette = palette(context);
        int ink = palette[0];

        // Scenery is added before the figure so the figure draws on top of it, and
        // so the frame covers the inner half of each decoration - they are meant to
        // look like they are standing behind it rather than pasted beside it.
        addScenery(context);

        stage = new FrameLayout(context);
        addView(stage, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));

        // The gallows is not part of the figure, so it sits outside the group that
        // gets scaled down when the figure has to fit inside it.
        gallows = new ImageView(context);
        gallows.setImageResource(R.drawable.gallows);
        gallows.setScaleType(ImageView.ScaleType.FIT_CENTER);
        gallows.setColorFilter(inkColour(context));
        gallows.setVisibility(GONE);
        gallows.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        stage.addView(gallows,
                new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));

        figure = new FrameLayout(context);
        stage.addView(figure,
                new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));

        for (int i = 0; i < PARTS.length; i++) {
            layers[i] = addLayer(PARTS[i], palette[SLOT[i]]);
        }
        deadEyeL = addLayer(R.drawable.robot_eye_dead_l, palette[0]);
        deadEyeR = addLayer(R.drawable.robot_eye_dead_r, palette[0]);
        frown = addLayer(R.drawable.robot_mouth_frown, palette[0]);
        setContentDescription(context.getString(R.string.robot_description));
    }

    /**
     * Reads the theme's scenery and adds a view for each piece it defines.
     *
     * <p>Every piece is optional and independent: a theme can set a frame and no
     * decorations, decorations and no frame, or nothing at all.
     */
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
            // Order is paint order. The frame goes down before the decorations,
            // so the characters stand in front of it rather than behind it.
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

    private ImageView addLayer(@DrawableRes int drawable, int ink) {
        ImageView v = new ImageView(getContext());
        v.setImageResource(drawable);
        v.setScaleType(ImageView.ScaleType.FIT_CENTER);
        v.setColorFilter(ink);
        v.setVisibility(GONE);
        // The parts are decorative; the view as a whole carries the description.
        v.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        figure.addView(v, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
        return v;
    }

    private static int inkColour(Context context) {
        TypedArray a = context.obtainStyledAttributes(new int[]{R.attr.hangmanInk});
        try {
            return a.getColor(0, 0xFF000000);
        } finally {
            a.recycle();
        }
    }

    /** The theme's robot colours, falling back to the ink colour for any it omits. */
    private static int[] palette(Context context) {
        int ink = inkColour(context);
        int[] out = new int[SLOT_INDEX.length];
        TypedArray a = context.obtainStyledAttributes(R.styleable.RobotPalette);
        try {
            for (int i = 0; i < SLOT_INDEX.length; i++) {
                out[i] = a.getColor(SLOT_INDEX[i], ink);
            }
        } finally {
            a.recycle();
        }
        return out;
    }

    /** Shows the first {@code count} parts and hides the rest. */
    public void setRevealed(int count) {
        revealed = Math.max(0, Math.min(count, PARTS.length));
        apply();
    }

    /**
     * Switches the robot to its defeated face: X eyes and a frown, replacing whichever
     * eyes and mouth are showing. Only meaningful once the robot is complete, which by
     * definition it is when the player has lost.
     */
    public void setLost(boolean value) {
        lost = value;
        apply();
    }

    private void apply() {
        for (int i = 0; i < layers.length; i++) {
            boolean on = i < revealed;
            if (lost && (i == EYE_L || i == EYE_R || i == MOUTH)) {
                on = false;           // the defeated face stands in for these
            }
            layers[i].setVisibility(on ? VISIBLE : GONE);
        }
        int face = lost ? VISIBLE : GONE;
        deadEyeL.setVisibility(face);
        deadEyeR.setVisibility(face);
        frown.setVisibility(face);
    }

    /**
     * Shows the gallows and shrinks the figure to hang inside it.
     *
     * <p>Both drawables share one viewport and the same aspect, so FIT_CENTER gives
     * them identical rectangles and the offsets below are plain fractions of the
     * view's own size - no measuring of drawable bounds required.
     */
    public void setGallowsMode(boolean value) {
        gallowsMode = value;
        gallows.setVisibility(value ? VISIBLE : GONE);
        applyGallowsTransform();
    }

    private void applyGallowsTransform() {
        figure.setPivotX(0f);
        figure.setPivotY(0f);
        float scale = gallowsMode ? GALLOWS_SCALE : 1f;
        figure.setScaleX(scale);
        figure.setScaleY(scale);
        figure.setTranslationX(gallowsMode ? getWidth() * GALLOWS_DX : 0f);
        figure.setTranslationY(gallowsMode ? getHeight() * GALLOWS_DY : 0f);
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        layoutScene(w, h);
        applyGallowsTransform();
    }

    /**
     * Places the frame, the decorations and the figure for a view of {@code w} by
     * {@code h}.
     *
     * <p>Everything is positioned by scaling and translating full-size layers rather
     * than by giving each one its own size. Changing a child's layout parameters from
     * inside {@code onSizeChanged} asks for a second layout pass in the middle of the
     * one already running; transforms are applied immediately and cannot be dropped.
     */
    private void layoutScene(int w, int h) {
        if (w == 0 || h == 0) {
            return;
        }
        if (frame == null) {
            place(decorLeft, w, h, DECOR_LEFT_H, -1, w * DECOR_MAX_W, w, h);
            place(decorRight, w, h, DECOR_RIGHT_H, 1, 0f, w * (1f - DECOR_MAX_W), h);
            stage.setScaleX(1f);
            stage.setScaleY(1f);
            stage.setTranslationX(0f);
            stage.setTranslationY(0f);
            return;
        }
        frame.setScaleX(FRAME_FIT);
        frame.setScaleY(FRAME_FIT);

        float[] rect = fitted(frame, w, h, FRAME_FIT);
        float[] in = frameInsets != null ? frameInsets : new float[]{0f, 0f, 0f, 0f};
        float left = rect[0] + rect[2] * in[0];
        float top = rect[1] + rect[3] * in[1];
        float right = rect[0] + rect[2] * (1f - in[2]);
        float bottom = rect[1] + rect[3] * (1f - in[3]);

        place(decorLeft, w, h, DECOR_LEFT_H, -1, left, right, bottom);
        place(decorRight, w, h, DECOR_RIGHT_H, 1, left, right, bottom);

        // Scale by how much the figure has to shrink, not by how much the stage
        // would: the stage is as wide as the whole view, but the figure inside it is
        // a tall, narrow drawing that only ever fills a third of that width. Using
        // the stage's width left the robot at well under half the size the window
        // had room for.
        float[] fig = fitted(layers[0], w, h, 1f);
        float scale = Math.min((right - left) / fig[2], (bottom - top) / fig[3]);
        stage.setPivotX(w / 2f);
        stage.setPivotY(h / 2f);
        stage.setScaleX(scale);
        stage.setScaleY(scale);
        stage.setTranslationX((left + right) / 2f - w / 2f);
        stage.setTranslationY((top + bottom) / 2f - h / 2f);
    }

    /** Where a FIT_CENTER layer's drawable lands, as left, top, width, height. */
    private static float[] fitted(ImageView v, int w, int h, float extra) {
        Drawable d = v.getDrawable();
        float iw = Math.max(1, d.getIntrinsicWidth());
        float ih = Math.max(1, d.getIntrinsicHeight());
        float s = Math.min(w / iw, h / ih) * extra;
        float fw = iw * s, fh = ih * s;
        return new float[]{(w - fw) / 2f, (h - fh) / 2f, fw, fh};
    }

    /**
     * Stands a decoration on the bottom edge, against the left ({@code anchorX} -1)
     * or right ({@code anchorX} 1) side, as large as it can be without covering the
     * frame's window.
     *
     * <p>There are two places it can go, and which is roomier depends entirely on the
     * shape of the view. In landscape the frame fits by height and leaves wide
     * margins, so the character goes beside it. In portrait the frame fills the width
     * and those margins all but vanish - sized to them a character came out barely
     * thirty pixels wide - but the frame then leaves vertical slack, so the character
     * stands below it instead. Taking whichever is larger covers both cases without
     * the view having to know which one it is in.
     *
     * <p>Either way it stays out of the window: beside it, it is narrower than the
     * margin; below it, it is shorter than the gap underneath. The window is
     * transparent, so a character reaching into it is drawn across the gallows and
     * the robot rather than hidden behind the frame.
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

    /** Re-reads the theme colour; call after the theme changes. */
    public void refreshTint() {
        int[] palette = palette(getContext());
        gallows.setColorFilter(inkColour(getContext()));
        for (int i = 0; i < layers.length; i++) {
            layers[i].setColorFilter(palette[SLOT[i]]);
        }
        deadEyeL.setColorFilter(palette[0]);
        deadEyeR.setColorFilter(palette[0]);
        frown.setColorFilter(palette[0]);
    }
}
