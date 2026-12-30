package com.example.m3etvlauncher;

interface IShellService {
    /** Shizuku reserved transaction code for destroy. */
    void destroy() = 16777114;

    /** Runs a shell command. Returns exitCode, stdout, stderr separated by NUL characters. */
    String exec(String command) = 1;

    /** Sets system locales (comma separated BCP-47 tags). Returns error message or empty. */
    String setLocales(String tags) = 2;

    /** Sets the system time zone (IANA id). Returns error message or empty. */
    String setTimeZone(String id) = 3;

    /** Starts the screensaver now through IDreamManager. Returns error message or empty. */
    String startDream() = 4;

    /** Presses a key. Returns false when the direct way is not available. */
    boolean injectKey(int code) = 5;

    /** Types text the virtual keyboard can make (ASCII). Returns false when it can't. */
    boolean injectText(String text) = 6;

    /** One touch event: action 0 down, 1 up, 2 move, in screen pixels. */
    boolean injectTouch(int action, float x, float y) = 7;

    /** One half of a gamepad button press, so a button can be held. */
    boolean injectPad(int code, boolean down) = 8;

    /** The screen as a JPEG no wider than width, or null. Protected video comes out black. */
    byte[] capture(int width, int quality) = 9;
}
