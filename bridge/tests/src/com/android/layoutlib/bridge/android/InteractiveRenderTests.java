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

import com.android.ide.common.rendering.api.RecyclableImage;
import com.android.ide.common.rendering.api.RenderSession;
import com.android.ide.common.rendering.api.Result;
import com.android.ide.common.rendering.api.SessionParams;
import com.android.ide.common.rendering.api.ViewInfo;
import com.android.layoutlib.bridge.SessionInteractiveData;
import com.android.layoutlib.bridge.bars.SoftKeyboardBar;
import com.android.layoutlib.bridge.impl.RenderAction;
import com.android.layoutlib.bridge.intensive.setup.LayoutPullParser;
import com.android.layoutlib.bridge.intensive.setup.LayoutlibBridgeClientCallback;

import org.junit.After;
import org.junit.Test;

import android.app.AlertDialog;
import android.content.Context;
import android.graphics.Rect;
import android.graphics.RectF;
import android.os.Handler;
import android.os.SystemClock;
import android.view.Choreographer;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewRootImpl_Accessor;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.view.WindowManagerGlobal;
import android.view.animation.AnimationUtils;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.concurrent.TimeUnit;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/**
 * Tests for interactive rendering capabilities in Layoutlib.
 */
public class InteractiveRenderTests extends InteractiveTestBase {

    private boolean mButtonClicked = false;

    @After
    public void cleanup() {
        endSession();
        SessionInteractiveData.sLastSessionTime.set(
                SessionInteractiveData.INITIAL_TIME_OFFSET_NANOS);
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
                new LayoutlibBridgeClientCallback(getLogger(), mDefaultClassLoader,
                        "com.android.layoutlib.test.myapplication");
        layoutLibCallback.initResources();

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
    public void testInitialUptimeAndAnimationTimeNonZero() {
        String layoutStr = "<FrameLayout xmlns:android=\"http://schemas.android.com/apk/res/android\"\n" +
                "              android:layout_width=\"match_parent\"\n" +
                "              android:layout_height=\"match_parent\"/>";

        LayoutPullParser parser = LayoutPullParser.createFromString(layoutStr);
        LayoutlibBridgeClientCallback callback =
                new LayoutlibBridgeClientCallback(getLogger(), mDefaultClassLoader,
                        "com.android.layoutlib.test.myapplication");
        SessionParams params = getSessionParamsBuilder()
                .setParser(parser)
                .setCallback(callback)
                .disableDecoration()
                .build();

        RenderSession session = sBridge.createSession(params);
        try {
            long expectedInitialMillis =
                    TimeUnit.NANOSECONDS.toMillis(SessionInteractiveData.INITIAL_TIME_OFFSET_NANOS);
            long[] initialTimes = new long[2];
            session.execute(() -> {
                initialTimes[0] = SystemClock.uptimeMillis();
                initialTimes[1] = AnimationUtils.currentAnimationTimeMillis();
            });
            assertTrue("Initial SystemClock.uptimeMillis() should be > 0", initialTimes[0] > 0L);
            assertTrue("Initial AnimationUtils.currentAnimationTimeMillis() should be > 0",
                    initialTimes[1] > 0L);
            assertEquals(expectedInitialMillis, initialTimes[0]);
            assertEquals(expectedInitialMillis, initialTimes[1]);

            session.setSystemTimeNanos(0L);
            long[] zeroSetTimes = new long[2];
            session.execute(() -> {
                zeroSetTimes[0] = SystemClock.uptimeMillis();
                zeroSetTimes[1] = AnimationUtils.currentAnimationTimeMillis();
            });
            assertTrue("SystemClock.uptimeMillis() after setSystemTimeNanos(0) should be > 0",
                    zeroSetTimes[0] > 0L);
            assertTrue("AnimationUtils.currentAnimationTimeMillis() after setSystemTimeNanos(0) "
                    + "should be > 0", zeroSetTimes[1] > 0L);
            assertEquals(expectedInitialMillis, zeroSetTimes[0]);
            assertEquals(expectedInitialMillis, zeroSetTimes[1]);
        } finally {
            session.dispose();
        }
    }

    @Test
    public void testShowImeAndDialogZOrdering() {
        String layoutStr = "<FrameLayout xmlns:android=\"http://schemas.android.com/apk/res/android\"\n" +
                "              android:layout_width=\"match_parent\"\n" +
                "              android:layout_height=\"match_parent\"/>";

        LayoutPullParser parser = LayoutPullParser.createFromString(layoutStr);
        LayoutlibBridgeClientCallback callback =
                new LayoutlibBridgeClientCallback(getLogger(), mDefaultClassLoader,
                        "com.android.layoutlib.test.myapplication");
        SessionParams params = getSessionParamsBuilder()
                .setParser(parser)
                .setCallback(callback)
                .setFlag(RenderParamsFlags.FLAG_KEY_SHOW_IME, true)
                .build();

        startSession(params);

        AlertDialog[] dialogHolder = new AlertDialog[1];
        mSession.execute(() -> {
            View root = (View) mSession.getRootViews().getFirst().getViewObject();
            AlertDialog dialog = new AlertDialog.Builder(root.getContext())
                    .setTitle("Dialog Title")
                    .setMessage("Dialog content")
                    .create();
            dialog.show();
            dialogHolder[0] = dialog;
        });

        mSession.render(50000);

        mSession.execute(() -> {
            List<View> windowViews = WindowManagerGlobal.getInstance().getWindowViews();
            View dialogDecor = dialogHolder[0].getWindow().getDecorView();
            SoftKeyboardBar imeView = null;
            for (View v : windowViews) {
                if (v instanceof SoftKeyboardBar skb) {
                    imeView = skb;
                }
            }
            assertNotNull("SoftKeyboardBar window should be present", imeView);

            WindowManager.LayoutParams dialogLp =
                    (WindowManager.LayoutParams) dialogDecor.getLayoutParams();
            WindowManager.LayoutParams imeLp =
                    (WindowManager.LayoutParams) imeView.getLayoutParams();
            assertEquals(WindowManager.LayoutParams.TYPE_INPUT_METHOD, imeLp.type);
            assertTrue("IME window type must be above Dialog window type",
                    imeLp.type > dialogLp.type);

            WindowInsets dialogInsets = dialogDecor.getRootWindowInsets();
            assertNotNull("Dialog root WindowInsets should not be null", dialogInsets);
            assertTrue("Dialog should also receive visible IME insets",
                    dialogInsets.isVisible(WindowInsets.Type.ime()));
            assertTrue("Dialog IME bottom inset should be positive",
                    dialogInsets.getInsets(WindowInsets.Type.ime()).bottom > 0);
        });
    }

    @Test
    public void testInteractiveImeShowHideAndKeyPress() {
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
        LayoutlibBridgeClientCallback callback =
                new LayoutlibBridgeClientCallback(getLogger(), mDefaultClassLoader,
                        "com.android.layoutlib.test.myapplication");
        SessionParams params = getSessionParamsBuilder()
                .setParser(parser)
                .setCallback(callback)
                .build();

        startSession(params);

        EditText[] editTextHolder = new EditText[1];
        mSession.execute(() -> {
            View root = (View) mSession.getRootViews().getFirst().getViewObject();
            EditText editText = (EditText) ((ViewGroup) root).getChildAt(0);
            editTextHolder[0] = editText;
            WindowInsets insets = editText.getRootWindowInsets();
            assertNotNull(insets);
            assertFalse("IME should initially be hidden",
                    insets.isVisible(WindowInsets.Type.ime()));
        });

        // 1. Click EditText to focus it and trigger InputMethodManager.showSoftInput
        int[] editLoc = new int[2];
        editTextHolder[0].getLocationOnScreen(editLoc);
        int clickX = editLoc[0] + editTextHolder[0].getWidth() / 2;
        int clickY = editLoc[1] + editTextHolder[0].getHeight() / 2;
        dispatchTouchEvent(RenderSession.TouchEventType.PRESS, clickX, clickY);
        advanceTime(TimeUnit.MILLISECONDS.toNanos(50));
        dispatchTouchEvent(RenderSession.TouchEventType.RELEASE, clickX, clickY);
        advanceTime(TimeUnit.MILLISECONDS.toNanos(50));
        mSession.render(50000);

        int[] keyTapCoords = new int[2];
        mSession.execute(() -> {
            WindowInsets insets = editTextHolder[0].getRootWindowInsets();
            assertTrue("IME should be visible after clicking EditText",
                    insets.isVisible(WindowInsets.Type.ime()));
            assertTrue("IME bottom inset should be positive",
                    insets.getInsets(WindowInsets.Type.ime()).bottom > 0);

            SoftKeyboardBar imeView = null;
            for (View v : WindowManagerGlobal.getInstance().getWindowViews()) {
                if (v instanceof SoftKeyboardBar skb) {
                    imeView = skb;
                }
            }
            assertNotNull("SoftKeyboardBar should be attached", imeView);
            Rect windowFrame = ViewRootImpl_Accessor.getWindowFrame(imeView.getViewRootImpl());
            RectF keyARect = imeView.getKeyBounds("a");
            assertNotNull("Key 'a' bounds should be present", keyARect);
            keyTapCoords[0] = windowFrame.left + Math.round(keyARect.centerX());
            keyTapCoords[1] = windowFrame.top + Math.round(keyARect.centerY());
        });

        // 2. Tap the 'a' key on the SoftKeyboardBar
        dispatchTouchEvent(RenderSession.TouchEventType.PRESS, keyTapCoords[0], keyTapCoords[1]);
        advanceTime(TimeUnit.MILLISECONDS.toNanos(50));
        dispatchTouchEvent(RenderSession.TouchEventType.RELEASE, keyTapCoords[0], keyTapCoords[1]);
        advanceTime(TimeUnit.MILLISECONDS.toNanos(50));

        assertEquals("a", editTextHolder[0].getText().toString());

        // 3. Hide the soft keyboard via InputMethodManager.hideSoftInputFromWindow
        mSession.execute(() -> {
            InputMethodManager imm = (InputMethodManager) editTextHolder[0].getContext()
                    .getSystemService(Context.INPUT_METHOD_SERVICE);
            imm.hideSoftInputFromWindow(editTextHolder[0].getWindowToken(), 0);
        });
        mSession.render(50000);

        mSession.execute(() -> {
            WindowInsets insets = editTextHolder[0].getRootWindowInsets();
            assertFalse("IME should be hidden after hideSoftInputFromWindow",
                    insets.isVisible(WindowInsets.Type.ime()));
            assertEquals(0, insets.getInsets(WindowInsets.Type.ime()).bottom);
        });

        // 4. Trigger show(ime()) and hide(ime()) during performTraversals via
        // OnGlobalLayoutListener
        int[] layoutAction = {1}; // 1 = show, 2 = hide, 0 = none
        mSession.execute(() -> {
            editTextHolder[0].getViewTreeObserver().addOnGlobalLayoutListener(() -> {
                if (layoutAction[0] == 1) {
                    layoutAction[0] = 0;
                    editTextHolder[0].getWindowInsetsController().show(WindowInsets.Type.ime());
                } else if (layoutAction[0] == 2) {
                    layoutAction[0] = 0;
                    editTextHolder[0].getWindowInsetsController().hide(WindowInsets.Type.ime());
                }
            });
            editTextHolder[0].requestLayout();
        });
        mSession.render(50000);

        mSession.execute(() -> {
            WindowInsets insets = editTextHolder[0].getRootWindowInsets();
            assertTrue("IME should remain visible when shown during performTraversals",
                    insets.isVisible(WindowInsets.Type.ime()));
            assertTrue("IME bottom inset should remain positive when shown during "
                    + "performTraversals",
                    insets.getInsets(WindowInsets.Type.ime()).bottom > 0);
            SoftKeyboardBar imeView = null;
            for (View v : WindowManagerGlobal.getInstance().getWindowViews()) {
                if (v instanceof SoftKeyboardBar skb) {
                    imeView = skb;
                }
            }
            assertNotNull("SoftKeyboardBar should be attached when shown during performTraversals",
                    imeView);
            assertTrue("SoftKeyboardBar should have positive measured width and height",
                    imeView.getWidth() > 0 && imeView.getHeight() > 0);

            layoutAction[0] = 2;
            editTextHolder[0].requestLayout();
        });
        mSession.render(50000);

        mSession.execute(() -> {
            WindowInsets insets = editTextHolder[0].getRootWindowInsets();
            assertFalse("IME should be hidden when hidden during performTraversals",
                    insets.isVisible(WindowInsets.Type.ime()));
            assertEquals(0, insets.getInsets(WindowInsets.Type.ime()).bottom);
        });
    }

    @Test
    public void testExecuteCallbacksDrainsHandlerPostedDuringFrame() {
        String layoutStr =
                "<FrameLayout xmlns:android=\"http://schemas.android.com/apk/res/android\"\n"
                        + "    android:layout_width=\"match_parent\"\n"
                        + "    android:layout_height=\"match_parent\" />";
        LayoutPullParser parser = LayoutPullParser.createFromString(layoutStr);
        LayoutlibBridgeClientCallback callback =
                new LayoutlibBridgeClientCallback(getLogger(), mDefaultClassLoader,
                        "com.android.layoutlib.test.myapplication");
        SessionParams params = getSessionParamsBuilder()
                .setParser(parser)
                .setCallback(callback)
                .disableDecoration()
                .build();

        RenderSession session = sBridge.createSession(params);
        try {
            long baseTimeNanos = TimeUnit.MILLISECONDS.toNanos(1000);
            session.setSystemTimeNanos(baseTimeNanos);

            boolean[] preFrameHandlerExecuted = new boolean[1];
            boolean[] frameCallbackExecuted = new boolean[1];
            boolean[] immediateHandlerExecuted = new boolean[1];
            boolean[] delayedHandlerExecuted = new boolean[1];

            session.execute(() -> {
                Handler handler = new Handler();
                handler.post(() -> {
                    preFrameHandlerExecuted[0] = true;
                    Choreographer.getInstance().postFrameCallback(frameTimeNanos -> {
                        frameCallbackExecuted[0] = true;
                        handler.post(() -> immediateHandlerExecuted[0] = true);
                        handler.postDelayed(() -> delayedHandlerExecuted[0] = true, 100);
                    });
                });
            });

            boolean hasMoreCallbacks = session.executeCallbacks(baseTimeNanos);
            assertTrue("Pre-frame Handler callback should have executed",
                    preFrameHandlerExecuted[0]);
            assertTrue("Frame callback should have executed", frameCallbackExecuted[0]);
            assertTrue("Immediate Handler callback posted during doFrame should execute in the "
                    + "same executeCallbacks call", immediateHandlerExecuted[0]);
            assertFalse("Delayed Handler callback posted during doFrame should not execute early",
                    delayedHandlerExecuted[0]);
            assertTrue("executeCallbacks should report pending delayed Handler callback",
                    hasMoreCallbacks);

            hasMoreCallbacks =
                    session.executeCallbacks(baseTimeNanos + TimeUnit.MILLISECONDS.toNanos(100));
            assertTrue("Delayed Handler callback should execute after delay elapses",
                    delayedHandlerExecuted[0]);
            assertFalse("No more Handler callbacks should remain", hasMoreCallbacks);
        } finally {
            session.dispose();
        }
    }

    public static class DefaultExecutorCaller implements Runnable {
        private final Runnable mDelegate;

        public DefaultExecutorCaller(Runnable delegate) {
            mDelegate = delegate;
        }

        @Override
        public void run() {
            mDelegate.run();
        }
    }

    @Test
    public void testDefaultExecutorCallbacksWhenSessionReleased() throws Exception {
        String layoutStr =
                "<FrameLayout xmlns:android=\"http://schemas.android.com/apk/res/android\"\n"
                        + "    android:layout_width=\"match_parent\"\n"
                        + "    android:layout_height=\"match_parent\" />";
        LayoutPullParser parser = LayoutPullParser.createFromString(layoutStr);

        ClassLoader customClassLoader = new ClassLoader(getClass().getClassLoader()) {
            @Override
            protected Class<?> loadClass(String name, boolean resolve)
                    throws ClassNotFoundException {
                if (name.equals(DefaultExecutorCaller.class.getName())) {
                    String path = name.replace('.', '/') + ".class";
                    try (InputStream is = getParent().getResourceAsStream(path)) {
                        assertNotNull(is);
                        byte[] bytes = is.readAllBytes();
                        Class<?> c = defineClass(name, bytes, 0, bytes.length);
                        if (resolve) {
                            resolveClass(c);
                        }
                        return c;
                    } catch (IOException e) {
                        throw new ClassNotFoundException(name, e);
                    }
                }
                return super.loadClass(name, resolve);
            }
        };
        Class<?> callerClass = customClassLoader.loadClass(DefaultExecutorCaller.class.getName());

        boolean[] composeAvailable = new boolean[]{false};
        int[] findComposeClassCount = new int[]{0};
        LayoutlibBridgeClientCallback callback =
                new LayoutlibBridgeClientCallback(getLogger(), mDefaultClassLoader,
                        "com.android.layoutlib.test.myapplication") {
                    @Override
                    public Class<?> findClass(String name) throws ClassNotFoundException {
                        if ("androidx.compose.ui.tooling.ComposeViewAdapter".equals(name)) {
                            if (!composeAvailable[0]) {
                                throw new ClassNotFoundException(name);
                            }
                            findComposeClassCount[0]++;
                            return callerClass;
                        }
                        return super.findClass(name);
                    }
                };

        SessionParams params = getSessionParamsBuilder()
                .setParser(parser)
                .setCallback(callback)
                .disableDecoration()
                .build();

        RenderSession session = sBridge.createSession(params);
        try {
            long baseTimeNanos = TimeUnit.MILLISECONDS.toNanos(5000);
            session.setSystemTimeNanos(baseTimeNanos);

            Handler[] handler = new Handler[1];
            Choreographer[] choreographer = new Choreographer[1];
            session.execute(() -> {
                handler[0] = new Handler();
                choreographer[0] = Choreographer.getInstance();
            });

            // Outside session.execute(), the session has been released and sCurrentContext is null.
            assertNull(RenderAction.getCurrentContext());

            // Before Compose classes are available, findContextFor returns null without poisoning
            // the cache for subsequent lookups.
            assertNull(RenderAction.findContextFor(customClassLoader));
            composeAvailable[0] = true;

            long[] observedUptimeMillis = new long[1];
            boolean[] immediateHandlerExecuted = new boolean[1];
            boolean[] frontOfQueueHandlerExecuted = new boolean[1];
            boolean[] delayedHandlerExecuted = new boolean[1];
            boolean[] delayedFrameExecuted = new boolean[1];
            boolean[] removedFrameExecuted = new boolean[1];
            Runnable removedFrameCallback = () -> removedFrameExecuted[0] = true;

            Runnable action = () -> {
                observedUptimeMillis[0] = SystemClock.uptimeMillis();
                handler[0].post(() -> immediateHandlerExecuted[0] = true);
                handler[0].postAtFrontOfQueue(() -> frontOfQueueHandlerExecuted[0] = true);
                handler[0].postDelayed(() -> delayedHandlerExecuted[0] = true, 100);
                choreographer[0].postCallbackDelayed(Choreographer.CALLBACK_ANIMATION,
                        () -> delayedFrameExecuted[0] = true, null, 100);
                choreographer[0].postCallbackDelayed(Choreographer.CALLBACK_ANIMATION,
                        removedFrameCallback, null, 100);
                choreographer[0].removeCallbacks(Choreographer.CALLBACK_ANIMATION,
                        removedFrameCallback, null);
            };
            Runnable caller = (Runnable) callerClass.getConstructor(Runnable.class)
                    .newInstance(action);

            Thread defaultExecutorThread =
                    new Thread(caller, "kotlinx.coroutines.DefaultExecutor");
            defaultExecutorThread.start();
            defaultExecutorThread.join();

            assertEquals(1, findComposeClassCount[0]);

            long expectedBaseUptimeMillis =
                    TimeUnit.NANOSECONDS.toMillis(
                            SessionInteractiveData.INITIAL_TIME_OFFSET_NANOS + baseTimeNanos);
            assertEquals(expectedBaseUptimeMillis, observedUptimeMillis[0]);

            // Advance by 50ms: immediate and front-of-queue Handler callbacks should execute,
            // while 100ms delayed Handler and Choreographer callbacks must not execute yet.
            session.executeCallbacks(baseTimeNanos + TimeUnit.MILLISECONDS.toNanos(50));
            assertTrue("Immediate Handler callback posted from DefaultExecutor should execute",
                    immediateHandlerExecuted[0]);
            assertTrue("Front-of-queue Handler callback posted from DefaultExecutor should execute",
                    frontOfQueueHandlerExecuted[0]);
            assertFalse("Delayed Handler callback executed too early",
                    delayedHandlerExecuted[0]);
            assertFalse("Delayed Choreographer callback executed too early",
                    delayedFrameExecuted[0]);

            // Advance by 150ms: both 100ms delayed callbacks should now execute.
            session.executeCallbacks(baseTimeNanos + TimeUnit.MILLISECONDS.toNanos(150));
            assertTrue("Delayed Handler callback should have executed",
                    delayedHandlerExecuted[0]);
            assertTrue("Delayed Choreographer callback should have executed",
                    delayedFrameExecuted[0]);
            assertFalse("Removed Choreographer callback should not have executed",
                    removedFrameExecuted[0]);
        } finally {
            session.dispose();
        }

        BridgeContext[] contextAfterDispose = new BridgeContext[1];
        Runnable afterDisposeCaller = (Runnable) callerClass.getConstructor(Runnable.class)
                .newInstance((Runnable) () ->
                        contextAfterDispose[0] = RenderAction.getCurrentOrCallingContext());
        Thread afterDisposeThread =
                new Thread(afterDisposeCaller, "kotlinx.coroutines.DefaultExecutor");
        afterDisposeThread.start();
        afterDisposeThread.join();
        assertNull(contextAfterDispose[0]);
    }

    @Test
    public void testMonotonicClockAcrossThreadsAndForcedRedrawAfterClockReset() throws Exception {
        // 1. Verify that advancing session time on one thread advances sLastSessionTime
        // monotonically for subsequent sessions created on other threads.
        String layoutStr =
                "<FrameLayout xmlns:android=\"http://schemas.android.com/apk/res/android\"\n" +
                        "    android:layout_width=\"100dp\"\n" +
                        "    android:layout_height=\"100dp\"\n" +
                        "    android:background=\"#FF0000\" />";
        LayoutPullParser parser1 = LayoutPullParser.createFromString(layoutStr);
        LayoutlibBridgeClientCallback callback1 =
                new LayoutlibBridgeClientCallback(getLogger(), mDefaultClassLoader,
                        "com.android.layoutlib.test.myapplication");

        SessionParams params1 = getSessionParamsBuilder().setParser(parser1).setCallback(
                callback1).disableDecoration().build();

        long highTimeNanos = TimeUnit.SECONDS.toNanos(10);
        RenderSession session1 = sBridge.createSession(params1);
        try {
            session1.setSystemTimeNanos(highTimeNanos);
            session1.executeCallbacks(highTimeNanos);
            Result res1 = session1.render(50000);
            assertTrue(res1.isSuccess());
        } finally {
            session1.dispose();
        }

        // On a separate thread, create a new SessionInteractiveData and verify its base offset
        // preserves the monotonic high-water mark rather than resetting to INITIAL_TIME_OFFSET_NANOS.
        long[] observedOffset = new long[1];
        Thread workerThread = new Thread(() -> {
            SessionInteractiveData data = new SessionInteractiveData();
            observedOffset[0] = data.getNanosTime();
        });
        workerThread.start();
        workerThread.join();

        long expectedMinOffset = SessionInteractiveData.INITIAL_TIME_OFFSET_NANOS + highTimeNanos;
        assertTrue("Expected offset >= " + expectedMinOffset + " but was " + observedOffset[0],
                observedOffset[0] >= expectedMinOffset);

        // 2. Verify that even if sLastSessionTime is artificially reset (simulating clock desync
        // where native TimeLord::mFrameTimeNanos remains at highTimeNanos),
        // LayoutlibRenderer.forceDrawNextFrame() ensures CanvasContext does not skip rendering
        // when a subsequent session renders at an earlier time.
        SessionInteractiveData.sLastSessionTime.set(
                SessionInteractiveData.INITIAL_TIME_OFFSET_NANOS);

        LayoutPullParser parser2 = LayoutPullParser.createFromString(layoutStr);
        LayoutlibBridgeClientCallback callback2 =
                new LayoutlibBridgeClientCallback(getLogger(), mDefaultClassLoader,
                        "com.android.layoutlib.test.myapplication");

        SessionParams params2 = getSessionParamsBuilder().setParser(parser2).setCallback(
                callback2).disableDecoration().build();

        RenderSession session2 = sBridge.createSession(params2);
        try {
            session2.setSystemTimeNanos(0);
            session2.executeCallbacks(0);
            Result res2 = session2.render(50000);
            assertTrue(res2.isSuccess());

            RecyclableImage rec1 = session2.getRecyclableImage();
            assertNotNull(rec1);
            BufferedImage imgInitial = rec1.getCopy();
            assertNotNull(imgInitial);
            assertEquals("Initial background should be red", 0xFFFF0000, imgInitial.getRGB(50, 50));
            rec1.close();

            // Mutate background to green
            session2.execute(() -> {
                List<ViewInfo> roots = session2.getRootViews();
                assertFalse(roots.isEmpty());
                View view = (View) roots.getFirst().getViewObject();
                view.setBackgroundColor(0xFF00FF00);
                view.invalidate();
            });

            // Advance time to 2 seconds (< highTimeNanos = 10s)
            long secondRenderTimeNanos = TimeUnit.SECONDS.toNanos(2);
            session2.setSystemTimeNanos(secondRenderTimeNanos);
            session2.executeCallbacks(secondRenderTimeNanos);

            Result res3 = session2.render(50000);
            assertTrue(res3.isSuccess());

            RecyclableImage rec2 = session2.getRecyclableImage();
            assertNotNull(rec2);
            BufferedImage imgUpdated = rec2.getCopy();
            assertNotNull(imgUpdated);
            assertEquals("Updated background should be green", 0xFF00FF00,
                    imgUpdated.getRGB(50, 50));
            rec2.close();
        } finally {
            session2.dispose();
        }
    }
}

