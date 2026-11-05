/*
 * Copyright (C) 2026 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.android.layoutlib.bridge.bars;

import com.android.layoutlib.bridge.android.BridgeContext;
import com.android.layoutlib.bridge.impl.ResourceHelper;

import android.annotation.NonNull;
import android.annotation.Nullable;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.SystemClock_Delegate;
import android.util.DisplayMetrics;
import android.util.TypedValue;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.widget.FrameLayout;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

/**
 * Simulated software keyboard (IME) view rendered inside a {@code TYPE_INPUT_METHOD} window.
 * <p>
 * Extends {@link FrameLayout} so that multi-window traversal and touch dispatch in
 * {@code RenderSessionImpl} treat this window root as a {@link android.view.ViewGroup}.
 */
public class SoftKeyboardBar extends FrameLayout {

    private static final int PORTRAIT_HEIGHT_DP = 252;
    private static final int LANDSCAPE_HEIGHT_DP = 176;
    private static final int SUGGESTION_STRIP_HEIGHT_DP = 40;
    private static final float KEY_CORNER_RADIUS_DP = 6f;
    private static final float KEY_HORIZONTAL_GAP_DP = 5f;
    private static final float KEY_VERTICAL_GAP_DP = 8f;

    private static final String SHIFT_LABEL = "\u21E7";
    private static final String DEL_LABEL = "\u232B";
    private static final String ENTER_LABEL = "\u21B5";
    private static final String SWITCH_LABEL = "?123";

    private static final String[][] KEY_ROWS = {
            {"q", "w", "e", "r", "t", "y", "u", "i", "o", "p"},
            {"a", "s", "d", "f", "g", "h", "j", "k", "l"},
            {SHIFT_LABEL, "z", "x", "c", "v", "b", "n", "m", DEL_LABEL},
            {SWITCH_LABEL, ",", " ", ".", ENTER_LABEL}};

    private final Paint mBgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mKeyPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mSpecialKeyPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mAccentKeyPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mTextPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mAccentTextPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mDividerPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private final List<KeyBounds> mKeyBounds = new ArrayList<>();
    @Nullable
    private final Consumer<KeyEvent> mKeyDispatcher;
    private boolean mShiftEnabled = false;

    private record KeyBounds(@NonNull String label, @NonNull RectF rect) {}

    public SoftKeyboardBar(@NonNull BridgeContext context,
            @Nullable Consumer<KeyEvent> keyDispatcher) {
        super(context);
        mKeyDispatcher = keyDispatcher;
        setWillNotDraw(false);

        boolean isLightTheme = ResourceHelper.getBooleanThemeFrameworkAttrValue(
                context.getRenderResources(), "isLightTheme", false);

        mBgPaint.setColor(isLightTheme ? 0xFFECEFF1 : 0xFF1E1F22);
        mKeyPaint.setColor(isLightTheme ? 0xFFFFFFFF : 0xFF2B2D30);
        mSpecialKeyPaint.setColor(isLightTheme ? 0xFFDADCE0 : 0xFF3C4043);
        mAccentKeyPaint.setColor(isLightTheme ? 0xFFD2E3FC : 0xFF004A77);

        DisplayMetrics metrics = context.getResources().getDisplayMetrics();
        float textSizePx = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 16f, metrics);

        mTextPaint.setColor(isLightTheme ? 0xFF202124 : 0xFFE3E3E3);
        mTextPaint.setTextSize(textSizePx);
        mTextPaint.setTextAlign(Paint.Align.CENTER);

        mAccentTextPaint.setColor(isLightTheme ? 0xFF1A73E8 : 0xFFC2E7FF);
        mAccentTextPaint.setTextSize(textSizePx);
        mAccentTextPaint.setTextAlign(Paint.Align.CENTER);

        mDividerPaint.setColor(isLightTheme ? 0xFFCFD8DC : 0xFF2B2D30);
        mDividerPaint.setStrokeWidth(dpToPx(1f));
    }

    public static int getPreferredHeightPx(@NonNull BridgeContext context) {
        DisplayMetrics metrics = context.getResources().getDisplayMetrics();
        boolean isLandscape = metrics.widthPixels > metrics.heightPixels;
        int heightDp = isLandscape ? LANDSCAPE_HEIGHT_DP : PORTRAIT_HEIGHT_DP;
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, heightDp, metrics);
    }

    private float dpToPx(float dp) {
        return TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, dp, getResources().getDisplayMetrics());
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int width = MeasureSpec.getSize(widthMeasureSpec);
        int heightMode = MeasureSpec.getMode(heightMeasureSpec);
        int height = heightMode == MeasureSpec.EXACTLY
                ? MeasureSpec.getSize(heightMeasureSpec)
                : getPreferredHeightPx((BridgeContext) getContext());
        setMeasuredDimension(width, height);
    }

    @Override
    protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
        super.onLayout(changed, left, top, right, bottom);
        computeKeyBounds(right - left, bottom - top);
    }

    private void computeKeyBounds(int width, int height) {
        mKeyBounds.clear();
        if (width <= 0 || height <= 0) {
            return;
        }
        float stripHeight = dpToPx(SUGGESTION_STRIP_HEIGHT_DP);
        float hGap = dpToPx(KEY_HORIZONTAL_GAP_DP);
        float vGap = dpToPx(KEY_VERTICAL_GAP_DP);
        float keysAreaTop = stripHeight + vGap;
        float keysAreaHeight = height - keysAreaTop - vGap;
        float rowHeight = (keysAreaHeight - 3 * vGap) / 4f;
        float standardKeyWidth = (width - (11 * hGap)) / 10f;

        for (int r = 0; r < KEY_ROWS.length; r++) {
            String[] row = KEY_ROWS[r];
            float top = keysAreaTop + r * (rowHeight + vGap);
            float bottom = top + rowHeight;
            float currentX = hGap;
            if (r == 1) {
                currentX += (standardKeyWidth + hGap) * 0.5f;
            }
            for (String rawLabel : row) {
                float keyWidth = standardKeyWidth;
                if (SHIFT_LABEL.equals(rawLabel) || DEL_LABEL.equals(rawLabel)
                        || SWITCH_LABEL.equals(rawLabel) || ENTER_LABEL.equals(rawLabel)) {
                    keyWidth = standardKeyWidth * 1.5f + hGap * 0.5f;
                } else if (" ".equals(rawLabel)) {
                    keyWidth = standardKeyWidth * 5f + hGap * 4f;
                }

                String displayLabel = (mShiftEnabled && rawLabel.length() == 1
                        && Character.isLetter(rawLabel.charAt(0)))
                        ? rawLabel.toUpperCase(Locale.ROOT) : rawLabel;

                RectF rect = new RectF(currentX, top, currentX + keyWidth, bottom);
                mKeyBounds.add(new KeyBounds(displayLabel, rect));
                currentX += keyWidth + hGap;
            }
        }
    }

    @Nullable
    public RectF getKeyBounds(@NonNull String label) {
        if (mKeyBounds.isEmpty() && getWidth() > 0 && getHeight() > 0) {
            computeKeyBounds(getWidth(), getHeight());
        }
        for (KeyBounds kb : mKeyBounds) {
            if (kb.label().equals(label)) {
                return new RectF(kb.rect());
            }
        }
        return null;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int width = getWidth();
        int height = getHeight();
        if (width <= 0 || height <= 0) {
            return;
        }

        // 1. Background surface
        canvas.drawRect(0, 0, width, height, mBgPaint);

        // 2. Top suggestion strip divider
        float stripHeight = dpToPx(SUGGESTION_STRIP_HEIGHT_DP);
        canvas.drawLine(0, stripHeight, width, stripHeight, mDividerPaint);

        // 3. Compute and draw keys
        if (mKeyBounds.isEmpty()) {
            computeKeyBounds(width, height);
        }
        float cornerRadius = dpToPx(KEY_CORNER_RADIUS_DP);
        Paint.FontMetrics fm = mTextPaint.getFontMetrics();
        float textBaselineOffset = -(fm.ascent + fm.descent) / 2f;

        for (KeyBounds kb : mKeyBounds) {
            String label = kb.label();
            RectF rect = kb.rect();
            Paint bgPaint = mKeyPaint;
            Paint labelPaint = mTextPaint;

            if (SHIFT_LABEL.equals(label) || DEL_LABEL.equals(label) ||
                    SWITCH_LABEL.equals(label)) {
                bgPaint = mSpecialKeyPaint;
            } else if (ENTER_LABEL.equals(label)) {
                bgPaint = mAccentKeyPaint;
                labelPaint = mAccentTextPaint;
            }

            canvas.drawRoundRect(rect, cornerRadius, cornerRadius, bgPaint);
            canvas.drawText(
                    label,
                    rect.centerX(),
                    rect.centerY() + textBaselineOffset,
                    labelPaint);
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (event.getActionMasked() == MotionEvent.ACTION_UP && mKeyDispatcher != null) {
            float x = event.getX();
            float y = event.getY();
            if (mKeyBounds.isEmpty() && getWidth() > 0 && getHeight() > 0) {
                computeKeyBounds(getWidth(), getHeight());
            }
            for (KeyBounds kb : mKeyBounds) {
                if (kb.rect().contains(x, y)) {
                    handleKeyTap(kb.label());
                    performClick();
                    return true;
                }
            }
        }
        return true;
    }

    private void handleKeyTap(@NonNull String label) {
        if (mKeyDispatcher == null) {
            return;
        }
        switch (label) {
            case SHIFT_LABEL -> {
                mShiftEnabled = !mShiftEnabled;
                computeKeyBounds(getWidth(), getHeight());
                invalidate();
                return;
            }
            case SWITCH_LABEL -> {
                return;
            }
            case DEL_LABEL -> {
                dispatchKeyCode(KeyEvent.KEYCODE_DEL, 0);
                return;
            }
            case ENTER_LABEL -> {
                dispatchKeyCode(KeyEvent.KEYCODE_ENTER, 0);
                return;
            }
            case " " -> {
                dispatchKeyCode(KeyEvent.KEYCODE_SPACE, 0);
                return;
            }
            case "," -> {
                dispatchKeyCode(KeyEvent.KEYCODE_COMMA, 0);
                return;
            }
            case "." -> {
                dispatchKeyCode(KeyEvent.KEYCODE_PERIOD, 0);
                return;
            }
        }
        if (label.length() == 1) {
            char c = label.charAt(0);
            char lower = Character.toLowerCase(c);
            if (lower >= 'a' && lower <= 'z') {
                int keyCode = KeyEvent.KEYCODE_A + (lower - 'a');
                int metaState = Character.isUpperCase(c) ? KeyEvent.META_SHIFT_ON : 0;
                dispatchKeyCode(keyCode, metaState);
            }
        }
    }

    private void dispatchKeyCode(int keyCode, int metaState) {
        if (mKeyDispatcher == null) {
            return;
        }
        long now = SystemClock_Delegate.uptimeMillis();
        // Use deviceId 1 (Generic keyboard) to match KeyEventHandling in layoutlib.
        mKeyDispatcher.accept(KeyEvent.obtain(now, now, KeyEvent.ACTION_DOWN, keyCode, 0,
                metaState, 1, 0, 0, InputDevice.SOURCE_KEYBOARD, null));
        mKeyDispatcher.accept(KeyEvent.obtain(now, now, KeyEvent.ACTION_UP, keyCode, 0,
                metaState, 1, 0, 0, InputDevice.SOURCE_KEYBOARD, null));
    }
}
