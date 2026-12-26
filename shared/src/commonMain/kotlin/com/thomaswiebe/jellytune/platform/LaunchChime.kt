package com.thomaswiebe.jellytune.platform

/** Plays the launch splash chime. No-op when audio cannot start. */
expect fun playLaunchChime()

/** Stops the launch chime if the splash leaves early. */
expect fun stopLaunchChime()
