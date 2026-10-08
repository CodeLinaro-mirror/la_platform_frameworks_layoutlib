/*
 * Copyright 2024 The Android Open Source Project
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

#include <android-base/logging.h>
#include <android-base/properties.h>
#include <android_runtime/AndroidRuntime.h>
#include <android_view_InputDevice.h>
#include <jni_wrappers.h>

#include <algorithm>
#include <clocale>
#include <cstring>
#include <sstream>
#include <string>
#include <unordered_map>
#include <vector>

#if defined(_WIN32)
#include <windows.h>
#include <dbghelp.h>
#else
#include <cxxabi.h>
#include <dlfcn.h>
#include <execinfo.h>
#endif

using namespace std;

static jclass bridge;
static jclass layoutLog;
static jclass nativeFrameworkException;
static jmethodID getLogId;
static jmethodID logMethodId;

namespace android {

static vector<string> parseCsv(const string& csvString) {
    vector<string> result;
    istringstream stream(csvString);
    string segment;
    while (getline(stream, segment, ',')) {
        result.push_back(segment);
    }
    return result;
}

// Creates an array of InputDevice from key character map files
static void init_keyboard(const vector<string>& keyboardPaths) {
    JNIEnv* env = AndroidRuntime::getJNIEnv();
    jclass inputDevice = FindClassOrDie(env, "android/view/InputDevice");
    jobjectArray inputDevicesArray =
            env->NewObjectArray(keyboardPaths.size(), inputDevice, nullptr);
    int keyboardId = 1;

    for (const string& path : keyboardPaths) {
        base::Result<std::unique_ptr<KeyCharacterMap>> charMap =
                KeyCharacterMap::load(path, KeyCharacterMap::Format::BASE);
        InputDeviceInfo info = InputDeviceInfo();
        info.initialize(keyboardId, /*generation=*/0, /*controllerNumber=*/0,
                        InputDeviceIdentifier(), "keyboard " + std::to_string(keyboardId),
                        /*isExternal=*/true, /*isVirtualDevice=*/false, /*hasMic=*/false,
                        ui::LogicalDisplayId::DEFAULT);
        info.setKeyboardType(AINPUT_KEYBOARD_TYPE_ALPHABETIC);
        info.setKeyCharacterMap(std::move(*charMap));

        jobject inputDeviceObj = android_view_InputDevice_create(env, info);
        if (inputDeviceObj) {
            env->SetObjectArrayElement(inputDevicesArray, keyboardId - 1, inputDeviceObj);
            env->DeleteLocalRef(inputDeviceObj);
        }
        keyboardId++;
    }

    if (bridge == nullptr) {
        bridge = FindClassOrDie(env, "com/android/layoutlib/bridge/Bridge");
        bridge = MakeGlobalRefOrDie(env, bridge);
    }
    jmethodID setInputManager = GetStaticMethodIDOrDie(env, bridge, "setInputManager",
                                                       "([Landroid/view/InputDevice;)V");
    env->CallStaticVoidMethod(bridge, setInputManager, inputDevicesArray);
    env->DeleteLocalRef(inputDevicesArray);
}

void LayoutlibLogger(base::LogId, base::LogSeverity severity, const char* tag, const char* file,
                     unsigned int line, const char* message) {
    JNIEnv* env = AndroidRuntime::getJNIEnv();
    jint logPrio = severity;
    jstring tagString = env->NewStringUTF(tag);
    jstring messageString = env->NewStringUTF(message);

    jobject bridgeLog = env->CallStaticObjectMethod(bridge, getLogId);

    env->CallVoidMethod(bridgeLog, logMethodId, logPrio, tagString, messageString);

    env->DeleteLocalRef(tagString);
    env->DeleteLocalRef(messageString);
    env->DeleteLocalRef(bridgeLog);
}

static string getNativeBacktrace(int maxFrames = 32) {
    ostringstream ss;
    void* buffer[64];
#if defined(_WIN32)
    unsigned short frames =
            CaptureStackBackTrace(0, min((DWORD)maxFrames, (DWORD)64), buffer, NULL);
    for (unsigned short i = 0; i < frames; i++) {
        ss << "    at [0x" << hex << (uintptr_t)buffer[i] << dec << "]\n";
    }
#else
    int size = backtrace(buffer, min(maxFrames, 64));
    char** symbols = backtrace_symbols(buffer, size);
    if (symbols != nullptr) {
        for (int i = 0; i < size; ++i) {
            string symbol = symbols[i];
            // Demangle symbol if possible
            // Format on Linux/glibc: path/to/lib(mangled_name+offset) [address]
            // Format on macOS: index   libname   address mangled_name + offset
            size_t nameStart = symbol.find('(');
            size_t nameEnd = symbol.find('+', nameStart);
            if (nameStart != string::npos && nameEnd != string::npos && nameStart < nameEnd) {
                string mangled = symbol.substr(nameStart + 1, nameEnd - nameStart - 1);
                int status = -1;
                char* demangled = abi::__cxa_demangle(mangled.c_str(), nullptr, nullptr, &status);
                if (status == 0 && demangled != nullptr) {
                    ss << "    at " << demangled << " (" << symbol.substr(0, nameStart) << ")\n";
                    free(demangled);
                    continue;
                }
            }
            ss << "    at " << symbol << "\n";
        }
        free(symbols);
    } else {
        ss << "    <unable to retrieve backtrace symbols>\n";
    }
#endif
    return ss.str();
}

void LayoutlibAborter(const char* abort_message) {
    // Layoutlib should not call abort() as it would terminate Studio.
    // Throw a structured exception back to Java instead.
    JNIEnv* env = AndroidRuntime::getJNIEnv();

    string message = "The Android framework has encountered a fatal error";
    if (abort_message && strlen(abort_message) > 0) {
        message += ": ";
        message += abort_message;
    }
    message += "\nNative backtrace:\n";
    message += getNativeBacktrace();

    if (env != nullptr) {
        jclass exClass = nativeFrameworkException;
        if (exClass == nullptr) {
            exClass = env->FindClass("com/android/layoutlib/bridge/NativeFrameworkException");
        }
        if (exClass != nullptr) {
            env->ThrowNew(exClass, message.c_str());
        } else {
            if (env->ExceptionCheck()) {
                env->ExceptionClear();
            }
            jniThrowRuntimeException(env, message.c_str());
        }
    } else {
        fprintf(stderr, "%s\n", message.c_str());
    }
}

class LayoutlibRuntime : public AndroidRuntime {
public:
    LayoutlibRuntime() : AndroidRuntime(nullptr, 0) {}

    void onVmCreated(JNIEnv* env) override {
        AndroidRuntime::onVmCreated(env);
        android::base::SetLogger(LayoutlibLogger);
        android::base::SetAborter(LayoutlibAborter);
    }

    void onStarted() override {
        JNIEnv* env = AndroidRuntime::getJNIEnv();

        jmethodID setSystemPropertiesMethod =
                GetStaticMethodIDOrDie(env, bridge, "setSystemProperties", "()V");
        env->CallStaticVoidMethod(bridge, setSystemPropertiesMethod);

        string keyboard_paths = base::GetProperty("ro.keyboard.paths", "");
        vector<string> keyboardPaths = parseCsv(keyboard_paths);
        init_keyboard(keyboardPaths);

        AndroidRuntime::onStarted();
    }
};

} // namespace android

using namespace android;

JNIEXPORT jint JNI_OnLoad(JavaVM* vm, void*) {
    JNIEnv* env = nullptr;
    if (vm->GetEnv(reinterpret_cast<void**>(&env), JNI_VERSION_1_6) != JNI_OK) {
        return JNI_ERR;
    }

    layoutLog = FindClassOrDie(env, "com/android/ide/common/rendering/api/ILayoutLog");
    layoutLog = MakeGlobalRefOrDie(env, layoutLog);
    logMethodId = GetMethodIDOrDie(env, layoutLog, "logAndroidFramework",
                                   "(ILjava/lang/String;Ljava/lang/String;)V");
    bridge = FindClassOrDie(env, "com/android/layoutlib/bridge/Bridge");
    bridge = MakeGlobalRefOrDie(env, bridge);
    getLogId = GetStaticMethodIDOrDie(env, bridge, "getLog",
                                      "()Lcom/android/ide/common/rendering/api/ILayoutLog;");

    nativeFrameworkException =
            FindClassOrDie(env, "com/android/layoutlib/bridge/NativeFrameworkException");
    nativeFrameworkException = MakeGlobalRefOrDie(env, nativeFrameworkException);

    Vector<String8> args;
    LayoutlibRuntime runtime;

    runtime.onVmCreated(env);
    runtime.start("LayoutlibRuntime", args, false);

    return JNI_VERSION_1_6;
}

JNIEXPORT void JNI_OnUnload(JavaVM* vm, void*) {
    JNIEnv* env = nullptr;
    vm->GetEnv(reinterpret_cast<void**>(&env), JNI_VERSION_1_6);
    env->DeleteGlobalRef(bridge);
    env->DeleteGlobalRef(layoutLog);
    env->DeleteGlobalRef(nativeFrameworkException);
}
