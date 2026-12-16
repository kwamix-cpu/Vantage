package vantage.compat;

import com.mojang.blaze3d.platform.InputConstants;

/**
 * Minecraft 26.3 reads the keyboard through SDL, so key codes are SDL scancodes and mouse buttons count from 1.
 * Vantage's shared code uses GLFW key codes and mouse buttons from 0, as on 26.2 and 1.21.11; this translates.
 */
public final class Keys {
    private Keys() {}

    private static final int[][] PAIRS = {
        {32, InputConstants.KEY_SPACE},
        {39, InputConstants.KEY_APOSTROPHE},
        {44, InputConstants.KEY_COMMA},
        {45, InputConstants.KEY_MINUS},
        {46, InputConstants.KEY_PERIOD},
        {47, InputConstants.KEY_SLASH},
        {48, InputConstants.KEY_0},
        {49, InputConstants.KEY_1},
        {50, InputConstants.KEY_2},
        {51, InputConstants.KEY_3},
        {52, InputConstants.KEY_4},
        {53, InputConstants.KEY_5},
        {54, InputConstants.KEY_6},
        {55, InputConstants.KEY_7},
        {56, InputConstants.KEY_8},
        {57, InputConstants.KEY_9},
        {59, InputConstants.KEY_SEMICOLON},
        {61, InputConstants.KEY_EQUALS},
        {65, InputConstants.KEY_A},
        {66, InputConstants.KEY_B},
        {67, InputConstants.KEY_C},
        {68, InputConstants.KEY_D},
        {69, InputConstants.KEY_E},
        {70, InputConstants.KEY_F},
        {71, InputConstants.KEY_G},
        {72, InputConstants.KEY_H},
        {73, InputConstants.KEY_I},
        {74, InputConstants.KEY_J},
        {75, InputConstants.KEY_K},
        {76, InputConstants.KEY_L},
        {77, InputConstants.KEY_M},
        {78, InputConstants.KEY_N},
        {79, InputConstants.KEY_O},
        {80, InputConstants.KEY_P},
        {81, InputConstants.KEY_Q},
        {82, InputConstants.KEY_R},
        {83, InputConstants.KEY_S},
        {84, InputConstants.KEY_T},
        {85, InputConstants.KEY_U},
        {86, InputConstants.KEY_V},
        {87, InputConstants.KEY_W},
        {88, InputConstants.KEY_X},
        {89, InputConstants.KEY_Y},
        {90, InputConstants.KEY_Z},
        {91, InputConstants.KEY_LBRACKET},
        {92, InputConstants.KEY_BACKSLASH},
        {93, InputConstants.KEY_RBRACKET},
        {96, InputConstants.KEY_GRAVE},
        {256, InputConstants.KEY_ESCAPE},
        {257, InputConstants.KEY_RETURN},
        {258, InputConstants.KEY_TAB},
        {259, InputConstants.KEY_BACKSPACE},
        {260, InputConstants.KEY_INSERT},
        {261, InputConstants.KEY_DELETE},
        {262, InputConstants.KEY_RIGHT},
        {263, InputConstants.KEY_LEFT},
        {264, InputConstants.KEY_DOWN},
        {265, InputConstants.KEY_UP},
        {266, InputConstants.KEY_PAGEUP},
        {267, InputConstants.KEY_PAGEDOWN},
        {268, InputConstants.KEY_HOME},
        {269, InputConstants.KEY_END},
        {280, InputConstants.KEY_CAPSLOCK},
        {281, InputConstants.KEY_SCROLLLOCK},
        {282, InputConstants.KEY_NUMLOCK},
        {283, InputConstants.KEY_PRINTSCREEN},
        {284, InputConstants.KEY_PAUSE},
        {290, InputConstants.KEY_F1},
        {291, InputConstants.KEY_F2},
        {292, InputConstants.KEY_F3},
        {293, InputConstants.KEY_F4},
        {294, InputConstants.KEY_F5},
        {295, InputConstants.KEY_F6},
        {296, InputConstants.KEY_F7},
        {297, InputConstants.KEY_F8},
        {298, InputConstants.KEY_F9},
        {299, InputConstants.KEY_F10},
        {300, InputConstants.KEY_F11},
        {301, InputConstants.KEY_F12},
        {302, InputConstants.KEY_F13},
        {303, InputConstants.KEY_F14},
        {304, InputConstants.KEY_F15},
        {305, InputConstants.KEY_F16},
        {306, InputConstants.KEY_F17},
        {307, InputConstants.KEY_F18},
        {308, InputConstants.KEY_F19},
        {309, InputConstants.KEY_F20},
        {310, InputConstants.KEY_F21},
        {311, InputConstants.KEY_F22},
        {312, InputConstants.KEY_F23},
        {313, InputConstants.KEY_F24},
        {320, InputConstants.KEY_NUMPAD0},
        {321, InputConstants.KEY_NUMPAD1},
        {322, InputConstants.KEY_NUMPAD2},
        {323, InputConstants.KEY_NUMPAD3},
        {324, InputConstants.KEY_NUMPAD4},
        {325, InputConstants.KEY_NUMPAD5},
        {326, InputConstants.KEY_NUMPAD6},
        {327, InputConstants.KEY_NUMPAD7},
        {328, InputConstants.KEY_NUMPAD8},
        {329, InputConstants.KEY_NUMPAD9},
        {330, 99 /* keypad . */},
        {331, 84 /* keypad / */},
        {332, InputConstants.KEY_MULTIPLY},
        {333, 86 /* keypad - */},
        {334, InputConstants.KEY_ADD},
        {335, InputConstants.KEY_NUMPADENTER},
        {336, InputConstants.KEY_NUMPADEQUALS},
        {340, InputConstants.KEY_LSHIFT},
        {341, InputConstants.KEY_LCONTROL},
        {342, InputConstants.KEY_LALT},
        {343, InputConstants.KEY_LGUI},
        {344, InputConstants.KEY_RSHIFT},
        {345, InputConstants.KEY_RCONTROL},
        {346, InputConstants.KEY_RALT},
        {347, InputConstants.KEY_RGUI},
        {348, 101 /* menu */},
    };

    private static final java.util.Map<Integer, Integer> TO_SDL = new java.util.HashMap<>();
    private static final java.util.Map<Integer, Integer> TO_GLFW = new java.util.HashMap<>();
    static {
        for (int[] p : PAIRS) { TO_SDL.put(p[0], p[1]); TO_GLFW.putIfAbsent(p[1], p[0]); }
    }

    /** A GLFW key code to Minecraft's own (SDL scancode). -1 stays -1 (unbound). */
    public static int toGame(int glfw) { return glfw < 0 ? glfw : TO_SDL.getOrDefault(glfw, -1); }

    /** Minecraft's key code (SDL scancode) to GLFW. Unknown keys become -1. */
    public static int toGlfw(int sdl) { return sdl < 0 ? sdl : TO_GLFW.getOrDefault(sdl, -1); }

    /** Minecraft's mouse button (left 1, middle 2, right 3) to GLFW's (left 0, right 1, middle 2). */
    public static int buttonToGlfw(int b) {
        return switch (b) {
            case InputConstants.MOUSE_BUTTON_LEFT -> 0;
            case InputConstants.MOUSE_BUTTON_RIGHT -> 1;
            case InputConstants.MOUSE_BUTTON_MIDDLE -> 2;
            default -> b - 1;
        };
    }
}
