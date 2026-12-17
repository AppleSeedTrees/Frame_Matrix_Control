package com.appleseedtrees.framematrix;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * The animations the user has drawn, one file each in the "animations" folder
 * next to the settings. A null folder keeps them in memory only (for tests).
 */
public final class AnimationLibrary
{
	private static final Logger log = Logger.getLogger(AnimationLibrary.class.getName());
	static final String EXTENSION = ".fmanim";
	/** How a saved animation is named in the settings, so it can sit beside the built-in ones. */
	static final String KEY_PREFIX = "custom:";

	private final Path dir;
	/** By name, ignoring case, in name order. */
	private final Map<String, CustomAnimation> animations = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
	private final List<Runnable> listeners = new CopyOnWriteArrayList<>();

	public AnimationLibrary(Path dir)
	{
		this.dir = dir;
		load();
	}

	public static Path defaultDir()
	{
		return Settings.defaultFile().resolveSibling("animations");
	}

	private void load()
	{
		if (dir == null || !Files.isDirectory(dir))
		{
			return;
		}
		try (DirectoryStream<Path> files = Files.newDirectoryStream(dir, "*" + EXTENSION))
		{
			for (Path f : files)
			{
				try
				{
					CustomAnimation a = CustomAnimation.read(new String(Files.readAllBytes(f), StandardCharsets.UTF_8));
					synchronized (this)
					{
						animations.put(a.name(), a);
					}
				}
				catch (IOException | RuntimeException e)
				{
					log.log(Level.WARNING, "Skipping animation " + f, e);
				}
			}
		}
		catch (IOException e)
		{
			log.log(Level.WARNING, "Could not read " + dir, e);
		}
	}

	public synchronized List<CustomAnimation> list()
	{
		return new ArrayList<>(animations.values());
	}

	public synchronized CustomAnimation get(String name)
	{
		return name == null ? null : animations.get(name);
	}

	/** Save an animation, replacing any with the same name. */
	public void save(CustomAnimation a) throws IOException
	{
		if (dir != null)
		{
			Files.createDirectories(dir);
			Path tmp = dir.resolve(fileName(a.name()) + ".tmp");
			Files.write(tmp, a.write().getBytes(StandardCharsets.UTF_8));
			Files.move(tmp, dir.resolve(fileName(a.name()) + EXTENSION),
				java.nio.file.StandardCopyOption.REPLACE_EXISTING);
		}
		synchronized (this)
		{
			animations.put(a.name(), a);
		}
		changed();
	}

	public void delete(String name) throws IOException
	{
		CustomAnimation gone;
		synchronized (this)
		{
			gone = animations.remove(name);
		}
		if (gone != null && dir != null)
		{
			Files.deleteIfExists(dir.resolve(fileName(gone.name()) + EXTENSION));
		}
		changed();
	}

	/** Run after every save or delete, on the thread that made the change. */
	public void addListener(Runnable r)
	{
		listeners.add(r);
	}

	private void changed()
	{
		for (Runnable r : listeners)
		{
			r.run();
		}
	}

	/**
	 * A file name for an animation's name: letters, digits, spaces, dashes and
	 * underscores kept, anything else (slashes, dots, colons) turned into "_",
	 * so a name can never reach outside the folder.
	 */
	static String fileName(String name)
	{
		String n = name.replaceAll("[^\\p{L}\\p{N} _-]", "_").trim();
		return n.isEmpty() ? "_" : n;
	}

	public static String keyFor(CustomAnimation a)
	{
		return KEY_PREFIX + a.name();
	}

	/**
	 * What a saved key plays: a built-in animation's name, or "custom:" and a
	 * drawn one's name. Null when the drawn one has since been deleted.
	 */
	public Playable resolve(String key)
	{
		if (key == null)
		{
			return null;
		}
		if (key.startsWith(KEY_PREFIX))
		{
			return get(key.substring(KEY_PREFIX.length()));
		}
		return Animation.parse(key, null);
	}
}
