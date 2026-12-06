package com.induztek.identity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.server.ResponseStatusException;

/** Descarga de fotos de perfil y formatos de imagen no permitidos. */
class ImageDownloadTest {
    @TempDir
    Path uploads;

    private ImageController controller() {
        return new ImageController(uploads.toString(), "http://localhost:8080/");
    }

    private static int statusOf(org.junit.jupiter.api.function.Executable action) {
        return assertThrows(ResponseStatusException.class, action).getStatusCode().value();
    }

    @Test
    void uploadedPngCanBeDownloadedWithCacheHeaders() throws IOException {
        ByteArrayOutputStream png = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(2, 2, BufferedImage.TYPE_INT_RGB), "png", png);
        ImageController.ImageResponse subida = controller().upload(
                new MockMultipartFile("file", "perfil.png", "image/png", png.toByteArray()));

        var respuesta = controller().get(subida.filename());

        assertEquals("http://localhost:8080/api/imagenes/" + subida.filename(), subida.url());
        assertEquals(MediaType.IMAGE_PNG, respuesta.getHeaders().getContentType());
        assertEquals("public, max-age=86400", respuesta.getHeaders().getFirst(HttpHeaders.CACHE_CONTROL));
    }

    @Test
    void jpgFilesAreServedAsJpeg() throws IOException {
        String nombre = "0f06ef70-4cef-43fe-a124-b10cdd70c250.jpg";
        Files.write(uploads.resolve(nombre), new byte[] {1, 2, 3});

        assertEquals(MediaType.IMAGE_JPEG, controller().get(nombre).getHeaders().getContentType());
    }

    @Test
    void invalidOrMissingNamesAreRejected() {
        assertEquals(400, statusOf(() -> controller().get("../secreto.jpg")));
        assertEquals(400, statusOf(() -> controller().get("perfil.gif")));
        assertEquals(404, statusOf(() -> controller().get("0f06ef70-4cef-43fe-a124-b10cdd70c250.png")));
    }

    @Test
    void gifImagesAreRejectedWith415() throws IOException {
        ByteArrayOutputStream gif = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(2, 2, BufferedImage.TYPE_INT_RGB), "gif", gif);

        assertEquals(415, statusOf(() -> controller().upload(
                new MockMultipartFile("file", "perfil.gif", "image/gif", gif.toByteArray()))));
    }
}
