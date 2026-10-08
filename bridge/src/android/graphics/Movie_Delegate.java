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
 * Delegate that intercepts {@link Movie#draw} calls.
 * When drawing to a canvas without a native canvas wrapper (e.g. {@code NopCanvas}),
 * native {@code nDraw} is skipped to prevent null pointer dereferences.
 */
public class Movie_Delegate {

    @LayoutlibDelegate
    public static void draw(Movie thisMovie, Canvas canvas, float x, float y, Paint paint) {
        if (canvas.getNativeCanvasWrapper() == 0) {
            return;
        }
        thisMovie.draw_Original(canvas, x, y, paint);
    }

    @LayoutlibDelegate
    public static void draw(Movie thisMovie, Canvas canvas, float x, float y) {
        if (canvas.getNativeCanvasWrapper() == 0) {
            return;
        }
        thisMovie.draw_Original(canvas, x, y);
    }
}
