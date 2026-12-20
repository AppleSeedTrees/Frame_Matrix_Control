package com.appleseedtrees.framematrix;

/** Where the timer's and the alarm's sounds go; the real one is {@link SoundPlayer}. */
interface SoundOutput
{
	/** Start this sound, stopping any other. */
	void play(AlarmSound sound, boolean loop);

	void stop();

	/** A sound that does nothing, for tests and when there is no sound device. */
	SoundOutput SILENT = new SoundOutput()
	{
		@Override
		public void play(AlarmSound sound, boolean loop)
		{
		}

		@Override
		public void stop()
		{
		}
	};
}
