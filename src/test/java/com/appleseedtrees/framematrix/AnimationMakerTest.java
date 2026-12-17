package com.appleseedtrees.framematrix;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.junit.Test;

/** The animation maker: drawing, frames, undo, loop and bounce, saving, and playing what was drawn. */
public class AnimationMakerTest
{
	private static byte[] frameWith(int x, int y, int level)
	{
		byte[] f = new byte[Frame.PIXELS];
		f[Frame.index(x, y)] = (byte) level;
		return f;
	}

	private static int at(byte[] img, int x, int y)
	{
		return img[Frame.index(x, y)] & 0xFF;
	}

	@Test
	public void loopAndBounceVisitFramesInOrder()
	{
		int[] loop = new int[7];
		int[] bounce = new int[9];
		for (int i = 0; i < loop.length; i++)
		{
			loop[i] = Playback.LOOP.frameAt(i, 3);
		}
		for (int i = 0; i < bounce.length; i++)
		{
			bounce[i] = Playback.BOUNCE.frameAt(i, 4);
		}
		assertEquals("[0, 1, 2, 0, 1, 2, 0]", Arrays.toString(loop));
		// Forward then back, without showing either end twice in a row.
		assertEquals("[0, 1, 2, 3, 2, 1, 0, 1, 2]", Arrays.toString(bounce));
		assertEquals(0, Playback.BOUNCE.frameAt(5, 1));
		assertEquals(1, Playback.BOUNCE.frameAt(3, 2));
	}

	@Test
	public void frameTimeSetsWhichFrameShows()
	{
		List<byte[]> frames = Arrays.asList(frameWith(0, 0, 255), frameWith(1, 0, 255), frameWith(2, 0, 255));
		CustomAnimation a = new CustomAnimation("Dots", 200, Playback.BOUNCE, frames);
		assertEquals(0, a.frameIndexAt(0.1));
		assertEquals(1, a.frameIndexAt(0.25));
		assertEquals(2, a.frameIndexAt(0.45));
		assertEquals(1, a.frameIndexAt(0.65));
		assertEquals(0, a.frameIndexAt(0.85));
		assertEquals(255, at(a.render(0.25, Side.RIGHT), 1, 0));
		// Frame time is kept within limits.
		assertEquals(CustomAnimation.MIN_FRAME_MS, new CustomAnimation("x", 1, Playback.LOOP, frames).frameMs());
	}

	@Test
	public void savedFormReadsBack()
	{
		byte[] one = frameWith(8, 33, 200);
		one[Frame.index(4, 17)] = 7;
		CustomAnimation a = new CustomAnimation("Heart beat", 90, Playback.BOUNCE, Arrays.asList(one, frameWith(0, 0, 255)));
		String text = a.write();
		assertTrue(text.startsWith(CustomAnimation.HEADER + "\n"));
		CustomAnimation back = CustomAnimation.read(text);
		assertEquals("Heart beat", back.name());
		assertEquals(90, back.frameMs());
		assertEquals(Playback.BOUNCE, back.playback());
		assertEquals(2, back.frameCount());
		assertArrayEquals(one, back.frame(0));
		assertEquals(255, at(back.frame(1), 0, 0));
	}

	@Test
	public void handEditedFilesAreForgiven()
	{
		String text = CustomAnimation.HEADER + "\r\n# a comment\nname:  Odd  \nframe-ms: lots\nplayback: sideways\nframe\n300 -5 x 9\n";
		CustomAnimation a = CustomAnimation.read(text);
		assertEquals("Odd", a.name());
		assertEquals(CustomAnimation.DEFAULT_FRAME_MS, a.frameMs());
		assertEquals(Playback.LOOP, a.playback());
		assertEquals(255, at(a.frame(0), 0, 0));
		assertEquals(0, at(a.frame(0), 1, 0));
		assertEquals(0, at(a.frame(0), 2, 0));
		assertEquals(9, at(a.frame(0), 3, 0));
		assertEquals(0, at(a.frame(0), 0, 1));
	}

	@Test(expected = IllegalArgumentException.class)
	public void otherFilesAreRefused()
	{
		CustomAnimation.read("hello\nframe\n");
	}

	@Test
	public void namesAreCleanedAndFileNamesStayInTheFolder()
	{
		assertEquals("Untitled", CustomAnimation.cleanName("   "));
		assertEquals("Two words", CustomAnimation.cleanName(" Two\n words "));
		assertEquals(CustomAnimation.MAX_NAME, CustomAnimation.cleanName("x".repeat(100)).length());
		assertFalse(AnimationLibrary.fileName("../../etc/passwd").contains("/"));
		assertFalse(AnimationLibrary.fileName("a\\b:c").contains("\\"));
		assertFalse(AnimationLibrary.fileName("..").contains("."));
	}

	@Test
	public void drawingFramesAndUndo()
	{
		AnimationDraft d = new AnimationDraft();
		assertEquals(1, d.frameCount());
		assertFalse(d.dirty());
		d.checkpoint();
		d.paint(2, 3, 180);
		d.paint(20, 3, 180); // off the module: ignored
		assertEquals(180, d.level(2, 3));
		assertTrue(d.dirty());
		d.duplicateFrame();
		assertEquals(2, d.frameCount());
		assertEquals(1, d.current());
		assertEquals(180, d.level(2, 3));
		assertNotNull(d.previousFrame());
		d.shift(1, -1);
		assertEquals(0, d.level(2, 3));
		assertEquals(180, d.level(3, 2));
		d.undo();
		assertEquals(180, d.level(2, 3));
		d.redo();
		assertEquals(180, d.level(3, 2));
		d.addFrame();
		assertEquals(3, d.frameCount());
		assertEquals(0, d.level(3, 2));
		d.moveFrame(-1);
		assertEquals(1, d.current());
		d.deleteFrame();
		assertEquals(2, d.frameCount());
		d.select(0);
		d.deleteFrame();
		d.deleteFrame();
		// The last frame is cleared, not removed.
		assertEquals(1, d.frameCount());
		assertEquals(0, d.level(2, 3));
	}

	@Test
	public void fillStopsAtOtherBrightness()
	{
		AnimationDraft d = new AnimationDraft();
		d.checkpoint();
		// A wall across row 10 splits the module in two.
		for (int x = 0; x < Frame.WIDTH; x++)
		{
			d.paint(x, 10, 255);
		}
		d.fill(0, 0, 60);
		assertEquals(60, d.level(8, 9));
		assertEquals(255, d.level(4, 10));
		assertEquals(0, d.level(4, 11));
		d.undo();
		assertEquals(0, d.level(8, 9));
		d.flip();
		d.fillAll(30);
		assertEquals(30, d.level(4, 20));
	}

	@Test
	public void wrapsWhenShiftingSoNothingIsLost()
	{
		AnimationDraft d = new AnimationDraft();
		d.checkpoint();
		d.paint(0, 0, 99);
		d.shift(-1, -1);
		assertEquals(99, d.level(Frame.WIDTH - 1, Frame.HEIGHT - 1));
	}

	@Test
	public void libraryKeepsAnimationsOnDisk() throws IOException
	{
		Path dir = Files.createTempDirectory("animations");
		AnimationLibrary lib = new AnimationLibrary(dir);
		int[] changes = {0};
		lib.addListener(() -> changes[0]++);
		lib.save(new CustomAnimation("Blink", 300, Playback.LOOP, Arrays.asList(frameWith(4, 4, 255), new byte[Frame.PIXELS])));
		lib.save(new CustomAnimation("a/b", 300, Playback.LOOP, Arrays.asList(frameWith(1, 1, 255))));
		assertEquals(2, changes[0]);
		try (java.util.stream.Stream<Path> files = Files.list(dir))
		{
			assertEquals(2, files.filter(f -> f.toString().endsWith(AnimationLibrary.EXTENSION)).count());
		}
		AnimationLibrary again = new AnimationLibrary(dir);
		assertEquals(2, again.list().size());
		assertNotNull(again.get("blink"));
		assertEquals(2, again.get("Blink").frameCount());
		again.delete("Blink");
		assertNull(again.get("Blink"));
		assertEquals(1, new AnimationLibrary(dir).list().size());
		// A broken file is skipped, not fatal.
		Files.write(dir.resolve("broken" + AnimationLibrary.EXTENSION), "nope".getBytes(StandardCharsets.UTF_8));
		assertEquals(1, new AnimationLibrary(dir).list().size());
	}

	@Test
	public void keysNameBuiltInAndDrawnAnimations() throws IOException
	{
		AnimationLibrary lib = new AnimationLibrary(null);
		CustomAnimation a = new CustomAnimation("Mine", 100, Playback.LOOP, Arrays.asList(frameWith(0, 0, 255)));
		lib.save(a);
		assertEquals(Animation.RAIN, lib.resolve("rain"));
		assertEquals("custom:Mine", AnimationLibrary.keyFor(a));
		assertEquals("Mine", ((CustomAnimation) lib.resolve("custom:Mine")).name());
		assertNull(lib.resolve("custom:Gone"));
		assertNull(lib.resolve("nonsense"));
	}

	private static Compositor compositor(Settings settings, CompositorTest.TestClock clock, AnimationLibrary lib)
	{
		DisplayManager displays = new DisplayManager(ArrayList::new, new SideMap(null));
		Compositor c = new Compositor(displays, settings, m -> Reading.unavailable("none"), clock);
		c.setLibrary(lib);
		return c;
	}

	@Test
	public void aSideAndTheLockScreenPlayWhatWasDrawn() throws IOException
	{
		AnimationLibrary lib = new AnimationLibrary(null);
		CustomAnimation a = new CustomAnimation("Corner", 500, Playback.LOOP,
			Arrays.asList(frameWith(0, 0, 255), frameWith(8, 33, 255)));
		lib.save(a);
		CompositorTest.TestClock clock = new CompositorTest.TestClock();
		Settings settings = new Settings(null);
		settings.setSource(Side.LEFT, Source.ANIMATION);
		settings.setAnimationKey(Side.LEFT, AnimationLibrary.keyFor(a));
		Compositor c = compositor(settings, clock, lib);
		c.tick();
		assertEquals(255, at(c.snapshot().left, 0, 0));
		for (int i = 0; i < 6; i++)
		{
			clock.millis += 100;
			c.tick();
		}
		assertEquals(0, at(c.snapshot().left, 0, 0));
		assertEquals(255, at(c.snapshot().left, 8, 33));
		assertNull(settings.animation(Side.LEFT));

		settings.setLockAction(LockAction.ANIMATION);
		settings.setLockAnimationKey(AnimationLibrary.keyFor(a));
		c.setLocked(() -> true);
		c.tick();
		assertEquals(Compositor.LOCK_MAX, at(c.snapshot().left, 8, 33));

		// Deleted: the side goes dark and the lock screen falls back to Breathing.
		lib.delete("Corner");
		c.setLocked(() -> false);
		c.tick();
		assertEquals(0, sumOf(c.snapshot().left));
		c.setLocked(() -> true);
		c.tick();
		assertTrue(sumOf(c.snapshot().left) > 0);
	}

	private static long sumOf(byte[] img)
	{
		long s = 0;
		for (byte b : img)
		{
			s += b & 0xFF;
		}
		return s;
	}

	@Test
	public void drawnAnimationChoicesSurviveARestart() throws IOException
	{
		Path file = Files.createTempFile("settings", ".properties");
		Settings s = new Settings(file);
		s.setAnimationKey(Side.LEFT, "custom:Blink");
		s.setLockAnimationKey("custom:Night sky");
		Settings back = new Settings(file);
		assertEquals("custom:Blink", back.animationKey(Side.LEFT));
		assertEquals("custom:Night sky", back.lockAnimationKey());
		assertNull(back.lockAnimation());
	}
}
