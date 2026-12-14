package com.terraformersmc.modmenu.api;

/**
 * Compile-time stand-in for Mod Menu's API, matching its signature. It is left out of the jar
 * (see build.gradle), so at run time the real Mod Menu class is used, and without Mod Menu
 * nothing loads it.
 */
public interface ModMenuApi {
    default ConfigScreenFactory<?> getModConfigScreenFactory() { return parent -> null; }
}
