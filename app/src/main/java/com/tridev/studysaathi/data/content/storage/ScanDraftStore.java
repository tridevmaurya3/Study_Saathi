package com.tridev.studysaathi.data.content.storage;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/** Keeps completed scanner batches in order across activity and process restarts. */
public final class ScanDraftStore {
    public static final int BATCH_SIZE = 10;
    public static final int MAX_PAGES = 600;
    private final File directory;

    public ScanDraftStore(File storage, long bookId, long chapterId) {
        if (bookId <= 0 || chapterId < 0) throw new IllegalArgumentException("Invalid scan target");
        directory = new File(new File(storage, "scan_drafts"), bookId + "_" + chapterId);
    }

    public List<File> pages() {
        List<File> result = new ArrayList<>();
        File[] batches = directory.listFiles(file -> file.isDirectory() && file.getName().startsWith("batch-"));
        if (batches == null) return result;
        Arrays.sort(batches, Comparator.comparing(File::getName));
        for (File batch : batches) {
            File[] pages = batch.listFiles(file -> file.isFile() && file.getName().endsWith(".jpg"));
            if (pages == null) continue;
            Arrays.sort(pages, Comparator.comparing(File::getName));
            result.addAll(Arrays.asList(pages));
        }
        return result;
    }

    public List<File> append(List<PageSource> sources) throws IOException {
        List<File> existing = pages();
        if (sources.isEmpty()) return existing;
        if (existing.size() + sources.size() > MAX_PAGES) throw new IOException("Scan exceeds 600 pages.");
        if (!directory.isDirectory() && !directory.mkdirs()) {
            throw new IOException("Could not create scan draft.");
        }
        cleanStagingFolders();
        File staging = new File(directory, ".incoming-" + UUID.randomUUID());
        if (!staging.mkdir()) throw new IOException("Could not prepare scan batch.");
        try {
            for (int i = 0; i < sources.size(); i++) {
                File page = new File(staging, padded(i + 1) + ".jpg");
                try (InputStream source = sources.get(i).open();
                     FileOutputStream output = new FileOutputStream(page)) {
                    if (source == null) throw new IOException("A scanned page could not be opened.");
                    byte[] buffer = new byte[32 * 1024];
                    int count;
                    while ((count = source.read(buffer)) != -1) output.write(buffer, 0, count);
                    if (output.getChannel().position() == 0) throw new IOException("A scanned page was empty.");
                    output.getFD().sync();
                }
            }
            int nextBatch = existing.isEmpty() ? 1 : Integer.parseInt(
                    existing.get(existing.size() - 1).getParentFile().getName().substring(6, 12)) + 1;
            File batch = new File(directory, "batch-" + padded(nextBatch) + "-" + UUID.randomUUID());
            Files.move(staging.toPath(), batch.toPath(), StandardCopyOption.ATOMIC_MOVE);
        } finally {
            deleteTree(staging);
        }
        return pages();
    }

    public List<File> removePage(File page) throws IOException {
        List<File> current = pages();
        if (!current.contains(page)) return current;
        Files.deleteIfExists(page.toPath());
        return pages();
    }

    public List<File> clearIfUnchanged(List<File> snapshot) throws IOException {
        List<File> current = pages();
        if (current.isEmpty() || !current.equals(snapshot)) return current;
        File discarded = new File(directory.getParentFile(), ".discarded-" + UUID.randomUUID());
        Files.move(directory.toPath(), discarded.toPath(), StandardCopyOption.ATOMIC_MOVE);
        deleteTree(discarded);
        return pages();
    }

    private void cleanStagingFolders() {
        File[] abandoned = directory.listFiles(file -> file.getName().startsWith(".incoming-"));
        if (abandoned != null) for (File staging : abandoned) deleteTree(staging);
    }

    private static String padded(int number) {
        return String.format(java.util.Locale.ROOT, "%06d", number);
    }

    private static void deleteTree(File target) {
        File[] children = target.listFiles();
        if (children != null) for (File child : children) deleteTree(child);
        target.delete();
    }

    public interface PageSource {
        InputStream open() throws IOException;
    }
}
