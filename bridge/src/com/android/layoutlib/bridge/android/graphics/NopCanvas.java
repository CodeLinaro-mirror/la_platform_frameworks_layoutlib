/*
 * Copyright (C) 2016 The Android Open Source Project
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

import android.graphics.Bitmap;
import android.graphics.BlendMode;
import android.graphics.Canvas;
import android.graphics.DrawFilter;
import android.graphics.Matrix;
import android.graphics.Matrix44;
import android.graphics.Mesh;
import android.graphics.NinePatch;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Picture;
import android.graphics.PorterDuff.Mode;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Region;
import android.graphics.RenderNode;
import android.graphics.Shader;
import android.graphics.fonts.Font;
import android.graphics.text.MeasuredText;

/**
 * Canvas implementation that does not do any rendering
 */
public class NopCanvas extends Canvas {

    private final boolean mInitialized;

    public NopCanvas() {
        super();
        mInitialized = true;
    }

    @Override
    public boolean isHardwareAccelerated() {
        // Return true during construction so Canvas.<init>() skips nInitRaster and Cleaner
        // registration. After construction, return false so views don't attempt to cast
        // this canvas to RecordingCanvas (e.g. in View#drawBackground).
        return !mInitialized;
    }

    @Override
    public boolean isOpaque() {
        return false;
    }

    @Override
    public boolean isHighContrastTextEnabled() {
        return false;
    }

    @Override
    public int saveUnclippedLayer(int left, int top, int right, int bottom) {
        return 0;
    }

    @Override
    public void restoreUnclippedLayer(int saveCount, Paint paint) {
    }

    @Override
    public int getWidth() {
        return 0;
    }

    @Override
    public int getHeight() {
        return 0;
    }

    @Override
    public void setBitmap(Bitmap bitmap) {
    }

    @Override
    public void translate(float dx, float dy) {
    }

    @Override
    public void scale(float sx, float sy) {
    }

    @Override
    public void rotate(float degrees) {
    }

    @Override
    public void skew(float sx, float sy) {
    }

    @Override
    public void concat(Matrix matrix) {
    }

    @Override
    public void concat(Matrix44 m) {
    }

    @Override
    public void setMatrix(Matrix matrix) {
    }

    @Override
    public void getMatrix(Matrix ctm) {
    }

    @Override
    public boolean clipRect(RectF rect, Region.Op op) {
        return true;
    }

    @Override
    public boolean clipRect(Rect rect, Region.Op op) {
        return true;
    }

    @Override
    public boolean clipRectUnion(Rect rect) {
        return true;
    }

    @Override
    public boolean clipRect(RectF rect) {
        return true;
    }

    @Override
    public boolean clipOutRect(RectF rect) {
        return true;
    }

    @Override
    public boolean clipRect(Rect rect) {
        return true;
    }

    @Override
    public boolean clipOutRect(Rect rect) {
        return true;
    }

    @Override
    public boolean clipRect(float left, float top, float right, float bottom, Region.Op op) {
        return true;
    }

    @Override
    public boolean clipRect(float left, float top, float right, float bottom) {
        return true;
    }

    @Override
    public boolean clipOutRect(float left, float top, float right, float bottom) {
        return true;
    }

    @Override
    public boolean clipRect(int left, int top, int right, int bottom) {
        return true;
    }

    @Override
    public boolean clipOutRect(int left, int top, int right, int bottom) {
        return true;
    }

    @Override
    public boolean clipPath(Path path, Region.Op op) {
        return true;
    }

    @Override
    public boolean clipPath(Path path) {
        return true;
    }

    @Override
    public boolean clipOutPath(Path path) {
        return true;
    }

    @Override
    public void clipShader(Shader shader) {
    }

    @Override
    public void clipOutShader(Shader shader) {
    }

    @Override
    public void setDrawFilter(DrawFilter filter) {
    }

    @Override
    public boolean quickReject(RectF rect) {
        return false;
    }

    @Override
    public boolean quickReject(Path path) {
        return false;
    }

    @Override
    public boolean getClipBounds(Rect bounds) {
        if (bounds != null) {
            bounds.setEmpty();
        }
        return false;
    }

    @Override
    public int save() {
        return 0;
    }

    @Override
    public int save(int saveFlags) {
        return 0;
    }

    @Override
    public int saveLayer(RectF bounds, Paint paint, int saveFlags) {
        return 0;
    }

    @Override
    public int saveLayer(RectF bounds, Paint paint) {
        return 0;
    }

    @Override
    public int saveLayer(float left, float top, float right, float bottom, Paint paint,
            int saveFlags) {
        return 0;
    }

    @Override
    public int saveLayer(float left, float top, float right, float bottom, Paint paint) {
        return 0;
    }

    @Override
    public int saveLayerAlpha(RectF bounds, int alpha, int saveFlags) {
        return 0;
    }

    @Override
    public int saveLayerAlpha(RectF bounds, int alpha) {
        return 0;
    }

    @Override
    public int saveLayerAlpha(float left, float top, float right, float bottom, int alpha,
            int saveFlags) {
        return 0;
    }

    @Override
    public int saveLayerAlpha(float left, float top, float right, float bottom, int alpha) {
        return 0;
    }

    @Override
    public void restore() {
    }

    @Override
    public int getSaveCount() {
        return 0;
    }

    @Override
    public void restoreToCount(int saveCount) {
    }

    @Override
    public void drawRGB(int r, int g, int b) {
    }

    @Override
    public void drawARGB(int a, int r, int g, int b) {
    }

    @Override
    public void drawColor(int color) {
    }

    @Override
    public void drawColor(int color, Mode mode) {
    }

    @Override
    public void drawPaint(Paint paint) {
    }

    @Override
    public void drawPoints(float[] pts, int offset, int count, Paint paint) {
    }

    @Override
    public void drawPoints(float[] pts, Paint paint) {
    }

    @Override
    public void drawPoint(float x, float y, Paint paint) {
    }

    @Override
    public void drawLine(float startX, float startY, float stopX, float stopY, Paint paint) {
    }

    @Override
    public void drawLines(float[] pts, int offset, int count, Paint paint) {
    }

    @Override
    public void drawLines(float[] pts, Paint paint) {
    }

    @Override
    public void drawRect(RectF rect, Paint paint) {
    }

    @Override
    public void drawRect(Rect r, Paint paint) {
    }

    @Override
    public void drawRect(float left, float top, float right, float bottom, Paint paint) {
    }

    @Override
    public void drawOval(RectF oval, Paint paint) {
    }

    @Override
    public void drawOval(float left, float top, float right, float bottom, Paint paint) {
    }

    @Override
    public void drawCircle(float cx, float cy, float radius, Paint paint) {
    }

    @Override
    public void drawArc(RectF oval, float startAngle, float sweepAngle, boolean useCenter,
            Paint paint) {
    }

    @Override
    public void drawArc(float left, float top, float right, float bottom, float startAngle,
            float sweepAngle, boolean useCenter, Paint paint) {
    }

    @Override
    public void drawRoundRect(RectF rect, float rx, float ry, Paint paint) {
    }

    @Override
    public void drawRoundRect(float left, float top, float right, float bottom, float rx, float ry,
            Paint paint) {
    }

    @Override
    public void drawPath(Path path, Paint paint) {
    }

    @Override
    public void drawRegion(Region region, Paint paint) {
    }

    @Override
    protected void throwIfCannotDraw(Bitmap bitmap) {
    }

    @Override
    public void drawPatch(NinePatch patch, Rect dst, Paint paint) {
    }

    @Override
    public void drawPatch(NinePatch patch, RectF dst, Paint paint) {
    }

    @Override
    public void drawBitmap(Bitmap bitmap, float left, float top, Paint paint) {
    }

    @Override
    public void drawBitmap(Bitmap bitmap, Rect src, RectF dst, Paint paint) {
    }

    @Override
    public void drawBitmap(Bitmap bitmap, Rect src, Rect dst, Paint paint) {
    }

    @Override
    public void drawBitmap(int[] colors, int offset, int stride, float x, float y, int width,
            int height, boolean hasAlpha, Paint paint) {
    }

    @Override
    public void drawBitmap(int[] colors, int offset, int stride, int x, int y, int width,
            int height, boolean hasAlpha, Paint paint) {
    }

    @Override
    public void drawBitmap(Bitmap bitmap, Matrix matrix, Paint paint) {
    }

    @Override
    public void drawBitmapMesh(Bitmap bitmap, int meshWidth, int meshHeight, float[] verts,
            int vertOffset, int[] colors, int colorOffset, Paint paint) {
    }

    @Override
    public void drawMesh(Mesh mesh, BlendMode blendMode, Paint paint) {
    }

    @Override
    public void drawVertices(VertexMode mode, int vertexCount, float[] verts, int vertOffset,
            float[] texs, int texOffset, int[] colors, int colorOffset, short[] indices,
            int indexOffset, int indexCount, Paint paint) {
    }

    @Override
    public void drawText(char[] text, int index, int count, float x, float y, Paint paint) {
    }

    @Override
    public void drawText(String text, float x, float y, Paint paint) {
    }

    @Override
    public void drawText(String text, int start, int end, float x, float y, Paint paint) {
    }

    @Override
    public void drawText(CharSequence text, int start, int end, float x, float y, Paint paint) {
    }

    @Override
    public void drawTextRun(char[] text, int index, int count, int contextIndex, int contextCount,
            float x, float y, boolean isRtl, Paint paint) {
    }

    @Override
    public void drawTextRun(CharSequence text, int start, int end, int contextStart, int contextEnd,
            float x, float y, boolean isRtl, Paint paint) {
    }

    @Override
    public void drawPosText(char[] text, int index, int count, float[] pos, Paint paint) {
    }

    @Override
    public void drawPosText(String text, float[] pos, Paint paint) {
    }

    @Override
    public void drawTextOnPath(char[] text, int index, int count, Path path, float hOffset,
            float vOffset, Paint paint) {
    }

    @Override
    public void drawTextOnPath(String text, Path path, float hOffset, float vOffset, Paint paint) {
    }

    @Override
    public void drawPicture(Picture picture) {
    }

    @Override
    public void drawPicture(Picture picture, RectF dst) {
    }

    @Override
    public void drawPicture(Picture picture, Rect dst) {
    }

    @Override
    public boolean quickReject(float left, float top, float right, float bottom) {
        return false;
    }

    @Override
    public void drawColor(long color) {
    }

    @Override
    public void drawColor(int color, BlendMode mode) {
    }

    @Override
    public void drawColor(long color, BlendMode mode) {
    }

    @Override
    public void drawDoubleRoundRect(RectF outer, float outerRx, float outerRy,
            RectF inner, float innerRx, float innerRy, Paint paint) {
    }

    @Override
    public void drawDoubleRoundRect(RectF outer, float[] outerRadii,
            RectF inner, float[] innerRadii, Paint paint) {
    }

    @Override
    public void drawGlyphs(int[] glyphIds, int glyphIdOffset, float[] positions,
            int positionOffset, int glyphCount, Font font, Paint paint) {
    }

    @Override
    public void drawTextRun(MeasuredText text, int start, int end, int contextStart,
            int contextEnd, float x, float y, boolean isRtl, Paint paint) {
    }

    @Override
    public void drawRenderNode(RenderNode renderNode) {
    }

    @Override
    public void punchHole(float left, float top, float right, float bottom, float rx, float ry,
            float alpha) {
    }
}
