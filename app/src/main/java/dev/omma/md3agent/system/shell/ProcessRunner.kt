package dev.omma.md3agent.system.shell

import android.os.Bundle
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.util.concurrent.TimeUnit

data class ShellResult(
    val exitCode: Int?,
    val stdout: String,
    val stderr: String,
    val timedOut: Boolean = false,
    /** The capture cap cut the stream; [stdout]/[stderr] are only a prefix. */
    val stdoutTruncated: Boolean = false,
    val stderrTruncated: Boolean = false,
) {
    fun toBundle() = Bundle().apply {
        exitCode?.let { putInt(KEY_EXIT_CODE, it) }
        putString(KEY_STDOUT, stdout)
        putString(KEY_STDERR, stderr)
        putBoolean(KEY_TIMED_OUT, timedOut)
        putBoolean(KEY_STDOUT_TRUNCATED, stdoutTruncated)
        putBoolean(KEY_STDERR_TRUNCATED, stderrTruncated)
    }

    companion object {
        private const val KEY_EXIT_CODE = "exitCode"
        private const val KEY_STDOUT = "stdout"
        private const val KEY_STDERR = "stderr"
        private const val KEY_TIMED_OUT = "timedOut"
        private const val KEY_STDOUT_TRUNCATED = "stdoutTruncated"
        private const val KEY_STDERR_TRUNCATED = "stderrTruncated"

        fun fromBundle(bundle: Bundle) = ShellResult(
            exitCode = if (bundle.containsKey(KEY_EXIT_CODE)) bundle.getInt(KEY_EXIT_CODE) else null,
            stdout = bundle.getString(KEY_STDOUT).orEmpty(),
            stderr = bundle.getString(KEY_STDERR).orEmpty(),
            timedOut = bundle.getBoolean(KEY_TIMED_OUT),
            stdoutTruncated = bundle.getBoolean(KEY_STDOUT_TRUNCATED),
            stderrTruncated = bundle.getBoolean(KEY_STDERR_TRUNCATED),
        )
    }
}

object ProcessRunner {
    private const val MAX_CAPTURE_BYTES = 256 * 1024
    private const val DRAIN_WAIT_MS = 2_000L

    /**
     * Runs [command] to completion or [timeoutMs]. [onStarted] receives the
     * process so a caller in another process/thread (the Shizuku service)
     * can kill it on demand. Interruption (the user pressing Stop) and
     * timeout both kill the whole process tree, not just the shell: a
     * `sleep 1000 &` child must not outlive the stop.
     */
    fun run(
        command: List<String>,
        timeoutMs: Long,
        workdir: File? = null,
        environment: Map<String, String> = emptyMap(),
        onStarted: (Process) -> Unit = {},
    ): ShellResult {
        val process = ProcessBuilder(command)
            .apply {
                workdir?.let(::directory)
                environment().putAll(environment)
            }
            .start()
        onStarted(process)
        process.outputStream.close()
        val stdout = StreamCollector(process.inputStream).apply { start() }
        val stderr = StreamCollector(process.errorStream).apply { start() }
        val finished = try {
            process.waitFor(timeoutMs, TimeUnit.MILLISECONDS)
        } catch (e: InterruptedException) {
            killTree(process)
            throw e
        }
        if (!finished) killTree(process)
        stdout.join(DRAIN_WAIT_MS)
        stderr.join(DRAIN_WAIT_MS)
        return ShellResult(
            exitCode = if (finished) process.exitValue() else null,
            stdout = stdout.text(),
            stderr = stderr.text(),
            timedOut = !finished,
            stdoutTruncated = stdout.truncated,
            stderrTruncated = stderr.truncated,
        )
    }

    /**
     * Kills [process] and every descendant we can reach. Android has no
     * ProcessHandle, so descendants are found by scanning /proc parent ids
     * and signalled directly; the root process itself is destroyed through
     * the Process API. Children owned by another uid (root shell) cannot be
     * signalled from here and are left to die with their parent session.
     */
    fun killTree(process: Process) {
        val rootPid = pidOf(process)
        if (rootPid != null) {
            descendantsOf(rootPid).forEach { pid ->
                runCatching { android.os.Process.killProcess(pid) }
            }
        }
        runCatching { process.destroyForcibly() }
        runCatching { process.destroy() }
    }

    private fun pidOf(process: Process): Int? = runCatching {
        val field = process.javaClass.getDeclaredField("pid")
        field.isAccessible = true
        (field.get(process) as? Number)?.toInt()?.takeIf { it > 0 }
    }.getOrNull()

    private fun descendantsOf(rootPid: Int): List<Int> {
        val children = HashMap<Int, MutableList<Int>>()
        val proc = File("/proc")
        val entries = runCatching { proc.listFiles() }.getOrNull().orEmpty()
        for (entry in entries) {
            val pid = entry.name.toIntOrNull() ?: continue
            val stat = runCatching { File(entry, "stat").readText() }.getOrNull() ?: continue
            // comm may contain spaces/parens; fields after the last ')' are
            // state, ppid, ... in that order.
            val rest = stat.substringAfterLast(')').trim().split(' ')
            val ppid = rest.getOrNull(1)?.toIntOrNull() ?: continue
            children.getOrPut(ppid) { mutableListOf() } += pid
        }
        val found = mutableListOf<Int>()
        val queue = ArrayDeque(children[rootPid].orEmpty())
        while (queue.isNotEmpty()) {
            val pid = queue.removeFirst()
            found += pid
            queue.addAll(children[pid].orEmpty())
        }
        // Deepest first is not critical for SIGKILL, but keeps parents from
        // respawning helpers while we walk.
        return found.asReversed()
    }

    private class StreamCollector(private val stream: InputStream) : Thread() {
        private val captured = ByteArrayOutputStream()

        @Volatile
        var truncated: Boolean = false
            private set

        init {
            isDaemon = true
        }

        override fun run() {
            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
            runCatching {
                stream.use {
                    while (true) {
                        val read = it.read(buffer)
                        if (read < 0) break
                        synchronized(captured) {
                            val room = MAX_CAPTURE_BYTES - captured.size()
                            if (room > 0) {
                                captured.write(buffer, 0, minOf(read, room))
                                if (read > room) truncated = true
                            } else {
                                truncated = true
                            }
                        }
                    }
                }
            }
        }

        fun text(): String = synchronized(captured) { captured.toString(Charsets.UTF_8.name()) }
    }
}
