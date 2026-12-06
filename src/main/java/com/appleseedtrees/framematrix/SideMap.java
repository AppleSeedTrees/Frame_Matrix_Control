package com.appleseedtrees.framematrix;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;

/**
 * Decides which module is the left one and which is the right one.
 *
 * <p>A saved choice (by USB serial number) wins. Otherwise modules are sorted
 * by port name and the first is RIGHT, the second LEFT, which matches how the
 * Framework 16 enumerates them on Jay's laptop. Run the app with
 * {@code --swap-sides} once to flip and save the choice.
 */
public final class SideMap
{
	static final String CONFIG_DIR = "frame-matrix-control";
	private static final String LEGACY_DIR = "led-matrix-helper";

	private final Path file;
	private final Properties props = new Properties();

	public SideMap(Path file)
	{
		this.file = file;
		Path source = file;
		if (file != null && !Files.isRegularFile(file) && file.getParent() != null)
		{
			// Settings from before the rename, when the app was the "LED Matrix helper".
			source = file.getParent().resolveSibling(LEGACY_DIR).resolve(file.getFileName());
		}
		if (source != null && Files.isRegularFile(source))
		{
			try (InputStream in = Files.newInputStream(source))
			{
				props.load(in);
			}
			catch (IOException e)
			{
				// Start from defaults if the file is unreadable.
			}
		}
	}

	public static Path defaultFile()
	{
		String os = System.getProperty("os.name", "").toLowerCase();
		Path base;
		if (os.contains("win") && System.getenv("APPDATA") != null)
		{
			base = Paths.get(System.getenv("APPDATA"));
		}
		else if (System.getenv("XDG_CONFIG_HOME") != null)
		{
			base = Paths.get(System.getenv("XDG_CONFIG_HOME"));
		}
		else
		{
			base = Paths.get(System.getProperty("user.home"), ".config");
		}
		return base.resolve(CONFIG_DIR).resolve("sides.properties");
	}

	public Map<Side, MatrixDevice> assign(List<MatrixDevice> devices)
	{
		Map<Side, MatrixDevice> out = new EnumMap<>(Side.class);
		List<MatrixDevice> rest = new ArrayList<>(devices);
		for (Side side : Side.values())
		{
			String sn = props.getProperty(side.label());
			if (sn == null || sn.isEmpty())
			{
				continue;
			}
			for (MatrixDevice d : rest)
			{
				if (sn.equals(d.serialNumber()))
				{
					out.put(side, d);
					rest.remove(d);
					break;
				}
			}
		}
		rest.sort(Comparator.comparing(MatrixDevice::portName));
		for (MatrixDevice d : rest)
		{
			if (!out.containsKey(Side.RIGHT))
			{
				out.put(Side.RIGHT, d);
			}
			else if (!out.containsKey(Side.LEFT))
			{
				out.put(Side.LEFT, d);
			}
		}
		return out;
	}

	/** Save the given assignment flipped, so the next start uses the other order. */
	public void saveSwapped(Map<Side, MatrixDevice> current) throws IOException
	{
		MatrixDevice l = current.get(Side.LEFT);
		MatrixDevice r = current.get(Side.RIGHT);
		props.setProperty(Side.LEFT.label(), r == null ? "" : r.serialNumber());
		props.setProperty(Side.RIGHT.label(), l == null ? "" : l.serialNumber());
		save();
	}

	private void save() throws IOException
	{
		Files.createDirectories(file.getParent());
		try (OutputStream out = Files.newOutputStream(file))
		{
			props.store(out, "Frame Matrix Control: USB serial number of each side");
		}
	}

	public Path file()
	{
		return file;
	}
}
