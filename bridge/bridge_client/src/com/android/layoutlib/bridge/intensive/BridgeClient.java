/*
 * Copyright (C) 2016 The Android Open Source Project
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

package com.android.layoutlib.bridge.intensive;

import com.android.ide.common.rendering.api.ILayoutLog;
import com.android.ide.common.rendering.api.RenderSession;
import com.android.ide.common.rendering.api.Result;
import com.android.ide.common.rendering.api.SessionParams;
import com.android.ide.common.rendering.api.SessionParams.RenderingMode;
import com.android.ide.common.resources.ResourceRepository;
import com.android.internal.lang.System_Delegate;
import com.android.layoutlib.bridge.Bridge;
import com.android.layoutlib.bridge.android.RenderParamsFlags;
import com.android.layoutlib.bridge.intensive.setup.ConfigGenerator;
import com.android.layoutlib.bridge.intensive.setup.LayoutPullParser;
import com.android.layoutlib.bridge.intensive.setup.LayoutlibBridgeClientCallback;
import com.android.layoutlib.bridge.intensive.util.ApkResourceIdManager;
import com.android.layoutlib.bridge.intensive.util.ApkResourceRepository;
import com.android.layoutlib.bridge.intensive.util.ImageUtils;
import com.android.layoutlib.bridge.intensive.util.TestFrameworkResourceRepository;
import com.android.layoutlib.bridge.intensive.util.ModuleClassLoader;
import com.android.layoutlib.bridge.intensive.util.SessionParamsBuilder;
import com.android.layoutlib.bridge.intensive.util.TestAssetRepository;
import com.android.utils.ILogger;

import org.junit.AfterClass;
import org.junit.Before;
import org.junit.BeforeClass;
import org.junit.Rule;
import org.junit.rules.TestWatcher;
import org.junit.runner.Description;

import android.annotation.NonNull;
import android.annotation.Nullable;
import android.os.Looper;
import android.view.Choreographer;

import java.awt.image.BufferedImage;
import java.io.File;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.util.ArrayList;
import java.util.concurrent.TimeUnit;

import com.google.android.collect.Lists;

import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.fail;

/**
 * Base class for render tests. The render tests load all the framework resources and a project
 * checked in this test's resources.
 *
 * <p>The main framework dependencies are:
 *
 * <ul>
 *   <li>Fonts directory
 *   <li>Framework Resources
 *   <li>ICU data
 *   <li>Hyphenation data
 *   <li>Keyboard files
 *   <li>build.prop file
 *   <li>Native library
 * </ul>
 *
 * <p>These are configured by system properties. If the properties are not set, this class will
 * attempt to find them in the build output directory (e.g. out/host/common/...). The properties
 * are:
 *
 * <ul>
 *   <li>{@value #BASE_DIR_PROPERTY}: The directory containing the platform resources (res).
 *   <li>{@value #NATIVE_LIB_PATH_PROPERTY}: The directory containing the native libraries used by
 *       layoutlib.
 *   <li>{@value #FONT_DIR_PROPERTY}: The directory with the system fonts.
 *   <li>{@value #ICU_DATA_PATH_PROPERTY}: The path to the ICU data file.
 *   <li>{@value #HYPHEN_DATA_DIR_PROPERTY}: The directory with the hyphenation data.
 *   <li>{@value #KEYBOARD_DIR_PROPERTY}: The directory with the keyboard files (.kcm).
 *   <li>{@value #BUILD_PROP_DIR_PROPERTY}: The directory with the build.prop file.
 * </ul>
 *
 * <p>The app resources are obtained from subclasses by implementing {@link #getAppResources()},
 * {@link #getAppTestAsset()}, and {@link #getAppClassesLocation()}.
 */
public abstract class BridgeClient {

    private static final String ANDROID_HOST_OUT_DIR_PROPERTY = "android_host_out.dir";
    private static final String NATIVE_LIB_PATH_PROPERTY = "native.lib.path";
    private static final String FONT_DIR_PROPERTY = "font.dir";
    private static final String ICU_DATA_PATH_PROPERTY = "icu.data.path";
    private static final String HYPHEN_DATA_DIR_PROPERTY = "hyphen.data.dir";
    private static final String KEYBOARD_DIR_PROPERTY = "keyboard.dir";
    private static final String PLATFORM_RES_ZIP_PROPERTY = "platform.res.zip";
    private static final String BASE_DIR_PROPERTY = "base.dir";
    private static final String BUILD_PROP_DIR_PROPERTY = "build.prop.dir";

    protected static final String BASE_DIR;
    private static final String PLATFORM_RES_ZIP;
    private static final String NATIVE_LIB_DIR_PATH;
    private static final String FONT_DIR;
    private static final String ICU_DATA_PATH;
    private static final String HYPHEN_DATA_DIR;
    private static final String KEYBOARD_DIR;
    private static final String BUILD_PROP_DIR;
    private static final String EMPTY_FRAME =
            "<?xml version=\"1.0\" encoding=\"utf-8\"?> <FrameLayout "
                    + "xmlns:android=\"http://schemas.android.com/apk/res/android\" "
                    + "android:layout_width=\"match_parent\" "
                    + "android:layout_height=\"match_parent\"> </FrameLayout>";
    protected static Bridge sBridge;
    /** List of log messages generated by a render call. It can be used to find specific errors */
    protected static final ArrayList<String> sRenderMessages = Lists.newArrayList();
    private static ILayoutLog sLayoutLibLog;
    private static ResourceRepository sFrameworkRepo;
    private static ResourceRepository sProjectResources;
    private static ILogger sLogger;

    static {
        // Test that System Properties are properly set.
        BASE_DIR = getBaseDir();
        if (BASE_DIR == null) {
            fail(String.format("System Property %1$s not properly set. The value is %2$s",
                    BASE_DIR_PROPERTY, System.getProperty(BASE_DIR_PROPERTY)));
        }

        NATIVE_LIB_DIR_PATH = getNativeLibDirPath();
        FONT_DIR = getFontDir();
        ICU_DATA_PATH = getIcuDataPath();
        HYPHEN_DATA_DIR = getHyphenDataDir();
        KEYBOARD_DIR = getKeyboardDir();
        BUILD_PROP_DIR = getBuildPropDir();
        PLATFORM_RES_ZIP = getPlatformResZip();
    }

    @Rule
    public TestWatcher sRenderMessageWatcher = new TestWatcher() {
        @Override
        protected void succeeded(Description description) {
            // We only check error messages if the rest of the test case was successful.
            if (!sRenderMessages.isEmpty()) {
                fail(description.getMethodName() + " render error message: " +
                        sRenderMessages.get(0));
            }
        }
    };
    @Rule
    public TestWatcher sMemoryLeakChecker = new TestWatcher() {
        @Override
        protected void succeeded(Description description) {
            if (Looper.myLooper() != null) {
                for (int i = Choreographer.CALLBACK_INPUT; i <= Choreographer.CALLBACK_COMMIT; ++i) {
                    if (Choreographer.getInstance().mCallbackQueues[i].mHead != null) {
                        fail("Memory leak: leftover frame callbacks are detected in Choreographer");
                    }
                }
            }
        }
    };
    protected ModuleClassLoader mDefaultClassLoader;
    protected ApkResourceIdManager mIdManager;
    private String mPackageName;
    private String mThemeName;

    public BridgeClient(String themeName) {
        init(themeName);
    }

    protected BridgeClient() {
        init("AppTheme");
    }

    private static String getNativeLibDirPath() {
        String nativeLibDirPath = System.getProperty(NATIVE_LIB_PATH_PROPERTY);
        if (nativeLibDirPath != null) {
            File nativeLibDir = new File(nativeLibDirPath);
            if (nativeLibDir.isDirectory()) {
                return nativeLibDir.getAbsolutePath();
            }
        }
        return BASE_DIR + "/../../../linux-x86/lib64/";
    }

    private static String getFontDir() {
        String fontDir = System.getProperty(FONT_DIR_PROPERTY);
        // The fonts are built into out/host/common/obj/PACKAGING/fonts_intermediates
        // as specified in build/make/core/layoutlib_data.mk, and PLATFORM_RES_DIR is
        // out/host/common/obj/PACKAGING/layoutlib-res_intermediates
        return fontDir != null ? fontDir : BASE_DIR + "/fonts_intermediates";
    }

    private static String getIcuDataPath() {
        String icuDataPath = System.getProperty(ICU_DATA_PATH_PROPERTY);
        return icuDataPath != null
                ? icuDataPath
                : BASE_DIR + "/../../../linux-x86/com.android.i18n/etc/icu/icudt78l.dat";
    }

    private static String getHyphenDataDir() {
        String hyphenDataDir = System.getProperty(HYPHEN_DATA_DIR_PROPERTY);
        return hyphenDataDir != null ? hyphenDataDir : BASE_DIR + "/hyphen_intermediates";
    }

    private static String getKeyboardDir() {
        String keyboardDir = System.getProperty(KEYBOARD_DIR_PROPERTY);
        // The keyboard files are built into
        // out/host/common/obj/PACKAGING/keyboards_intermediates
        // as specified in build/make/core/layoutlib_data.mk, and PLATFORM_RES_DIR is
        // out/host/common/obj/PACKAGING/layoutlib-res_intermediates
        return keyboardDir != null ? keyboardDir : BASE_DIR + "/keyboards_intermediates";
    }

    private static String getBuildPropDir() {
        String buildPropDir = System.getProperty(BUILD_PROP_DIR_PROPERTY);
        return buildPropDir != null
                ? buildPropDir
                : BASE_DIR + "/layoutlib-build-prop_intermediates";
    }

    private static String getPlatformResZip() {
        String platformResZipPath = System.getProperty(PLATFORM_RES_ZIP_PROPERTY);
        return platformResZipPath != null
                ? platformResZipPath
                : BASE_DIR + "/../../../../soong/.intermediates/frameworks/layoutlib/" +
                "layoutlib-res/linux_glibc_common/gen/res.zip";
    }

    private static String getAndroidHostOutDir() {
        String androidHostOutDir = System.getProperty(ANDROID_HOST_OUT_DIR_PROPERTY);
        if (androidHostOutDir != null && !androidHostOutDir.isEmpty()
                && new File(androidHostOutDir).isDirectory()) {
            return androidHostOutDir;
        }

        androidHostOutDir = System.getenv("ANDROID_HOST_OUT");
        if (androidHostOutDir != null && !androidHostOutDir.isEmpty()
                && new File(androidHostOutDir).isDirectory()) {
            return androidHostOutDir;
        }

        return null;
    }

    private static String getBaseDir() {
        String platformDir = System.getProperty(BASE_DIR_PROPERTY);
        if (platformDir != null && !platformDir.isEmpty() && new File(platformDir).isDirectory()) {
            return platformDir;
        }
        // System Property not set. Try to find the directory in the build directory.
        String androidHostOut = getAndroidHostOutDir();
        if (androidHostOut != null) {
            platformDir = getPlatformDirFromHostOut(new File(androidHostOut));
            if (platformDir != null) {
                return platformDir;
            }
        }
        String workingDirString = System.getProperty("user.dir");
        File workingDir = new File(workingDirString);
        // Test if workingDir is android checkout root.
        platformDir = getPlatformDirFromRoot(workingDir);
        if (platformDir != null) {
            return platformDir;
        }

        // Test if workingDir is platform/frameworks/base/tools/layoutlib/bridge.
        File currentDir = workingDir;
        if (currentDir.getName().equalsIgnoreCase("bridge")) {
            currentDir = currentDir.getParentFile();
        }

        // Find frameworks/layoutlib
        while (currentDir != null && !"layoutlib".equals(currentDir.getName())) {
            currentDir = currentDir.getParentFile();
        }

        if (currentDir == null ||
                currentDir.getParentFile() == null ||
                !"frameworks".equals(currentDir.getParentFile().getName())) {
            return null;
        }

        // Test if currentDir is  platform/frameworks/layoutlib. That is, root should be
        // workingDir/../../ (2 levels up)
        for (int i = 0; i < 2; i++) {
            if (currentDir != null) {
                currentDir = currentDir.getParentFile();
            }
        }
        return currentDir == null ? null : getPlatformDirFromRoot(currentDir);
    }

    private static String getPlatformDirFromRoot(File root) {
        if (!root.isDirectory()) {
            return null;
        }
        File out = new File(root, "out");
        if (!out.isDirectory()) {
            return null;
        }
        File host = new File(out, "host");
        if (!host.isDirectory()) {
            return null;
        }
        File common = new File(host, "common");
        if (!common.isDirectory()) {
            return null;
        }
        File obj = new File(common, "obj");
        if (!obj.isDirectory()) {
            return null;
        }
        File packaging = new File(obj, "PACKAGING");
        if (!packaging.isDirectory()) {
            return null;
        }
        return packaging.getAbsolutePath();
    }

    private static String getPlatformDirFromHostOut(File out) {
        if (!out.isDirectory()) {
            return null;
        }
        File resDir = new File(out, "layoutlib-res_intermediates");
        if (!resDir.isDirectory()) {
            return null;
        }

        return resDir.getAbsolutePath();
    }

    /**
     * Initialize the bridge and the resource maps.
     */
    @BeforeClass
    public static void beforeClass() {
        File res = new File(PLATFORM_RES_ZIP);
        sFrameworkRepo = TestFrameworkResourceRepository.create(res.getAbsoluteFile().toPath());

        File fontLocation = new File(FONT_DIR);
        File buildProp = new File(BUILD_PROP_DIR, "layoutlib-build.prop");
        String[] keyboardPaths = new String[0];
        sBridge = new Bridge();
        sBridge.init(ConfigGenerator.loadProperties(buildProp), fontLocation, NATIVE_LIB_DIR_PATH,
                ICU_DATA_PATH, HYPHEN_DATA_DIR, keyboardPaths, ConfigGenerator.getEnumMap(res),
                getLayoutLog());
        Bridge.getLock().lock();
        try {
            Bridge.setLog(getLayoutLog());
        } finally {
            Bridge.getLock().unlock();
        }
    }

    @AfterClass
    public static void tearDown() {
        sLayoutLibLog = null;
        sFrameworkRepo = null;
        sProjectResources = null;
        sLogger = null;
        sBridge = null;
    }

    private static ILayoutLog getLayoutLog() {
        if (sLayoutLibLog == null) {
            sLayoutLibLog = new ILayoutLog() {
                @Override
                public void warning(@Nullable String tag, @NonNull String message,
                        @Nullable Object viewCookie,
                        @Nullable Object data) {
                    System.out.println("BridgeClient: LayoutLog: Warning " + tag + ": " + message);
                    failWithMsg(message);
                }

                @Override
                public void fidelityWarning(@Nullable String tag, String message,
                        Throwable throwable, Object cookie, Object data) {

                    System.out.println("FidelityWarning " + tag + ": " + message);
                    if (throwable != null) {
                        throwable.printStackTrace();
                    }
                    failWithMsg(message == null ? "" : message);
                }

                @Override
                public void error(@Nullable String tag, @NonNull String message,
                        @Nullable Object viewCookie,
                        @Nullable Object data) {
                    System.out.println("Error " + tag + ": " + message);
                    failWithMsg(message);
                }

                @Override
                public void error(@Nullable String tag, @NonNull String message,
                        @Nullable Throwable throwable,
                        @Nullable Object viewCookie, @Nullable Object data) {
                    System.out.println("Error " + tag + ": " + message);
                    if (throwable != null) {
                        throwable.printStackTrace();
                    }
                    failWithMsg(message);
                }

                @Override
                public void logAndroidFramework(int priority, String tag, String message) {
                    System.out.println("Android framework message " + tag + ": " + message);
                }
            };
        }
        return sLayoutLibLog;
    }

    protected static void ignoreAllLogging() {
        sLayoutLibLog = new ILayoutLog() {
        };
        sLogger = new ILogger() {
            @Override
            public void error(Throwable t, String msgFormat, Object... args) {
            }

            @Override
            public void warning(String msgFormat, Object... args) {
            }

            @Override
            public void info(String msgFormat, Object... args) {
            }

            @Override
            public void verbose(String msgFormat, Object... args) {
            }
        };
    }

    protected static ILogger getLogger() {
        if (sLogger == null) {
            sLogger = new ILogger() {
                @Override
                public void error(Throwable t, @Nullable String msgFormat, Object... args) {
                    if (t != null) {
                        t.printStackTrace();
                    }
                    failWithMsg(msgFormat == null ? "" : msgFormat, args);
                }

                @Override
                public void warning(@NonNull String msgFormat, Object... args) {
                    failWithMsg(msgFormat, args);
                }

                @Override
                public void info(@NonNull String msgFormat, Object... args) {
                    // pass.
                }

                @Override
                public void verbose(@NonNull String msgFormat, Object... args) {
                    // pass.
                }
            };
        }
        return sLogger;
    }

    private static void failWithMsg(@NonNull String msgFormat, Object... args) {
        sRenderMessages.add(args == null ? msgFormat : String.format(msgFormat, args));
    }

    public abstract String getAppTestDir();

    protected abstract String getAppTestRes();

    protected abstract String getAppResources();

    protected abstract String getAppGoldenDir();

    protected abstract String getAppTestAsset();

    protected abstract String getAppClassesLocation();

    private void init(String themeName) {
        mPackageName = "NOT_INITIALIZED";
        mThemeName = themeName;
        initProjectResources();
    }

    protected void setPackageName(String packageName) {
        mPackageName = packageName;
    }

    private void initProjectResources() {
        String TEST_RESOURCE_FOLDER = getAppTestRes();
        File res = new File(TEST_RESOURCE_FOLDER);
        mIdManager = new ApkResourceIdManager(getLogger());
        mIdManager.loadApkResources(res.getAbsolutePath());
        sProjectResources = new ApkResourceRepository(res.getAbsolutePath(), mIdManager::findById);
    }

    @NonNull
    protected RenderResult render(com.android.ide.common.rendering.api.Bridge bridge,
            SessionParams params,
            long frameTimeNanos) {
        return render(bridge, params, frameTimeNanos, null);
    }

    @NonNull
    protected RenderResult render(com.android.ide.common.rendering.api.Bridge bridge,
            SessionParams params,
            long frameTimeNanos,
            @Nullable RenderSessionListener listener) {
        // TODO: Set up action bar handler properly to test menu rendering.
        // Create session params.
        System_Delegate.setNanosTime(TimeUnit.MILLISECONDS.toNanos(871732800000L));

        RenderSession session = bridge.createSession(params);

        try {
            if (frameTimeNanos != -1) {
                session.setElapsedFrameTimeNanos(frameTimeNanos);
            }

            if (!session.getResult().isSuccess()) {
                getLogger().error(session.getResult().getException(),
                        session.getResult().getErrorMessage());
            } else {
                // Render the session with a timeout of 50s.
                Result renderResult = session.render(50000);
                if (!renderResult.isSuccess()) {
                    getLogger().error(session.getResult().getException(),
                            session.getResult().getErrorMessage());
                }
            }
            if (listener != null) {
                listener.beforeDisposed(session);
            }

            return RenderResult.getFromSession(session);
        } finally {
            session.dispose();
            if (params.getAssets() instanceof TestAssetRepository) {
                ((TestAssetRepository) params.getAssets()).close();
            }
            if (params.getLayoutlibCallback() instanceof LayoutlibBridgeClientCallback) {
                ((LayoutlibBridgeClientCallback) params.getLayoutlibCallback()).dispose();
            }
        }
    }

    /**
     * Compares the golden image with the passed image
     */
    protected void verify(@NonNull String goldenImageName, @NonNull BufferedImage image) {
        try {
            String goldenImagePath = getAppGoldenDir() + goldenImageName;
            ImageUtils.requireSimilar(goldenImagePath, image);
        } catch (IOException e) {
            getLogger().error(e, e.getMessage());
        }
    }

    /**
     * Create a new rendering session and test that rendering the given layout doesn't throw any
     * exceptions and matches the provided image.
     * <p>
     * If frameTimeNanos is >= 0 a frame will be executed during the rendering. The time indicates
     * how far in the future is.
     */
    @Nullable
    protected RenderResult renderAndVerify(SessionParams params, String goldenFileName,
            long frameTimeNanos) {
        RenderResult result = render(sBridge, params, frameTimeNanos);
        assertNotNull(result.getImage());
        verify(goldenFileName, result.getImage());

        return result;
    }

    /**
     * Create a new rendering session and test that rendering the given layout doesn't throw any
     * exceptions and matches the provided image.
     */
    @Nullable
    protected RenderResult renderAndVerify(SessionParams params, String goldenFileName) {
        return renderAndVerify(params, goldenFileName, TimeUnit.SECONDS.toNanos(2));
    }

    @Before
    public void beforeTestCase() {
        initClassLoader();
        sRenderMessages.clear();
    }

    protected void initClassLoader() {
        // Default class loader with access to the app classes
        mDefaultClassLoader = new ModuleClassLoader(getAppClassesLocation(),
                getClass().getClassLoader());
    }

    @NonNull
    protected LayoutPullParser createParserFromPath(String layoutPath) {
        return LayoutPullParser.createFromPath(getAppResources() + "/layout/" + layoutPath);
    }

    @NonNull
    private LayoutPullParser createParserFromString(String layoutStr) {
        return LayoutPullParser.createFromString(layoutStr);
    }

    /**
     * Create a new rendering session and test that rendering the given layout on nexus 5
     * doesn't throw any exceptions and matches the provided image.
     */
    @Nullable
    protected RenderResult renderAndVerify(String layoutFileName, String goldenFileName,
            boolean decoration)
            throws ClassNotFoundException, FileNotFoundException {
        return renderAndVerify(layoutFileName, goldenFileName, ConfigGenerator.NEXUS_5, decoration);
    }

    /**
     * Create a new rendering session and test that rendering the given layout on given device
     * doesn't throw any exceptions and matches the provided image.
     */
    @Nullable
    private RenderResult renderAndVerify(String layoutFileName, String goldenFileName,
            ConfigGenerator deviceConfig, boolean decoration) throws ClassNotFoundException,
            FileNotFoundException {
        SessionParams params = createSessionParams(layoutFileName, deviceConfig);
        if (!decoration) {
            params.setForceNoDecor();
        }
        return renderAndVerify(params, goldenFileName);
    }

    protected SessionParams createSessionParams(String layoutFileName, ConfigGenerator deviceConfig)
            throws ClassNotFoundException {
        // Create the layout pull parser.

        LayoutPullParser parser;
        if (layoutFileName != null) {
            parser = createParserFromPath(layoutFileName);
        } else {
            parser = createParserFromString(EMPTY_FRAME);

        }
        // Create LayoutLibCallback.
        LayoutlibBridgeClientCallback layoutLibCallback =
                new LayoutlibBridgeClientCallback(mDefaultClassLoader, mPackageName,
                        mIdManager);
        // TODO: Set up action bar handler properly to test menu rendering.
        // Create session params.
        return getSessionParamsBuilder()
                .setParser(parser)
                .setConfigGenerator(deviceConfig)
                .setCallback(layoutLibCallback)
                .setTheme(mThemeName, true)
                .build();
    }

    /**
     * Returns a pre-configured {@link SessionParamsBuilder} for target API 22, Normal rendering
     * mode, AppTheme as theme and Nexus 5.
     */
    @NonNull
    protected SessionParamsBuilder getSessionParamsBuilder() {
        return new SessionParamsBuilder()
                .setLayoutLog(getLayoutLog())
                .setFrameworkResources(sFrameworkRepo)
                .setConfigGenerator(ConfigGenerator.NEXUS_5)
                .setProjectResources(sProjectResources)
                .setTheme("AppTheme", true)
                .setRenderingMode(RenderingMode.NORMAL)
                .setTargetSdk(28)
                .setFlag(RenderParamsFlags.FLAG_DO_NOT_RENDER_ON_CREATE, true)
                .setAssetRepository(
                        new TestAssetRepository(getAppTestAsset()));
    }

    /**
     * Listener for render process.
     */
    public interface RenderSessionListener {

        /**
         * Called before session is disposed after rendering.
         */
        void beforeDisposed(RenderSession session);
    }
}
