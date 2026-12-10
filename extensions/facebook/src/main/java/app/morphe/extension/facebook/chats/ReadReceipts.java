/*
 * Copyright 2026 Hushfacebook contributors
 * https://github.com/SysAdminDoC/Hushfacebook
 *
 * Modified for Flyboy Patches, 2026: the switch is read from FlyboySettings, not Hushfacebook's
 * settings, and the log and counters are the small stand-ins in the shim package.
 */
package app.morphe.extension.facebook.chats;

import app.morphe.extension.facebook.settings.FlyboySettings;
import app.morphe.extension.facebook.shim.FamilyNames;
import app.morphe.extension.facebook.shim.HookStatus;

/**
 * What the Hide read receipts patch asks before Facebook tells the sender that you've read a chat.
 *
 * <p>A chat that opens inside Facebook marks a thread read through Mailbox, Messenger's on-device
 * store. Its mark-read makes the future it answers and then posts the call that does the work, and
 * {@link #holdsChatRead} is asked in between. While the switch is on, the future goes back without
 * the call: nothing reaches the sender, and the chat stays unread on this phone too.
 *
 * <p>Off, paused, settings that aren't ready yet, or a failure in here, and Facebook sends the read.
 */
public final class ReadReceipts {
    /** What the diagnostic report counts each time a read is held back. */
    static final String READ_HELD = "chat read held back";

    private ReadReceipts() {
    }

    /** Injection point, in Mailbox's mark-read once its future is made: true hands that back unsent. */
    public static boolean holdsChatRead() {
        try {
            HookStatus.invoked(FamilyNames.READ_RECEIPTS);
            if (!FlyboySettings.get(FlyboySettings.HIDE_READ_RECEIPTS, false)) return false;
            HookStatus.counted(FamilyNames.READ_RECEIPTS, READ_HELD);
            return true;
        } catch (Throwable failure) {
            HookStatus.threw(FamilyNames.READ_RECEIPTS, READ_HELD, failure);
            return false;
        }
    }
}
