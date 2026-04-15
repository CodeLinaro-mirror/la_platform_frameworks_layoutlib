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
import com.android.utils.ILogger;

import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

import android.util.Pair;

/**
 * Resolve both application and framework resource.
 * <p>
 * Application resources are resolved from the information stored in the apk
 * resource table (resources.arsc). Framework resources are resolved from the
 * information in com.android.internal.R class
 */
public class ApkResourceIdManager {
    private final SingleNamespaceIdMapping mApkResources =
            new SingleNamespaceIdMapping(ResourceNamespace.RES_AUTO);
    private final SingleNamespaceIdMapping mFrameworkResources;
    private final ILogger mLogger;

    /**
     * Creates a new instance of {@link ApkResourceIdManager}.
     * It automatically loads the framework resources.
     */
    public ApkResourceIdManager(ILogger logger) {
        FrameworkResourceIdsProvider frameworkResourceIdsProvider =
                FrameworkResourceIdsProvider.getInstance();
        mFrameworkResources = frameworkResourceIdsProvider.loadFrameworkIds(false);
        mLogger = logger;
    }

    /**
     * Resolves a resource ID to a {@link ResourceReference}.
     * It first searches in the application resources and then in the framework resources.
     *
     * @param id the resource ID to resolve
     * @return the resolved {@link ResourceReference}, or null if not found
     */
    public ResourceReference findById(int id) {
        ResourceReference ref = mApkResources.findById(id);
        return ref != null ? ref : mFrameworkResources.findById(id);
    }

    /**
     * Resolves a {@link ResourceReference} to its corresponding resource ID.
     * It first searches in the application resources and then in the framework resources.
     *
     * @param resource the {@link ResourceReference} to resolve
     * @return the resolved resource ID, or 0 if not found
     */
    public int getId(ResourceReference resource) {
        int id = mApkResources.getId(resource);
        return id != 0 ? id : mFrameworkResources.getId(resource);
    }

    /**
     * Loads application resources from an APK file.
     * The resources are read from the resources.arsc file inside the APK.
     *
     * @param apkPath the path to the APK file
     */
    public void loadApkResources(String apkPath) {
        ApkResourcesIterator.forEveryResource(apkPath,
                (stringPool, resType, folderConfig, resId, typeChunkEntry) -> {
                    Pair<ResourceNamespace, String> pair =
                            ApkResourceRepository.extractNameAndNamespace(typeChunkEntry.key());
                    String name = pair.second;
                    mApkResources.getFromIdMap().put(resId, new Pair<>(resType, name));
                    mApkResources.getToIdMap().computeIfAbsent(resType, k -> new HashMap<>()).put(
                            name, resId);
                });
    }

    /**
     * Generates R classes (as byte arrays) for the loaded APK resources.
     * This is useful to simulate the presence of an R class at runtime.
     *
     * @param packageName the package name for the generated R class
     * @return a map containing the fully qualified class names as keys and their corresponding
     * bytecode as values
     */
    public Map<String, byte[]> generateRClassesBytes(String packageName) {
        try {
            String rClassName = packageName.replace('.', '/') + "/R";
            Map<String, byte[]> classes = new HashMap<>();

            ClassWriter cw = new ClassWriter(0);
            cw.visit(Opcodes.V1_8, Opcodes.ACC_PUBLIC | Opcodes.ACC_FINAL, rClassName, null,
                    "java/lang/Object", null);

            createEmptyConstructor(cw);

            for (Map.Entry<ResourceType, HashMap<String, Integer>> entry :
                    mApkResources.getToIdMap().entrySet()) {
                String typeName = entry.getKey().getName();
                String innerClassName = rClassName + "$" + typeName;

                cw.visitInnerClass(innerClassName, rClassName, typeName,
                        Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC | Opcodes.ACC_FINAL);

                ClassWriter innerCw = new ClassWriter(0);
                innerCw.visit(Opcodes.V1_8,
                        Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC | Opcodes.ACC_FINAL, innerClassName,
                        null, "java/lang/Object", null);
                innerCw.visitInnerClass(innerClassName, rClassName, typeName,
                        Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC | Opcodes.ACC_FINAL);

                createEmptyConstructor(innerCw);

                for (Map.Entry<String, Integer> resEntry : entry.getValue().entrySet()) {
                    String name = resEntry.getKey().replace('.', '_').replace(':', '_');
                    int value = resEntry.getValue();
                    innerCw.visitField(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC | Opcodes.ACC_FINAL,
                            name, "I", null, value).visitEnd();
                }

                innerCw.visitEnd();
                classes.put(packageName + ".R$" + typeName, innerCw.toByteArray());
            }

            cw.visitEnd();
            classes.put(packageName + ".R", cw.toByteArray());

            return classes;
        } catch (Exception e) {
            mLogger.error(e, "Failed to generate R classes");
            return Collections.emptyMap();
        }
    }

    /**
     * Generates an empty constructor for the given {@link ClassWriter}.
     *
     * @param cw the {@link ClassWriter} to generate the constructor for
     */
    private static void createEmptyConstructor(ClassWriter cw) {
        MethodVisitor mv = cw.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
        mv.visitCode();
        mv.visitVarInsn(Opcodes.ALOAD, 0);
        mv.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
        mv.visitInsn(Opcodes.RETURN);
        mv.visitMaxs(1, 1);
        mv.visitEnd();
    }
}
