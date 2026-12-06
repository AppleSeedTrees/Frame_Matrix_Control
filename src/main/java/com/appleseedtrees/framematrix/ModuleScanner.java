package com.appleseedtrees.framematrix;

import com.fazecast.jSerialComm.SerialPort;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;

/** Finds LED Matrix modules by USB ID (32AC:0020) and opens them. */
final class ModuleScanner
{
	private static final Logger log = Logger.getLogger(ModuleScanner.class.getName());

	static final int VID = 0x32AC;
	static final int PID = 0x0020;

	private ModuleScanner()
	{
	}

	static List<SerialPort> findPorts()
	{
		List<SerialPort> out = new ArrayList<>();
		for (SerialPort p : SerialPort.getCommPorts())
		{
			if (p.getVendorID() == VID && p.getProductID() == PID)
			{
				out.add(p);
			}
		}
		return out;
	}

	static List<MatrixDevice> openAll()
	{
		List<MatrixDevice> out = new ArrayList<>();
		for (SerialPort p : findPorts())
		{
			try
			{
				out.add(new MatrixDevice(new JSerialLink(p), p.getSerialNumber()));
			}
			catch (IOException e)
			{
				log.log(Level.WARNING, e.getMessage());
			}
		}
		return out;
	}
}
