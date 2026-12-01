package app.morphe.extension.youtube.patches;

import java.util.Map;

import app.morphe.extension.shared.Logger;

/**
 * Flyboy Patches: blocks every Short from starting.
 */
@SuppressWarnings("unused")
public class RemoveShortsPatch {

    /**
     * Injection point. Called when a Shorts playback intent loads.
     *
     * @return True to consume the intent, so the Short never opens or plays.
     */
    public static boolean onVideoIntentLoaded(Map<Object, Object> playbackStartDescriptorMap, String videoId) {
        Logger.printDebug(() -> "Blocking Short: " + videoId);
        return true;
    }
}
