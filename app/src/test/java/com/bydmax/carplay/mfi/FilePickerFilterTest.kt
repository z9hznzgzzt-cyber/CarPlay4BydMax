package com.bydmax.carplay.mfi

import com.bydmax.carplay.ui.FilePickerHelper
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FilePickerFilterTest {
    @Test
    fun rejectsBydGalleryAndContactsAsDocumentPickers() {
        assertFalse(FilePickerHelper.isRealDocumentPickerPackage("com.byd.auto_photo"))
        assertFalse(FilePickerHelper.isRealDocumentPickerPackage("com.byd.bluetoothcall"))
        assertFalse(FilePickerHelper.isRealDocumentPickerPackage("com.vendor.gallery"))
        assertFalse(FilePickerHelper.isRealDocumentPickerPackage(""))

        assertTrue(FilePickerHelper.isRealDocumentPickerPackage("com.android.documentsui"))
        assertTrue(FilePickerHelper.isRealDocumentPickerPackage("com.google.android.documentsui"))
    }

    @Test
    fun hidesMacOsJunkAndFiltersByExtension() {
        assertFalse(FilePickerHelper.isVisibleEntryName("._certificate.p7b", isDirectory = false, requiredExtension = "p7b"))
        assertFalse(FilePickerHelper.isVisibleEntryName("._identity.pk8", isDirectory = false, requiredExtension = "pk8"))
        assertFalse(FilePickerHelper.isVisibleEntryName("__MACOSX", isDirectory = true, requiredExtension = "p7b"))
        assertFalse(FilePickerHelper.isVisibleEntryName(".DS_Store", isDirectory = false, requiredExtension = ""))

        assertTrue(FilePickerHelper.isVisibleEntryName("MFI", isDirectory = true, requiredExtension = "p7b"))
        assertTrue(FilePickerHelper.isVisibleEntryName("certificate.p7b", isDirectory = false, requiredExtension = "p7b"))
        assertFalse(FilePickerHelper.isVisibleEntryName("identity.pk8", isDirectory = false, requiredExtension = "p7b"))
        assertTrue(FilePickerHelper.isVisibleEntryName("identity.pk8", isDirectory = false, requiredExtension = "pk8"))
    }
}
