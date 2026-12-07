package com.arca.expressive;

import android.os.ParcelFileDescriptor;

interface IShizukuFileService {
    void destroy();
    String listDirectoryJson(String path);
    String statJson(String path);
    ParcelFileDescriptor openFile(String path, String mode);
    boolean mkdirs(String path);
    boolean deleteRecursive(String path);
    boolean rename(String fromPath, String toPath);
    boolean copyFile(String fromPath, String toPath);
    boolean exists(String path);
    int runShellCommand(String command);
}
