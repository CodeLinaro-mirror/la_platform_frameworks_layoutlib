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

import com.android.ide.common.resources.configuration.FolderConfiguration;
import com.android.resources.ResourceType;

import com.google.devrel.gmscore.tools.apk.arsc.Chunk;
import com.google.devrel.gmscore.tools.apk.arsc.PackageChunk;
import com.google.devrel.gmscore.tools.apk.arsc.ResourceFile;
import com.google.devrel.gmscore.tools.apk.arsc.ResourceIdentifier;
import com.google.devrel.gmscore.tools.apk.arsc.ResourceTableChunk;
import com.google.devrel.gmscore.tools.apk.arsc.StringPoolChunk;
import com.google.devrel.gmscore.tools.apk.arsc.TypeChunk;
import com.google.devrel.gmscore.tools.apk.arsc.TypeSpecChunk;

import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

public final class ApkResourcesIterator {
    private ApkResourcesIterator() {}

    public static void forEveryResource(String apkPath, ResourceEntryProcessor processor) {
        try (ZipFile zipFile = new ZipFile(apkPath)) {
            ZipEntry zipEntry = zipFile.getEntry("resources.arsc");
            if (zipEntry == null) {
                return;
            }
            try (InputStream is = zipFile.getInputStream(zipEntry)) {
                ResourceFile resourceFile = ResourceFile.fromInputStream(is);
                List<Chunk> chunks = resourceFile.getChunks();
                if (chunks.isEmpty() ||
                        !(chunks.getFirst() instanceof ResourceTableChunk resourceTable)) {
                    return;
                }
                StringPoolChunk stringPool = resourceTable.getStringPool();
                for (PackageChunk pkg : resourceTable.getPackages()) {
                    for (TypeSpecChunk typeSpec : pkg.getTypeSpecChunks()) {
                        ResourceType resType = ResourceType.fromXmlTagName(typeSpec.getTypeName());
                        if (resType == null) {
                            continue;
                        }
                        for (TypeChunk typeChunk : pkg.getTypeChunks(typeSpec.getId())) {
                            String qualifierString = typeChunk.getConfiguration().toString();
                            if ("default".equals(qualifierString)) {
                                qualifierString = "";
                            }
                            FolderConfiguration folderConfig =
                                    FolderConfiguration.getConfigForQualifierString(
                                            qualifierString);
                            if (folderConfig == null) {
                                throw new RuntimeException(
                                        "Unrecognized configuration " + qualifierString);
                            }

                            for (Map.Entry<Integer, TypeChunk.Entry> entry :
                                    typeChunk.getEntries().entrySet()) {
                                int rowId = entry.getKey();
                                TypeChunk.Entry typeChunkEntry = entry.getValue();
                                ResourceIdentifier binaryId =
                                        ResourceIdentifier.create(pkg.getId(), typeSpec.getId(),
                                                rowId);
                                processor.onResourceEntry(stringPool, resType, folderConfig,
                                        ResourceIdentifier.asInt(binaryId.packageId(),
                                                binaryId.typeId(), binaryId.entryId()),
                                        typeChunkEntry);
                            }
                        }
                    }
                }
            }
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }
}
