// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 hakarune
package io.github.hakarune.hangman;

import android.content.Context;
import android.content.res.TypedArray;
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

    private final ImageView[] layers = new ImageView[PARTS.length];
    private final FrameLayout figure;
    private final ImageView gallows;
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

        // The gallows is not part of the figure, so it sits outside the group that
        // gets scaled down when the figure has to fit inside it.
        gallows = new ImageView(context);
        gallows.setImageResource(R.drawable.gallows);
        gallows.setScaleType(ImageView.ScaleType.FIT_CENTER);
        gallows.setColorFilter(inkColour(context));
        gallows.setVisibility(GONE);
        gallows.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        addView(gallows, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));

        figure = new FrameLayout(context);
        addView(figure, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));

        for (int i = 0; i < PARTS.length; i++) {
            layers[i] = addLayer(PARTS[i], palette[SLOT[i]]);
        }
        deadEyeL = addLayer(R.drawable.robot_eye_dead_l, palette[0]);
        deadEyeR = addLayer(R.drawable.robot_eye_dead_r, palette[0]);
        frown = addLayer(R.drawable.robot_mouth_frown, palette[0]);
        setContentDescription(context.getString(R.string.robot_description));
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
        applyGallowsTransform();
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
