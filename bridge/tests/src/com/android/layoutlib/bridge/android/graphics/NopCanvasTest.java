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

package com.android.layoutlib.bridge.android.graphics;

import android.graphics.Matrix44;
import android.graphics.Rect;

import org.junit.Test;

import java.lang.reflect.Field;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class NopCanvasTest {

    @Test
    public void testIsHardwareAccelerated() {
        NopCanvas canvas = new NopCanvas();
        assertFalse(
                "NopCanvas should report false after construction so views don't cast to"
                        + " RecordingCanvas",
                canvas.isHardwareAccelerated());
    }

    @Test
    public void testBypassesNativeAllocation() throws Exception {
        NopCanvas canvas = new NopCanvas();
        assertEquals("mNativeCanvasWrapper should be 0 (no native raster initialized)",
                0L, canvas.getNativeCanvasWrapper());

        Field finalizerField = android.graphics.Canvas.class.getDeclaredField("mFinalizer");
        finalizerField.setAccessible(true);
        assertNull("mFinalizer should be null because native allocation registry was bypassed",
                finalizerField.get(canvas));
    }

    @Test
    public void testDrawingOperationsAreNoOps() {
        NopCanvas canvas = new NopCanvas();
        assertEquals(0, canvas.save());
        assertEquals(0, canvas.getSaveCount());
        assertEquals(0, canvas.saveUnclippedLayer(0, 0, 10, 10));
        canvas.restoreUnclippedLayer(0, null);
        canvas.restore();
        assertFalse(canvas.isHighContrastTextEnabled());
        assertFalse(canvas.isOpaque());
        assertEquals(0, canvas.getWidth());
        assertEquals(0, canvas.getHeight());
        canvas.translate(10, 10);
        canvas.scale(2, 2);
        canvas.rotate(45);
        canvas.skew(1, 1);
        canvas.concat(new Matrix44());
        assertTrue(canvas.clipRectUnion(new Rect(0, 0, 10, 10)));
        canvas.drawRect(0, 0, 10, 10, null);
        canvas.drawCircle(5, 5, 5, null);
        canvas.drawRegion(null, null);
        canvas.drawMesh(null, null, null);
        canvas.drawRenderNode(null);
        canvas.punchHole(0, 0, 10, 10, 2, 2, 0.5f);
    }
}
