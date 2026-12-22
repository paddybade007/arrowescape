package com.paddy.ropeescape.game;

import com.paddy.ropeescape.R;

public enum BoardTheme {
    SKY_BLUE("Sky Blue", R.drawable.theme_sky_blue, 0xFF284A80),
    NATURAL_WHITE("Natural White", R.drawable.theme_natural_white, 0xFF33494A),
    MINT_GREEN("Mint Green", R.drawable.theme_mint_green, 0xFF165445),
    SOFT_LAVENDER("Soft Lavender", R.drawable.theme_soft_lavender, 0xFF513673),
    WARM_CREAM("Warm Cream", R.drawable.theme_warm_cream, 0xFF704719);

    public final String label;
    public final int artwork;
    public final int hudInk;

    BoardTheme(String label, int artwork, int hudInk) {
        this.label = label;
        this.artwork = artwork;
        this.hudInk = hudInk;
    }

    private static final BoardTheme[] CYCLE = {
            NATURAL_WHITE, SKY_BLUE, MINT_GREEN, SOFT_LAVENDER, WARM_CREAM
    };

    public static BoardTheme forLevel(int levelNumber) {
        return CYCLE[(Math.max(1, levelNumber) - 1) % CYCLE.length];
    }

    public static BoardTheme fromSavedName(String saved) {
        if ("SAGE_LEAVES".equals(saved)) return MINT_GREEN;
        if ("LILAC_LEAVES".equals(saved)) return SOFT_LAVENDER;
        for (BoardTheme theme : values()) {
            if (theme.name().equals(saved)) return theme;
        }
        return NATURAL_WHITE;
    }
}
