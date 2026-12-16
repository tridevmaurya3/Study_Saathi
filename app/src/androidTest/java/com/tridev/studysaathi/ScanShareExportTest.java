package com.tridev.studysaathi;

import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.pdf.PdfRenderer;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import androidx.core.content.FileProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import com.tridev.studysaathi.data.content.storage.ScanShareFiles;
import com.tridev.studysaathi.ui.ScanShareUi;
import org.junit.Test;
import org.junit.runner.RunWith;
import java.io.File;
import java.io.FileOutputStream;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class ScanShareExportTest {
    @Test public void twentyScansRetainOrderBytesAndReadOnlySharing() throws Exception {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        File folder = ScanShareFiles.newFolder(context);
        try {
            List<Uri> scans = new ArrayList<>();
            for (int i = 0; i < 20; i++) {
                File source = new File(folder, "source-" + i + ".jpg");
                Bitmap bitmap = Bitmap.createBitmap(80, 100, Bitmap.Config.ARGB_8888);
                bitmap.eraseColor(Color.rgb(i * 10, 100, 200));
                try (FileOutputStream out = new FileOutputStream(source)) {
                    assertTrue(bitmap.compress(Bitmap.CompressFormat.JPEG, 90, out));
                } finally { bitmap.recycle(); }
                scans.add(Uri.fromFile(source));
            }
            List<File> images = ScanShareFiles.images(context, folder, scans);
            assertEquals(20, images.size());
            ArrayList<Uri> attachments = new ArrayList<>();
            for (int i = 0; i < scans.size(); i++) {
                assertArrayEquals(Files.readAllBytes(new File(scans.get(i).getPath()).toPath()),
                        Files.readAllBytes(images.get(i).toPath()));
                attachments.add(FileProvider.getUriForFile(context, context.getPackageName() + ".fileprovider", images.get(i)));
            }
            Intent multi = ScanShareUi.createSendIntent(context, attachments, "image/*");
            assertEquals(Intent.ACTION_SEND_MULTIPLE, multi.getAction());
            assertEquals(20, multi.getClipData().getItemCount());
            assertTrue((multi.getFlags() & Intent.FLAG_GRANT_READ_URI_PERMISSION) != 0);
            assertEquals(0, multi.getFlags() & Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
            File pdf = ScanShareFiles.scanPdf(context, folder, scans);
            try (PdfRenderer renderer = new PdfRenderer(ParcelFileDescriptor.open(pdf, ParcelFileDescriptor.MODE_READ_ONLY))) {
                assertEquals(20, renderer.getPageCount());
            }
            Uri pdfUri = FileProvider.getUriForFile(context, context.getPackageName() + ".fileprovider", pdf);
            Intent single = ScanShareUi.createSendIntent(context, new ArrayList<>(Collections.singletonList(pdfUri)), "application/pdf");
            assertEquals(Intent.ACTION_SEND, single.getAction());
            assertEquals("application/pdf", single.getType());
            assertEquals(pdfUri, single.getClipData().getItemAt(0).getUri());
        } finally { ScanShareFiles.remove(folder); }
    }

    @Test public void digitalPdfPaginatesHindiAndRejectsMissingScan() throws Exception {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        File folder = ScanShareFiles.newFolder(context);
        try {
            StringBuilder content = new StringBuilder();
            for (int i = 0; i < 200; i++) content.append("संस्कृत पाठ — हिन्दी व्याख्या ").append(i).append("\n");
            File pdf = ScanShareFiles.digitalPdf(context, folder, Collections.singletonList(
                    new ScanShareFiles.DigitalSection(content.toString(), null)));
            try (PdfRenderer renderer = new PdfRenderer(ParcelFileDescriptor.open(pdf, ParcelFileDescriptor.MODE_READ_ONLY))) {
                assertTrue(renderer.getPageCount() > 1);
            }
            try {
                ScanShareFiles.images(context, folder, Collections.singletonList(Uri.fromFile(new File(folder, "missing.jpg"))));
                fail("Missing scan must not silently produce a partial export");
            } catch (java.io.IOException expected) { /* expected */ }
        } finally { ScanShareFiles.remove(folder); }
    }
}
