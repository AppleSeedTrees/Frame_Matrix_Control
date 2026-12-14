package com.appleseedtrees.framematrix;

import java.io.IOException;
import java.util.Arrays;

/**
 * One LED Matrix module. Speaks the inputmodule-rs serial protocol:
 * every command is {@code 0x32 0xAC <id> <params>}.
 *
 * <p>The firmware parses one command per USB read and drops anything else in
 * the same packet, so every command is written on its own followed by a short
 * pause.
 */
public final class MatrixDevice implements AutoCloseable
{
	static final int CMD_BRIGHTNESS = 0x00;
	static final int CMD_SLEEP = 0x03;
	static final int CMD_STAGE_COL = 0x07;
	static final int CMD_FLUSH_COLS = 0x08;
	static final int CMD_VERSION = 0x20;

	/** Pause after each command, in ms. 5 ms was reliable on Jay's modules. */
	static final long WRITE_GAP_MS = 5;

	private final SerialLink link;
	private final String serialNumber;
	private byte[] lastShown;

	public MatrixDevice(SerialLink link, String serialNumber)
	{
		this.link = link;
		this.serialNumber = serialNumber == null ? "" : serialNumber;
	}

	public String serialNumber()
	{
		return serialNumber;
	}

	public String portName()
	{
		return link.name();
	}

	/** Hardware brightness. The app keeps this at 255 and dims in software. */
	public void setHardwareBrightness(int value) throws IOException
	{
		command(CMD_BRIGHTNESS, (byte) Shading.clamp(value, 0, 255));
	}

	public void sleep(boolean sleeping) throws IOException
	{
		command(CMD_SLEEP, (byte) (sleeping ? 1 : 0));
		if (sleeping)
		{
			lastShown = null;
		}
	}

	/** Firmware version as "major.minor.patch", or null if the module did not answer. */
	public String version() throws IOException
	{
		link.write(new byte[]{0x32, (byte) 0xAC, CMD_VERSION});
		byte[] r = link.read(32, 500);
		if (r.length < 3)
		{
			return null;
		}
		int major = r[0] & 0xFF;
		int minor = (r[1] & 0xF0) >> 4;
		int patch = r[1] & 0x0F;
		return major + "." + minor + "." + patch + ((r[2] & 1) != 0 ? "-pre" : "");
	}

	/**
	 * Show an image of logical levels (column-major, see {@link Frame}).
	 *
	 * @param force send even if it matches what is already shown (keepalive)
	 * @return true if anything was written
	 */
	public boolean show(byte[] image, Shading shading, boolean force) throws IOException
	{
		Update update = prepare(image, shading, force);
		if (update == null)
		{
			return false;
		}
		for (byte[] cmd : update.commands)
		{
			write(cmd);
		}
		update.done();
		return true;
	}

	/**
	 * The commands that would show an image, without sending them, so several
	 * modules can be written in turn and share one pause between commands.
	 *
	 * @return null if the module already shows this image and {@code force} is not set
	 */
	Update prepare(byte[] image, Shading shading, boolean force)
	{
		byte[] mapped = new byte[Frame.PIXELS];
		for (int i = 0; i < Frame.PIXELS; i++)
		{
			mapped[i] = (byte) shading.map(image[i] & 0xFF);
		}
		if (!force && lastShown != null && Arrays.equals(mapped, lastShown))
		{
			return null;
		}
		byte[][] commands = new byte[Frame.WIDTH + 1][];
		for (int x = 0; x < Frame.WIDTH; x++)
		{
			byte[] cmd = new byte[4 + Frame.HEIGHT];
			cmd[0] = 0x32;
			cmd[1] = (byte) 0xAC;
			cmd[2] = CMD_STAGE_COL;
			cmd[3] = (byte) x;
			System.arraycopy(mapped, x * Frame.HEIGHT, cmd, 4, Frame.HEIGHT);
			commands[x] = cmd;
		}
		commands[Frame.WIDTH] = new byte[]{0x32, (byte) 0xAC, CMD_FLUSH_COLS};
		return new Update(mapped, commands);
	}

	/** Send one command with no pause; the caller waits {@link #WRITE_GAP_MS} before this module's next one. */
	void send(byte[] cmd) throws IOException
	{
		link.write(cmd);
	}

	/** A prepared image: its commands, and what the module shows once they are all sent. */
	final class Update
	{
		final byte[][] commands;
		private final byte[] mapped;

		private Update(byte[] mapped, byte[][] commands)
		{
			this.mapped = mapped;
			this.commands = commands;
		}

		/** Call after every command was sent. */
		void done()
		{
			lastShown = mapped;
		}
	}

	private void command(int id, byte... params) throws IOException
	{
		byte[] cmd = new byte[3 + params.length];
		cmd[0] = 0x32;
		cmd[1] = (byte) 0xAC;
		cmd[2] = (byte) id;
		System.arraycopy(params, 0, cmd, 3, params.length);
		write(cmd);
	}

	private void write(byte[] cmd) throws IOException
	{
		link.write(cmd);
		try
		{
			Thread.sleep(WRITE_GAP_MS);
		}
		catch (InterruptedException e)
		{
			Thread.currentThread().interrupt();
			throw new IOException("interrupted", e);
		}
	}

	@Override
	public void close()
	{
		link.close();
	}
}
