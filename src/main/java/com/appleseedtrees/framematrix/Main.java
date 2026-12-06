package com.appleseedtrees.framematrix;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.logging.Logger;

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
		for (int i = 0; i < args.length; i++)
		{
			switch (args[i])
			{
				case "--port":
					port = Integer.parseInt(args[++i]);
					break;
				case "--list":
					mode = "list";
					break;
				case "--identify":
					mode = "identify";
					break;
				case "--swap-sides":
					mode = "swap";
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

		SideMap sideMap = new SideMap(SideMap.defaultFile());
		switch (mode)
		{
			case "list":
				list(sideMap);
				return;
			case "identify":
				identify(sideMap);
				return;
			case "swap":
				swap(sideMap);
				return;
			default:
				run(port, sideMap);
		}
	}

	private static void usage()
	{
		System.out.println("Usage: java -jar frame-matrix-control.jar [options]\n"
			+ "  (no option)     run and wait for the RuneLite plugin\n"
			+ "  --port N        listen on 127.0.0.1:N (default " + FrameServer.DEFAULT_PORT + ")\n"
			+ "  --list          list the LED Matrix modules found\n"
			+ "  --identify      show L and R on the modules for 5 seconds\n"
			+ "  --swap-sides    swap which module is left and right, and remember it");
	}

	private static void run(int port, SideMap sideMap) throws IOException, InterruptedException
	{
		DisplayManager displays = new DisplayManager(ModuleScanner::openAll, sideMap);
		FrameServer server;
		try
		{
			server = new FrameServer(port, displays);
		}
		catch (java.net.BindException e)
		{
			System.err.println("Port " + port + " is in use. Is Frame Matrix Control already running?");
			System.exit(1);
			return;
		}
		displays.start();
		server.start();
		log.info("Frame Matrix Control " + FrameServer.VERSION + " listening on 127.0.0.1:" + server.port());

		CountDownLatch done = new CountDownLatch(1);
		Runtime.getRuntime().addShutdownHook(new Thread(() ->
		{
			server.close();
			displays.close();
			done.countDown();
		}));
		done.await();
	}

	private static void list(SideMap sideMap) throws IOException
	{
		List<MatrixDevice> devs = ModuleScanner.openAll();
		if (devs.isEmpty())
		{
			System.out.println("No LED Matrix modules found (USB 32AC:0020).");
			return;
		}
		Map<Side, MatrixDevice> sides = sideMap.assign(devs);
		for (Map.Entry<Side, MatrixDevice> e : sides.entrySet())
		{
			MatrixDevice d = e.getValue();
			System.out.printf("%-5s %s  serial %s  firmware %s%n", e.getKey().label(), d.portName(),
				d.serialNumber(), d.version());
		}
		devs.forEach(MatrixDevice::close);
	}

	private static void identify(SideMap sideMap) throws IOException, InterruptedException
	{
		List<MatrixDevice> devs = ModuleScanner.openAll();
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
		devs.forEach(MatrixDevice::close);
	}

	private static void swap(SideMap sideMap) throws IOException
	{
		List<MatrixDevice> devs = ModuleScanner.openAll();
		Map<Side, MatrixDevice> sides = sideMap.assign(devs);
		sideMap.saveSwapped(sides);
		System.out.println("Swapped. Saved to " + sideMap.file());
		devs.forEach(MatrixDevice::close);
	}
}
