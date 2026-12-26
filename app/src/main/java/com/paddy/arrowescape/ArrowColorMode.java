package com.paddy.arrowescape;

enum ArrowColorMode {
    THEME("Theme Default"), MONOCHROME("Classic Monochrome"), COLORFUL("Colorful"),
    SINGLE("Single Color"), NEON("Neon Glow"), PASTEL("Pastel Colors"), GRADIENT("Gradient"),
    GLOSSY_NEON("Glossy Neon");

    final String label;

    ArrowColorMode(String label) { this.label = label; }
}
