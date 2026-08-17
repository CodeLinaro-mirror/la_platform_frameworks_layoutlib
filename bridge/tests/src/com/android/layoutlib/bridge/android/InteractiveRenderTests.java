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
import com.android.internal.lang.System_Delegate;
import com.android.layoutlib.bridge.SessionInteractiveData;
import com.android.layoutlib.bridge.intensive.setup.LayoutPullParser;
import com.android.layoutlib.bridge.intensive.setup.LayoutlibBridgeClientCallback;


import org.junit.After;
import org.junit.Test;

import android.os.Handler;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Choreographer;
import android.view.animation.AnimationUtils;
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
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertTrue;

/**
 * Tests for interactive rendering capabilities in Layoutlib.
 */
public class InteractiveRenderTests extends InteractiveTestBase {

    private boolean mButtonClicked = false;

    @After
    public void cleanup() {
        endSession();
        SessionInteractiveData.sLastSessionTime.remove();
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
                .disableDecoration()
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

        // 4. Simulate a click event using exact screen center of the button
        int[] buttonLoc = new int[2];
        View btnView = (View) mSession.getRootViews().getFirst()
                .getChildren().getFirst().getViewObject();
        btnView.getLocationOnScreen(buttonLoc);
        int clickX = buttonLoc[0] + btnView.getWidth() / 2;
        int clickY = buttonLoc[1] + btnView.getHeight() / 2;
        dispatchTouchEvent(RenderSession.TouchEventType.PRESS, clickX, clickY);
        advanceTime(TimeUnit.MILLISECONDS.toNanos(100));
        dispatchTouchEvent(RenderSession.TouchEventType.RELEASE, clickX, clickY);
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
                getSessionParamsBuilder().setParser(parser).setCallback(layoutLibCallback).disableDecoration()
                        .build();

        // 2. Start the interactive session
        startSession(params);

        final List<MotionEvent> events = new ArrayList<>();

        // 3. Add touch listener
        mSession.execute(() -> {
            ViewInfo rootInfo = mSession.getRootViews().getFirst();
            ViewInfo viewInfo = rootInfo.getChildren().getFirst();
            View view = (View) viewInfo.getViewObject();
            view.setOnTouchListener((v, event) -> {
                events.add(MotionEvent.obtain(event));
                return true;
            });
        });

        // 4. Simulate a drag event using exact screen coordinates of touch_view
        int[] viewLoc = new int[2];
        View targetView = (View) mSession.getRootViews().getFirst()
                .getChildren().getFirst().getViewObject();
        targetView.getLocationOnScreen(viewLoc);
        int startX = viewLoc[0] + 50;
        int startY = viewLoc[1] + 50;
        dispatchTouchEvent(RenderSession.TouchEventType.PRESS, startX, startY);
        advanceTime(TimeUnit.MILLISECONDS.toNanos(100));
        dispatchTouchEvent(RenderSession.TouchEventType.DRAG, startX + 10, startY + 10);
        advanceTime(TimeUnit.MILLISECONDS.toNanos(100));
        dispatchTouchEvent(RenderSession.TouchEventType.DRAG, startX + 20, startY + 20);
        advanceTime(TimeUnit.MILLISECONDS.toNanos(100));
        dispatchTouchEvent(RenderSession.TouchEventType.RELEASE, startX + 20, startY + 20);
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
                getSessionParamsBuilder().setParser(parser).setCallback(layoutLibCallback).disableDecoration()
                        .build();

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

        // 4. Simulate key events using a lightweight component (avoid AWT peer timeout)
        Component dummy = new java.awt.Component() {};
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

    @Test
    public void testOneChoreographerPerSession() {
        String layoutStr = "<FrameLayout xmlns:android=\"http://schemas.android.com/apk/res/android\"\n" +
                "              android:layout_width=\"match_parent\"\n" +
                "              android:layout_height=\"match_parent\"/>";

        LayoutPullParser parser1 = LayoutPullParser.createFromString(layoutStr);
        LayoutlibBridgeClientCallback callback1 =
                new LayoutlibBridgeClientCallback(mDefaultClassLoader,
                        "com.android.layoutlib.test.myapplication", mIdManager);
        SessionParams params1 = getSessionParamsBuilder()
                .setParser(parser1)
                .setCallback(callback1)
                .disableDecoration()
                .build();

        LayoutPullParser parser2 = LayoutPullParser.createFromString(layoutStr);
        LayoutlibBridgeClientCallback callback2 =
                new LayoutlibBridgeClientCallback(mDefaultClassLoader,
                        "com.android.layoutlib.test.myapplication", mIdManager);
        SessionParams params2 = getSessionParamsBuilder()
                .setParser(parser2)
                .setCallback(callback2)
                .disableDecoration()
                .build();

        RenderSession session1 = sBridge.createSession(params1);
        RenderSession session2 = sBridge.createSession(params2);

        try {
            Choreographer[] choreographers = new Choreographer[2];
            session1.execute(() -> choreographers[0] = Choreographer.getInstance());
            session2.execute(() -> choreographers[1] = Choreographer.getInstance());

            assertNotNull("Session 1 choreographer should not be null", choreographers[0]);
            assertNotNull("Session 2 choreographer should not be null", choreographers[1]);
            assertNotSame("Each RenderSession must have its own distinct Choreographer instance",
                    choreographers[0], choreographers[1]);
        } finally {
            session1.dispose();
            session2.dispose();
        }
    }

    @Test
    public void testClockPerSessionIsolation() {
        String layoutStr = "<FrameLayout xmlns:android=\"http://schemas.android.com/apk/res/android\"\n" +
                "              android:layout_width=\"match_parent\"\n" +
                "              android:layout_height=\"match_parent\"/>";

        LayoutPullParser parser1 = LayoutPullParser.createFromString(layoutStr);
        LayoutlibBridgeClientCallback callback1 =
                new LayoutlibBridgeClientCallback(mDefaultClassLoader,
                        "com.android.layoutlib.test.myapplication", mIdManager);
        SessionParams params1 = getSessionParamsBuilder()
                .setParser(parser1)
                .setCallback(callback1)
                .disableDecoration()
                .build();

        LayoutPullParser parser2 = LayoutPullParser.createFromString(layoutStr);
        LayoutlibBridgeClientCallback callback2 =
                new LayoutlibBridgeClientCallback(mDefaultClassLoader,
                        "com.android.layoutlib.test.myapplication", mIdManager);
        SessionParams params2 = getSessionParamsBuilder()
                .setParser(parser2)
                .setCallback(callback2)
                .disableDecoration()
                .build();

        RenderSession session1 = sBridge.createSession(params1);
        RenderSession session2 = sBridge.createSession(params2);

        try {
            session1.setSystemTimeNanos(1000L);
            session2.setSystemTimeNanos(5000L);
            session1.executeCallbacks(2000L);
            session2.executeCallbacks(8000L);

            long[] session1Nanos = new long[1];
            long[] session2Nanos = new long[1];

            session1.execute(() -> session1Nanos[0] = System_Delegate.nanoTime());
            session2.execute(() -> session2Nanos[0] = System_Delegate.nanoTime());

            assertEquals(2000L, session1Nanos[0]);
            assertEquals(8000L, session2Nanos[0]);
        } finally {
            session1.dispose();
            session2.dispose();
        }
    }

    @Test
    public void testCallbackExecutionUptimeTimebase() {
        String layoutStr = "<FrameLayout xmlns:android=\"http://schemas.android.com/apk/res/android\"\n" +
                "              android:layout_width=\"match_parent\"\n" +
                "              android:layout_height=\"match_parent\"/>";

        LayoutPullParser parser = LayoutPullParser.createFromString(layoutStr);
        LayoutlibBridgeClientCallback callback =
                new LayoutlibBridgeClientCallback(mDefaultClassLoader,
                        "com.android.layoutlib.test.myapplication", mIdManager);
        SessionParams params = getSessionParamsBuilder()
                .setParser(parser)
                .setCallback(callback)
                .disableDecoration()
                .build();

        RenderSession session = sBridge.createSession(params);
        try {
            long bootTimeNanos = TimeUnit.MILLISECONDS.toNanos(871732800000L);
            session.setSystemTimeNanos(bootTimeNanos);

            boolean[] handlerExecuted = new boolean[1];
            boolean[] frameExecuted = new boolean[1];
            Handler[] handler = new Handler[1];

            session.execute(() -> {
                handler[0] = new Handler();
                handler[0].postDelayed(() -> handlerExecuted[0] = true, 100);

                Choreographer choreographer = Choreographer.getInstance();
                choreographer.postCallbackDelayed(Choreographer.CALLBACK_ANIMATION,
                        () -> frameExecuted[0] = true, null, 100);
            });

            // Advance by 50ms in nanoTime (uptime is 50ms, dueTime is 100ms)
            session.executeCallbacks(bootTimeNanos + TimeUnit.MILLISECONDS.toNanos(50));
            assertFalse("Handler callback executed too early", handlerExecuted[0]);
            assertFalse("Choreographer callback executed too early", frameExecuted[0]);

            // Advance by 150ms in nanoTime (uptime is 150ms, dueTime is 100ms)
            session.executeCallbacks(bootTimeNanos + TimeUnit.MILLISECONDS.toNanos(150));
            assertTrue("Handler callback should have executed", handlerExecuted[0]);
            assertTrue("Choreographer callback should have executed", frameExecuted[0]);
        } finally {
            session.dispose();
        }
    }

    @Test
    public void testSecondSessionInteractiveNoDelay() {
        String layoutStr = "<FrameLayout xmlns:android=\"http://schemas.android.com/apk/res/android\"\n" +
                "              android:layout_width=\"match_parent\"\n" +
                "              android:layout_height=\"match_parent\"/>";

        LayoutPullParser parser1 = LayoutPullParser.createFromString(layoutStr);
        LayoutlibBridgeClientCallback callback1 =
                new LayoutlibBridgeClientCallback(mDefaultClassLoader,
                        "com.android.layoutlib.test.myapplication", mIdManager);
        SessionParams params1 = getSessionParamsBuilder()
                .setParser(parser1)
                .setCallback(callback1)
                .disableDecoration()
                .build();

        LayoutPullParser parser2 = LayoutPullParser.createFromString(layoutStr);
        LayoutlibBridgeClientCallback callback2 =
                new LayoutlibBridgeClientCallback(mDefaultClassLoader,
                        "com.android.layoutlib.test.myapplication", mIdManager);
        SessionParams params2 = getSessionParamsBuilder()
                .setParser(parser2)
                .setCallback(callback2)
                .disableDecoration()
                .build();

        RenderSession session1 = sBridge.createSession(params1);
        try {
            // Run session 1 up to 10,000 ms
            session1.setSystemTimeNanos(TimeUnit.MILLISECONDS.toNanos(10000));
            session1.executeCallbacks(TimeUnit.MILLISECONDS.toNanos(10000));
        } finally {
            session1.dispose();
        }

        // Create session 2 starting at 0 ms
        RenderSession session2 = sBridge.createSession(params2);
        try {
            session2.setSystemTimeNanos(0);

            boolean[] callbackExecuted = new boolean[1];
            session2.execute(() -> {
                Choreographer choreographer = Choreographer.getInstance();
                choreographer.postCallbackDelayed(Choreographer.CALLBACK_ANIMATION,
                        () -> callbackExecuted[0] = true, null, 16);
            });

            // Advance session 2 to 20ms: callback scheduled at 16ms should execute immediately
            session2.executeCallbacks(TimeUnit.MILLISECONDS.toNanos(20));
            assertTrue("Session 2 animation callback should have executed without delay",
                    callbackExecuted[0]);
        } finally {
            session2.dispose();
        }
    }
}

