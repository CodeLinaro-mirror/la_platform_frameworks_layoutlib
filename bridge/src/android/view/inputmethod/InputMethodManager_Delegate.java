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

package android.view.inputmethod;

import com.android.layoutlib.bridge.impl.BridgeWindowSession;
import com.android.tools.layoutlib.annotations.LayoutlibDelegate;

import android.os.IBinder;
import android.os.ResultReceiver;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowInsetsController;


/**
 * Delegate used to provide new implementation of a select few methods of {@link InputMethodManager}
 *
 * Through the layoutlib_create tool, the original  methods of InputMethodManager have been replaced
 * by calls to methods of the same name in this delegate class.
 *
 */
public class InputMethodManager_Delegate {

    // ---- Overridden methods ----

    @LayoutlibDelegate
    /*package*/ static boolean isInEditMode() {
        return true;
    }


    @LayoutlibDelegate
    /*package*/ static boolean showSoftInput(InputMethodManager thisManager, View view, int flags) {
        return showSoftInputInternal(view, null);
    }

    @LayoutlibDelegate
    /*package*/ static boolean showSoftInput(InputMethodManager thisManager, View view, int flags,
            ResultReceiver resultReceiver) {
        return showSoftInputInternal(view, resultReceiver);
    }

    @LayoutlibDelegate
    /*package*/ static boolean showSoftInput(InputMethodManager thisManager, View view,
            int flags, ResultReceiver resultReceiver, int reason) {
        return showSoftInputInternal(view, resultReceiver);
    }

    @LayoutlibDelegate
    /*package*/ static boolean showSoftInput(InputMethodManager thisManager, View view,
            ImeTracker.Token statsToken, int flags, ResultReceiver resultReceiver, int reason) {
        return showSoftInputInternal(view, resultReceiver);
    }

    @LayoutlibDelegate
    /*package*/ static boolean hideSoftInputFromWindow(InputMethodManager thisManager,
            IBinder windowToken, int flags) {
        return hideSoftInputInternal(null);
    }

    @LayoutlibDelegate
    /*package*/ static boolean hideSoftInputFromWindow(InputMethodManager thisManager,
            IBinder windowToken, int flags, ResultReceiver resultReceiver) {
        return hideSoftInputInternal(resultReceiver);
    }

    @LayoutlibDelegate
    /*package*/ static boolean hideSoftInputFromWindow(InputMethodManager thisManager,
            IBinder windowToken, int flags, ResultReceiver resultReceiver, int reason,
            ImeTracker.Token statsToken) {
        return hideSoftInputInternal(resultReceiver);
    }

    private static boolean showSoftInputInternal(View view, ResultReceiver resultReceiver) {
        if (view != null) {
            WindowInsetsController controller = view.getWindowInsetsController();
            if (controller != null) {
                controller.show(WindowInsets.Type.ime());
            }
        }
        BridgeWindowSession.requestImeVisibility(true);
        if (resultReceiver != null) {
            resultReceiver.send(InputMethodManager.RESULT_SHOWN, null);
        }
        return true;
    }

    private static boolean hideSoftInputInternal(ResultReceiver resultReceiver) {
        BridgeWindowSession.requestImeVisibility(false);
        if (resultReceiver != null) {
            resultReceiver.send(InputMethodManager.RESULT_HIDDEN, null);
        }
        return true;
    }
}
