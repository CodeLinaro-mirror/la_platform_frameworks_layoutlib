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

import com.android.SdkConstants;
import com.android.ide.common.rendering.api.ResourceNamespace;
import com.android.ide.common.rendering.api.ResourceReference;
import com.android.ide.common.rendering.api.ResourceValue;
import com.android.ide.common.resources.ResourceItem;
import com.android.ide.common.resources.configuration.FolderConfiguration;
import com.android.ide.common.util.PathString;
import com.android.resources.ResourceType;

/** {@link ResourceItem} of the {@link ApkResourceRepository}. */
class ApkResourceItem implements ResourceItem {
    private final ResourceReference mResRef;
    private final FolderConfiguration mFolderConfig;
    private final ResourceValue mApkResValue;
    private final boolean mFileBased;

    ApkResourceItem(
            ResourceReference resRef,
            FolderConfiguration folderConfig,
            ResourceValue apkResValue) {
        this.mResRef = resRef;
        this.mFolderConfig = folderConfig;
        this.mApkResValue = apkResValue;
        String value = apkResValue.getValue();
        this.mFileBased = value != null && isResourceFileReference(value, resRef.getResourceType());
    }

    @Override
    public FolderConfiguration getConfiguration() {
        return mFolderConfig;
    }

    @Override
    public String getName() {
        return mResRef.getName();
    }

    @Override
    public ResourceType getType() {
        return mResRef.getResourceType();
    }

    @Override
    public ResourceNamespace getNamespace() {
        return mResRef.getNamespace();
    }

    @Override
    public String getLibraryName() {
        return null;
    }

    @Override
    public ResourceValue getResourceValue() {
        return mApkResValue;
    }

    @Override
    public PathString getSource() {
        return null;
    }

    @Override
    public boolean isFileBased() {
        return mFileBased;
    }

    private static final String RES_FOLDER_SLASH = SdkConstants.RES_FOLDER + "/";

    /** Heuristic to determine whether the resource value is resource file reference. */
    static boolean isResourceFileReference(String resValue, ResourceType resType) {
        return resType != ResourceType.STRING && resValue.startsWith(RES_FOLDER_SLASH);
    }
}
