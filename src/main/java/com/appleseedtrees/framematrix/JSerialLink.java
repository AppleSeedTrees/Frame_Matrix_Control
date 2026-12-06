package com.appleseedtrees.framematrix;

import com.fazecast.jSerialComm.SerialPort;
import java.io.IOException;
import java.util.Arrays;

/** {@link SerialLink} over a real USB serial port, using jSerialComm. */
final class JSerialLink implements SerialLink
{
	private final SerialPort port;

	JSerialLink(SerialPort port) throws IOException
	{
		this.port = port;
		port.setBaudRate(115200);
		port.setComPortTimeouts(SerialPort.TIMEOUT_READ_SEMI_BLOCKING | SerialPort.TIMEOUT_WRITE_BLOCKING, 500, 500);
		if (!port.openPort())
		{
			throw new IOException("could not open " + port.getSystemPortPath()
				+ " (on Linux, check you are in the group that owns it, e.g. uucp or dialout)");
		}
	}

	@Override
	public void write(byte[] data) throws IOException
	{
		int n = port.writeBytes(data, data.length);
		if (n != data.length)
		{
			throw new IOException("write to " + name() + " failed (" + n + ")");
		}
	}

	@Override
	public byte[] read(int max, int timeoutMs) throws IOException
	{
		port.setComPortTimeouts(SerialPort.TIMEOUT_READ_SEMI_BLOCKING | SerialPort.TIMEOUT_WRITE_BLOCKING, timeoutMs, 500);
		byte[] buf = new byte[max];
		int n = port.readBytes(buf, max);
		if (n < 0)
		{
			throw new IOException("read from " + name() + " failed");
		}
		return Arrays.copyOf(buf, n);
	}

	@Override
	public String name()
	{
		return port.getSystemPortPath();
	}

	@Override
	public void close()
	{
		port.closePort();
	}
}
