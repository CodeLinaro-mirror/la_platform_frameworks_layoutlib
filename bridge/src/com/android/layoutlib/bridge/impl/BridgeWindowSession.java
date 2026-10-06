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

package com.android.layoutlib.bridge.impl;

import android.annotation.NonNull;
import android.annotation.Nullable;
import android.content.res.Configuration;
import android.graphics.Rect;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.IWindow;
import android.view.IWindowSession;
import android.view.SurfaceControl;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.view.WindowManagerGlobal;
import android.view.WindowRelayoutResult;
import android.view.inputmethod.ImeTracker;

import java.util.function.Consumer;

public class BridgeWindowSession extends IWindowSession.Default {
    @Nullable
    private static Consumer<Boolean> sImeVisibilityListener;

    public static void setImeVisibilityListener(@Nullable Consumer<Boolean> listener) {
        sImeVisibilityListener = listener;
    }

    public static void requestImeVisibility(boolean visible) {
        if (sImeVisibilityListener != null) {
            sImeVisibilityListener.accept(visible);
        }
    }

    @Override
    public void updateRequestedVisibleTypes(IWindow window, int visibleTypes,
            ImeTracker.Token statsToken) {
        requestImeVisibility((visibleTypes & WindowInsets.Type.ime()) != 0);
    }

    private void populateRelayoutResult(@NonNull DisplayMetrics metrics,
            @NonNull WindowRelayoutResult result) {
        result.frames.compatScale = 1.0f;
        Configuration config = new Configuration();
        config.windowConfiguration.setBounds(
                new Rect(0, 0, metrics.widthPixels, metrics.heightPixels));
        config.windowConfiguration.setMaxBounds(
                new Rect(0, 0, metrics.widthPixels, metrics.heightPixels));
        result.mergedConfiguration.setConfiguration(config, config);
    }

    @Override
    public int addToDisplayAsUser(IWindow window, WindowManager.LayoutParams attrs,
            int viewVisibility, int displayId, int userId, int requestedVisibleTypes,
            android.view.InputChannel outInputChannel, WindowRelayoutResult outRelayoutResult) {
        if (outRelayoutResult != null) {
            DisplayMetrics metrics = RenderAction.getCurrentContext().getMetrics();
            populateRelayoutResult(metrics, outRelayoutResult);
        }
        return WindowManagerGlobal.ADD_OKAY | WindowManagerGlobal.ADD_FLAG_APP_VISIBLE;
    }

    @Override
    public int relayout(IWindow window, WindowManager.LayoutParams attrs, int requestedWidth,
            int requestedHeight, int viewVisibility, int flags, int seq, int lastSyncSeqId,
            WindowRelayoutResult outRelayoutResult, SurfaceControl outSurfaceControl) {
        if (outRelayoutResult == null) {
            return WindowManagerGlobal.RELAYOUT_RES_SURFACE_CHANGED;
        }
        DisplayMetrics metrics = RenderAction.getCurrentContext().getMetrics();
        populateRelayoutResult(metrics, outRelayoutResult);
        int layoutX = 0;
        int layoutY = 0;
        if (attrs != null) {
            int gravity = attrs.gravity;
            if (gravity == 0) {
                gravity = Gravity.START | Gravity.TOP;
            }
            Rect outRect = new Rect();
            Rect displayRect = new Rect(0, 0, metrics.widthPixels, metrics.heightPixels);
            Gravity.apply(gravity, requestedWidth, requestedHeight, displayRect, attrs.x,
                    attrs.y, outRect);
            layoutX = outRect.left;
            layoutY = outRect.top;
        }
        outRelayoutResult.frames.frame.set(layoutX, layoutY, layoutX + requestedWidth,
                layoutY + requestedHeight);
        outRelayoutResult.frames.displayFrame.set(0, 0, metrics.widthPixels,
                metrics.heightPixels);
        outRelayoutResult.frames.compatScale = 1.0f;
        return WindowManagerGlobal.RELAYOUT_RES_SURFACE_CHANGED;
    }

    @Override
    public int relayout2(IWindow window, WindowManager.LayoutParams attrs, int requestedWidth,
            int requestedHeight, int viewVisibility, int flags, int seq, int lastSyncSeqId,
            SurfaceControl surface, WindowRelayoutResult outRelayoutResult) {
        return relayout(window, attrs, requestedWidth, requestedHeight, viewVisibility, flags, seq,
                lastSyncSeqId, outRelayoutResult, surface);
    }
}
