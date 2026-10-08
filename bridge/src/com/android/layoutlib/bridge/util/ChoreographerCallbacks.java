/*
 * Copyright (C) 2020 The Android Open Source Project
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

package com.android.layoutlib.bridge.util;

import com.android.ide.common.rendering.api.ILayoutLog;
import com.android.tools.layoutlib.annotations.NotNull;

import android.os.SystemClock_Delegate;
import android.util.SparseArray;
import android.util.TimeUtils;
import android.view.Choreographer;
import android.view.Choreographer.FrameCallback;

import java.util.ArrayList;
import java.util.List;

/**
 * Manages {@link android.view.Choreographer} callbacks. Keeps track of the currently active
 * callbacks and allows to execute callbacks if their time is due.
 *
 * <p>Callbacks are held in a separate queue per {@link android.view.Choreographer} callback type,
 * mirroring the framework {@code Choreographer}, which indexes its {@code CallbackQueue[]} by the
 * {@code CALLBACK_*} constant. Executing a given type therefore drains only the callbacks that
 * were posted for that type, so a caller that drives several types within one frame runs each
 * callback at most once per frame.
 */
public class ChoreographerCallbacks {
    // Simple wrapper around ArrayList to be able to use protected removeRange method
    private static class RangeList<T> extends ArrayList<T> {
        private void removeFrontElements(int n) {
            removeRange(0, n);
        }
    }

    private static class Callback {
        private final Object mAction;
        private final Object mToken;
        private final long mDueTime;

        private Callback(@NotNull Object action, Object token, long dueTime) {
            mAction = action;
            mToken = token;
            mDueTime = dueTime;
        }
    }

    private final SparseArray<RangeList<Callback>> mCallbacksByType = new SparseArray<>();

    /**
     * Returns the queue for the given callback type, creating it on first use. Callers must hold
     * the {@code mCallbacksByType} lock.
     */
    private RangeList<Callback> queueFor(int callbackType) {
        RangeList<Callback> queue = mCallbacksByType.get(callbackType);
        if (queue == null) {
            queue = new RangeList<>();
            mCallbacksByType.put(callbackType, queue);
        }
        return queue;
    }

    public void add(int callbackType, Object action, Object token, long delayMillis) {
        synchronized (mCallbacksByType) {
            RangeList<Callback> queue = queueFor(callbackType);
            int idx = 0;
            final long now = SystemClock_Delegate.uptimeMillis();
            final long dueTime = now + delayMillis;
            while (idx < queue.size()) {
                if (queue.get(idx).mDueTime > dueTime) {
                    break;
                } else {
                    ++idx;
                }
            }
            queue.add(idx, new Callback(action, token, dueTime));
        }
    }

    public void remove(int callbackType, Object action, Object token) {
        synchronized (mCallbacksByType) {
            RangeList<Callback> queue = mCallbacksByType.get(callbackType);
            if (queue == null) {
                return;
            }
            queue.removeIf(el -> (action == null || el.mAction == action)
                    && (token == null || el.mToken == token));
        }
    }

    public void execute(int callbackType, long uptimeNanos, @NotNull ILayoutLog logger) {
        List<Callback> toExecute;
        synchronized (mCallbacksByType) {
            RangeList<Callback> queue = mCallbacksByType.get(callbackType);
            if (queue == null || queue.isEmpty()) {
                return;
            }
            int idx = 0;
            long uptimeMs = uptimeNanos / TimeUtils.NANOS_PER_MS;
            while (idx < queue.size()) {
                if (queue.get(idx).mDueTime > uptimeMs) {
                    break;
                } else {
                    ++idx;
                }
            }
            toExecute = new ArrayList<>(queue.subList(0, idx));
            queue.removeFrontElements(idx);
        }

        // We run the callbacks outside of the synchronized block to avoid deadlocks caused by
        // callbacks calling back into ChoreographerCallbacks.
        toExecute.forEach(p -> executeSafely(p.mAction, uptimeNanos, logger));
    }

    public void clear() {
        synchronized (mCallbacksByType) {
            mCallbacksByType.clear();
        }
    }

    private static void executeSafely(@NotNull Object action, long frameTimeNanos,
            @NotNull ILayoutLog logger) {
        try {
            if (action instanceof FrameCallback callback) {
                callback.doFrame(frameTimeNanos);
            } else if (action instanceof Choreographer.VsyncCallback vsyncCallback) {
                Choreographer.FrameData frameData = new Choreographer.FrameData(frameTimeNanos);
                vsyncCallback.onVsync(frameData);
            } else if (action instanceof Runnable runnable) {
                runnable.run();
            } else {
                logger.error(ILayoutLog.TAG_BROKEN,
                        "Unexpected action as Choreographer callback", null, null);
            }
        } catch (Throwable t) {
            logger.error(ILayoutLog.TAG_BROKEN, "Failed executing Choreographer callback", t,
                    null, null);
        }
    }
}
