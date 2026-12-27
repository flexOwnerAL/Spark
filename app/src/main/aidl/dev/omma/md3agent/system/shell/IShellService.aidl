package dev.omma.md3agent.system.shell;

import android.os.Bundle;

interface IShellService {
    void destroy() = 16777114;

    Bundle run(String command, long timeoutMs) = 1;

    /** Kills the command currently running in run(), tree included. */
    void killCurrent() = 2;
}
