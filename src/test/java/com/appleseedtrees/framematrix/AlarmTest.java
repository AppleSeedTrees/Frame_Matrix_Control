package com.appleseedtrees.framematrix;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;

import org.junit.Test;

/** The clock alarm, the sounds made in code, and which sound plays when. */
public class AlarmTest
{
	/** A clock the test moves by hand, starting Monday 21 December 2026 at 06:59:30 UTC. */
	static final class HandClock extends Clock
	{
		long millis = Instant.parse("2026-12-21T06:59:30Z").toEpochMilli();

		@Override
		public ZoneId getZone()
		{
			return ZoneOffset.UTC;
		}

		@Override
		public Clock withZone(ZoneId zone)
		{
			return this;
		}

		@Override
		public Instant instant()
		{
			return Instant.ofEpochMilli(millis);
		}
	}

	private static final LocalTime SEVEN = LocalTime.of(7, 0);

	@Test
	public void ringsAtTheSetMinuteOnce()
	{
		HandClock clock = new HandClock();
		AlarmClock alarm = new AlarmClock(clock);
		assertFalse(alarm.check(true, SEVEN, AlarmRepeat.EVERY_DAY));
		assertEquals(AlarmClock.State.IDLE, alarm.state());
		clock.millis += 31_000;
		assertTrue(alarm.check(true, SEVEN, AlarmRepeat.EVERY_DAY));
		assertEquals(AlarmClock.State.RINGING, alarm.state());
		alarm.stop();
		assertEquals(AlarmClock.State.FADING, alarm.state());
		clock.millis += 2_000;
		// Still 07:00: it doesn't ring a second time for the same minute.
		assertFalse(alarm.check(true, SEVEN, AlarmRepeat.EVERY_DAY));
		assertEquals(AlarmClock.State.IDLE, alarm.state());
	}

	@Test
	public void doesntRingWhenOffOrOnTheWrongDay()
	{
		HandClock clock = new HandClock();
		clock.millis += 31_000;
		assertFalse(new AlarmClock(clock).check(false, SEVEN, AlarmRepeat.EVERY_DAY));
		// 21 December 2026 is a Monday.
		assertFalse(new AlarmClock(clock).check(true, SEVEN, AlarmRepeat.WEEKENDS));
		assertTrue(new AlarmClock(clock).check(true, SEVEN, AlarmRepeat.WEEKDAYS));
	}

	@Test
	public void turningItOnLateDoesntRingForAMissedTime()
	{
		HandClock clock = new HandClock();
		clock.millis += 15 * 60_000;
		assertFalse(new AlarmClock(clock).check(true, SEVEN, AlarmRepeat.EVERY_DAY));
	}

	@Test
	public void snoozeRingsAgainAfterNineMinutes()
	{
		HandClock clock = new HandClock();
		AlarmClock alarm = new AlarmClock(clock);
		clock.millis += 31_000;
		alarm.check(true, SEVEN, AlarmRepeat.EVERY_DAY);
		alarm.snooze();
		clock.millis += 2_000;
		assertEquals(AlarmClock.State.SNOOZED, alarm.state());
		clock.millis += AlarmClock.SNOOZE_MS;
		alarm.check(true, SEVEN, AlarmRepeat.EVERY_DAY);
		assertEquals(AlarmClock.State.RINGING, alarm.state());
		assertTrue(alarm.msRinging() < 1000);
	}

	@Test
	public void stopsByItselfAfterTenMinutes()
	{
		HandClock clock = new HandClock();
		AlarmClock alarm = new AlarmClock(clock);
		alarm.ringNow();
		clock.millis += AlarmClock.RING_MS + 1;
		assertEquals(AlarmClock.State.FADING, alarm.state());
		clock.millis += AlarmClock.FADE_MS + 1;
		assertEquals(AlarmClock.State.IDLE, alarm.state());
	}

	@Test
	public void saysWhenItNextRings()
	{
		LocalDateTime mondayMorning = LocalDateTime.of(2026, 12, 21, 6, 0);
		assertEquals("Rings today at 07:00", AlarmClock.next(true, SEVEN, AlarmRepeat.EVERY_DAY, mondayMorning));
		assertEquals("Rings tomorrow at 07:00", AlarmClock.next(true, SEVEN, AlarmRepeat.EVERY_DAY, mondayMorning.plusHours(2)));
		assertEquals("Rings on Saturday at 07:00", AlarmClock.next(true, SEVEN, AlarmRepeat.WEEKENDS, mondayMorning));
		assertEquals("Alarm off", AlarmClock.next(false, SEVEN, AlarmRepeat.WEEKENDS, mondayMorning));
	}

	@Test
	public void weekdaysAndWeekends()
	{
		LocalDate saturday = LocalDate.of(2026, 12, 26);
		assertFalse(AlarmRepeat.WEEKDAYS.ringsOn(saturday));
		assertTrue(AlarmRepeat.WEEKENDS.ringsOn(saturday));
		assertTrue(AlarmRepeat.ONCE.ringsOn(saturday));
	}

	@Test
	public void everySoundIsMadeAndLoopsWithoutAClick()
	{
		for (AlarmSound s : AlarmSound.values())
		{
			if (s == AlarmSound.NONE || s == AlarmSound.MATCH)
			{
				continue;
			}
			float[] clip = SoundSynth.render(s);
			assertTrue(s + " length", clip.length > SoundSynth.RATE && clip.length < 10 * SoundSynth.RATE);
			float max = 0;
			double energy = 0;
			for (float v : clip)
			{
				assertFalse(s + " NaN", Float.isNaN(v));
				max = Math.max(max, Math.abs(v));
				energy += v * v;
			}
			assertEquals(s + " peak", 0.8, max, 0.001);
			assertTrue(s + " is quiet", energy / clip.length > 1e-4);
			// Silent at both ends, so a loop doesn't click.
			assertEquals(0, clip[0], 1e-6);
			assertEquals(0, clip[clip.length - 1], 0.01);
			// The same every time.
			assertEquals(clip[clip.length / 3], SoundSynth.render(s)[clip.length / 3], 0f);
		}
	}

	@Test
	public void matchPicksTheEndingsOwnSound()
	{
		assertEquals(AlarmSound.UFO, AlarmSound.MATCH.resolve(TimerEnding.STARFIELD));
		assertEquals(AlarmSound.WAVES, AlarmSound.MATCH.resolve(TimerEnding.TIDE));
		assertEquals(AlarmSound.BELL, AlarmSound.BELL.resolve(TimerEnding.TIDE));
		assertNull(AlarmSound.NONE.resolve(TimerEnding.TIDE));
		for (TimerEnding e : TimerEnding.values())
		{
			AlarmSound s = AlarmSound.matching(e);
			assertTrue(s != AlarmSound.NONE && s != AlarmSound.MATCH);
		}
	}

	/** Records what the compositor asks to play. */
	private static final class Recorder implements SoundOutput
	{
		final List<String> calls = new ArrayList<>();

		@Override
		public void play(AlarmSound sound, boolean loop)
		{
			calls.add("play " + sound + (loop ? " loop" : ""));
		}

		@Override
		public void stop()
		{
			calls.add("stop");
		}
	}

	@Test
	public void theAlarmRingsOnTheModulesWithItsSoundAndATimerEndingHasItsOwn() throws Exception
	{
		HandClock clock = new HandClock();
		Settings settings = new Settings(null);
		Compositor c = new Compositor(new DisplayManager(ArrayList::new, new SideMap(null)), settings,
			m -> Reading.unavailable("none"), clock);
		Recorder sound = new Recorder();
		c.setSound(sound);
		settings.setSource(Side.LEFT, Source.OFF);
		settings.setSource(Side.RIGHT, Source.OFF);
		settings.setAlarmOn(true);
		settings.setAlarmTime(SEVEN);
		settings.setAlarmRepeat(AlarmRepeat.ONCE);
		settings.setAlarmEnding(TimerEnding.STARFIELD);
		settings.setAlarmSound(AlarmSound.MATCH);
		c.tick();
		assertTrue(sound.calls.isEmpty());
		clock.millis += 31_000 + 2_000;
		c.tick();
		assertEquals(AlarmClock.State.RINGING, c.alarm().state());
		assertEquals(List.of("play UFO loop"), sound.calls);
		assertFalse("a Once alarm turns itself off", settings.alarmOn());
		// The ending fades in over its first seconds.
		clock.millis += 3_000;
		c.tick();
		assertEquals("still one sound, not restarted", 1, sound.calls.size());
		int lit = 0;
		for (byte b : c.snapshot().left)
		{
			lit += (b & 0xFF) > 0 ? 1 : 0;
		}
		assertTrue("the ending shows", lit > 0);
		c.alarm().stop();
		c.tick();
		assertEquals("stop", sound.calls.get(sound.calls.size() - 1));

		settings.setTimerSound(AlarmSound.BELL);
		c.countdown().start(1);
		clock.millis += 1_500;
		c.tick();
		assertEquals("play Bell loop", sound.calls.get(sound.calls.size() - 1));
		c.countdown().cancel();
		c.tick();
		assertEquals("stop", sound.calls.get(sound.calls.size() - 1));
	}

	@Test
	public void alarmSettingsSurviveARestart() throws IOException
	{
		Path file = Files.createTempFile("settings", ".properties");
		Settings s = new Settings(file);
		assertFalse(s.alarmOn());
		assertEquals(LocalTime.of(7, 0), s.alarmTime());
		s.setAlarmOn(true);
		s.setAlarmTime(LocalTime.of(6, 45));
		s.setAlarmRepeat(AlarmRepeat.WEEKENDS);
		s.setAlarmEnding(TimerEnding.TIDE);
		s.setAlarmSound(AlarmSound.WAVES);
		s.setTimerSound(AlarmSound.NONE);
		s.setSoundVolume(35);
		Settings back = new Settings(file);
		assertTrue(back.alarmOn());
		assertEquals(LocalTime.of(6, 45), back.alarmTime());
		assertEquals(AlarmRepeat.WEEKENDS, back.alarmRepeat());
		assertEquals(TimerEnding.TIDE, back.alarmEnding());
		assertEquals(AlarmSound.WAVES, back.alarmSound());
		assertEquals(AlarmSound.NONE, back.timerSound());
		assertEquals(35, back.soundVolume());
	}
}
