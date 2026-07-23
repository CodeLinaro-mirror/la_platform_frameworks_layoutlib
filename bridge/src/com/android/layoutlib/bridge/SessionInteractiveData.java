package com.android.layoutlib.bridge;

import com.android.layoutlib.bridge.util.ChoreographerCallbacks;
import com.android.layoutlib.bridge.util.HandlerMessageQueue;
import com.android.tools.layoutlib.annotations.NotNull;

import java.util.concurrent.atomic.AtomicLong;

public class SessionInteractiveData {
    public static final ThreadLocal<Long> sLastSessionTime =
            ThreadLocal.withInitial(() -> 0L);

    private final HandlerMessageQueue mHandlerMessageQueue = new HandlerMessageQueue();
    private final ChoreographerCallbacks mChoreographerCallbacks = new ChoreographerCallbacks();
    private final long mTimeOffset = sLastSessionTime.get();
    // Current system time in nanos
    private final AtomicLong mNanosTime = new AtomicLong(0);

    @NotNull
    public HandlerMessageQueue getHandlerMessageQueue() {
        return mHandlerMessageQueue;
    }

    @NotNull
    public ChoreographerCallbacks getChoreographerCallbacks() { return mChoreographerCallbacks; }

    public void setNanosTime(long nanos) {
        mNanosTime.set(nanos);
        sLastSessionTime.set(Math.max(sLastSessionTime.get(), nanos + mTimeOffset));
    }

    public long getNanosTime() {
        return mNanosTime.get() + mTimeOffset;
    }

    public void dispose() {
        mHandlerMessageQueue.clear();
        mChoreographerCallbacks.clear();
    }
}
