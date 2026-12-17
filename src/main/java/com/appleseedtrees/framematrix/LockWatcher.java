package com.appleseedtrees.framematrix;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;

/**
 * Notices when the screen is locked. It asks systemd-logind for the session's
 * {@code LockedHint}, which KDE's screen locker sets on lock and clears on
 * unlock; where logind can't answer, it asks the desktop's
 * {@code org.freedesktop.ScreenSaver} over D-Bus. Both are read-only queries
 * that come with the system, so nothing extra is installed.
 *
 * <p>On Windows it looks for the lock screen itself: Windows runs
 * {@code LogonUI.exe} only while the lock or sign-in screen shows, and
 * {@code tasklist}, which comes with Windows, lists it without needing
 * administrator rights.
 *
 * <p>When nothing answers, the screen counts as unlocked.
 */
public final class LockWatcher implements AutoCloseable
{
	static final long POLL_MS = 2_000;
	static final long COMMAND_TIMEOUT_MS = 1_500;

	/** Runs a command and returns what it printed, or null when it failed. Tests pass their own. */
	private final Function<List<String>, String> runner;
	private final String sessionId;
	private final boolean windows;
	private final ScheduledExecutorService timer = Executors.newSingleThreadScheduledExecutor(r ->
	{
		Thread t = new Thread(r, "lock-watch");
		t.setDaemon(true);
		return t;
	});
	private volatile boolean locked;
	/** Which way of asking last worked, for the window. */
	private volatile String how = "not checked yet";

	public LockWatcher()
	{
		this(LockWatcher::run, System.getenv("XDG_SESSION_ID"),
			System.getProperty("os.name", "").toLowerCase().contains("win"));
	}

	LockWatcher(Function<List<String>, String> runner, String sessionId)
	{
		this(runner, sessionId, false);
	}

	LockWatcher(Function<List<String>, String> runner, String sessionId, boolean windows)
	{
		this.runner = runner;
		this.sessionId = sessionId == null || sessionId.isBlank() ? "auto" : sessionId.trim();
		this.windows = windows;
	}

	public void start()
	{
		timer.scheduleWithFixedDelay(this::poll, 0, POLL_MS, TimeUnit.MILLISECONDS);
	}

	public boolean locked()
	{
		return locked;
	}

	public String how()
	{
		return how;
	}

	/** True once a check found a way to tell whether the screen is locked. */
	public boolean seen()
	{
		return how.startsWith("from");
	}

	/** Ask once. Package-private for tests. */
	void poll()
	{
		if (windows)
		{
			pollWindows();
			return;
		}
		String hint = runner.apply(List.of("loginctl", "show-session", sessionId, "-p", "LockedHint", "--value"));
		if (hint != null && (hint.trim().equals("yes") || hint.trim().equals("no")))
		{
			locked = hint.trim().equals("yes");
			how = "from logind";
			return;
		}
		String active = runner.apply(List.of("dbus-send", "--session", "--print-reply",
			"--dest=org.freedesktop.ScreenSaver", "/ScreenSaver", "org.freedesktop.ScreenSaver.GetActive"));
		if (active != null && active.contains("boolean"))
		{
			locked = active.contains("boolean true");
			how = "from the desktop's screen saver";
			return;
		}
		locked = false;
		how = "no lock information on this system";
	}

	/** Windows: the screen is locked while LogonUI.exe runs. */
	private void pollWindows()
	{
		String list = runner.apply(List.of("tasklist", "/FI", "IMAGENAME eq LogonUI.exe", "/FO", "CSV", "/NH"));
		if (list == null)
		{
			locked = false;
			how = "no lock information on this system";
			return;
		}
		locked = list.toLowerCase(java.util.Locale.ROOT).contains("\"logonui.exe\"");
		how = "from the Windows lock screen";
	}

	private static String run(List<String> command)
	{
		try
		{
			Process p = new ProcessBuilder(command).redirectErrorStream(true).start();
			String out;
			try (InputStream in = p.getInputStream())
			{
				out = new String(in.readNBytes(4096), StandardCharsets.UTF_8);
			}
			if (!p.waitFor(COMMAND_TIMEOUT_MS, TimeUnit.MILLISECONDS))
			{
				p.destroyForcibly();
				return null;
			}
			return p.exitValue() == 0 ? out : null;
		}
		catch (IOException e)
		{
			return null;
		}
		catch (InterruptedException e)
		{
			Thread.currentThread().interrupt();
			return null;
		}
	}

	@Override
	public void close()
	{
		timer.shutdownNow();
	}
}
