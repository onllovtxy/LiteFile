package com.dualpanefm.app.shizuku;

import android.os.Bundle;
import android.os.ParcelFileDescriptor;

interface IShizukuFileService {
    void destroy() = 16777114;
    int getUid() = 1;
    boolean isDirectory(String path) = 2;
    Bundle listDirectory(String dirPath, boolean showHidden, String filterQuery) = 3;
    Bundle getProperties(in String[] paths) = 4;
    Bundle getFileInfo(String path) = 5;
    ParcelFileDescriptor openReadOnly(String path) = 6;
}
