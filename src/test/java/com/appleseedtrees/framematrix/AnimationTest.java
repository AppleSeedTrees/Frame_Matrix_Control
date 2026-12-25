package com.appleseedtrees.framematrix;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import org.junit.Test;

/** The built-in animations, the source groups, and animations on a side and on the lock screen. */
public class AnimationTest
{
	private static long litSum(byte[] img)
	{
		long sum = 0;
		for (byte b : img)
		{
			sum += b & 0xFF;
		}
		return sum;
	}

	private static int max(byte[] img)
	{
		int m = 0;
		for (byte b : img)
		{
			m = Math.max(m, b & 0xFF);
		}
		return m;
	}

	@Test
	public void thereAreTwentyAnimationsAndEachOneMoves()
	{
		assertEquals(20, Animation.values().length);
		for (Animation a : Animation.values())
		{
			boolean moved = false;
			boolean lit = false;
			byte[] first = a.render(10.0, Side.LEFT);
			assertEquals(Frame.PIXELS, first.length);
			for (double t = 10.2; t < 16; t += 0.7)
			{
				byte[] img = a.render(t, Side.LEFT);
				moved |= !Arrays.equals(first, img);
				lit |= litSum(img) > 0;
			}
			assertTrue(a + " never lights up", lit);
			assertTrue(a + " doesn't move", moved);
		}
	}

	@Test
	public void eachAnimationReachesFullBrightnessSomewhere()
	{
		// Brightness and Contrast scale from here, so an animation that never gets bright looks dull on the modules.
		for (Animation a : Animation.values())
		{
			int brightest = 0;
			for (double t = 0; t < 30; t += 0.5)
			{
				brightest = Math.max(brightest, max(a.render(t, Side.LEFT)));
			}
			assertTrue(a + " peaks at " + brightest, brightest >= 180);
		}
	}

	@Test
	public void framesDependOnlyOnTimeAndSide()
	{
		for (Animation a : Animation.values())
		{
			assertTrue(a + " gives different frames for the same moment",
				Arrays.equals(a.render(42.3, Side.RIGHT), a.render(42.3, Side.RIGHT)));
		}
		// The two modules aren't copies of each other.
		assertFalse(Arrays.equals(Animation.RAIN.render(5, Side.LEFT), Animation.RAIN.render(5, Side.RIGHT)));
	}

	@Test
	public void lifeFollowsTheRules()
	{
		boolean[] cells = new boolean[Frame.PIXELS];
		// A blinker: three in a column turn into three in a row.
		cells[Frame.index(4, 10)] = true;
		cells[Frame.index(4, 11)] = true;
		cells[Frame.index(4, 12)] = true;
		boolean[] next = Animations.lifeStep(cells);
		assertTrue(next[Frame.index(3, 11)] && next[Frame.index(4, 11)] && next[Frame.index(5, 11)]);
		assertFalse(next[Frame.index(4, 10)] || next[Frame.index(4, 12)]);
		assertTrue(Arrays.equals(cells, Animations.lifeStep(next)));
	}

	@Test
	public void cometGoesAllTheWayRound()
	{
		int perimeter = 2 * (Frame.WIDTH + Frame.HEIGHT) - 4;
		boolean[] seen = new boolean[Frame.PIXELS];
		for (int p = 0; p < perimeter; p++)
		{
			int[] xy = Animations.edge(p);
			assertTrue(xy[0] == 0 || xy[0] == Frame.WIDTH - 1 || xy[1] == 0 || xy[1] == Frame.HEIGHT - 1);
			seen[Frame.index(xy[0], xy[1])] = true;
		}
		int count = 0;
		for (boolean b : seen)
		{
			count += b ? 1 : 0;
		}
		assertEquals(perimeter, count);
	}

	@Test
	public void hashIsSpreadOut()
	{
		double sum = 0;
		int n = 0;
		for (int a = 0; a < 50; a++)
		{
			for (int b = 0; b < 50; b++)
			{
				double h = Animations.hash(a, b, 7);
				assertTrue(h >= 0 && h < 1);
				sum += h;
				n++;
			}
		}
		assertEquals(0.5, sum / n, 0.03);
	}

	@Test
	public void sourcesAreGrouped()
	{
		assertEquals(Source.Category.OSRS, Source.HITPOINTS.category());
		assertEquals(Source.Category.OSRS, Source.APPS.category());
		assertEquals(Source.Category.SYSTEM, Source.GPU_SPLIT.category());
		assertEquals(Source.Category.ANIMATIONS, Source.ANIMATION.category());
		assertEquals(Source.Category.OTHER, Source.OFF.category());
		int total = 0;
		for (Source.Category c : Source.Category.values())
		{
			assertFalse(c + " is empty", c.sources().isEmpty());
			total += c.sources().size();
		}
		assertEquals(Source.values().length, total);
	}

	private static Compositor compositor(Settings settings, CompositorTest.TestClock clock)
	{
		DisplayManager displays = new DisplayManager(ArrayList::new, new SideMap(null));
		return new Compositor(displays, settings, m -> Reading.unavailable("none"), clock);
	}

	@Test
	public void aSideCanPlayAnAnimation()
	{
		CompositorTest.TestClock clock = new CompositorTest.TestClock();
		Settings settings = new Settings(null);
		settings.setSource(Side.LEFT, Source.ANIMATION);
		settings.setAnimation(Side.LEFT, Animation.WAVES);
		settings.setSource(Side.RIGHT, Source.OFF);
		Compositor c = compositor(settings, clock);
		c.tick();
		clock.millis += 1500;
		c.tick();
		byte[] one = c.snapshot().left;
		assertTrue(litSum(one) > 0);
		assertEquals(0, litSum(c.snapshot().right));
		clock.millis += 500;
		c.tick();
		assertFalse(Arrays.equals(one, c.snapshot().left));
	}

	@Test
	public void speedChangesHowFastItPlaysWithoutAJump()
	{
		CompositorTest.TestClock clock = new CompositorTest.TestClock();
		Settings settings = new Settings(null);
		settings.setSource(Side.LEFT, Source.ANIMATION);
		settings.setAnimation(Side.LEFT, Animation.WAVES);
		Compositor c = compositor(settings, clock);
		c.tick();
		for (int i = 0; i < 20; i++)
		{
			clock.millis += 100;
			c.tick();
		}
		// Two seconds at normal speed.
		assertTrue(Arrays.equals(Animation.WAVES.render(2.0, Side.LEFT), c.snapshot().left));
		settings.setAnimationSpeed(200);
		for (int i = 0; i < 10; i++)
		{
			clock.millis += 100;
			c.tick();
		}
		// One more second at double speed is two more seconds of animation.
		assertTrue(Arrays.equals(Animation.WAVES.render(4.0, Side.LEFT), c.snapshot().left));
		settings.setAnimationSpeed(1000);
		assertEquals(Settings.MAX_ANIMATION_SPEED, settings.animationSpeed());
	}

	@Test
	public void lockScreenPlaysTheChosenAnimationDimmed()
	{
		CompositorTest.TestClock clock = new CompositorTest.TestClock();
		Settings settings = new Settings(null);
		settings.setLockAction(LockAction.ANIMATION);
		settings.setLockAnimation(Animation.PLASMA);
		Compositor c = compositor(settings, clock);
		c.setLocked(() -> true);
		int brightest = 0;
		for (int i = 0; i < 40; i++)
		{
			clock.millis += 250;
			c.tick();
			brightest = Math.max(brightest, max(c.snapshot().left));
		}
		assertTrue(brightest > 0);
		assertTrue(brightest <= Compositor.LOCK_MAX);
	}

	@Test
	public void oldLockSettingsBecomeTheMatchingAnimation() throws IOException
	{
		Path file = Files.createTempFile("settings", ".properties");
		Files.write(file, "lock.action=breathing\n".getBytes(StandardCharsets.ISO_8859_1));
		Settings breathing = new Settings(file);
		assertEquals(LockAction.ANIMATION, breathing.lockAction());
		assertEquals(Animation.BREATHING, breathing.lockAnimation());
		Files.write(file, "lock.action=fractal\n".getBytes(StandardCharsets.ISO_8859_1));
		Settings fractal = new Settings(file);
		assertEquals(LockAction.ANIMATION, fractal.lockAction());
		assertEquals(Animation.WAVES, fractal.lockAnimation());
		Files.write(file, "lock.action=keep\n".getBytes(StandardCharsets.ISO_8859_1));
		assertEquals(LockAction.KEEP, new Settings(file).lockAction());
	}

	@Test
	public void animationSettingsSurviveARestart() throws IOException
	{
		Path file = Files.createTempFile("settings", ".properties");
		Settings s = new Settings(file);
		s.setSource(Side.RIGHT, Source.ANIMATION);
		s.setAnimation(Side.RIGHT, Animation.LAVA_LAMP);
		s.setLockAction(LockAction.ANIMATION);
		s.setLockAnimation(Animation.AURORA);
		s.setAnimationSpeed(150);
		Settings back = new Settings(file);
		assertEquals(Source.ANIMATION, back.source(Side.RIGHT));
		assertEquals(Animation.LAVA_LAMP, back.animation(Side.RIGHT));
		assertEquals(LockAction.ANIMATION, back.lockAction());
		assertEquals(Animation.AURORA, back.lockAnimation());
		assertEquals(150, back.animationSpeed());
	}

	@Test
	public void starfieldAnimationIsTheSameSkyAsTheStarfieldBar()
	{
		// At full, the bar is the sky below its top line, so every row under it matches
		// (13.5 s falls between shooting stars, which start lower in the bar).
		byte[] anim = Animation.STARFIELD.render(13.5, Side.LEFT);
		byte[] bar = ExtraBars.render(Style.STARFIELD, 1, 13.5, Side.LEFT, Frame.HEIGHT);
		int cap = (int) Math.floor(AnimatedBar.top(1, Frame.HEIGHT));
		int lit = 0;
		for (int y = cap + 1; y < Frame.HEIGHT; y++)
		{
			for (int x = 0; x < Frame.WIDTH; x++)
			{
				int i = Frame.index(x, y);
				assertEquals("pixel " + x + "," + y, bar[i] & 0xFF, anim[i] & 0xFF, 1);
				lit += (anim[i] & 0xFF) > 0 ? 1 : 0;
			}
		}
		assertTrue("stars are lit", lit > 5);
	}

	@Test
	public void starfieldAnimationStarsStayPut()
	{
		// Two frames a tenth of a second apart light the same pixels (stars shimmer, they don't move).
		byte[] a = Animation.STARFIELD.render(20.0, Side.RIGHT);
		byte[] b = Animation.STARFIELD.render(20.1, Side.RIGHT);
		int moved = 0;
		for (int i = 0; i < a.length; i++)
		{
			if (((a[i] & 0xFF) > 0) != ((b[i] & 0xFF) > 0))
			{
				moved++;
			}
		}
		assertTrue("only a shooting star may move, moved " + moved, moved <= 6);
	}
}
