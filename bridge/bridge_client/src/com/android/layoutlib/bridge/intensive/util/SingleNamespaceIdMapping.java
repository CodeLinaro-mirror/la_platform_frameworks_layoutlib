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
import com.android.ide.common.rendering.api.ResourceReference;
import com.android.resources.ResourceType;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;

import android.util.Pair;

/** Keeps a bidirectional mapping between type+name and a numeric id, for a known namespace. */
public class SingleNamespaceIdMapping {
    private final ResourceNamespace mNamespace;
    private final Map<ResourceType, HashMap<String, Integer>> mToIdMap =
            new EnumMap<>(ResourceType.class);
    private final HashMap<Integer, Pair<ResourceType, String>> mFromIdMap = new HashMap<>();

    public SingleNamespaceIdMapping(ResourceNamespace namespace) {
        this.mNamespace = namespace;
    }

    public Map<ResourceType, HashMap<String, Integer>> getToIdMap() {
        return mToIdMap;
    }

    public HashMap<Integer, Pair<ResourceType, String>> getFromIdMap() {
        return mFromIdMap;
    }

    /** Returns the id of the given resource or 0 if not known. */
    public int getId(ResourceReference resourceReference) {
        HashMap<String, Integer> map = mToIdMap.get(resourceReference.getResourceType());
        if (map != null && map.containsKey(resourceReference.getName())) {
            return map.get(resourceReference.getName());
        } else {
            return 0;
        }
    }

    /** Returns the {@link ResourceReference} for the given id, if known. */
    public ResourceReference findById(int id) {
        Pair<ResourceType, String> pair = mFromIdMap.get(id);
        if (pair != null) {
            return new ResourceReference(mNamespace, pair.first, pair.second);
        }
        return null;
    }
}
