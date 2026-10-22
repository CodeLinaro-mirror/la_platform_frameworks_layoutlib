/*
 * Copyright (C) 2014 The Android Open Source Project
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
package com.android.internal.lang;

import com.android.layoutlib.bridge.android.BridgeContext;

import java.util.concurrent.TimeUnit;

import static com.android.layoutlib.bridge.impl.RenderAction.getCurrentContext;
import static com.android.layoutlib.bridge.impl.RenderAction.getCurrentOrCallingContext;

/**
 * Provides alternative implementations of methods that don't exist on the host VM.
 * This also providers a time control that allows to set a specific system time.
 *
 * @see ReplaceMethodCallsAdapter
 */
public class System_Delegate {
    public static void log(String message) {
        // ignore.
    }

    public static void log(String message, Throwable th) {
        // ignore.
    }

    public static void setNanosTime(long nanos) {
        BridgeContext context = getCurrentContext();
        if (context != null) {
            context.getSessionInteractiveData().setNanosTime(nanos);
        }
    }

    public static void setBootTimeNanos(long nanos) {}

    public static long nanoTime() {
        BridgeContext context = getCurrentOrCallingContext();
        if (context != null) {
            return context.getSessionInteractiveData().getNanosTime();
        }
        return 0;
    }

    private static final long BASE_WALL_TIME_MILLIS = 871731240000L;

    public static long currentTimeMillis() {
        return BASE_WALL_TIME_MILLIS + TimeUnit.NANOSECONDS.toMillis(nanoTime());
    }

    // This is no-op since layoutlib infrastructure loads all the native libraries.
    public static void loadLibrary(String libname) {
        // ignore.
    }
}
