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

import org.junit.Assert;
import org.junit.Before;
import org.junit.Test;

import android.annotation.NonNull;
import android.annotation.Nullable;
import android.util.TimeUtils;
import android.view.Choreographer;
import android.view.Choreographer.FrameCallback;

import java.util.ArrayList;

public class ChoreographerCallbacksTest {

    private static final int ANIMATION = Choreographer.CALLBACK_ANIMATION;
    private static final int TRAVERSAL = Choreographer.CALLBACK_TRAVERSAL;

    private static class ValidatingLogger implements ILayoutLog {
        @Override
        public void error(@Nullable String tag, @NonNull String message,
                @Nullable Object viewCookie, @Nullable Object data) {
            errorMessages.add(message);
        }

        @Override
        public void error(@Nullable String tag, @NonNull String message,
                @Nullable Throwable throwable, @Nullable Object viewCookie, @Nullable Object data) {
            errorMessages.add(message);
        }

        private final ArrayList<String> errorMessages = new ArrayList<>();
    }

    private final ValidatingLogger logger = new ValidatingLogger();

    @Before
    public void setUp() {
        logger.errorMessages.clear();
    }

    @Test
    public void testAddAndExecuteInOrder() {
        ChoreographerCallbacks callbacks = new ChoreographerCallbacks();
        ArrayList<Integer> order = new ArrayList<>();

        callbacks.add(ANIMATION, (Runnable) () -> order.add(2), null, 200);
        callbacks.add(ANIMATION, (FrameCallback) frameTimeNanos -> order.add(1), null, 100);
        callbacks.execute(ANIMATION, 200 * TimeUtils.NANOS_PER_MS, logger);

        Assert.assertArrayEquals(order.toArray(), new Object[] { 1, 2 });
        Assert.assertTrue(logger.errorMessages.isEmpty());
    }

    @Test
    public void testAddAndExecuteOnlyDue() {
        ChoreographerCallbacks callbacks = new ChoreographerCallbacks();
        ArrayList<Integer> order = new ArrayList<>();

        callbacks.add(ANIMATION, (Runnable) () -> order.add(2), null, 200);
        callbacks.add(ANIMATION, (FrameCallback) frameTimeNanos -> order.add(1), null, 100);
        callbacks.execute(ANIMATION, 100 * TimeUtils.NANOS_PER_MS, logger);

        Assert.assertArrayEquals(order.toArray(), new Object[] { 1 });
        Assert.assertTrue(logger.errorMessages.isEmpty());
    }

    @Test
    public void testRemove() {
        ChoreographerCallbacks callbacks = new ChoreographerCallbacks();
        ArrayList<Integer> order = new ArrayList<>();

        Runnable runnable = () -> order.add(2);
        callbacks.add(ANIMATION, runnable, null, 200);
        callbacks.add(ANIMATION, (FrameCallback) frameTimeNanos -> order.add(1), null, 100);
        callbacks.remove(ANIMATION, runnable, null);
        callbacks.execute(ANIMATION, 200 * TimeUtils.NANOS_PER_MS, logger);

        Assert.assertArrayEquals(order.toArray(), new Object[] { 1 });
        Assert.assertTrue(logger.errorMessages.isEmpty());
    }

    @Test
    public void testErrorIfUnknownCallbackType() {
        ChoreographerCallbacks callbacks = new ChoreographerCallbacks();

        callbacks.add(ANIMATION, new Object(), null, 100);
        callbacks.execute(ANIMATION, 200 * TimeUtils.NANOS_PER_MS, logger);

        Assert.assertFalse(logger.errorMessages.isEmpty());
        Assert.assertEquals(logger.errorMessages.get(0), "Unexpected action as Choreographer callback");
    }

    @Test
    public void testRemoveNullAction() {
        ChoreographerCallbacks callbacks = new ChoreographerCallbacks();
        ArrayList<Integer> order = new ArrayList<>();

        Object token1 = new Object();
        Object token2 = new Object();
        callbacks.add(ANIMATION, (Runnable) () -> order.add(2), token1, 200);
        callbacks.add(ANIMATION, (FrameCallback) frameTimeNanos -> order.add(1), token1, 100);
        callbacks.add(ANIMATION, (Runnable) () -> order.add(3), token2, 100);
        callbacks.add(ANIMATION, (Runnable) () -> order.add(4), null, 200);
        callbacks.remove(ANIMATION, null, token1);
        callbacks.execute(ANIMATION, 200 * TimeUtils.NANOS_PER_MS, logger);

        Assert.assertArrayEquals(order.toArray(), new Object[] { 3, 4 });
        Assert.assertTrue(logger.errorMessages.isEmpty());
    }

    /**
     * A callback posted for one callback type must only run when that same type is executed.
     *
     * <p>Without a queue per type, a caller that drains more than one callback type within a
     * single {@code Choreographer.doFrame} would run every due callback once per drain, so a
     * callback posted for {@code CALLBACK_ANIMATION} would also run on the
     * {@code CALLBACK_TRAVERSAL} drain of the same frame.
     */
    @Test
    public void testExecuteDoesNotRunOtherCallbackTypes() {
        ChoreographerCallbacks callbacks = new ChoreographerCallbacks();
        ArrayList<Integer> order = new ArrayList<>();

        callbacks.add(ANIMATION, (Runnable) () -> order.add(1), null, 0);
        callbacks.add(TRAVERSAL, (Runnable) () -> order.add(2), null, 0);

        callbacks.execute(ANIMATION, 100 * TimeUtils.NANOS_PER_MS, logger);
        Assert.assertArrayEquals(new Object[] { 1 }, order.toArray());

        callbacks.execute(TRAVERSAL, 100 * TimeUtils.NANOS_PER_MS, logger);
        Assert.assertArrayEquals(new Object[] { 1, 2 }, order.toArray());

        // Both queues are now empty and nothing re-posted itself, so a further drain of either
        // type runs nothing.
        callbacks.execute(ANIMATION, 100 * TimeUtils.NANOS_PER_MS, logger);
        callbacks.execute(TRAVERSAL, 100 * TimeUtils.NANOS_PER_MS, logger);
        Assert.assertArrayEquals(new Object[] { 1, 2 }, order.toArray());

        Assert.assertTrue(logger.errorMessages.isEmpty());
    }

    /**
     * A callback that re-posts itself while running must not be picked up again by the drain of a
     * different callback type in the same frame.
     *
     * <p>{@code AnimationHandler} follows this pattern: it re-posts itself with a zero delay on
     * every frame to schedule the next animation tick, so the re-posted entry is immediately due.
     * Sharing one queue across types would let a later drain in the same frame find that entry
     * due and run the animation callback a second time.
     */
    @Test
    public void testRepostedAnimationCallbackDoesNotRunOnTraversalDrain() {
        ChoreographerCallbacks callbacks = new ChoreographerCallbacks();
        int[] animationRuns = { 0 };
        long currentTimeNanos = 100 * TimeUtils.NANOS_PER_MS;

        Runnable[] holder = new Runnable[1];
        holder[0] = () -> {
            animationRuns[0]++;
            // As AnimationHandler does: re-post with a zero delay to schedule the next tick.
            callbacks.add(ANIMATION, holder[0], null, 0);
        };
        callbacks.add(ANIMATION, holder[0], null, 0);

        callbacks.execute(ANIMATION, currentTimeNanos, logger);
        callbacks.execute(TRAVERSAL, currentTimeNanos, logger);

        Assert.assertEquals(1, animationRuns[0]);
        Assert.assertTrue(logger.errorMessages.isEmpty());
    }

    @Test
    public void testRemoveOnDifferentTypeIsNoOp() {
        ChoreographerCallbacks callbacks = new ChoreographerCallbacks();
        ArrayList<Integer> order = new ArrayList<>();

        Runnable runnable = () -> order.add(1);
        callbacks.add(ANIMATION, runnable, null, 0);
        callbacks.remove(TRAVERSAL, runnable, null);
        callbacks.execute(ANIMATION, 100 * TimeUtils.NANOS_PER_MS, logger);

        Assert.assertArrayEquals(new Object[] { 1 }, order.toArray());
        Assert.assertTrue(logger.errorMessages.isEmpty());
    }
}
