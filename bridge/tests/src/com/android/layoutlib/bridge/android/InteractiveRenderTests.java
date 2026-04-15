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

package com.android.layoutlib.bridge.android;

import com.android.ide.common.rendering.api.RenderSession;
import com.android.ide.common.rendering.api.SessionParams;
import com.android.ide.common.rendering.api.ViewInfo;
import com.android.layoutlib.bridge.intensive.setup.LayoutPullParser;
import com.android.layoutlib.bridge.intensive.setup.LayoutlibBridgeClientCallback;


import org.junit.After;
import org.junit.Test;

import android.text.Editable;
import android.text.TextWatcher;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;

import java.awt.Component;
import java.awt.event.KeyEvent;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

/**
 * Tests for interactive rendering capabilities in Layoutlib.
 */
public class InteractiveRenderTests extends InteractiveTestBase {

    private boolean mButtonClicked = false;

    @After
    public void cleanup() {
        endSession();
    }

    @Test
    public void testButtonClickInteraction() throws ClassNotFoundException {
        // 1. Create layout with a Button
        String layoutStr = "<LinearLayout xmlns:android=\"http://schemas.android.com/apk/res/android\"\n" +
                "              android:padding=\"16dp\"\n" +
                "              android:orientation=\"vertical\"\n" +
                "              android:layout_width=\"match_parent\"\n" +
                "              android:layout_height=\"match_parent\">\n" +
                "    <Button\n" +
                "        android:id=\"@+id/click_button\"\n" +
                "        android:text=\"Click Me\"\n" +
                "        android:layout_width=\"wrap_content\"\n" +
                "        android:layout_height=\"wrap_content\"/>\n" +
                "</LinearLayout>";

        LayoutPullParser parser = LayoutPullParser.createFromString(layoutStr);

        LayoutlibBridgeClientCallback layoutLibCallback =
                new LayoutlibBridgeClientCallback(mDefaultClassLoader,
                        "com.android.layoutlib.test.myapplication", mIdManager);

        SessionParams params = getSessionParamsBuilder()
                .setParser(parser)
                .setCallback(layoutLibCallback)
                .build();

        // 2. Start the interactive session
        startSession(params);

        // 3. Add click listener from within session context
        mSession.execute(() -> {
            List<ViewInfo> roots = mSession.getRootViews();
            assertFalse("No root views found", roots.isEmpty());

            ViewInfo rootInfo = roots.getFirst();
            assertFalse("Root view has no children", rootInfo.getChildren().isEmpty());

            ViewInfo buttonInfo = rootInfo.getChildren().getFirst(); // Button is the first child
            assertNotNull("ButtonInfo has no view object", buttonInfo.getViewObject());

            Button button = (Button) buttonInfo.getViewObject();
            button.setOnClickListener(v -> mButtonClicked = true);
        });

        // 4. Simulate a click event
        // coordinates (180, 288) hit the center of the button
        dispatchTouchEvent(RenderSession.TouchEventType.PRESS, 180, 288);
        advanceTime(TimeUnit.MILLISECONDS.toNanos(100));
        dispatchTouchEvent(RenderSession.TouchEventType.RELEASE, 180, 288);
        advanceTime(TimeUnit.MILLISECONDS.toNanos(100));

        // 5. Verify listener was called
        assertTrue("Button was not clicked", mButtonClicked);
    }

    @Test
    public void testDragInteraction() {
        // 1. Create layout with a View
        String layoutStr =
                "<LinearLayout xmlns:android=\"http://schemas.android.com/apk/res/android\"\n" +
                        "              android:padding=\"16dp\"\n" +
                        "              android:orientation=\"vertical\"\n" +
                        "              android:layout_width=\"match_parent\"\n" +
                        "              android:layout_height=\"match_parent\">\n" +
                        "    <View\n" +
                        "        android:id=\"@+id/touch_view\"\n" +
                        "        android:layout_width=\"100dp\"\n" +
                        "        android:layout_height=\"100dp\"/>\n" +
                        "</LinearLayout>";

        LayoutPullParser parser = LayoutPullParser.createFromString(layoutStr);

        LayoutlibBridgeClientCallback layoutLibCallback =
                new LayoutlibBridgeClientCallback(mDefaultClassLoader,
                        "com.android.layoutlib.test.myapplication", mIdManager);

        SessionParams params =
                getSessionParamsBuilder().setParser(parser).setCallback(layoutLibCallback).build();

        // 2. Start the interactive session
        startSession(params);

        final List<MotionEvent> events = new ArrayList<>();

        // 3. Add touch listener
        mSession.execute(() -> {
            View view =
                    (View) mSession.getRootViews().getFirst().getChildren()
                            .getFirst().getViewObject();
            view.setOnTouchListener((v, event) -> {
                events.add(MotionEvent.obtain(event));
                return true;
            });
        });

        // 4. Simulate a drag event
        dispatchTouchEvent(RenderSession.TouchEventType.PRESS, 50, 50);
        advanceTime(TimeUnit.MILLISECONDS.toNanos(100));
        dispatchTouchEvent(RenderSession.TouchEventType.DRAG, 60, 60);
        advanceTime(TimeUnit.MILLISECONDS.toNanos(100));
        dispatchTouchEvent(RenderSession.TouchEventType.DRAG, 70, 70);
        advanceTime(TimeUnit.MILLISECONDS.toNanos(100));
        dispatchTouchEvent(RenderSession.TouchEventType.RELEASE, 70, 70);
        advanceTime(TimeUnit.MILLISECONDS.toNanos(100));

        // 5. Verify events
        assertEquals(4, events.size());
        assertEquals(MotionEvent.ACTION_DOWN, events.get(0).getAction());
        assertEquals(MotionEvent.ACTION_MOVE, events.get(1).getAction());
        assertEquals(MotionEvent.ACTION_MOVE, events.get(2).getAction());
        assertEquals(MotionEvent.ACTION_UP, events.get(3).getAction());

        assertEquals(50f, events.get(0).getX(), 0.1f);
        assertEquals(60f, events.get(1).getX(), 0.1f);
        assertEquals(70f, events.get(2).getX(), 0.1f);
    }

    @Test
    public void testKeyEventInteraction() {
        // 1. Create layout with an EditText
        String layoutStr =
                "<LinearLayout xmlns:android=\"http://schemas.android.com/apk/res/android\"\n" +
                        "              android:padding=\"16dp\"\n" +
                        "              android:orientation=\"vertical\"\n" +
                        "              android:layout_width=\"match_parent\"\n" +
                        "              android:layout_height=\"match_parent\">\n" +
                        "    <EditText\n" +
                        "        android:id=\"@+id/edit_text\"\n" +
                        "        android:layout_width=\"match_parent\"\n" +
                        "        android:layout_height=\"wrap_content\"/>\n" +
                        "</LinearLayout>";

        LayoutPullParser parser = LayoutPullParser.createFromString(layoutStr);

        LayoutlibBridgeClientCallback layoutLibCallback =
                new LayoutlibBridgeClientCallback(mDefaultClassLoader,
                        "com.android.layoutlib.test.myapplication", mIdManager);

        SessionParams params =
                getSessionParamsBuilder().setParser(parser).setCallback(layoutLibCallback).build();

        // 2. Start the interactive session
        startSession(params);

        final StringBuilder textReceived = new StringBuilder();

        // 3. Focus the EditText and send key events
        mSession.execute(() -> {
            View root = (View) mSession.getRootViews().getFirst().getViewObject();
            EditText editText = (EditText) ((ViewGroup) root).getChildAt(0);
            editText.requestFocus();
            editText.addTextChangedListener(new TextWatcher() {
                @Override
                public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

                @Override
                public void onTextChanged(CharSequence s, int start, int before, int count) {
                    textReceived.setLength(0);
                    textReceived.append(s.toString());
                }

                @Override
                public void afterTextChanged(Editable s) {}
            });
        });

        // 4. Simulate key events
        Component dummy = new java.awt.Button();
        mSession.triggerKeyEvent(
                new KeyEvent(dummy, KeyEvent.KEY_PRESSED, 0, 0, KeyEvent.VK_A, 'a'));
        mSession.triggerKeyEvent(
                new KeyEvent(dummy, KeyEvent.KEY_RELEASED, 0, 0, KeyEvent.VK_A, 'a'));
        advanceTime(TimeUnit.MILLISECONDS.toNanos(100));

        mSession.triggerKeyEvent(
                new KeyEvent(dummy, KeyEvent.KEY_PRESSED, 0, 0, KeyEvent.VK_B, 'b'));
        mSession.triggerKeyEvent(
                new KeyEvent(dummy, KeyEvent.KEY_RELEASED, 0, 0, KeyEvent.VK_B, 'b'));
        advanceTime(TimeUnit.MILLISECONDS.toNanos(100));

        // 5. Verify text
        assertEquals("ab", textReceived.toString());
    }
}

