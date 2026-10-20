/*
 * Copyright (C) 2017 The Android Open Source Project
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

package android.content.res;

import com.android.ide.common.rendering.api.ResourceNamespace;
import com.android.ide.common.rendering.api.ResourceValue;
import com.android.ide.common.rendering.api.ResourceValueImpl;
import com.android.ide.common.rendering.api.SessionParams;
import com.android.ide.common.resources.ResourceValueMap;
import com.android.layoutlib.bridge.Bridge;
import com.android.layoutlib.bridge.BridgeRenderSession;
import com.android.layoutlib.bridge.android.BridgeContext;
import com.android.layoutlib.bridge.android.RenderTestBase;
import com.android.layoutlib.bridge.impl.RenderAction;
import com.android.layoutlib.bridge.impl.RenderActionTestUtil;
import com.android.layoutlib.bridge.intensive.LayoutLibTestCallback;
import com.android.layoutlib.bridge.intensive.setup.LayoutPullParser;
import com.android.resources.ResourceType;
import com.android.resources.ResourceUrl;

import org.junit.AfterClass;
import org.junit.BeforeClass;
import org.junit.Test;

import android.annotation.NonNull;
import android.annotation.Nullable;
import android.os.Looper;
import android.util.DisplayMetrics;

import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.fail;

public class Resources_DelegateTest extends RenderTestBase {
    @BeforeClass
    public static void setUp() {
        Looper.prepareMainLooper();
    }

    @AfterClass
    public static void tearDown() {
        BridgeRenderSession.cleanupThread();
    }

    private static void assertResourceUrl(@Nullable String pkg, @NonNull String name,
            @NonNull ResourceType type, @Nullable ResourceUrl url) {
        assertNotNull(url);
        assertEquals(type, url.type);
        assertEquals(pkg, url.namespace);
        assertEquals(name, url.name);
    }

    @Test
    public void resourceUrlFromName() {
        try {
            Resources_Delegate.resourceUrlFromName("pkg:name", null, null);
            fail("Expected IllegalArgumentException since no type was defined");
        } catch (IllegalArgumentException ignored) {
        }

        assertNull(Resources_Delegate.resourceUrlFromName("package:invalid/name", null, null));
        assertNull(Resources_Delegate.resourceUrlFromName("package:name", "invalid", null));
        assertResourceUrl("package", "name", ResourceType.ID,
                Resources_Delegate.resourceUrlFromName("package:name", "id", null));
        assertResourceUrl("package", "name", ResourceType.ID,
                Resources_Delegate.resourceUrlFromName("name", "id", "package"));
        assertResourceUrl("package", "test", ResourceType.STRING,
                Resources_Delegate.resourceUrlFromName("package:string/test", null, null));
        assertResourceUrl(null, "test", ResourceType.STRING,
                Resources_Delegate.resourceUrlFromName("string/test", null, null));


        // Type and package in the name take precedence over the passed defType and defPackage
        assertResourceUrl("p1", "r1", ResourceType.STRING,
                Resources_Delegate.resourceUrlFromName("p1:string/r1", "id", "p2"));
        assertResourceUrl("p2", "r1", ResourceType.STRING,
                Resources_Delegate.resourceUrlFromName("string/r1", "id", "p2"));
        assertResourceUrl("p1", "r1", ResourceType.ID,
                Resources_Delegate.resourceUrlFromName("p1:r1", "id", "p2"));
    }

    @Test
    public void getFraction() throws Exception {
        LayoutPullParser parser = LayoutPullParser.createFromPath("/empty.xml");
        LayoutLibTestCallback callback =
                new LayoutLibTestCallback(getLogger(), mDefaultClassLoader);

        ResourceValue fractionPercent = new ResourceValueImpl(
                ResourceNamespace.ANDROID, ResourceType.FRACTION, "config_test_percent", "50%");
        ResourceValue fractionParent = new ResourceValueImpl(
                ResourceNamespace.ANDROID, ResourceType.FRACTION, "config_test_parent", "200%p");
        ResourceValue fractionDecimal = new ResourceValueImpl(
                ResourceNamespace.ANDROID, ResourceType.FRACTION, "config_test_decimal", "33.3%");
        ResourceValue fractionDecimalParent = new ResourceValueImpl(
                ResourceNamespace.ANDROID, ResourceType.FRACTION, "config_test_decimal_parent",
                "12.5%p");
        ResourceValue fractionNegative = new ResourceValueImpl(
                ResourceNamespace.ANDROID, ResourceType.FRACTION, "config_test_negative", "-50%");
        ResourceValue fractionNegativeParent = new ResourceValueImpl(
                ResourceNamespace.ANDROID, ResourceType.FRACTION, "config_test_negative_parent",
                "-100%p");
        ResourceValue unitlessNumber = new ResourceValueImpl(
                ResourceNamespace.ANDROID, ResourceType.FRACTION, "config_test_unitless", "50");
        ResourceValue notFraction = new ResourceValueImpl(
                ResourceNamespace.ANDROID, ResourceType.FRACTION, "config_test_invalid",
                "not_a_fraction");

        ResourceValueMap fractionMap = ResourceValueMap.create();
        fractionMap.put(fractionPercent);
        fractionMap.put(fractionParent);
        fractionMap.put(fractionDecimal);
        fractionMap.put(fractionDecimalParent);
        fractionMap.put(fractionNegative);
        fractionMap.put(fractionNegativeParent);
        fractionMap.put(unitlessNumber);
        fractionMap.put(notFraction);

        Map<ResourceType, ResourceValueMap> frameworkOverlay = Map.of(
                ResourceType.FRACTION, fractionMap);

        SessionParams params = getSessionParamsBuilder()
                .setParser(parser)
                .setCallback(callback)
                .setTheme("Theme.Material.Light", false)
                .setFrameworkOverlayResources(frameworkOverlay)
                .build();

        DisplayMetrics metrics = new DisplayMetrics();
        metrics.setToDefaults();
        Configuration config = RenderAction.getConfiguration(params);

        BridgeContext context = new BridgeContext(
                params.getProjectKey(), metrics, params.getResources(),
                params.getAssets(), params.getLayoutlibCallback(), config,
                params.getTargetSdkVersion(), params.isRtlSupported());
        context.initResources(params.getAssets());
        BridgeContext oldContext = RenderActionTestUtil.setBridgeContext(context);

        try {
            Resources resources = context.getResources();

            int idPercent = Bridge.getResourceId(ResourceType.FRACTION, "config_test_percent");
            int idParent = Bridge.getResourceId(ResourceType.FRACTION, "config_test_parent");
            int idDecimal = Bridge.getResourceId(ResourceType.FRACTION, "config_test_decimal");
            int idDecimalParent = Bridge.getResourceId(
                    ResourceType.FRACTION, "config_test_decimal_parent");
            int idNegative = Bridge.getResourceId(ResourceType.FRACTION, "config_test_negative");
            int idNegativeParent = Bridge.getResourceId(
                    ResourceType.FRACTION, "config_test_negative_parent");
            int idUnitless = Bridge.getResourceId(ResourceType.FRACTION, "config_test_unitless");
            int idInvalid = Bridge.getResourceId(ResourceType.FRACTION, "config_test_invalid");

            // Verify % fraction: 50% of base 100 is 50.0f, of base 200 is 100.0f
            assertEquals(50.0f, resources.getFraction(idPercent, 100, 100), 0.001f);
            assertEquals(100.0f, resources.getFraction(idPercent, 200, 1000), 0.001f);

            // Verify %p parent fraction: 200%p of pbase 50 is 100.0f, of pbase 25 is 50.0f
            assertEquals(100.0f, resources.getFraction(idParent, 100, 50), 0.001f);
            assertEquals(50.0f, resources.getFraction(idParent, 100, 25), 0.001f);

            // Verify decimal fractions
            assertEquals(33.3f, resources.getFraction(idDecimal, 100, 100), 0.001f);
            assertEquals(25.0f, resources.getFraction(idDecimalParent, 100, 200), 0.001f);

            // Verify negative fractions
            assertEquals(-50.0f, resources.getFraction(idNegative, 100, 100), 0.001f);
            assertEquals(-50.0f, resources.getFraction(idNegativeParent, 100, 50), 0.001f);

            // Verify NotFoundException when resource value is unitless (e.g. "50")
            try {
                resources.getFraction(idUnitless, 100, 100);
                fail("Expected NotFoundException for unitless number resource");
            } catch (Resources.NotFoundException expected) {
            }

            // Verify NotFoundException when resource value is not a valid fraction
            try {
                resources.getFraction(idInvalid, 100, 100);
                fail("Expected NotFoundException for invalid fraction resource");
            } catch (Resources.NotFoundException expected) {
            }

            // Verify NotFoundException for non-existent resource ID
            try {
                resources.getFraction(0x01ff9999, 100, 100);
                fail("Expected NotFoundException for missing resource ID");
            } catch (Resources.NotFoundException expected) {
            }
        } finally {
            RenderActionTestUtil.setBridgeContext(oldContext);
            context.disposeResources();
        }
    }
}
