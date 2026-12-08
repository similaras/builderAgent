package com.rootdock.agent.version;

import com.rootdock.agent.common.exceptions.ValidationException;
import com.rootdock.agent.project.ProjectSlug;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.PosixFilePermissions;
import java.time.Duration;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Service
public class VersionScreenshotService {
    private static final Logger log = LoggerFactory.getLogger(VersionScreenshotService.class);
    private static final int MAX_IMAGE_BYTES = 20 * 1024 * 1024;
    private static final byte[] PNG_HEADER = {(byte) 0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a};
    private final RunnerProperties properties;
    private final URI endpoint;
    private final String previewUrlTemplate;
    private final HttpClient client;

    @Autowired
    public VersionScreenshotService(RunnerProperties properties,
            @Value("${screenshot.gotenberg-url:http://127.0.0.1:3005}") String gotenbergUrl,
            @Value("${screenshot.preview-url-template:http://%s.preview.localhost:9090}") String previewUrlTemplate) {
        this(properties, gotenbergUrl, previewUrlTemplate, HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build());
    }

    VersionScreenshotService(RunnerProperties properties, String gotenbergUrl, String previewUrlTemplate, HttpClient client) {
        this.properties = properties;
        this.endpoint = URI.create(gotenbergUrl.replaceAll("/+$", "") + "/forms/chromium/screenshot/url");
        this.previewUrlTemplate = previewUrlTemplate;
        this.client = client;
    }

    public void capture(String projectSlug, String version) {
        if (!ProjectSlug.isValid(projectSlug) || version == null || !version.matches("v[0-9]+")) {
            throw new ValidationException(HttpStatus.BAD_REQUEST, "Invalid screenshot project or version", version, null);
        }
        Path project = properties.workspacePath().resolve(projectSlug);
        Path versionDir = project.resolve(version);
        Path screenshotDir = versionDir.resolve("screenshot");
        Path temporary = null;
        try {
            if (!Files.isDirectory(project, LinkOption.NOFOLLOW_LINKS) || !Files.isDirectory(versionDir, LinkOption.NOFOLLOW_LINKS)) {
                throw new IOException("Version directory is missing or symbolic link");
            }
            String boundary = "----builder-" + UUID.randomUUID();
            String previewUrl = previewUrlTemplate.replace("%s", projectSlug).replace("{projectSlug}", projectSlug).replace("{version}", version);
            String body = field(boundary, "url", previewUrl) + field(boundary, "width", "1440")
                    + field(boundary, "height", "900") + field(boundary, "format", "png")
                    + field(boundary, "clip", "true") + "--" + boundary + "--\r\n";
            var request = HttpRequest.newBuilder(endpoint).timeout(Duration.ofSeconds(120))
                    .header("Content-Type", "multipart/form-data; boundary=" + boundary)
                    .header("Accept", "image/png").POST(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8)).build();
            var response = client.send(request, HttpResponse.BodyHandlers.ofInputStream());
            byte[] image;
            try (var stream = response.body()) {
                if (response.statusCode() < 200 || response.statusCode() >= 300) throw new IOException("Gotenberg HTTP " + response.statusCode());
                if (!response.headers().firstValue("Content-Type").orElse("").toLowerCase(java.util.Locale.ROOT).startsWith("image/png"))
                    throw new IOException("Gotenberg returned a non-PNG response");
                image = stream.readNBytes(MAX_IMAGE_BYTES + 1);
            }
            if (image.length > MAX_IMAGE_BYTES || image.length < PNG_HEADER.length || !java.util.Arrays.equals(PNG_HEADER, java.util.Arrays.copyOf(image, PNG_HEADER.length)))
                throw new IOException("Gotenberg returned an invalid or oversized PNG");
            Files.createDirectories(screenshotDir);
            if (!Files.isDirectory(screenshotDir, LinkOption.NOFOLLOW_LINKS)) throw new IOException("Invalid screenshot directory");
            boolean posix = screenshotDir.getFileSystem().supportedFileAttributeViews().contains("posix");
            if (posix) Files.setPosixFilePermissions(screenshotDir, PosixFilePermissions.fromString("rwxr-xr-x"));
            temporary = Files.createTempFile(screenshotDir, ".preview-", ".tmp");
            Files.write(temporary, image);
            if (posix) Files.setPosixFilePermissions(temporary, PosixFilePermissions.fromString("rw-r--r--"));
            Files.move(temporary, screenshotDir.resolve("preview.png"), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException | InterruptedException ex) {
            if (ex instanceof InterruptedException) Thread.currentThread().interrupt();
            log.warn("Could not generate preview screenshot for project {} version {}", projectSlug, version, ex);
            throw new ValidationException(HttpStatus.BAD_GATEWAY, "Could not generate preview screenshot", version, versionDir.toString());
        } finally {
            if (temporary != null) try { Files.deleteIfExists(temporary); } catch (IOException ignored) { }
        }
    }

    private static String field(String boundary, String name, String value) {
        return "--" + boundary + "\r\nContent-Disposition: form-data; name=\"" + name + "\"\r\n\r\n" + value + "\r\n";
    }
}
