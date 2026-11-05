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

package android.os;

import com.android.layoutlib.bridge.SessionInteractiveData;
import com.android.layoutlib.bridge.android.BridgeContext;
import com.android.layoutlib.bridge.android.RenderTestBase;
import com.android.layoutlib.bridge.impl.RenderActionTestUtil;

import org.junit.Test;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

public class HandlerThread_DelegateTest extends RenderTestBase {

    @Test
    public void getLooperReturnsPublishedLooperAfterThreadExited() throws InterruptedException {
        HandlerThread thread = new HandlerThread("exits-before-getLooper");
        thread.start();
        thread.join(TimeUnit.SECONDS.toMillis(5));
        assertFalse(thread.isAlive());
        assertNotNull("thread exited without publishing a looper", thread.mLooper);
        assertSame(thread.mLooper, thread.getLooper());
    }

    @Test
    public void getLooperReturnsNullForThreadThatWasNeverStarted() {
        assertNull(new HandlerThread("never-started").getLooper());
    }

    @Test
    public void cleanUpHandlesExitedAndNullContextThreads() throws InterruptedException {
        // Start a thread when there is no active BridgeContext (null context)
        HandlerThread threadWithoutContext = new HandlerThread("no-context");
        threadWithoutContext.start();
        threadWithoutContext.join(TimeUnit.SECONDS.toMillis(5));
        assertFalse(threadWithoutContext.isAlive());
        assertNotNull(threadWithoutContext.getLooper());

        // Calling cleanUp with null should not throw or affect threadWithoutContext
        HandlerThread_Delegate.cleanUp(null);
        assertNotNull(threadWithoutContext.getLooper());

        // Start a thread with an active BridgeContext set
        BridgeContext mockContext = mock(BridgeContext.class);
        when(mockContext.getSessionInteractiveData()).thenReturn(new SessionInteractiveData());
        BridgeContext previousContext = RenderActionTestUtil.setBridgeContext(mockContext);
        try {
            HandlerThread threadWithContext = new HandlerThread("with-context");
            threadWithContext.start();
            threadWithContext.join(TimeUnit.SECONDS.toMillis(5));
            assertFalse(threadWithContext.isAlive());
            assertNotNull(threadWithContext.getLooper());

            // Calling cleanUp should handle already-exited threads safely without throwing
            HandlerThread_Delegate.cleanUp(mockContext);
            assertNotNull(threadWithContext.getLooper());
        } finally {
            HandlerThread_Delegate.cleanUp(mockContext);
            RenderActionTestUtil.setBridgeContext(previousContext);
        }
    }

    @Test
    public void cleanUpQuitsRunningThreadsForContext() throws InterruptedException {
        BridgeContext mockContext = mock(BridgeContext.class);
        when(mockContext.getSessionInteractiveData()).thenReturn(new SessionInteractiveData());
        BridgeContext previousContext = RenderActionTestUtil.setBridgeContext(mockContext);
        CountDownLatch quitLatch = new CountDownLatch(1);
        try {
            HandlerThread thread = new HandlerThread("running-thread") {
                @Override
                protected void onLooperPrepared() {
                    try {
                        quitLatch.await(5, TimeUnit.SECONDS);
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                    }
                }

                @Override
                public boolean quit() {
                    quitLatch.countDown();
                    return super.quit();
                }
            };
            thread.start();
            assertNotNull(thread.getLooper());
            assertTrue(thread.isAlive());

            // cleanUp should quit the active running thread
            HandlerThread_Delegate.cleanUp(mockContext);

            assertTrue(quitLatch.await(5, TimeUnit.SECONDS));
            thread.join(TimeUnit.SECONDS.toMillis(5));
            assertFalse("thread should have been quit and terminated", thread.isAlive());
        } finally {
            quitLatch.countDown();
            HandlerThread_Delegate.cleanUp(mockContext);
            RenderActionTestUtil.setBridgeContext(previousContext);
        }
    }
}
