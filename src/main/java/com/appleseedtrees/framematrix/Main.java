package com.appleseedtrees.framematrix;

import com.formdev.flatlaf.FlatDarkLaf;
import java.awt.GraphicsEnvironment;
import java.io.IOException;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.logging.Logger;
import javax.swing.SwingUtilities;

/**
 * Frame Matrix Control: receives frames from local apps, such as the RuneLite plugin, on 127.0.0.1 and
 * draws them on the Framework 16 LED Matrix modules.
 */
public final class Main
{
	private static final Logger log = Logger.getLogger(Main.class.getName());

	private Main()
	{
	}

	public static void main(String[] args) throws Exception
	{
		System.setProperty("java.util.logging.SimpleFormatter.format", "%1$tT %4$s %5$s%6$s%n");
		int port = FrameServer.DEFAULT_PORT;
		String mode = "run";
		boolean background = false;
		String timerArg = null;
		for (int i = 0; i < args.length; i++)
		{
			switch (args[i])
			{
				case "--port":
					port = FrameServer.parsePort(i + 1 < args.length ? args[++i] : null);
					if (port < 0)
					{
						System.err.println("--port needs a number from 1 to 65535, such as --port " + FrameServer.DEFAULT_PORT);
						System.exit(2);
					}
					break;
				case "--background":
					background = true;
					break;
				case "--list":
					mode = "list";
					break;
				case "--sensors":
					mode = "sensors";
					break;
				case "--identify":
					mode = "identify";
					break;
				case "--swap-sides":
					mode = "swap";
					break;
				case "--timer":
					if (i + 1 >= args.length)
					{
						System.err.println("--timer needs a length such as 25m, or stop or pause");
						System.exit(2);
					}
					mode = "timer";
					timerArg = args[++i];
					break;
				case "-h":
				case "--help":
					usage();
					return;
				default:
					System.err.println("Unknown option " + args[i]);
					usage();
					System.exit(2);
			}
		}

		if (mode.equals("timer"))
		{
			System.exit(TimerCommand.run(timerArg, port));
			return;
		}
		SideMap sideMap = new SideMap(SideMap.defaultFile());
		switch (mode)
		{
			case "list":
				list(sideMap);
				return;
			case "sensors":
				sensors();
				return;
			case "identify":
				identify(sideMap);
				return;
			case "swap":
				swap(sideMap);
				return;
			default:
				run(port, sideMap, background || GraphicsEnvironment.isHeadless());
		}
	}

	private static void usage()
	{
		System.out.println("Usage: java -jar frame-matrix-control.jar [options]\n"
			+ "  (no option)     open the window and drive the modules\n"
			+ "  --background    start without the window (open the app again to show it)\n"
			+ "  --port N        listen on 127.0.0.1:N (default " + FrameServer.DEFAULT_PORT + ")\n"
			+ "  --list          list the LED Matrix modules found\n"
			+ "  --sensors       print the PC readings for 5 seconds (to check what this computer reports)\n"
			+ "  --identify      show L and R on the modules for 5 seconds\n"
			+ "  --swap-sides    swap which module is left and right, and remember it\n"
			+ "  --timer LENGTH  start the countdown in the running app, such as 25m, 90s or 1m30s\n"
			+ "  --timer pause   pause the countdown, or resume it\n"
			+ "  --timer stop    stop the countdown, or dismiss its ending");
	}

	private static void run(int port, SideMap sideMap, boolean background) throws IOException, InterruptedException
	{
		Settings settings = new Settings(Settings.defaultFile());
		DisplayManager displays = new DisplayManager(sideMap, ModuleScanner::openAll);
		OshiStats stats = new OshiStats();
		boolean windows = isWindows();
		GpuStats gpus = new GpuStats();
		WindowsGpu windowsGpu = new WindowsGpu();
		SystemStats gpuReadings = windows ? windowsGpu : gpus;
		LinuxStats linux = new LinuxStats();
		GameStats game = new GameStats(settings::gamePort, System::currentTimeMillis);
		SystemStats readings = m -> m.isGame() ? game.read(m) : m.isGpu() ? gpuReadings.read(m)
			: m.isLinux() ? linux.read(m) : stats.read(m);
		Compositor compositor = new Compositor(displays, settings, readings, Clock.systemDefaultZone());
		AnimationLibrary library = new AnimationLibrary(AnimationLibrary.defaultDir());
		compositor.setLibrary(library);
		compositor.setBattery(linux::dischargingPercent);
		compositor.setCores(linux::coreLoads);
		LockWatcher lock = new LockWatcher();
		compositor.setLocked(lock::locked);
		WindowsLight windowsLight = new WindowsLight();
		java.util.function.DoubleSupplier lux = windows ? windowsLight::lux : linux::lux;
		compositor.setLux(lux);
		compositor.setXpDrops(game::lastDrop);
		game.setWanted(compositor::usesGame);
		WeatherService weather = new WeatherService(settings::place, settings::fahrenheit, System::currentTimeMillis);
		weather.setWanted(compositor::usesWeather);
		compositor.setWeather(weather::latest, weather::status);
		SoundPlayer sound = new SoundPlayer(settings::soundVolume);
		compositor.setSound(sound);
		MainWindow[] window = new MainWindow[1];
		boolean gui = !GraphicsEnvironment.isHeadless();
		Runnable show = () -> SwingUtilities.invokeLater(() ->
		{
			if (window[0] != null)
			{
				window[0].showWindow();
			}
		});
		FrameServer server;
		try
		{
			server = new FrameServer(port, displays, compositor, gui ? show : null, compositor.countdown());
		}
		catch (java.net.BindException e)
		{
			if (!background && askRunningCopyToShow(port))
			{
				System.out.println("Frame Matrix Control is already running; showing its window.");
				return;
			}
			System.err.println("Port " + port + " is in use. Is Frame Matrix Control already running?");
			System.exit(1);
			return;
		}
		displays.start();
		stats.start();
		linux.start();
		lock.start();
		if (windows)
		{
			windowsLight.start();
			windowsGpu.start();
		}
		else
		{
			gpus.start();
		}
		game.start();
		weather.start();
		compositor.start();
		server.start();
		if (gui)
		{
			SwingUtilities.invokeLater(() ->
			{
				FlatDarkLaf.setup();
				window[0] = new MainWindow(compositor, displays, settings, game::status,
					() -> lightStatus(lux.getAsDouble(), lock), library, () -> System.exit(0));
				if (!background)
				{
					window[0].showWindow();
				}
			});
		}
		log.info("Frame Matrix Control " + FrameServer.VERSION + " listening on 127.0.0.1:" + server.port());

		CountDownLatch done = new CountDownLatch(1);
		Runtime.getRuntime().addShutdownHook(new Thread(() ->
		{
			compositor.close();
			stats.close();
			linux.close();
			lock.close();
			windowsLight.close();
			windowsGpu.close();
			gpus.close();
			game.close();
			weather.close();
			sound.close();
			server.close();
			displays.close();
			done.countDown();
		}));
		done.await();
	}

	/** The line under the room light box: what the sensor reads, and whether locking is seen. */
	static String lightStatus(double lux, LockWatcher lock)
	{
		String light = lux < 0 ? "No light sensor found" : "Room light " + Math.round(lux) + " lux";
		return lock.seen() || lock.how().startsWith("not checked") ? light
			: light + " · can't tell when the screen locks";
	}

	/** Another copy is running: ask it to show its window. True if it answered. */
	private static boolean askRunningCopyToShow(int port)
	{
		try
		{
			HttpURLConnection c = (HttpURLConnection) URI.create("http://127.0.0.1:" + port + "/app/show").toURL().openConnection();
			c.setRequestMethod("POST");
			c.setDoOutput(true);
			c.setConnectTimeout(1000);
			c.setReadTimeout(2000);
			c.setRequestProperty("Content-Type", "application/octet-stream");
			try (OutputStream out = c.getOutputStream())
			{
				out.write(new byte[0]);
			}
			return c.getResponseCode() == 204;
		}
		catch (IOException e)
		{
			return false;
		}
	}

	private static void sensors() throws InterruptedException
	{
		OshiStats stats = new OshiStats();
		boolean windows = isWindows();
		GpuStats gpus = new GpuStats();
		WindowsGpu windowsGpu = new WindowsGpu();
		SystemStats gpuReadings = windows ? windowsGpu : gpus;
		LinuxStats linux = new LinuxStats();
		if (windows)
		{
			windowsGpu.start();
		}
		else
		{
			List<GpuStats.Card> cards = gpus.cards();
			if (cards.isEmpty())
			{
				System.out.println("GPUs: no AMD graphics cards found in /sys/class/drm");
			}
			for (GpuStats.Card card : cards)
			{
				System.out.println("GPU: " + card);
			}
			gpus.start();
		}
		stats.start();
		linux.start();
		for (int i = 0; i < 5; i++)
		{
			Thread.sleep(1000);
			System.out.println("--- " + (i + 1) + " s");
			for (Metric m : Metric.values())
			{
				if (m.isGame())
				{
					continue;
				}
				Reading r = m.isGpu() ? gpuReadings.read(m) : m.isLinux() ? linux.read(m) : stats.read(m);
				System.out.printf("%-14s %s%n", m.name().toLowerCase(), r.text);
			}
		}
		stats.close();
		gpus.close();
		windowsGpu.close();
		linux.close();
	}

	private static boolean isWindows()
	{
		return System.getProperty("os.name", "").toLowerCase().contains("win");
	}

	private static void list(SideMap sideMap) throws IOException
	{
		List<MatrixDevice> devs = ModuleScanner.openAll();
		if (devs.isEmpty())
		{
			System.out.println("No LED Matrix modules found (USB 32AC:0020).");
			return;
		}
		try
		{
			Map<Side, MatrixDevice> sides = sideMap.assign(devs);
			for (Map.Entry<Side, MatrixDevice> e : sides.entrySet())
			{
				MatrixDevice d = e.getValue();
				System.out.printf("%-5s %s  serial %s  firmware %s%n", e.getKey().label(), d.portName(),
					d.serialNumber(), d.version());
			}
		}
		finally
		{
			devs.forEach(MatrixDevice::close);
		}
	}

	private static void identify(SideMap sideMap) throws IOException, InterruptedException
	{
		List<MatrixDevice> devs = ModuleScanner.openAll();
		try
		{
			Map<Side, MatrixDevice> sides = sideMap.assign(devs);
			Shading shading = Shading.defaults();
			for (Map.Entry<Side, MatrixDevice> e : sides.entrySet())
			{
				e.getValue().setHardwareBrightness(255);
				e.getValue().show(Glyphs.bigLetter(e.getKey() == Side.LEFT ? 'L' : 'R'), shading, true);
				System.out.println(e.getKey().label() + " module (" + e.getValue().portName() + ") shows "
					+ (e.getKey() == Side.LEFT ? "L" : "R"));
			}
			System.out.println("If they are the wrong way round, run with --swap-sides.");
			Thread.sleep(5000);
		}
		finally
		{
			devs.forEach(MatrixDevice::close);
		}
	}

	private static void swap(SideMap sideMap) throws IOException
	{
		List<MatrixDevice> devs = ModuleScanner.openAll();
		try
		{
			sideMap.saveSwapped(sideMap.assign(devs));
			System.out.println("Swapped. Saved to " + sideMap.file());
		}
		finally
		{
			devs.forEach(MatrixDevice::close);
		}
	}
}
