package com.carterminal.common;

/** Proportional sizing for fit (letterbox) and fill (center-crop) display modes. */
public final class VideoLayout {
    private VideoLayout() {}

    public static Size compute(int sourceWidth, int sourceHeight, int targetWidth, int targetHeight, boolean crop) {
        if (sourceWidth <= 0 || sourceHeight <= 0 || targetWidth <= 0 || targetHeight <= 0) {
            throw new IllegalArgumentException("Display dimensions must be positive");
        }
        float sx = (float) targetWidth / sourceWidth;
        float sy = (float) targetHeight / sourceHeight;
        float scale = crop ? Math.max(sx, sy) : Math.min(sx, sy);
        return new Size(Math.max(1, Math.round(sourceWidth * scale)),
                Math.max(1, Math.round(sourceHeight * scale)));
    }

    public static final class Size {
        public final int width;
        public final int height;

        private Size(int width, int height) {
            this.width = width;
            this.height = height;
        }
    }
}
