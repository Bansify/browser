package com.bansify.browser.updater;

import android.os.ParcelFileDescriptor;

interface IShizukuApkInstaller {
    /**
     * Streams a verified APK from [pfd] into `pm install -r -S <sizeBytes>` inside the
     * Shizuku-privileged UserService process. Returns 0 on success or a non-zero exit code.
     */
    int installApk(in ParcelFileDescriptor pfd, long sizeBytes, String installerPackage) = 1;

    /** Returns the captured stdout/stderr summary from the most recent [installApk] call. */
    String getLastError() = 2;

    /** Standard Shizuku UserService teardown transaction code. */
    void destroy() = 16777114;
}
