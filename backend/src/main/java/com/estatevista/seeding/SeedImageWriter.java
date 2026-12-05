package com.estatevista.seeding;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;

import com.estatevista.property.image.ImageStorage;
import com.estatevista.property.image.PropertyImageProcessor;
import com.estatevista.property.image.SanitizedImage;
import com.estatevista.property.image.StoredImage;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Writes 3-5 operator-supplied licensed images per published property.
 *
 * <p>Images are read only from {@code SEED_IMAGE_DIR/<subtype>} or
 * {@code SEED_IMAGE_DIR/<category>/<subtype>}. They pass through the existing
 * sanitizer and the existing {@link ImageStorage} boundary. Existing image rows
 * for a property are never uploaded again, so reruns do not duplicate
 * Cloudinary assets. If any step fails, the caller deletes every asset uploaded
 * during that attempt.</p>
 */
@Component
public class SeedImageWriter {

    private static final Logger log = LoggerFactory.getLogger(SeedImageWriter.class);
    private static final Set<String> EXTENSIONS = Set.of("jpg", "jpeg", "png", "webp");
    static final int MIN_IMAGES_PER_PROPERTY = 3;
    static final int MAX_IMAGES_PER_PROPERTY = 5;

    private final ObjectProvider<ImageStorage> storageProvider;
    private final PropertyImageProcessor processor;
    private final NamedParameterJdbcTemplate jdbc;

    public SeedImageWriter(
            ObjectProvider<ImageStorage> storageProvider,
            PropertyImageProcessor processor,
            NamedParameterJdbcTemplate jdbc) {
        this.storageProvider = storageProvider;
        this.processor = processor;
        this.jdbc = jdbc;
    }

    public boolean storageAvailable() {
        return storageProvider.getIfAvailable() != null;
    }

    public boolean hasImages(Path root, String category, String subtype) {
        return filesFor(root, category, subtype).size() >= MIN_IMAGES_PER_PROPERTY;
    }

    public int write(
            UUID propertyId,
            String propertyTitle,
            int index,
            String category,
            String subtype,
            Path root,
            List<StoredImage> uploaded) {
        ImageStorage storage = storageProvider.getIfAvailable();
        if (storage == null) {
            throw new IllegalStateException(
                    "Image seeding was requested but no ImageStorage adapter is configured. "
                            + "Enable Cloudinary or rerun without --images.");
        }
        List<Path> files = filesFor(root, category, subtype);
        if (files.size() < MIN_IMAGES_PER_PROPERTY) {
            throw new IllegalStateException(
                    "At least " + MIN_IMAGES_PER_PROPERTY
                            + " licensed seed images are required for subtype '" + subtype
                            + "' under " + root + "; found " + files.size() + ". Expected "
                            + root.resolve(subtype) + " or "
                            + root.resolve(category).resolve(subtype) + ".");
        }

        int requested = MIN_IMAGES_PER_PROPERTY
                + (index % (MAX_IMAGES_PER_PROPERTY - MIN_IMAGES_PER_PROPERTY + 1));
        int count = Math.min(requested, files.size());
        Instant now = Instant.now();
        for (int imageIndex = 0; imageIndex < count; imageIndex++) {
            Path file = files.get((index + imageIndex) % files.size());
            SanitizedImage sanitized;
            try {
                sanitized = processor.sanitize(new SeedMultipartFile(file));
            } catch (IOException exception) {
                throw new IllegalStateException(
                        "Could not read seed image " + file.getFileName(), exception);
            }
            UUID publicId = SeedIds.propertyImage(propertyId, imageIndex);
            StoredImage stored = storage.upload(propertyId, publicId.toString(), sanitized);
            uploaded.add(stored);

            MapSqlParameterSource parameters = new MapSqlParameterSource()
                    .addValue("id", SeedIds.propertyImageRow(propertyId, imageIndex))
                    .addValue("propertyId", propertyId)
                    .addValue("storageProvider", stored.storageProvider())
                    .addValue("storagePublicId", stored.storagePublicId())
                    .addValue("imageUrl", stored.imageUrl())
                    .addValue("altText", altText(propertyTitle, imageIndex))
                    .addValue("sortOrder", imageIndex)
                    .addValue("isPrimary", imageIndex == 0)
                    .addValue("now", Timestamp.from(now));
            jdbc.update("""
                    insert into property_images
                        (id, property_id, storage_provider, storage_public_id,
                         image_url, alt_text, sort_order, is_primary, created_at)
                    values
                        (:id, :propertyId, :storageProvider, :storagePublicId,
                         :imageUrl, :altText, :sortOrder, :isPrimary, :now)
                    on conflict (id) do nothing
                    """, parameters);
        }
        return count;
    }

    static String altText(String title, int index) {
        return title + " image " + (index + 1);
    }

    public void cleanup(List<StoredImage> uploaded) {
        if (uploaded.isEmpty()) {
            return;
        }
        ImageStorage storage = storageProvider.getIfAvailable();
        if (storage == null) {
            return;
        }
        for (StoredImage image : uploaded) {
            try {
                storage.delete(image.storageProvider(), image.storagePublicId());
            } catch (RuntimeException exception) {
                log.warn("Seed image cleanup failed publicId={} error={}",
                        image.storagePublicId(), exception.getClass().getSimpleName());
            }
        }
    }

    List<Path> filesFor(Path root, String category, String subtype) {
        if (root == null) {
            return List.of();
        }
        Path directory = findChild(root, subtype);
        if (directory == null) {
            Path categoryDirectory = findChild(root, category);
            if (categoryDirectory != null) {
                directory = findChild(categoryDirectory, subtype);
            }
        }
        if (directory == null) {
            return List.of();
        }
        try (Stream<Path> entries = Files.list(directory)) {
            List<Path> files = new ArrayList<>(entries
                    .filter(Files::isRegularFile)
                    .filter(SeedImageWriter::isImage)
                    .sorted(Comparator.comparing(path -> path.getFileName().toString()))
                    .toList());
            return List.copyOf(files);
        } catch (IOException exception) {
            throw new IllegalStateException(
                    "Could not list seed image directory " + directory, exception);
        }
    }

    private static Path findChild(Path parent, String name) {
        if (parent == null || !Files.isDirectory(parent)) {
            return null;
        }
        try (Stream<Path> entries = Files.list(parent)) {
            return entries
                    .filter(Files::isDirectory)
                    .filter(path -> path.getFileName().toString()
                            .equalsIgnoreCase(name))
                    .sorted()
                    .findFirst()
                    .orElse(null);
        } catch (IOException exception) {
            return null;
        }
    }

    private static boolean isImage(Path path) {
        String name = path.getFileName().toString().toLowerCase(Locale.ROOT);
        int dot = name.lastIndexOf('.');
        return dot >= 0 && EXTENSIONS.contains(name.substring(dot + 1));
    }
}
