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

import com.android.ide.common.rendering.api.ArrayResourceValueImpl;
import com.android.ide.common.rendering.api.AttrResourceValueImpl;
import com.android.ide.common.rendering.api.PluralsResourceValueImpl;
import com.android.ide.common.rendering.api.ResourceNamespace;
import com.android.ide.common.rendering.api.ResourceReference;
import com.android.ide.common.rendering.api.ResourceValue;
import com.android.ide.common.rendering.api.ResourceValueImpl;
import com.android.ide.common.rendering.api.StyleItemResourceValueImpl;
import com.android.ide.common.rendering.api.StyleResourceValueImpl;
import com.android.ide.common.resources.AbstractResourceRepository;
import com.android.ide.common.resources.ResourceItem;
import com.android.ide.common.resources.ResourceVisitor;
import com.android.ide.common.resources.SingleNamespaceResourceRepository;
import com.android.resources.ResourceType;
import com.android.tools.apk.analyzer.BinaryXmlParser;

import com.google.common.collect.ArrayListMultimap;
import com.google.common.collect.ListMultimap;
import com.google.devrel.gmscore.tools.apk.arsc.StringPoolChunk;
import com.google.devrel.gmscore.tools.apk.arsc.TypeChunk;

import java.util.Collection;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

import android.util.Pair;

/** {@link AbstractResourceRepository} for reading resources stored in binary encoded format e.g.
 *  in application apk. */
public class ApkResourceRepository extends AbstractResourceRepository {

    private final Map<ResourceType, Map<ResourceNamespace, ListMultimap<String, ResourceItem>>>
            mResourceMap = new EnumMap<>(ResourceType.class);

    public ApkResourceRepository(String apkPath,
            Function<Integer, ResourceReference> resourceIdResolver) {
        ApkResourcesIterator.forEveryResource(apkPath,
                (stringPool, resType, folderConfig, resId, typeChunkEntry) -> {
                    String namespacedName = typeChunkEntry.key();
                    Pair<ResourceNamespace, String> pair = extractNameAndNamespace(namespacedName);
                    ResourceNamespace namespace = pair.first;
                    String name = pair.second;
                    ResourceReference resRef = new ResourceReference(namespace, resType, name);
                    ResourceValue resValue =
                            createResValue(typeChunkEntry, resRef, apkPath, stringPool,
                                    resourceIdResolver);

                    ApkResourceItem resourceItem =
                            new ApkResourceItem(resRef, folderConfig, resValue);

                    mResourceMap.computeIfAbsent(resType, k -> new HashMap<>()).computeIfAbsent(
                            namespace, k -> ArrayListMultimap.create()).put(name, resourceItem);
                });
    }

    @Override
    public ResourceVisitor.VisitResult accept(ResourceVisitor visitor) {
        for (Map<ResourceNamespace, ListMultimap<String, ResourceItem>> u : mResourceMap.values()) {
            for (ListMultimap<String, ResourceItem> resTypeCollection : u.values()) {
                for (ResourceItem item : resTypeCollection.values()) {
                    if (visitor.visit(item) == ResourceVisitor.VisitResult.ABORT) {
                        return ResourceVisitor.VisitResult.ABORT;
                    }
                }
            }
        }
        return ResourceVisitor.VisitResult.CONTINUE;
    }

    @Override
    public Collection<ResourceItem> getPublicResources(ResourceNamespace namespace,
            ResourceType type) {
        return Collections.emptyList();
    }

    @Override
    public Set<ResourceNamespace> getNamespaces() {
        Set<ResourceNamespace> namespaces = new HashSet<>();
        for (Map<ResourceNamespace, ListMultimap<String, ResourceItem>> map :
                mResourceMap.values()) {
            namespaces.addAll(map.keySet());
        }
        return namespaces;
    }

    @Override
    public Collection<SingleNamespaceResourceRepository> getLeafResourceRepositories() {
        return Collections.emptyList();
    }

    @Override
    protected ListMultimap<String, ResourceItem> getResourcesInternal(ResourceNamespace namespace,
            ResourceType resourceType) {
        Map<ResourceNamespace, ListMultimap<String, ResourceItem>> map =
                mResourceMap.get(resourceType);
        if (map != null) {
            ListMultimap<String, ResourceItem> result = map.get(namespace);
            if (result != null) {
                return result;
            }
        }
        return ArrayListMultimap.create();
    }

    // Special resource types defined in
    // frameworks/base/libs/androidfw/include/androidfw/ResourceTypes.h
    private static final int ATTR_TYPE = 0x01000000;
    private static final int ATTR_MIN = 0x01000001;
    private static final int ATTR_MAX = 0x01000002;
    private static final Set<Integer> SERVICE_VALS = Set.of(ATTR_TYPE, ATTR_MIN, ATTR_MAX);

    // Plural support constants defined in
    // frameworks/base/libs/androidfw/include/androidfw/ResourceTypes.h
    private static final int ATTR_OTHER = 0x01000004;
    private static final int ATTR_ZERO = 0x01000005;
    private static final int ATTR_ONE = 0x01000006;
    private static final int ATTR_TWO = 0x01000007;
    private static final int ATTR_FEW = 0x01000008;
    private static final int ATTR_MANY = 0x01000009;
    private static final Map<Integer, String> PLURALS_NAMES =
            Map.of(ATTR_OTHER, "other", ATTR_ZERO, "zero", ATTR_ONE, "one", ATTR_TWO, "two",
                    ATTR_FEW, "few", ATTR_MANY, "many");

    private static ResourceValue createResValue(TypeChunk.Entry typeChunkEntry,
            ResourceReference resRef, String apkPath, StringPoolChunk stringPool,
            Function<Integer, ResourceReference> resLookUp) {
        switch (resRef.getResourceType()) {
            // Following logic in frameworks/base/tools/aapt2/format/binary/ResEntryWriter.cpp
            // MapFlattenVisitor.Visit(Attribute)
            case ATTR: {
                if (typeChunkEntry.value() != null) {
                    throw new IllegalArgumentException(
                            "Unexpected [" + typeChunkEntry.value() + "] value for ATTR");
                }
                AttrResourceValueImpl attrValue = new AttrResourceValueImpl(resRef, null);
                typeChunkEntry.values().entrySet().stream().filter(
                        entry -> !SERVICE_VALS.contains(entry.getKey())).forEach(entry -> {
                    int resId = entry.getKey();
                    com.google.devrel.gmscore.tools.apk.arsc.ResourceValue binVal =
                            entry.getValue();
                    ResourceReference lookedUp = resLookUp.apply(resId);
                    attrValue.addValue(
                            lookedUp != null ? lookedUp.getName() : String.valueOf(resId),
                            binVal.data(), null);
                });
                return attrValue;
            }
            case STYLE: {
                if (typeChunkEntry.value() != null) {
                    throw new IllegalArgumentException(
                            "Unexpected [" + typeChunkEntry.value() + "] value for STYLE");
                }
                String parentStyle = null;
                if (typeChunkEntry.parentEntry() != 0) {
                    ResourceReference parent = resLookUp.apply(typeChunkEntry.parentEntry());
                    parentStyle = parent != null ? parent.getQualifiedName() : null;
                }
                StyleResourceValueImpl styleValue =
                        new StyleResourceValueImpl(resRef, parentStyle, null);
                typeChunkEntry.values().forEach((i, v) -> {
                    ResourceReference lookedUp = resLookUp.apply(i);
                    String itemName =
                            lookedUp != null ? lookedUp.getQualifiedName() : String.valueOf(i);
                    String itemVal = formatVal(v, stringPool, resLookUp);
                    styleValue.addItem(
                            new StyleItemResourceValueImpl(resRef.getNamespace(), itemName, itemVal,
                                    null));
                });
                return styleValue;
            }
            case PLURALS: {
                if (typeChunkEntry.value() != null) {
                    throw new IllegalArgumentException(
                            "Unexpected [" + typeChunkEntry.value() + "] value for PLURALS");
                }
                PluralsResourceValueImpl pluralsValue =
                        new PluralsResourceValueImpl(resRef, null, null);
                typeChunkEntry.values().forEach((i, v) -> {
                    String itemQuantity = PLURALS_NAMES.get(i);
                    if (itemQuantity == null) {
                        throw new IllegalArgumentException("Unknown quantity " + i + " for plural");
                    }
                    String itemVal = formatVal(v, stringPool, resLookUp);
                    pluralsValue.addPlural(itemQuantity, itemVal);
                });
                return pluralsValue;
            }
            case ARRAY: {
                if (typeChunkEntry.value() != null) {
                    throw new IllegalArgumentException(
                            "Unexpected [" + typeChunkEntry.value() + "] value for ARRAY");
                }
                ArrayResourceValueImpl arrayValue = new ArrayResourceValueImpl(resRef, null);
                typeChunkEntry.values().forEach((i, v) -> {
                    String itemVal = formatVal(v, stringPool, resLookUp);
                    arrayValue.addElement(itemVal);
                });
                return arrayValue;
            }
            default: {
                com.google.devrel.gmscore.tools.apk.arsc.ResourceValue binResVal =
                        typeChunkEntry.value();
                if (binResVal == null) {
                    throw new IllegalArgumentException(
                            "Unexpected null value for " + resRef.getResourceType());
                }
                return new ResourceValueImpl(resRef,
                        convertToApkRefIfNeeded(formatVal(binResVal, stringPool, resLookUp),
                                resRef.getResourceType(), apkPath));
            }
        }
    }

    public static Pair<ResourceNamespace, String> extractNameAndNamespace(String namespacedName) {
        // In the namespaced case the namespace and the name are separated by $ symbol
        int separatorIdx = namespacedName.indexOf('$');
        // If it is the first character, there is still no namespace
        if (separatorIdx > 0) {
            return new Pair<>(
                    ResourceNamespace.fromPackageName(namespacedName.substring(0, separatorIdx)),
                    namespacedName.substring(separatorIdx + 1));
        } else {
            return new Pair<>(ResourceNamespace.RES_AUTO, namespacedName);
        }
    }

    private static String formatVal(
            com.google.devrel.gmscore.tools.apk.arsc.ResourceValue binResVal,
            StringPoolChunk stringPool, Function<Integer, ResourceReference> resLookUp) {
        return BinaryXmlParser.formatValue(binResVal, stringPool, resId -> {
            ResourceReference lookedUp = resLookUp.apply(resId);
            if (lookedUp == null) {
                throw new IllegalArgumentException("Could not resolve resource id " + resId);
            }
            return lookedUp.getResourceUrl().toString();
        });
    }

    /**
     * Some resources have references to resource files as their values. This makes these
     * references fully resolvable by prepending the
     * containing apk path and specifying apk protocol.
     */
    private static String convertToApkRefIfNeeded(String resValue, ResourceType resType,
            String apkPath) {
        return ApkResourceItem.isResourceFileReference(resValue, resType) ?
                "apk://" + apkPath + "!/" + resValue : resValue;
    }
}
