package com.example.m3etvlauncher;

interface IShellService {
    /** Shizuku reserved transaction code for destroy. */
    void destroy() = 16777114;

    /** Runs a shell command as shell/root. Returns "exitCode\nstdout\nstderr". */
    String exec(String command) = 1;
}
