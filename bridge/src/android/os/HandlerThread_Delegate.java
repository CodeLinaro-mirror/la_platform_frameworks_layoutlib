/*
 * Copyright (C) 2011 The Android Open Source Project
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

package android.os;

import com.android.layoutlib.bridge.android.BridgeContext;
import com.android.layoutlib.bridge.impl.RenderAction;
import com.android.tools.layoutlib.annotations.LayoutlibDelegate;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Delegate overriding selected methods of android.os.HandlerThread
 *
 * Through the layoutlib_create tool, selected methods of HandlerThread have been replaced
 * by calls to methods of the same name in this delegate class.
 *
 *
 */
public class HandlerThread_Delegate {

    private static final Map<BridgeContext, List<HandlerThread>> sThreads = new HashMap<>();

    public static void cleanUp(BridgeContext context) {
        if (context == null) {
            return;
        }
        List<HandlerThread> list;
        synchronized (sThreads) {
            list = sThreads.remove(context);
        }
        if (list != null) {
            for (HandlerThread thread : list) {
                if (thread.isAlive()) {
                    thread.quit();
                }
            }
        }
    }

    // -------- Delegate methods

    /**
     * Unlike Android framework which returns null if !isAlive(), Layoutlib returns the
     * published mLooper even after the thread has exited to prevent NullPointerExceptions
     * in host rendering and teardown callbacks.
     */
    @LayoutlibDelegate
    /*package*/ static Looper getLooper(HandlerThread theThread) {
        Looper looper = theThread.getLooper_Original();
        if (looper != null) {
            return looper;
        }
        synchronized (theThread) {
            return theThread.mLooper;
        }
    }

    @LayoutlibDelegate
    /*package*/ static void run(HandlerThread theThread) {
        // record the thread so that it can be quit() on clean up.
        BridgeContext context = RenderAction.getCurrentContext();
        if (context != null) {
            synchronized (sThreads) {
                List<HandlerThread> list =
                        sThreads.computeIfAbsent(context, k -> new ArrayList<>());
                list.add(theThread);
            }
        }

        theThread.run_Original();
    }
}
