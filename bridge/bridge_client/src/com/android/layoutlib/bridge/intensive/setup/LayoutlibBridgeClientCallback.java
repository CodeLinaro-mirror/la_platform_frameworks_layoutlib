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

package com.android.layoutlib.bridge.intensive.setup;

import com.android.SdkConstants;
import com.android.ide.common.rendering.api.ActionBarCallback;
import com.android.ide.common.rendering.api.AdapterBinding;
import com.android.ide.common.rendering.api.ILayoutPullParser;
import com.android.ide.common.rendering.api.LayoutlibCallback;
import com.android.ide.common.rendering.api.ResourceReference;
import com.android.ide.common.rendering.api.ResourceValue;
import com.android.layoutlib.bridge.intensive.util.ApkResourceIdManager;
import com.android.tools.apk.analyzer.BinaryXmlParser;

import org.kxml2.io.KXmlParser;
import org.xmlpull.v1.XmlPullParser;
import org.xmlpull.v1.XmlPullParserException;

import android.annotation.NonNull;
import android.annotation.Nullable;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Constructor;
import java.util.HashMap;
import java.util.Map;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;

import com.google.common.io.ByteStreams;
import com.google.common.primitives.Shorts;
import com.google.devrel.gmscore.tools.apk.arsc.Chunk;

public class LayoutlibBridgeClientCallback extends LayoutlibCallback {
    private final Map<String, JarFile> mJarCache = new HashMap<>();
    private final ActionBarCallback mActionBarCallback = new ActionBarCallback();
    private final ClassLoader mModuleClassLoader;
    private final ApkResourceIdManager mIdManager;
    private final String mPackageName;

    public LayoutlibBridgeClientCallback(ClassLoader classLoader,
            String packageName, ApkResourceIdManager idManager) {
        mModuleClassLoader = classLoader;
        mPackageName = packageName;
        mIdManager = idManager;
    }

    @Override
    public Object loadView(@NonNull String name, @NonNull Class[] constructorSignature,
            Object[] constructorArgs)
            throws Exception {
        Class<?> viewClass = mModuleClassLoader.loadClass(name);
        Constructor<?> viewConstructor = viewClass.getConstructor(constructorSignature);
        viewConstructor.setAccessible(true);
        return viewConstructor.newInstance(constructorArgs);
    }

    @Override
    public ResourceReference resolveResourceId(int id) {
        return mIdManager.findById(id);
    }

    @Override
    public int getOrGenerateResourceId(@NonNull ResourceReference resource) {
        return mIdManager.getId(resource);
    }

    @Override
    public ILayoutPullParser getParser(@NonNull ResourceValue layoutResource) {
        String value = layoutResource.getValue();
        if (value == null) {
            return null;
        }
        try {
            byte[] data = null;
            if (value.startsWith("jar:") || value.startsWith("apk:")) {
                data = readAndDecodeArchiveResource(value);
            }
            if (data != null) {
                return LayoutPullParser.createFromStream(new ByteArrayInputStream(data));
            }
            return LayoutPullParser.createFromFile(new File(value));
        } catch (IOException e) {
            return null;
        }
    }

    private static boolean isBinaryEncoded(String path, byte[] resourceBytes) {
        return path.startsWith("apk:") &&
                path.endsWith(SdkConstants.DOT_XML) &&
                resourceBytes.length > 2 &&
                Shorts.fromBytes(resourceBytes[1], resourceBytes[0]) == Chunk.Type.XML.code();
    }

    @Override
    public AdapterBinding getAdapterBinding(Object viewObject, Map<String, String> attributes) {
        return null;
    }

    @Override
    public ActionBarCallback getActionBarCallback() {
        return mActionBarCallback;
    }

    @Override
    @Nullable
    public XmlPullParser createXmlParserForPsiFile(@NonNull String fileName) {
        return createXmlParserForFile(fileName);
    }

    @Override
    @Nullable
    public XmlPullParser createXmlParserForFile(@NonNull String fileName) {
        try {
            byte[] data;
            if (fileName.startsWith("jar:") || fileName.startsWith("apk:")) {
                data = readAndDecodeArchiveResource(fileName);
            } else {
                try (InputStream stream = new FileInputStream(fileName)) {
                    data = ByteStreams.toByteArray(stream);
                }
            }

            if (data == null) {
                return null;
            }

            KXmlParser parser = new KXmlParser();
            parser.setInput(new ByteArrayInputStream(data), null);
            parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, true);
            return parser;
        } catch (IOException | XmlPullParserException e) {
            return null;
        }
    }

    @Override
    @NonNull
    public XmlPullParser createXmlParser() {
        return new KXmlParser();
    }

    @Override
    public String getApplicationId() {
        return mPackageName;
    }

    @Override
    public String getResourcePackage() {
        return mPackageName;
    }

    @Override
    public Class<?> findClass(String name) throws ClassNotFoundException {
        return mModuleClassLoader.loadClass(name);
    }

    @Nullable
    private byte[] readJarResource(String path) throws IOException {
        int index = path.indexOf("!/");
        if (index == -1) {
            return null;
        }
        String jarPath = path.substring(4, index);
        String entryPath = path.substring(index + 2);
        JarFile jarFile = mJarCache.get(jarPath);
        if (jarFile == null) {
            jarFile = new JarFile(jarPath);
            mJarCache.put(jarPath, jarFile);
        }

        JarEntry entry = jarFile.getJarEntry(entryPath);
        if (entry != null) {
            try (InputStream is = jarFile.getInputStream(entry)) {
                return ByteStreams.toByteArray(is);
            }
        }
        return null;
    }

    @Nullable
    private byte[] readAndDecodeArchiveResource(String path) throws IOException {
        byte[] data = readJarResource(path);
        if (data != null && isBinaryEncoded(path, data)) {
            data = BinaryXmlParser.decodeXml(data, resId -> {
                ResourceReference ref = resolveResourceId(resId);
                return ref != null ? ref.getResourceUrl().toString() : null;
            });
        }
        return data;
    }

    public void dispose() {
        for (JarFile jarFile : mJarCache.values()) {
            try {
                jarFile.close();
            } catch (IOException ignore) {
            }
        }
        mJarCache.clear();
    }
}
