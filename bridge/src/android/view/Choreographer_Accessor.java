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

package android.view;

import com.android.layoutlib.bridge.impl.RenderAction;

import android.os.Handler;

/**
 * Class allowing access to package-protected/promoted methods/fields of Choreographer.
 */
public class Choreographer_Accessor {

    public static void cleanupThread() {
        Choreographer.sThreadInstance.remove();
        Choreographer.sSfThreadInstance.remove();
        Choreographer.sMainInstance = null;
    }

    public static void setupThread(RenderAction<?> session) {
        Choreographer choreographer = session.getChoreographer();
        if (choreographer != null) {
            Choreographer.sThreadInstance.set(choreographer);
            Choreographer.sSfThreadInstance.set(choreographer);
            Choreographer.sMainInstance = choreographer;
        } else {
            cleanupThread();
        }
    }

    public static void dispose(Choreographer choreographer) {
        if (choreographer != null) {
            ((Handler) choreographer.mHandler).removeCallbacksAndMessages(null);
            choreographer.invalidate();
        }
    }
}
