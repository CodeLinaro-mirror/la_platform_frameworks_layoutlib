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

package android.graphics;

import com.android.tools.layoutlib.annotations.LayoutlibDelegate;

/**
 * Delegate that intercepts {@link Camera#applyToCanvas(Canvas)} calls.
 * When applied to a canvas without a native canvas wrapper (e.g. {@code NopCanvas}),
 * native {@code nativeApplyToCanvas} is skipped to prevent null pointer dereferences.
 */
public class Camera_Delegate {

    @LayoutlibDelegate
    public static void applyToCanvas(Camera thisCamera, Canvas canvas) {
        if (canvas.getNativeCanvasWrapper() == 0) {
            return;
        }
        thisCamera.applyToCanvas_Original(canvas);
    }
}
