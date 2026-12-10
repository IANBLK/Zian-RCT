package com.ianblk.zianrct.client;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class NpcEditorLayoutTest {
    /** El gestor de NPC (incluida la Liga) pide un lienzo de 600x360; con escala GUI 2, 3 y 4 en 1920x1080 debe caber entero. */
    @Test void editorCanvasFitsGuiScales2To4() {
        for (int scale = 2; scale <= 4; scale++) {
            int width = 1920 / scale, height = 1080 / scale;
            var layout = ResponsiveLayout.fit(width, height, 600, 360);
            assertTrue(layout.width() >= 600 && layout.height() >= 360, "escala " + scale);
            assertTrue(layout.width() * layout.scale() <= width + 1 && layout.height() * layout.scale() <= height + 1, "escala " + scale);
        }
    }
}
