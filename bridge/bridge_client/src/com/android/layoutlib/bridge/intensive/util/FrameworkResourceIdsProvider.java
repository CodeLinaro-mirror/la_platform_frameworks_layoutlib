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

package com.android.layoutlib.bridge.intensive.util;

import com.android.ide.common.rendering.api.ResourceNamespace;
import com.android.resources.ResourceType;

import android.util.Pair;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Objects;

class FrameworkResourceIdsProvider {
    private static final FrameworkResourceIdsProvider INSTANCE = new FrameworkResourceIdsProvider();

    static FrameworkResourceIdsProvider getInstance() {
        return FrameworkResourceIdsProvider.INSTANCE;
    }

    private abstract static class LoadedState {
    }

    private static class NotLoaded extends LoadedState {
    }

    private static class Loaded extends LoadedState {
        private final boolean mUseRBytecodeParsing;
        private final Class<?> mRClass;

        private Loaded(boolean useRBytecodeParsing, Class<?> rClass) {
            this.mUseRBytecodeParsing = useRBytecodeParsing;
            this.mRClass = rClass;
        }

        @Override
        public boolean equals(Object o) {
            if (this == o) {
                return true;
            }
            if (o == null || getClass() != o.getClass()) {
                return false;
            }
            Loaded loaded = (Loaded) o;
            return mUseRBytecodeParsing == loaded.mUseRBytecodeParsing &&
                    Objects.equals(mRClass, loaded.mRClass);
        }

        @Override
        public int hashCode() {
            return Objects.hash(mUseRBytecodeParsing, mRClass);
        }
    }

    private final Object mLoadFrameworkIdsLock = new Object();
    private LoadedState mLoadedState = new NotLoaded();
    private final SingleNamespaceIdMapping mFrameworkIds =
            new SingleNamespaceIdMapping(ResourceNamespace.ANDROID);

    public SingleNamespaceIdMapping loadFrameworkIds(boolean useRBytecodeParsing) {
        synchronized (mLoadFrameworkIdsLock) {
            Class<?> rClass = com.android.internal.R.class;

            Loaded targetState = new Loaded(useRBytecodeParsing, rClass);
            if (mLoadedState.equals(targetState)) {
                return mFrameworkIds;
            }
            mLoadedState = targetState;

            mFrameworkIds.getToIdMap().put(ResourceType.ANIM, new HashMap<>(75));
            mFrameworkIds.getToIdMap().put(ResourceType.ATTR, new HashMap<>(1752));
            mFrameworkIds.getToIdMap().put(ResourceType.ARRAY, new HashMap<>(181));
            mFrameworkIds.getToIdMap().put(ResourceType.BOOL, new HashMap<>(382));
            mFrameworkIds.getToIdMap().put(ResourceType.COLOR, new HashMap<>(151));
            mFrameworkIds.getToIdMap().put(ResourceType.DIMEN, new HashMap<>(310));
            mFrameworkIds.getToIdMap().put(ResourceType.DRAWABLE, new HashMap<>(519));
            mFrameworkIds.getToIdMap().put(ResourceType.ID, new HashMap<>(526));
            mFrameworkIds.getToIdMap().put(ResourceType.INTEGER, new HashMap<>(226));
            mFrameworkIds.getToIdMap().put(ResourceType.LAYOUT, new HashMap<>(221));
            mFrameworkIds.getToIdMap().put(ResourceType.PLURALS, new HashMap<>(33));
            mFrameworkIds.getToIdMap().put(ResourceType.STRING, new HashMap<>(1585));
            mFrameworkIds.getToIdMap().put(ResourceType.STYLE, new HashMap<>(794));

            mFrameworkIds.getFromIdMap().clear();

            loadIdsFromResourceClass(rClass, mFrameworkIds);

            return mFrameworkIds;
        }
    }

    private static final Comparator<String> FIELD_NAME_ORDERING = (name1, name2) -> {
        int len1 = name1.length();
        int len2 = name2.length();
        int lim = Math.min(len1, len2);

        for (int i = 0; i < lim; i++) {
            char c1 = name1.charAt(i);
            char c2 = name2.charAt(i);

            if (c1 != c2) {
                if (c1 == '_') {
                    return -1;
                }
                if (c2 == '_') {
                    return 1;
                }
                boolean lower1 = Character.isLowerCase(c1);
                boolean upper2 = Character.isUpperCase(c2);
                if (lower1 && upper2) {
                    return -1;
                }
                boolean upper1 = Character.isUpperCase(c1);
                boolean lower2 = Character.isLowerCase(c2);
                if (upper1 && lower2) {
                    return 1;
                }
                return c1 - c2;
            }
        }
        return len1 - len2;
    };

    private static void loadIdsFromResourceClass(Class<?> klass, SingleNamespaceIdMapping into) {
        if (!"R".equals(klass.getSimpleName())) {
            throw new AssertionError("Numeric ids can only be loaded from top-level R classes.");
        }

        Comparator<Field> fieldOrdering =
                (f1, f2) -> FIELD_NAME_ORDERING.compare(f1.getName(), f2.getName());

        for (Class<?> innerClass : klass.getDeclaredClasses()) {
            ResourceType type = ResourceType.fromClassName(innerClass.getSimpleName());
            if (type == null) {
                continue;
            }

            if (type != ResourceType.STYLEABLE) {
                HashMap<String, Integer> toIdMap =
                        into.getToIdMap().computeIfAbsent(type, k -> new HashMap<>());
                HashMap<Integer, Pair<ResourceType, String>> fromIdMap = into.getFromIdMap();

                for (Field field : innerClass.getDeclaredFields()) {
                    if (field.getType() != int.class || !Modifier.isStatic(field.getModifiers())) {
                        continue;
                    }
                    try {
                        int id = field.getInt(null);
                        String name = field.getName();
                        toIdMap.put(name, id);
                        fromIdMap.put(id, new Pair<>(type, name));
                    } catch (IllegalAccessException ignored) {
                    }
                }
            } else {
                HashMap<String, Integer> toIdMap =
                        into.getToIdMap().computeIfAbsent(ResourceType.ATTR, k -> new HashMap<>());
                HashMap<Integer, Pair<ResourceType, String>> fromIdMap = into.getFromIdMap();

                int[] currentArray = new int[0];
                String currentStyleable = "";

                Field[] fieldsArray = innerClass.getFields();
                Arrays.sort(fieldsArray, fieldOrdering);
                for (Field field : fieldsArray) {
                    if (field.getType().isArray()) {
                        try {
                            currentArray = (int[]) field.get(null);
                            currentStyleable = field.getName();
                        } catch (IllegalAccessException ignored) {
                        }
                    } else {
                        String attrName = field.getName().substring(currentStyleable.length() + 1);
                        try {
                            int attrId = currentArray[field.getInt(null)];
                            toIdMap.put(attrName, attrId);
                            fromIdMap.put(attrId, new Pair<>(ResourceType.ATTR, attrName));
                        } catch (IllegalAccessException ignored) {
                        }
                    }
                }
            }
        }
    }
}
