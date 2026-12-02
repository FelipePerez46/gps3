package com.countryross.gps.waypoint;

/** Cores disponiveis para os marcadores (0xRRGGBB). */
public final class WaypointColors {
    public static final int[] RGB = {
            0xE63232, // vermelho
            0xF0902A, // laranja
            0xF2E04A, // amarelo
            0x58E04F, // verde
            0x3FC9D6, // ciano
            0x4F7BE8, // azul
            0xB05CE0, // roxo
            0xE8E8E8  // branco
    };
    public static final int DEFAULT = 4;

    private WaypointColors() {}

    public static int clamp(int i) {
        return Math.max(0, Math.min(RGB.length - 1, i));
    }

    public static int rgb(int i) {
        return RGB[clamp(i)];
    }
}
