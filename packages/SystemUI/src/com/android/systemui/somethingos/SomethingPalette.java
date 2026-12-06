/*
 * SPDX-FileCopyrightText: 2026 The SomethingOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.somethingos;

import static android.util.TypedValue.TYPE_INT_COLOR_ARGB8;

import android.content.ContentResolver;
import android.content.om.FabricatedOverlay;
import android.provider.Settings;
import android.util.ArrayMap;
import android.util.Pair;

import com.android.systemui.monet.DynamicColors;

import com.google.ux.material.libmonet.dynamiccolor.DynamicColor;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * NothingOS's monochrome system palette.
 *
 * <p>NothingOS has three styles: Classic and Translucent keep the system in fixed greys (black
 * pages, grey cards, white accents in dark mode), and only Dynamic uses Android's wallpaper
 * colours (Material You). The style is the secure setting {@link #STYLE_SETTING}: "classic"
 * (default), "translucent" or "dynamic". Translucent differs from Classic only in the launcher
 * and widgets, so both get this palette.
 *
 * <p>ThemeOverlayController builds its colour overlays as usual, with the monochrome style so
 * the tonal palettes (system_accent1_*, system_neutral1_*...) are grey, then {@link #apply}
 * replaces the Material colour roles (system_surface_dark, system_primary_light...) with the
 * values below. They match those measured from NothingOS for the Settings restyle.
 */
public final class SomethingPalette {

    /** Secure setting with the style: "classic", "translucent" or "dynamic". */
    public static final String STYLE_SETTING = "somethingos_theme_style";
    public static final String STYLE_DYNAMIC = "dynamic";

    /** Colour roles, as named by DynamicColors: {light, dark}. */
    private static final Map<String, int[]> ROLES = new ArrayMap<>();

    static {
        // Pages and surfaces
        role("background", 0xFFF1F1F1, 0xFF000000);
        role("surface", 0xFFF1F1F1, 0xFF000000);
        role("surface_dim", 0xFFE6E6E6, 0xFF000000);
        role("surface_container_lowest", 0xFFFFFFFF, 0xFF000000);
        role("surface_container_low", 0xFFF6F6F6, 0xFF0D0D0D);
        role("surface_container", 0xFFF1F1F1, 0xFF000000);
        role("surface_container_high", 0xFFFFFFFF, 0xFF222222);
        role("surface_container_highest", 0xFFE4E4E4, 0xFF2E2E2E);
        // Cards
        role("surface_bright", 0xFFFBFBFB, 0xFF191919);
        role("surface_variant", 0xFFFBFBFB, 0xFF191919);
        // Text and icons
        role("on_background", 0xFF0E0E0E, 0xFFFBFBFB);
        role("on_surface", 0xFF0E0E0E, 0xFFFBFBFB);
        role("on_surface_variant", 0xFF6F6F6F, 0xFF999999);
        role("outline", 0xFFC6C6C6, 0xFF454545);
        role("outline_variant", 0xFFE0E0E0, 0xFF2A2A2A);
        role("inverse_surface", 0xFF1B1B1B, 0xFFE0E0E0);
        role("inverse_on_surface", 0xFFF1F1F1, 0xFF191919);
        role("inverse_primary", 0xFFE0E0E0, 0xFF191919);
        // Accents: near-black in light mode, near-white in dark, where Material You uses
        // the wallpaper colour (switches, sliders, buttons, selection).
        role("primary", 0xFF1B1B1B, 0xFFE0E0E0);
        role("on_primary", 0xFFFFFFFF, 0xFF191919);
        role("primary_container", 0xFFE4E4E4, 0xFF2E2E2E);
        role("on_primary_container", 0xFF0E0E0E, 0xFFFBFBFB);
        role("secondary", 0xFF3A3A3A, 0xFFC8C8C8);
        role("on_secondary", 0xFFFFFFFF, 0xFF191919);
        role("secondary_container", 0xFFE4E4E4, 0xFF2E2E2E);
        role("on_secondary_container", 0xFF0E0E0E, 0xFFFBFBFB);
        role("tertiary", 0xFF3A3A3A, 0xFFC8C8C8);
        role("on_tertiary", 0xFFFFFFFF, 0xFF191919);
        role("tertiary_container", 0xFFE4E4E4, 0xFF2E2E2E);
        role("on_tertiary_container", 0xFF0E0E0E, 0xFFFBFBFB);
    }

    private static void role(String name, int light, int dark) {
        ROLES.put(name, new int[] {light, dark});
    }

    private SomethingPalette() {}

    /** True unless the user picked the Dynamic (Material You) style. */
    public static boolean isActive(ContentResolver resolver, int userId) {
        return !STYLE_DYNAMIC.equals(
                Settings.Secure.getStringForUser(resolver, STYLE_SETTING, userId));
    }

    /**
     * Replaces the Material colour roles in Android's dynamic colour overlay with ours. Only
     * roles that overlay defines are touched, so a renamed role is skipped rather than breaking
     * the overlay.
     */
    public static void apply(FabricatedOverlay overlay) {
        Set<String> known = new HashSet<>();
        for (Pair<String, DynamicColor> color : DynamicColors.getAllDynamicColorsMapped()) {
            known.add(color.first);
        }
        for (Map.Entry<String, int[]> role : ROLES.entrySet()) {
            if (!known.contains(role.getKey())) continue;
            String prefix = "android:color/system_" + role.getKey();
            overlay.setResourceValue(prefix + "_light", TYPE_INT_COLOR_ARGB8,
                    role.getValue()[0], null);
            overlay.setResourceValue(prefix + "_dark", TYPE_INT_COLOR_ARGB8,
                    role.getValue()[1], null);
        }
    }
}
